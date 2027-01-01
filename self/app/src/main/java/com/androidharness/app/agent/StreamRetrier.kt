package com.androidharness.app.agent
import com.androidharness.app.llm.ProviderConfig
import com.androidharness.app.llm.RequestOptions
import com.androidharness.app.llm.StreamEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Proof of life for a stream under [stallGuard]. The SSE reader calls
 * [touch] for every line it reads, keep-alive comments included, so a
 * provider that is still reasoning but sends only pings is not mistaken for
 * a dead one. Nested guards share the signal through [parent].
 */
internal class StreamActivity(private val parent: StreamActivity?) :
    AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<StreamActivity>

    internal val signals = Channel<Unit>(Channel.CONFLATED)

    fun touch() {
        signals.trySend(Unit)
        parent?.touch()
    }
}

/** Thrown by [stallGuard] when the connection went quiet for the whole window. */
internal class StreamStalledException(val silentMs: Long) : IOException(stalledMessage(silentMs))

internal fun stalledMessage(silentMs: Long): String =
    "Stream stalled - no data received for ${StreamRetrier.formatStall(silentMs)} (timed out)"

/**
 * Thrown by [repetitionGuard] when the model starts emitting the same text
 * block repeatedly (classic generation loop). Treated as a terminal failure
 * for the attempt so the caller can surface a clear error instead of letting
 * the UI fill with the same paragraph forever.
 */
internal class StreamRepetitionException(
    val repeatedUnit: String,
    val repeatCount: Int,
) : IOException(repetitionMessage(repeatedUnit, repeatCount))

internal fun repetitionMessage(unit: String, count: Int): String {
    val preview = unit.take(80).replace("\n", " ").trim()
    val suffix = if (unit.length > 80) "…" else ""
    return "Stream repetition detected - the same block (≈${unit.length} chars) was emitted $count times in a row: \"$preview$suffix\""
}

/**
 * Detects pathological text repetition inside a single generation stream.
 * Content-agnostic: no keyword / sentence denylist.
 *
 * Two complementary checks (either one triggers):
 *
 * 1. **Consecutive exact repeats**  
 *    A suffix of length ≥ [minUnitLen] appears contiguously ≥ [maxRepeats] times.
 *    Catches classic "AAAA…" loops.
 *
 * 2. **High-frequency reappearance of a long window**  
 *    The most recent window of length [windowLen] also occurs ≥ [maxWindowHits]
 *    times inside the recent buffer (non-overlapping scan).  
 *    Catches "slightly rephrased but same paragraph over and over" loops
 *    that the strict consecutive check can miss.
 *
 * Short units are ignored so normal prose, lists, and code that reuse short
 * patterns do not false-positive. Buffer is bounded to keep cost linear.
 */
internal class OutputRepetitionDetector(
    private val minUnitLen: Int = 48,
    private val maxRepeats: Int = 3,
    private val windowLen: Int = 96,
    private val maxWindowHits: Int = 4,
    private val maxBufferChars: Int = 12_288,
) {
    private val buffer = StringBuilder()

    /** Feed newly emitted text. Returns true when a loop has been detected. */
    fun feed(text: String): Boolean {
        if (text.isEmpty()) return false
        buffer.append(text)
        if (buffer.length > maxBufferChars) {
            buffer.delete(0, buffer.length - maxBufferChars)
        }
        return detectConsecutive() || detectFrequentWindow()
    }

    fun reset() {
        buffer.clear()
    }

    /** Classic consecutive exact-block repetition. */
    private fun detectConsecutive(): Boolean {
        val s = buffer
        val len = s.length
        if (len < minUnitLen * maxRepeats) return false

        var unitLen = minOf(minUnitLen * 4, len / maxRepeats)
        while (unitLen >= minUnitLen) {
            if (len < unitLen * maxRepeats) {
                unitLen = unitLen / 2
                continue
            }
            val unitStart = len - unitLen
            var count = 1
            var pos = unitStart
            while (pos >= unitLen) {
                val prevStart = pos - unitLen
                if (!regionEquals(s, prevStart, unitStart, unitLen)) break
                count++
                pos = prevStart
                if (count >= maxRepeats) return true
            }
            unitLen = if (unitLen > minUnitLen * 2) unitLen / 2 else unitLen - 6
        }
        return false
    }

    /**
     * Non-consecutive but dense reappearance of the latest window.
     * Catches loops that insert small variations between near-identical blocks.
     */
    private fun detectFrequentWindow(): Boolean {
        val s = buffer
        val len = s.length
        if (len < windowLen * maxWindowHits) return false

        val windowStart = len - windowLen
        var hits = 1
        var pos = windowStart - windowLen
        // Non-overlapping backward scan; stop early once threshold is reached.
        while (pos >= 0) {
            if (regionEquals(s, pos, windowStart, windowLen)) {
                hits++
                if (hits >= maxWindowHits) return true
                pos -= windowLen
            } else {
                // Small step to tolerate minor insertions/deletions between repeats.
                pos -= windowLen / 4
            }
        }
        return false
    }

    private fun regionEquals(s: CharSequence, a: Int, b: Int, n: Int): Boolean {
        var i = 0
        while (i < n) {
            if (s[a + i] != s[b + i]) return false
            i++
        }
        return true
    }

    /** For diagnostics / exception message. */
    fun lastUnit(approxLen: Int = 128): String {
        val s = buffer.toString()
        return s.takeLast(approxLen.coerceAtMost(s.length))
    }
}

/**
 * Fails a silent stream instead of hanging forever: the SSE client's read
 * timeout is infinite by design, so a dead gateway that keeps the socket open
 * would stall a request indefinitely. Any event or any line on the wire
 * (see [StreamActivity]) resets the window. Before the first output the
 * window is [firstOutputTimeoutMs], since a model may reason for minutes
 * before it says anything. Throws [StreamStalledException], which
 * [StreamRetrier] routes into the normal retry policy.
 *
 * Only real output ends that longer window. The client emits its own notices
 * ([StreamEvent.ThinkingConfigured], [StreamEvent.ProviderChanged],
 * [StreamEvent.Retrying]) before the provider has sent a byte, and counting
 * those as output used to drop every reasoning request back to the plain
 * window at t=0.
 */
internal fun <T> Flow<T>.stallGuard(timeoutMs: Long = StreamRetrier.DEFAULT_STALL_TIMEOUT_MS, firstOutputTimeoutMs: Long = timeoutMs): Flow<T> {
    val upstream = this
    return channelFlow {
        val activity = StreamActivity(currentCoroutineContext()[StreamActivity])
        val produced = AtomicBoolean(false)
        val watchdog = launch {
            while (true) {
                val limit = if (produced.get()) timeoutMs else maxOf(timeoutMs, firstOutputTimeoutMs)
                withTimeoutOrNull(limit) { activity.signals.receive() } ?: throw StreamStalledException(limit)
            }
        }
        withContext(activity) {
            upstream.collect { event ->
                if (event !is StreamEvent || !event.isLocalNotice()) produced.set(true)
                activity.touch()
                send(event)
                activity.touch()
            }
        }
        watchdog.cancel()
    }
}

/**
 * Aborts a stream that has started repeating the same long text block.
 * Uses [OutputRepetitionDetector]; see its docs for the detection rules.
 *
 * Text is extracted generically so the guard stays independent of the exact
 * sealed hierarchy of [StreamEvent] (deltas, batches, tool payloads, …).
 * Local notices (ThinkingConfigured / ProviderChanged / Retrying) are ignored.
 *
 * The exception is terminal for the attempt (same policy as a non-retryable
 * failure): re-emitting the loop would only duplicate UI content.
 */
internal fun Flow<StreamEvent>.repetitionGuard(
    minUnitLen: Int = 64,
    maxRepeats: Int = 3,
): Flow<StreamEvent> {
    val upstream = this
    return channelFlow {
        val detector = OutputRepetitionDetector(minUnitLen = minUnitLen, maxRepeats = maxRepeats)
        upstream.collect { event ->
            if (!event.isLocalNotice()) {
                val text = event.extractEmittedText()
                if (text != null && detector.feed(text)) {
                    val unit = detector.lastUnit()
                    throw StreamRepetitionException(unit, maxRepeats)
                }
            }
            send(event)
        }
    }
}

/**
 * Best-effort extraction of user-visible text from a stream event.
 * Handles Batch recursively and falls back to common property names
 * (text / content / delta / message) so the guard works even when new
 * event subtypes are added without updating this file.
 */
private fun StreamEvent.extractEmittedText(): String? {
    return when (this) {
        is StreamEvent.Batch -> {
            val parts = events.mapNotNull { it.extractEmittedText() }
            if (parts.isEmpty()) null else parts.joinToString("")
        }
        else -> textFromCommonProperties(this)
    }
}

private fun textFromCommonProperties(event: Any): String? {
    val names = arrayOf("text", "content", "delta", "message", "outputText", "value")
    for (name in names) {
        try {
            val field = event.javaClass.getDeclaredField(name)
            field.isAccessible = true
            val v = field.get(event)
            when (v) {
                is String -> if (v.isNotEmpty()) return v
                is CharSequence -> if (v.isNotEmpty()) return v.toString()
            }
        } catch (_: Exception) {
            // field missing or inaccessible — try next name
        }
    }
    // Some payloads nest the text one level deeper (e.g. data class with a "delta" object).
    try {
        val deltaField = event.javaClass.getDeclaredField("delta")
        deltaField.isAccessible = true
        val nested = deltaField.get(event) ?: return null
        return textFromCommonProperties(nested)
    } catch (_: Exception) {
        return null
    }
}

/** Events this client emits itself, before the provider has sent anything. */
private fun StreamEvent.isLocalNotice(): Boolean = when (this) {
    is StreamEvent.ThinkingConfigured, is StreamEvent.ProviderChanged, is StreamEvent.Retrying -> true
    is StreamEvent.Batch -> events.all { it.isLocalNotice() }
    else -> false
}

/**
 * The single shared retry wrapper for every streamed LLM request the engine
 * makes, main turn, subagent turn, compaction. Transient failures (HTTP
 * 408/429/5xx, network drops, stalled gateways) are retried with
 * [RetryPolicy]'s backoff; permanent errors surface at once.
 *
 * A failure only retries while the attempt produced no output at all:
 * re-emitting deltas the UI already showed would duplicate them. Each call
 * site states which of its buffers count as output via [hasOutput] and
 * resets its buffers per attempt via [onAttemptStart]. In-band failures
 * ([StreamEvent.Failure]) and thrown exceptions are classified identically.
 */
internal object StreamRetrier {

    /** 429/quota を表すメッセージかどうかを語境界で判定する。 */
    private val RATE_LIMIT_MESSAGE = Regex(
        """(?ix)(\b429\b|rate\s+limit|too\s+many\s+requests|quota\s+exceeded|insufficient\s+quota|resource\s+exhausted)"""
    )

    /** コンテキスト上限・トークン上限はレート制限ではないため除外する。 */
    private val CONTEXT_LIMIT_MESSAGE = Regex(
        """(?ix)(context\s+(length|window|limit)|maximum\s+(context|tokens)|too\s+(long|large)|token\s+limit|prompt\s+too\s+long)"""
    )

    /**
     * 429 以外のエラーをレート制限と誤判定しないためのメッセージ判定。
     *
     * コンテキスト上限（context length / max tokens）は "limit" を含むため先に除外し、
     * 残りは語境界で "rate limit" / "429" / "too many requests" 等だけを拾う。
     * internal: 単体テストから直接検証できるようにする。
     */
    internal fun isRateLimitMessage(failure: String?): Boolean {
        val text = failure?.lowercase() ?: return false
        if (CONTEXT_LIMIT_MESSAGE.containsMatchIn(text)) return false
        return RATE_LIMIT_MESSAGE.containsMatchIn(text)
    }

    /** Error text used when the stream stalled and [stallGuard] cut it off. */
    const val STALLED_STREAM_MESSAGE = "Stream stalled - no data received for 90s (timed out)"

    /** The stall window for internal calls (history compaction, fallback) that do not use the user's setting. */
    const val DEFAULT_STALL_TIMEOUT_MS = 900_000L

    /**
     * 設定の「ストリーム停止のタイムアウト」の初期値。この改造版では 90 秒（D-18）。
     * 900 秒だと止まった応答を 15 分待ち続け、自動実行が進まなかった。実機では 90 秒で止まった応答から
     * 自動で再開できることを確認済み。履歴の要約など内部の呼び出しは [DEFAULT_STALL_TIMEOUT_MS] のまま。
     */
    const val DEFAULT_STALL_TIMEOUT_SECONDS = 90
    const val MIN_STALL_TIMEOUT_SECONDS = 30
    const val MAX_STALL_TIMEOUT_SECONDS = 3_600

    /** Saved value meaning "never pause a silent stream". */
    const val STALL_TIMEOUT_NEVER = 0

    /** Window used for [STALL_TIMEOUT_NEVER]; small enough that adding to it cannot overflow. */
    const val NO_STALL_LIMIT_MS = Long.MAX_VALUE / 4

    /** The user's stall window in ms, kept inside the range the picker offers. */
    fun stallTimeoutMs(seconds: Int): Long =
        if (seconds == STALL_TIMEOUT_NEVER) NO_STALL_LIMIT_MS
        else seconds.coerceIn(MIN_STALL_TIMEOUT_SECONDS, MAX_STALL_TIMEOUT_SECONDS) * 1_000L

    /** "90s", "5 min" or "2 min 30s"; the same wording the Settings picker uses. */
    fun formatStall(ms: Long): String {
        val seconds = ms / 1_000
        val minutes = seconds / 60
        val rest = seconds % 60
        return when {
            seconds < 120 && rest != 0L || seconds < 60 -> "${seconds}s"
            rest == 0L -> "$minutes min"
            else -> "$minutes min ${rest}s"
        }
    }

    /** True for a pause caused by [stallGuard], so the paused card can offer a longer wait. */
    fun isStallFailure(reason: String?): Boolean =
        reason != null && (reason.contains("stalled - no data received", ignoreCase = true) ||
            reason.contains("Generation stalled", ignoreCase = true))

    /** True when the stream was aborted by [repetitionGuard] (model generation loop). */
    fun isRepetitionFailure(reason: String?): Boolean =
        reason != null && reason.contains("Stream repetition detected", ignoreCase = true)

    /** How long a reasoning model may stay fully silent before its first event. */
    const val REASONING_FIRST_OUTPUT_MS = 300_000L

    /**
     * The stall window before the first event. With thinking on, a model or a
     * gateway that sends no keep-alives can be quiet for minutes while it
     * reasons, so it gets [REASONING_FIRST_OUTPUT_MS] instead of [stallTimeoutMs].
     */
    fun firstOutputWindow(stallTimeoutMs: Long, thinking: ThinkingLevel, config: ProviderConfig? = null): Long {
        val window = if (thinking == ThinkingLevel.OFF) stallTimeoutMs else maxOf(stallTimeoutMs, REASONING_FIRST_OUTPUT_MS)
        return if (config != null && selfHosted(config)) maxOf(window, SELF_HOSTED_FIRST_OUTPUT_MS) else window
    }

    /**
     * [firstOutputWindow] for the level the request will actually send. A user
     * selection of Off does not mean the server was asked for no reasoning:
     * models with always-on thinking resolve Off to their default level, so
     * the window has to follow the resolved value, not the selection.
     */
    fun firstOutputWindow(stallTimeoutMs: Long, options: RequestOptions, config: ProviderConfig): Long =
        firstOutputWindow(stallTimeoutMs, resolvedThinking(options, config), config)

    /**
     * The reasoning work this request may actually cause. Always-on models
     * turn an Off selection into a real level, so that wins. Models with no
     * reasoning control get the plain window. Unknown or self-managed models
     * (thinking style Automatic) send no dial, so the user's own selection is
     * the only intent available and it is kept.
     */
    private fun resolvedThinking(options: RequestOptions, config: ProviderConfig): ThinkingLevel {
        val resolved = runCatching { options.resolveThinking(config) }.getOrNull() ?: return options.thinking
        return when {
            resolved.spec.style == ThinkingSpecs.Style.NONE -> ThinkingLevel.OFF
            resolved.level != ThinkingLevel.OFF -> resolved.level
            else -> maxOf(resolved.level, options.thinking)
        }
    }

    /**
     * How long a server on this device or the local network may stay silent
     * before its first token. llama.cpp sends nothing while it reads the
     * prompt, and on a phone CPU a full agent prompt can take minutes.
     */
    const val SELF_HOSTED_FIRST_OUTPUT_MS = 600_000L

    /**
     * A server on this device or the local network (llama.cpp, Ollama, LM
     * Studio). Resending a request it is still reading only restarts that
     * work, so a silent stall there is final instead of retried.
     */
    fun selfHosted(config: ProviderConfig): Boolean =
        com.androidharness.app.llm.OpenAiCompatProvider.isLocalHost(config.baseUrl)

    /**
     * Streams until completion or terminal failure. Returns null on success,
     * otherwise the final failure message (from an exception or from
     * [StreamEvent.Failure]).
     *
     * @param streamFor        builds one attempt's raw flow; retried as-is.
     * @param onAttemptStart   clears caller buffers before each attempt.
     * @param hasOutput        whether this attempt produced output yet; when
     *                         true a failure is terminal, never retried.
     * @param handleEvent      consumes non-failure events (deltas, usage…).
     * @param retryReason      formats the message shown in [AgentEvent.Retrying].
     * @param emitEvent        sink for [AgentEvent.Retrying] announcements.
     * @param sleep            waits out the backoff; injectable for tests.
     * @param stallTimeoutMs   stallGuard window; injectable for tests.
     * @param firstOutputTimeoutMs stallGuard window before the first event,
     *                         longer while a model may reason in silence.
     * @param retryStalls      false when resending a silent request would only
     *                         restart the work, as on a self-hosted server.
     */
    internal suspend fun run(
        streamFor: () -> Flow<StreamEvent>,
        onAttemptStart: () -> Unit,
        hasOutput: () -> Boolean,
        handleEvent: suspend (StreamEvent) -> Unit,
        retryReason: (String) -> String,
        emitEvent: suspend (com.androidharness.app.agent.events.AgentEvent) -> Unit = {},
        sleep: suspend (Long) -> Unit = { delay(it) },
        stallTimeoutMs: Long = DEFAULT_STALL_TIMEOUT_MS,
        firstOutputTimeoutMs: Long = stallTimeoutMs,
        allowRetries: Boolean = true,
        retryStalls: Boolean = true,
        onTerminalFailure: (recoverable: Boolean) -> Unit = {},
        /** Fires when a terminal failure is a rate limit (429/quota). For measurement only. */
        onRateLimitHit: suspend (retryAfterSeconds: Long?) -> Unit = {},
        /**
         * Fires before every actual [streamFor] invocation — i.e. once per
         * real API request, including retries. Use this to count API calls
         * rather than [StreamRetrier.run] invocations, which represent
         * logical requests that may be retried.
         */
        onApiCall: suspend (attempt: Int) -> Unit = {},
        /**
         * Fires after each attempt finishes, with the real outcome of that
         * attempt: success, or failure with whether it was a rate limit.
         * attempt is 1-based and matches the value passed to [onApiCall].
         */
        onApiResult: suspend (attempt: Int, success: Boolean, rateLimit: Boolean, retryAfterSeconds: Long?) -> Unit = { _, _, _, _ -> },
    ): String? {
        var attempt = 0
        while (true) {
            kotlin.coroutines.coroutineContext[TaskBudget]?.check()
            onAttemptStart()
            onApiCall(attempt + 1)
            var failure: String? = null
            var failureCode: Int? = null
            var retryAllowed = true
            var cause: Throwable? = null
            var retryAfterSeconds: Long? = null
            try {
                streamFor()
                    .stallGuard(stallTimeoutMs, firstOutputTimeoutMs)
                    .repetitionGuard()
                    .takeWhile { event ->
                        when (event) {
                            is StreamEvent.Failure -> {
                                failure = event.message
                                failureCode = event.code
                                retryAllowed = event.retryable != false
                                retryAfterSeconds = event.retryAfterSeconds
                            }
                            else -> handleEvent(event)
                        }
                        event !is StreamEvent.Failure
                    }.collect { }
            } catch (stall: StreamStalledException) {
                // stallGuard: a silent gateway kept the socket open, treat
                // like any transient failure so retries can kick in.
                failure = stalledMessage(stall.silentMs)
                if (!retryStalls) retryAllowed = false
            } catch (rep: StreamRepetitionException) {
                // Model entered a generation loop. Treat as terminal for this
                // attempt: output was already produced, so retrying would only
                // duplicate the repeated block in the UI.
                failure = rep.message
                retryAllowed = false
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                cause = e
                failure = e.message ?: e.javaClass.simpleName
                if (e is com.androidharness.app.llm.ApiException) {
                    retryAfterSeconds = e.retryAfterSeconds
                }
            }

            // 429 の判定は HTTP ステータスを第一とし、メッセージは語境界で絞る。
            // "429" の単なる部分一致（例: 行番号やサイズ）や、コンテキスト上限
            // （context length / max tokens）をレート制限と誤判定しない。
            val isRateLimit = failureCode == 429 || isRateLimitMessage(failure)
            // 429 検知時に常に rate limit hit を記録する。
            // リトライ可能・不可能にかかわらず、このリクエスト実行単位で429が発生した事実を記録する。
            // onRateLimitHit は重複防止ロジック（同一 hitId の再記録を防ぐ）を内包するため、
            // 複数回の429 発生时も安全に呼び出せる。
            if (isRateLimit && failure != null) onRateLimitHit(retryAfterSeconds)

            // 実際の結果を試行ごとに記録する。attempt は onApiCall と同じ 1 始まりの番号。
            onApiResult(attempt + 1, failure == null, isRateLimit, retryAfterSeconds)

            val retryable = allowRetries && retryAllowed && failure != null &&
                attempt < RetryPolicy.MAX_RETRIES &&
                !hasOutput() &&
                RetryPolicy.isRetryable(cause, failure, failureCode)
            if (!retryable) {
                if (failure != null) onTerminalFailure(allowRetries && retryAllowed && RetryPolicy.isRetryable(cause, failure, failureCode))
                return failure
            }

            attempt++
            val delayMs = RetryPolicy.delayMs(attempt)
            val failureMsg = failure ?: ""
            emitEvent(
                com.androidharness.app.agent.events.AgentEvent.Retrying(
                    attempt = attempt,
                    delayMs = delayMs,
                    reason = retryReason(failureMsg),
                )
            )
            sleep(delayMs)
        }
    }
}
