package com.androidharness.app.agent

import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.Role
import com.androidharness.app.llm.ProviderConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

@Serializable
/** [steering] is the pick from holding send; null follows the Settings steering mode. */
data class QueuedPrompt(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val steering: com.androidharness.app.data.SteeringMode? = null,
)

@Serializable
data class TaskLimits(val tokens: Long = 0, val cost: Double = 0.0, val minutes: Long = 0) {
    init { require(tokens >= 0 && cost.isFinite() && cost >= 0 && minutes in 0..525600) }
}

@Serializable
data class TaskRecord(
    val status: String = "idle",
    val reason: String? = null,
    val provider: ProviderConfig? = null,
    val allowModelFallback: Boolean = true,
    val fallbackMode: com.androidharness.app.llm.FallbackMode = com.androidharness.app.llm.FallbackMode.DEFAULT,
    val fallbackOverride: com.androidharness.app.llm.FallbackPolicy? = null,
    val fallbackPrimary: ProviderConfig? = null,
    val usedProviderIds: Set<String> = emptySet(),
    val workspacePath: String = "",
    val workspacePaths: List<String> = emptyList(),
    val mode: String = "ACT",
    val thinking: String = "OFF",
    val maxOutput: Int = 32768,
    val maxContext: Int = 1000000,
    /** Null follows app settings; zero explicitly selects automatic (80%) for this chat. */
    val autoCompactTokens: Int? = null,
    val maxIterations: Int = 0,
    val turnId: String = "",
    val initialPrompt: String = "",
    val initialPromptId: String = "",
    val automationRunId: String? = null,
    val completed: Boolean = false,
    val images: List<com.androidharness.app.core.ImageRef> = emptyList(),
    val queue: List<QueuedPrompt> = emptyList(),
    val pins: String = "",
    val summaryOverride: String? = null,
    val contextAfter: Long = 0,
    val limits: TaskLimits = TaskLimits(),
    val usedTokens: Long = 0,
    val usedCost: Double = 0.0,
    val elapsedMs: Long = 0,
    val autoContinue: Boolean = false,
    val autoContinueLimit: Int = 3,
    val autoContinueAttempts: Int = 0,
    /** Null follows the app setting; a non-blank value is sent when this chat resumes, manually or automatically. */
    val resumePrompt: String? = null,
    /**
     * 生成途中の応答状態のスナップショット（JSON）。
     * プロセス終了後も保存済み状態から再開できるよう、中断・失敗直前に LiveRunState の主要フィールドを保存する。
     * ファイルパスやチャット本文は含めるが、API キー等の秘密情報は含めない。
     */
    val interruptedState: String? = null,
) {
    val resumable: Boolean get() = status == "running" || status == "paused" || status == "interrupted"
}

/** 実行中タスクの中断時点状態。TaskRecord.interruptedState に JSON として保存される。 */
@Serializable
data class InterruptedState(
    val streamingText: String? = null,
    val streamingThinking: String? = null,
    val liveMessageId: String? = null,
    val lastCommittedId: String? = null,
    val turnId: String? = null,
    val pendingApprovalId: String? = null,
    val pendingQuestionId: String? = null,
    val pendingEnvironmentId: String? = null,
)

/** Private app storage, atomic replacement, no credentials. Writes finish before actions proceed. */
class TaskControlStore(private val directory: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val flows = mutableMapOf<String, MutableStateFlow<TaskRecord>>()
    @Synchronized fun flow(id: String): MutableStateFlow<TaskRecord> = flows.getOrPut(id) {
        val file = file(id)
        MutableStateFlow(if (file.exists()) runCatching { json.decodeFromString<TaskRecord>(file.readText()).let { saved ->
                // Only disk restoration means a running task lost its process.
                if (saved.status == "running") saved.copy(status = "interrupted") else saved
            } }
            .getOrElse { TaskRecord(status = "paused", reason = "Saved task settings could not be read. Chat history is still available.") }
            else TaskRecord())
    }
    @Synchronized fun update(id: String, transform: (TaskRecord) -> TaskRecord): TaskRecord {
        val flow = flow(id)
        val next = transform(flow.value)
        directory.mkdirs()
        val target = file(id)
        val tmp = File(directory, "${target.name}.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(json.encodeToString(next).toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        check(tmp.renameTo(target)) { "Could not save task progress" }
        flow.value = next
        return next
    }
    private fun file(id: String): File {
        require(id.matches(Regex("[a-zA-Z0-9-]+")))
        return File(directory, "$id.json")
    }
}

class TaskPaused(val reasonText: String) : RuntimeException(reasonText)

/** Shared by the parent, compaction, and every subagent through coroutine context. */
class TaskBudget(
    private val limits: TaskLimits,
    private var tokens: Long,
    private var cost: Double,
    private val priorMs: Long,
    /** 12/27 フェーズ 12：作業の指示の文（範囲の外への書き込みを数えるためだけに使う。記録だけ）。 */
    val scopeText: String = "",
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<TaskBudget> {
        const val TOKEN_LIMIT = "Token limit reached"
        const val COST_LIMIT = "Estimated cost limit reached"
        const val TIME_LIMIT = "Time limit reached"
        /** 上限に達して止めたときの理由（TaskRecord.reason）。 */
        val LIMIT_REASONS = setOf(TOKEN_LIMIT, COST_LIMIT, TIME_LIMIT)
    }
    private val started = clock()
    // 12/27 時間の上限（Time limit）で止まった回の内訳を測る（記録だけ）：この回の道具の実行時間の合計・回数・最長。
    private var toolMs = 0L
    private var toolCalls = 0
    private var longestToolMs = 0L
    private var timeLimitNoted = false
    // 12/27 1 分あたりのトークンが 12/25 3.1 万→12/27 0.9 万に下がった原因を分ける（記録だけ）：提供元の再試行の待ち時間と、回の終わりの内訳。
    private var retryWaitMs = 0L
    private var retryCount = 0
    private var runEndNoted = false
    /** 提供元の再試行（混雑・上限で別のモデルへ）の待ち時間を足す。 */
    @Synchronized fun addRetryWait(ms: Long) {
        if (ms < 0) return
        retryWaitMs += ms
        retryCount++
    }
    /** 作業の回が終わったときに一度だけ呼ぶ。この回の経過を道具・再試行の待ち・それ以外（返事待ち）に分けて数える。 */
    @Synchronized fun noteRunEnd(completed: Boolean, runTokens: Long) {
        if (runEndNoted) return
        runEndNoted = true
        RunTimeUsage.record(completed, clock() - started, toolMs, toolCalls, retryWaitMs, retryCount, runTokens)
    }
    private val startTokens = tokens
    /** この回（再開の前の分を除く）に使ったトークン。 */
    @Synchronized fun runTokens(): Long = tokens - startTokens
    /** 道具の実行が 1 回終わるたびに呼ぶ（サブエージェントも同じ予算を使うので、合計はこの回の経過を超えることがある）。 */
    @Synchronized fun addTool(ms: Long) {
        if (ms < 0) return
        toolMs += ms
        toolCalls++
        longestToolMs = maxOf(longestToolMs, ms)
    }
    @Synchronized fun add(input: Int, output: Int, dollars: Double?) {
        tokens += input.toLong() + output
        cost += dollars ?: 0.0
    }
    @Synchronized fun usage(): Triple<Long, Double, Long> = Triple(tokens, cost, priorMs + clock() - started)
    @Synchronized fun check() {
        val u = usage()
        val reason = when {
            limits.tokens > 0 && u.first >= limits.tokens -> TOKEN_LIMIT
            limits.cost > 0 && u.second >= limits.cost -> COST_LIMIT
            limits.minutes > 0 && u.third >= limits.minutes * 60000 -> TIME_LIMIT
            else -> null
        }
        if (reason == TIME_LIMIT && !timeLimitNoted) {
            timeLimitNoted = true
            TimeLimitUsage.record(clock() - started, toolMs, toolCalls, longestToolMs)
        }
        if (reason != null) throw TaskPaused(reason)
        // 12/28 利用者「電池が 20% 以下の時は活動を一時停止」：次の区切りで中断にする（充電が始まったら再開）。
        if (BatteryGate.paused()) throw TaskPaused(BatteryGate.PAUSE_REASON)
    }
}

/** Close orphan tool calls without replaying operations whose outcome is unknown. */
object RunRecovery {
    const val CONTINUE_PROMPT = "Resume the interrupted task from saved progress. Completed tool results are authoritative. Inspect uncertain outcomes before further actions; do not repeat completed operations."
    const val MAX_PROMPT_CHARS = 2000

    /** The chat's own prompt wins, then the app setting, then the built-in text. Blank values never win. */
    fun resolvePrompt(chat: String?, app: String): String =
        chat?.trim()?.takeIf { it.isNotEmpty() } ?: app.trim().takeIf { it.isNotEmpty() } ?: CONTINUE_PROMPT

    /** Text the user typed, trimmed and capped; null when it is empty or just the prompt that would apply anyway. */
    fun customPrompt(typed: String, fallback: String): String? =
        typed.trim().take(MAX_PROMPT_CHARS).trim().takeIf { it.isNotEmpty() && it != fallback.trim() }

    const val CHAT_CONTINUATION_ID_PREFIX = "internal-chat-continuation-"
    fun isInternalChatContinuation(id: String?): Boolean = id?.startsWith(CHAT_CONTINUATION_ID_PREFIX) == true
    fun missingResults(messages: List<ChatMessage>): List<ChatMessage> {
        val results = messages.filter { it.role == Role.TOOL }.mapNotNull { it.toolCallId }.toSet()
        return messages.filter { it.role == Role.ASSISTANT && it.toolCallId == null }
            .flatMap { it.toolCalls }.filter { it.id !in results }.map {
                ChatMessage(role = Role.TOOL, toolCallId = it.id, toolName = it.name, isError = true,
                    text = "Interrupted: outcome unknown. Inspect the current state before taking another action. Do not blindly repeat this operation.")
            }
    }
    fun context(messages: List<ChatMessage>, record: TaskRecord): List<ChatMessage> {
        val slice = messages.filter { it.createdAt >= record.contextAfter ||
            (it.role == Role.SYSTEM && it.text.startsWith(AgentEngine.COMPACTION_PREFIX)) }
        val history = ContextHygiene.forModel(slice)
        return if (record.summaryOverride == null) history else
            listOf(ContextHygiene.summaryMessage(record.summaryOverride)) + history.filterNot {
                it.role == Role.SYSTEM && (it.text.startsWith(AgentEngine.COMPACTION_PREFIX) ||
                    it.text.startsWith(ContextHygiene.COMPACTION_NOTICE_PREFIX))
            }
    }
}

/** Successful writes from the interrupted task are never executed twice. */
class RecoveryLedger(messages: List<ChatMessage>) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<RecoveryLedger>
    private val outcomes = messages.filter { it.role == Role.TOOL }.associateBy { it.toolCallId }
    private val calls = messages.filter { it.role == Role.ASSISTANT && it.toolCallId == null }
        .flatMap { it.toolCalls }.associateBy { signature(it) }
    fun result(call: com.androidharness.app.core.ToolCallData): com.androidharness.app.tools.ToolResult? {
        // Restoration rechecks missing/current-hash preconditions itself. A
        // previously restored file may have vanished again during interruption.
        if (call.name == "file_restore") return null
        val original = calls[signature(call)] ?: return null
        val outcome = outcomes[original.id]
        if (outcome != null && !outcome.isError) return com.androidharness.app.tools.ToolResult(true,
            "Already completed before interruption; not repeated.\n${outcome.text}")
        if (outcome == null || outcome.text.startsWith("Interrupted: outcome unknown"))
            return com.androidharness.app.tools.ToolResult(false,
                "This operation has an uncertain outcome from interruption. Inspect current state and choose a safe next step; it was not repeated.")
        return null
    }
    private fun signature(call: com.androidharness.app.core.ToolCallData): String =
        call.name + ":" + runCatching { Json.parseToJsonElement(call.argumentsJson).toString() }.getOrDefault(call.argumentsJson)
}
