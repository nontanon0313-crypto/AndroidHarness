package com.androidharness.app.agent.events

import com.androidharness.app.agent.ApprovalRequest
import com.androidharness.app.agent.ContextEstimate
import com.androidharness.app.agent.EnvironmentRequest
import com.androidharness.app.agent.LiveCodeDraft
import com.androidharness.app.agent.QuestionRequest
import com.androidharness.app.agent.ThinkingTiming
import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.ToolCallData
import com.androidharness.app.data.env.PackageInstallStatus
import com.androidharness.app.tools.ToolResult

/**
 * エージェント実行ループが発行するイベントの契約。
 * パッケージ: com.androidharness.app.agent.events
 * 利用側は必ず import com.androidharness.app.agent.events.AgentEvent が必要。
 */
sealed interface AgentEvent {
    data class ProviderChanged(
        val config: com.androidharness.app.llm.ProviderConfig,
        val reason: String,
        val persistSelection: Boolean = true,
    ) : AgentEvent

    data class ProviderUsed(val providerId: String) : AgentEvent
    data class Notice(val text: String) : AgentEvent
    data class Text(val delta: String) : AgentEvent
    data class Thinking(val delta: String) : AgentEvent
    data class ThinkingProgress(val timing: ThinkingTiming) : AgentEvent
    data class CodeDraft(val draft: LiveCodeDraft) : AgentEvent
    data object CodeDraftsCleared : AgentEvent
    data class CodeDraftRemoved(val id: String) : AgentEvent
    data class ToolStarted(val call: ToolCallData) : AgentEvent
    data class PackageProgress(val callId: String, val status: PackageInstallStatus) : AgentEvent
    data class ToolFinished(val callId: String, val result: ToolResult) : AgentEvent
    data class ApprovalNeeded(val request: ApprovalRequest) : AgentEvent
    data class QuestionNeeded(val request: QuestionRequest) : AgentEvent
    data class EnvironmentNeeded(val request: EnvironmentRequest) : AgentEvent
    data class AssistantCommitted(val message: ChatMessage) : AgentEvent
    data class ToolMessageCommitted(val message: ChatMessage) : AgentEvent
    data class UserMessageInjected(val message: ChatMessage) : AgentEvent
    data object DraftDiscarded : AgentEvent
    data class EstimatedContext(val estimate: ContextEstimate) : AgentEvent
    data class RateLimited(val retryAfterMs: Long) : AgentEvent
    data class Retrying(val attempt: Int, val delayMs: Long, val reason: String) : AgentEvent
    data class Compacting(val reason: String) : AgentEvent
    data class Compacted(val summary: String, val retainedMessageCount: Int = 0) : AgentEvent
    data class Error(val message: String, val recoverable: Boolean = false) : AgentEvent

    data class Usage(
        val inputTokens: Int,
        val outputTokens: Int,
        val cachedInputTokens: Int,
        val cacheWriteTokens: Int = 0,
        val model: String = "",
        val providerName: String = "",
        val cacheReported: Boolean = false,
        val cachePrices: com.androidharness.app.llm.ModelsDev.CachePrices? = null,
        val parentCallId: String? = null,
        val providerKey: String? = null,
        val reasoningTokens: Int? = null,
    ) : AgentEvent

    data class SubagentStep(val toolCallId: String, val line: String) : AgentEvent
    data class SubagentPreview(val toolCallId: String, val text: String) : AgentEvent
    data class SubagentMessageCommitted(val parentCallId: String, val message: ChatMessage) : AgentEvent

    data class FileEdited(
        val turnId: String,
        val relPath: String,
        val added: Long,
        val removed: Long,
        val existedBefore: Boolean = false,
        val existsAfter: Boolean = true,
        val beforeText: String? = null,
        val callId: String? = null,
        val countsKnown: Boolean = true,
    ) : AgentEvent

    data class CodeActivity(val path: String, val added: Long, val removed: Long, val activityId: String) : AgentEvent
    data class Finished(val reason: String? = null) : AgentEvent
}
