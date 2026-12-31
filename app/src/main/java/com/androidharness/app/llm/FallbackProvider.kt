package com.androidharness.app.llm

import com.androidharness.app.agent.RetryPolicy
import com.androidharness.app.agent.StreamRetrier
import com.androidharness.app.agent.TaskBudget
import com.androidharness.app.agent.ThinkingSpecs
import com.androidharness.app.agent.stallGuard
import com.androidharness.app.core.ChatMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.transform
import kotlin.coroutines.coroutineContext

internal enum class FallbackFailureKind { QUOTA, TRANSIENT, TERMINAL }

/** 途切れたモデルを休ませる長さ（12/29）。上限の既定 10 分より短くし、他のモデルが休み中の夜に枠を空け過ぎない。 */
internal const val STALL_COOL_MS = 5 * 60_000L

/** 返事の途中で通信が切れた失敗か（12/29）。途切れと同じく、そのモデルを [STALL_COOL_MS] 休ませる対象。 */
internal fun midStreamCut(message: String): Boolean =
    Regex("connection abort|connection reset|unexpected end of stream", RegexOption.IGNORE_CASE).containsMatchIn(message)

internal fun fallbackFailureKind(failure: StreamEvent.Failure, cause: Throwable? = null): FallbackFailureKind {
    if (failure.code == 401 || failure.code == 403) return FallbackFailureKind.TERMINAL
    val quotaCodes = setOf(HarnessFreeLimit.QUOTA_CODE, "insufficient_quota", "quota_exceeded", "credit_balance_too_low",
        "subscription_sharing_usage_limit_exceeded", "usage_limit_reached", "billing_hard_limit_reached")
    val quotaText = Regex("insufficient[_ ]quota|quota (?:is )?(?:exceeded|exhausted)|exceeded.{0,30}quota|" +
        "insufficient (?:credits|balance)|credit balance.{0,20}(?:low|exhausted)|usage limit (?:reached|exceeded)", RegexOption.IGNORE_CASE)
    if (failure.errorCode?.lowercase() in quotaCodes || failure.code == 402 ||
        ((failure.code == null || failure.code == 429) && quotaText.containsMatchIn(failure.message))) return FallbackFailureKind.QUOTA
    if (failure.retryable == false) return FallbackFailureKind.TERMINAL
    val transientCode = failure.code == null && failure.errorCode?.lowercase() in setOf(
        "rate_limit_exceeded", "rate_limit_error", "resource_exhausted", "overloaded_error", "unavailable", "deadline_exceeded")
    return if (transientCode || RetryPolicy.isRetryable(cause, failure.message, failure.code)) FallbackFailureKind.TRANSIENT else FallbackFailureKind.TERMINAL
}

/** Each destination uses its own credentials. Only explicitly configured routes can be attempted. */
class FallbackProvider(
    private val factory: (ProviderConfig) -> LlmProvider,
    private val resolve: suspend (FallbackTarget) -> ProviderConfig?,
    private val keyFor: suspend (ProviderConfig) -> String,
    private val destination: (ProviderConfig) -> String = { it.baseUrl.trimEnd('/').lowercase() },
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    private val stallTimeoutMs: Long = com.androidharness.app.agent.StreamRetrier.DEFAULT_STALL_TIMEOUT_MS,
    /** The live Settings value; read per attempt so a change applies on the next request. */
    private val currentStallTimeoutMs: (suspend () -> Long)? = null,
) : LlmProvider {
    private var primary: ProviderConfig? = null
    private var managedChanged = false
    override fun streamChat(config: ProviderConfig, apiKey: String, systemPrompt: String,
        messages: List<ChatMessage>, tools: List<ToolSchema>, options: RequestOptions): Flow<StreamEvent> = flow {
        val consent = coroutineContext[FallbackRun]
        if (consent == null) {
            factory(config).streamChat(config, apiKey, systemPrompt, messages, tools, options).collect {
                if (it is StreamEvent.Failure && ModelCooldown.enabled && ModelCooldown.permanent(it.message)) ModelCooldown.cool(config.id, config.model, ModelCooldown.PERMANENT_MS, "直らない失敗：" + it.message.take(400))
                emit(it)
            }
            return@flow
        }
        var current = config
        val original = primary ?: config.also { primary = it }
        val tried = mutableSetOf(FallbackTarget(current.id, current.model), FallbackTarget(original.id, original.model))
        var attempts = 0
        // One group per turn keeps every retry and failover attempt together in the console.
        val debugGroup = options.debugGroup ?: java.util.UUID.randomUUID().toString()
        // Counts every send of this turn, including failover hops (attempts resets per provider).
        var debugAttempts = 0
        var lastFailure: StreamEvent.Failure? = null
        val initialPolicy = consent.policy()
        val approvedPrimary = consent.primary ?: original
        val rootDestination = destination(approvedPrimary)
        fun allowed(candidate: ProviderConfig, policy: FallbackPolicy): Boolean =
            if (policy.sameProviderOnly) candidate.id == approvedPrimary.id && destination(candidate) == rootDestination
            else (candidate.id == approvedPrimary.id && destination(candidate) == rootDestination) ||
                FallbackTarget(candidate.id, candidate.model) in policy.targets
        if (initialPolicy?.enabled == true && !allowed(current, initialPolicy)) {
            emit(StreamEvent.Failure("${current.name} is outside this chat's allowed fallback routes. Review Fallbacks or the subagent model.", retryable = false))
            return@flow
        }
        if (initialPolicy == null || !initialPolicy.enabled) {
            if (managedChanged && (current.id != original.id || current.model != original.model)) {
                emit(StreamEvent.Failure("Fallback routing changed. Review the model before continuing.", retryable = false))
                return@flow
            }
            val key = apiKey
            if (key.isBlank()) emit(StreamEvent.Failure("${current.name}: credentials are unavailable. Reconnect this provider.", retryable = false))
            else factory(current).streamChat(current, key, systemPrompt, messages, tools, options).collect { emit(it) }
            return@flow
        }
        // 使用量の上限などで休ませているモデルは飛ばし、休んでいない切り替え先から始める（12/16 利用者の決定：無料分を使い回して止まらない）。
        if (ModelCooldown.enabled && ModelCooldown.isCooling(current.id, current.model)) {
            for (target in FallbackDefer.order(initialPolicy.targets)) {
                if (target in tried || ModelCooldown.isCooling(target.providerId, target.model)) continue
                val candidate = resolve(target) ?: continue
                if (!allowed(candidate, initialPolicy) || keyFor(candidate).isBlank()) continue
                current = candidate
                managedChanged = true
                tried += target
                emit(StreamEvent.ProviderChanged(current, "Resting model skipped · using ${current.name} · ${current.model}", persistSelection = false))
                break
            }
        }
        while (true) {
            coroutineContext[TaskBudget]?.check()
            if (lastFailure != null && consent.policy()?.enabled != true) {
                emit(lastFailure.copy(retryable = false))
                return@flow
            }
            if (current.id != original.id || current.model != original.model) {
                val live = consent.policy()?.takeIf { it.enabled && it.valid() }
                if (live == null || FallbackTarget(current.id, current.model) !in live.targets ||
                    !allowed(current, live)) {
                    emit(StreamEvent.Failure("Fallback routing changed. Choose a model or resume after reviewing Fallbacks.", retryable = false))
                    return@flow
                }
            }
            var output = false
            var failure: StreamEvent.Failure? = null
            var cause: Throwable? = null
            val key = keyFor(current)
            if (key.isBlank()) {
                emit(StreamEvent.Failure("${current.name}: credentials are unavailable. Reconnect this provider.", retryable = false))
                return@flow
            }
            val beforeSend = consent.policy()?.takeIf { it.enabled && it.valid() }
            val selectedConnection = current.id == approvedPrimary.id && destination(current) == rootDestination
            if ((beforeSend == null && (!selectedConnection || lastFailure != null)) ||
                (beforeSend != null && !allowed(current, beforeSend))) {
                emit(StreamEvent.Failure("Fallback routing changed. Review Fallbacks before continuing.", retryable = false))
                return@flow
            }
            val timeout = if (com.androidharness.app.local.LocalModelCatalog.isLocal(current.id)) 600_000 else currentStallTimeoutMs?.invoke() ?: stallTimeoutMs
            // What this attempt actually asks the model to reason with, so the
            // stall guard's first-output window matches the work requested.
            val attemptThinking = ThinkingSpecs.resolvedForModel(current.model, options.thinking,
                ModelsDev.providerKeyFor(current.baseUrl)).level
            flow {
                factory(current).streamChat(current, key, systemPrompt, messages, tools,
                    options.copy(thinking = attemptThinking,
                        debugGroup = debugGroup, debugAttempt = ++debugAttempts))
                    .collect { emit(it) }
            }.flattenEvents().stallGuard(timeout, StreamRetrier.firstOutputWindow(timeout, attemptThinking, current)).catch { e ->
                when (e) {
                    is com.androidharness.app.agent.StreamStalledException -> {
                        // 12/29：途切れは 24h 39 回のうち 36 回が同じモデル（poolside/laguna-xs-2.1・その日の実行の半分）に偏り、
                        // 作業が中断してまた同じモデルで始まっていた。途切れたモデルを短く休ませ、次の作業・再開は別のモデルで始める
                        // （休みが明けて 15 分以内にまた途切れれば cool が倍にする）。端末のモデルは休ませない。
                        if (ModelCooldown.enabled && !com.androidharness.app.local.LocalModelCatalog.isLocal(current.id)) {
                            ModelCooldown.cool(current.id, current.model, STALL_COOL_MS, "返事が途切れた")
                            com.androidharness.app.automation.FeatureUsage.hit("stallCooled")
                        }
                        emit(StreamEvent.Failure(com.androidharness.app.agent.stalledMessage(e.silentMs)))
                    }
                    is CancellationException -> throw e
                    is com.androidharness.app.agent.TaskPaused -> throw e
                    else -> {
                        cause = e
                        emit(StreamEvent.Failure(e.message ?: "Provider request failed", code = (e as? ApiException)?.code,
                            errorCode = (e as? ApiException)?.errorCode))
                    }
                }
            }.takeWhile { event ->
                if (event is StreamEvent.Failure) { failure = event; false }
                else {
                    if (event.hasResponseOutput()) output = true
                    emit(event)
                    true
                }
            }.collect { }
            val failed = failure ?: run { if (ModelCooldown.enabled) ModelCooldown.succeeded(current.id, current.model); return@flow }
            lastFailure = failed
            val kind = fallbackFailureKind(failed, cause)
            // 送る量や回数の上限（413・429）と使い切り（402 など）は、そのモデルをしばらく休ませる。
            val rotate = ModelCooldown.enabled
            val limited = rotate && (kind == FallbackFailureKind.QUOTA || failed.code == 413 || failed.code == 429)
            if (limited) ModelCooldown.limited(current.id, current.model, failed.message, failed.retryAfterSeconds?.toLong())
            if (rotate && ModelCooldown.permanent(failed.message)) ModelCooldown.cool(current.id, current.model, ModelCooldown.PERMANENT_MS, "直らない失敗：" + failed.message.take(400))
            // 返事が始まる前の失敗なら、モデル固有の失敗（提供終了・道具の非対応など）でも次のモデルへ進む。
            if (output || (!rotate && kind == FallbackFailureKind.TERMINAL)) {
                // 12/29 18:32：返事の途中で通信が切れた（Software caused connection abort）24h 18 回のうち 16 回が途切れと同じ
                // poolside/laguna-xs-2.1 で、途切れ（StreamStalledException）と違い休ませていなかった。途切れと同じく短く休ませる。
                if (output && rotate && midStreamCut(failed.message) &&
                    !com.androidharness.app.local.LocalModelCatalog.isLocal(current.id)) {
                    ModelCooldown.cool(current.id, current.model, STALL_COOL_MS, "返事が途切れた")
                    com.androidharness.app.automation.FeatureUsage.hit("abortCooled")
                }
                emit(failed.copy(retryable = false))
                return@flow
            }
            // 12/31 12:32：ここで 70 字に切ってから渡していたので、ModelCooldown.shortReason が誤りの JSON の message を取り出せず、Gemini の 400 が「Requests end」で切れたままだった。長めに渡し、縮めるのは shortReason に任せる。
            if (kind == FallbackFailureKind.TERMINAL && !limited) ModelCooldown.cool(current.id, current.model, ModelCooldown.BROKEN_MS, "使えない失敗：" + failed.message.take(400))
            val policy = consent.policy()?.takeIf { it.enabled && it.valid() }
            if (policy == null) { emit(failed.copy(retryable = false)); return@flow }
            if (kind == FallbackFailureKind.TRANSIENT && !limited && attempts < policy.retries) {
                attempts++
                val wait = RetryPolicy.delayMs(attempts)
                emit(StreamEvent.Retrying(attempts, wait, "${current.name}: ${failed.message.take(160)}"))
                sleep(wait)
                continue
            }
            val currentIndex = if (managedChanged) policy.targets.indexOf(FallbackTarget(current.id, current.model)) else -1
            var next: ProviderConfig? = null
            // 順に回す：今のモデルの次から最後まで、続けて先頭から今のモデルの手前まで。休ませているものは飛ばす。
            val rotated = if (rotate) policy.targets.drop(currentIndex + 1) + policy.targets.take((currentIndex + 1).coerceAtLeast(0))
                else policy.targets.drop(currentIndex + 1)
            // 12/26：打ち切り・検証の不合格が多いモデルは、切り替え先でも後回しにする（[FallbackDefer]）。
            val ordered = if (rotate) FallbackDefer.order(rotated) else rotated
            for (target in ordered) {
                if (target in tried || (rotate && ModelCooldown.isCooling(target.providerId, target.model))) continue
                val livePolicy = consent.policy()?.takeIf { it.enabled && it.valid() } ?: break
                if (target !in livePolicy.targets) continue
                val candidate = resolve(target) ?: continue
                if (!allowed(candidate, livePolicy)) continue
                if (keyFor(candidate).isBlank()) continue
                next = candidate
                break
            }
            val livePolicy = consent.policy()?.takeIf { it.enabled && it.valid() }
            if (next == null || livePolicy == null || FallbackTarget(next.id, next.model) !in livePolicy.targets ||
                !allowed(next, livePolicy)) {
                if (limited) ModelCooldown.recordAllLimited()
                emit(failed.copy(message = "${current.name}: ${failed.message}\nNo allowed fallback model could continue. Review Fallbacks in the model picker.", retryable = false))
                return@flow
            }
            // 12/26：後回しにしなければ選ばれていたはずの切り替え先が、打ち切り・検証の不合格が多いモデルだったか（記録用）。
            if (rotate && FallbackDefer.models.isNotEmpty()) runCatching {
                val plain = rotated.firstOrNull { t -> t !in tried && !ModelCooldown.isCooling(t.providerId, t.model) && t in livePolicy.targets }
                if (plain != null && plain.model in FallbackDefer.models) com.androidharness.app.automation.FeatureUsage.hit(
                    if (next.model in FallbackDefer.models) com.androidharness.app.automation.FeatureUsage.FALLBACK_PRONE_KEPT
                    else com.androidharness.app.automation.FeatureUsage.FALLBACK_PRONE_SKIPPED)
            }
            current = next
            managedChanged = true
            lastFailure = null
            tried += FallbackTarget(current.id, current.model)
            attempts = 0
            val reason = if (kind == FallbackFailureKind.QUOTA) "Quota exhausted" else "Temporary failure after retries"
            emit(StreamEvent.ProviderChanged(current, "$reason · switched to ${current.name} · ${current.model}", persistSelection = false))
        }
    }
}

private fun Flow<StreamEvent>.flattenEvents(): Flow<StreamEvent> = transform { event ->
    suspend fun send(value: StreamEvent) {
        if (value is StreamEvent.Batch) value.events.forEach { send(it) } else emit(value)
    }
    send(event)
}

internal fun StreamEvent.hasResponseOutput(): Boolean = when (this) {
    is StreamEvent.TextDelta -> text.isNotEmpty()
    is StreamEvent.ThinkingDelta -> text.isNotEmpty()
    is StreamEvent.ToolCallDelta, is StreamEvent.ToolCallReady, is StreamEvent.ToolCallBatch,
    is StreamEvent.Usage, is StreamEvent.Done -> true
    is StreamEvent.Batch -> events.any { it.hasResponseOutput() }
    else -> false
}
