package com.androidharness.app.agent

import com.androidharness.app.llm.StreamEvent

/**
 * One model API call's measured metrics. All token counts come from the
 * provider's usage event; when a provider does not emit usage, the fields
 * stay 0 and [usageReported] is false. Characters/4 estimates are kept
 * separate and never mixed in here.
 *
 * @param source Where this request originated: "main", "task", "nudge",
 *               "aside", or "compact".
 * @param retryable true when this attempt was a retry of a previous failure.
 */
data class RequestMetrics(
    val source: String,
    val provider: String,
    val model: String,
    val inputTokens: Int,
    val outputTokens: Int,
    val cachedInputTokens: Int,
    val cacheWriteTokens: Int,
    val cacheReported: Boolean,
    val reasoningTokens: Int?,
    val toolCallCount: Int,
    val toolExecutedCount: Int,
    val attempt: Int,
    val success: Boolean,
    val finishReason: String?,
    val retryable: Boolean,
    /** 各API発行に割り当てられる一意ID。並列実行時のプレースホルダー登録とUsage更新の対応付けに使用する。 */
    val requestId: String = java.util.UUID.randomUUID().toString(),
    /** 発行元のセッション ID。サブエージェントを含めたセッション単位のロールアップに使用する。 */
    val sessionId: String = "",
    /** 発行元のユーザー入力（ターン）ID。ユーザー入力単位の集計に使用する。 */
    val turnId: String = "",
)

/**
 * Accumulates [RequestMetrics] for one agent turn and exposes session totals.
 *
 * Design:
 * - Cumulative counters ([totalApiCalls], [totalInputTokens], …) are stored
 *   separately from the detail [requests] list and are NEVER decreased when
 *   old entries are evicted. This ensures totals remain correct even after
 *   the 1000-entry cap discards old detail records.
 * - [record] registers a placeholder with zero token counts; the cumulative
 *   token counters are NOT incremented here. [update] applies the *delta*
 *   between the new and old metric values, so applying Usage more than once
 *   for the same [requestId] never double-counts.
 * - A bounded [pendingUsage] map keeps placeholders for requests whose
 *   Usage has not yet been received. When [MAX_PENDING] is reached, the oldest
 *   pending entry is evicted and [pendingOverflowCount] is incremented so the
 *   loss of its token data is detectable. Entries are never silently dropped
 *   without being counted.
 * - Per-sessionId and per-turnId breakdown maps are capped at [MAX_SESSIONS]
 *   and [MAX_TURNS] respectively. Oldest keys are evicted when the cap is
 *   exceeded; the global cumulative counters are never decreased by eviction.
 * - Thread-safe: every method is synchronised so subagents running in async
 *   children can record their own requests without a separate lock.
 */
class RequestMetricsAccumulator {
    private val lock = Any()
    private val requests = mutableListOf<RequestMetrics>()

    /** 詳細記録の上限。これを超えたら最古のエントリから削除する。累積値は維持される。 */
    private val MAX_REQUESTS = 1000
    /** Usage未確定リクエストの上限。これを超えたら最古のエントリを破棄する（一時情報の無制限増加防止）。 */
    private val MAX_PENDING = 10000
    /** セッション別集計マップの保持上限。これを超えたら最古のセッションIDから削除する。累積値は維持される。 */
    private val MAX_SESSIONS = 100
    /** ターン別集計マップの保持上限。これを超えたら最古のターンIDから削除する。累積値は維持される。 */
    private val MAX_TURNS = 1000

    // ---- Cumulative counters (never decreased by record eviction) ----

    private var totalApiCalls = 0
    private var totalInputTokens = 0
    private var totalOutputTokens = 0
    private var totalCachedInputTokens = 0
    private var totalCacheWriteTokens = 0
    private var totalToolCalls = 0
    private var totalToolExecuted = 0
    private var totalRetries = 0

    /** pendingUsage の上限到達によりUsage適用を逃したリクエスト数。計測値欠落の検出に使用する。 */
    private var pendingOverflowCount = 0
    /** pendingUsage 破棄によりトークン集計が欠落したリクエスト数。 */
    private var lostRequestCount = 0

    // ---- Per-sessionId breakdowns (insertion order preserved for eviction) ----

    private val sessionIdToApiCalls = linkedMapOf<String, Int>()
    private val sessionIdToInputTokens = linkedMapOf<String, Int>()
    private val sessionIdToOutputTokens = linkedMapOf<String, Int>()
    private val sessionIdToCachedInputTokens = linkedMapOf<String, Int>()
    private val sessionIdToCacheWriteTokens = linkedMapOf<String, Int>()
    private val sessionIdToToolCalls = linkedMapOf<String, Int>()
    private val sessionIdToToolExecuted = linkedMapOf<String, Int>()
    private val sessionIdToRetries = linkedMapOf<String, Int>()

    // ---- Per-turnId breakdowns (insertion order preserved for eviction) ----

    private val turnIdToApiCalls = linkedMapOf<String, Int>()
    private val turnIdToInputTokens = linkedMapOf<String, Int>()
    private val turnIdToOutputTokens = linkedMapOf<String, Int>()
    private val turnIdToCachedInputTokens = linkedMapOf<String, Int>()
    private val turnIdToCacheWriteTokens = linkedMapOf<String, Int>()
    private val turnIdToRetries = linkedMapOf<String, Int>()

    // ---- Per-source breakdowns (insertion order preserved for eviction) ----

    private val sourceToApiCalls = linkedMapOf<String, Int>()
    private val sourceToInputTokens = linkedMapOf<String, Int>()
    private val sourceToOutputTokens = linkedMapOf<String, Int>()
    private val sourceToCachedInputTokens = linkedMapOf<String, Int>()
    private val sourceToCacheWriteTokens = linkedMapOf<String, Int>()
    private val sourceToRetries = linkedMapOf<String, Int>()

    /**
     * Usage未確定リクエストの一時管理領域。
     * 詳細記録がevictedされた後もUsageを適用できるようにする。
     * Usage確定後に削除し、無制限増加を防ぐ。
     */
    private val pendingUsage = linkedMapOf<String, RequestMetrics>()

    /** Records one request. Call from the coroutine that owns the request. */
    fun record(metrics: RequestMetrics) {
        synchronized(lock) {
            requests.add(metrics)
            while (requests.size > MAX_REQUESTS) {
                requests.removeAt(0)
            }

            // 一時管理領域に追加（Usage未確定として保持）
            pendingUsage[metrics.requestId] = metrics
            while (pendingUsage.size > MAX_PENDING) {
                // 最古のエントリを破棄。Usage未確定のまま失われたトークン集計は
                // pendingOverflowCount / lostRequestCount で検出可能にする。
                pendingUsage.remove(pendingUsage.keys.first())
                pendingOverflowCount++
                lostRequestCount++
            }

            // Count this as a provider call attempt
            totalApiCalls++
            sessionIdToApiCalls[metrics.sessionId] = (sessionIdToApiCalls[metrics.sessionId] ?: 0) + 1
            turnIdToApiCalls[metrics.turnId] = (turnIdToApiCalls[metrics.turnId] ?: 0) + 1
            sourceToApiCalls[metrics.source] = (sourceToApiCalls[metrics.source] ?: 0) + 1
            if (metrics.retryable) {
                totalRetries++
                sessionIdToRetries[metrics.sessionId] = (sessionIdToRetries[metrics.sessionId] ?: 0) + 1
                turnIdToRetries[metrics.turnId] = (turnIdToRetries[metrics.turnId] ?: 0) + 1
                sourceToRetries[metrics.source] = (sourceToRetries[metrics.source] ?: 0) + 1
            }

            // セッション別・ターン別マップの保持上限を強制（古いキーから削除）
            evictOldestSessionIfLocked()
            evictOldestTurnIfLocked()
        }
    }

    /** セッション別集計マップの保持上限を強制。超過時は最古のセッションIDをすべてのマップから削除する。累積カウンタは変更しない。 */
    private fun evictOldestSessionIfLocked() {
        while (sessionIdToApiCalls.size > MAX_SESSIONS) {
            val oldestKey = sessionIdToApiCalls.keys.first()
            sessionIdToApiCalls.remove(oldestKey)
            sessionIdToInputTokens.remove(oldestKey)
            sessionIdToOutputTokens.remove(oldestKey)
            sessionIdToCachedInputTokens.remove(oldestKey)
            sessionIdToCacheWriteTokens.remove(oldestKey)
            sessionIdToToolCalls.remove(oldestKey)
            sessionIdToToolExecuted.remove(oldestKey)
            sessionIdToRetries.remove(oldestKey)
        }
    }

    /** ターン別集計マップの保持上限を強制。超過時は最古のターンIDをすべてのマップから削除する。累積カウンタは変更しない。 */
    private fun evictOldestTurnIfLocked() {
        while (turnIdToApiCalls.size > MAX_TURNS) {
            val oldestKey = turnIdToApiCalls.keys.first()
            turnIdToApiCalls.remove(oldestKey)
            turnIdToInputTokens.remove(oldestKey)
            turnIdToOutputTokens.remove(oldestKey)
            turnIdToCachedInputTokens.remove(oldestKey)
            turnIdToCacheWriteTokens.remove(oldestKey)
            turnIdToRetries.remove(oldestKey)
        }
    }

    /**
     * Replaces the entry identified by [requestId] in place — the placeholder
     * pre-registered when the API request started is overwritten with real
     * usage/tool data once the stream finishes. [requestId] is unique per API
     * issuance, so parallel subagents never clobber each other's records.
     *
     * Differential update: only the delta between the new and old metric values
     * is added to the cumulative counters, so applying Usage more than once
     * for the same [requestId] never double-counts.
     *
     * Late-arriving Usage (after detail record eviction): cumulative counters
     * are still updated correctly using the stored placeholder from [pendingUsage].
     *
     * Never adds a duplicate; returns false when nothing matches.
     */
    fun update(requestId: String, transform: (RequestMetrics) -> RequestMetrics): Boolean =
        synchronized(lock) {
            // 詳細記録に存在するか確認
            val detailIdx = requests.indexOfFirst { it.requestId == requestId }
            val pending = pendingUsage[requestId]

            // 詳細記録にも pendingUsage にも存在しない場合は false
            if (detailIdx < 0 && pending == null) return@synchronized false

            val old = if (detailIdx >= 0) requests[detailIdx] else pending!!

            val updated = runCatching { transform(old) }.getOrElse { old }
            if (updated == old) return@synchronized false

            // Differential update of cumulative counters
            val dInput = updated.inputTokens - old.inputTokens
            val dOutput = updated.outputTokens - old.outputTokens
            val dCached = updated.cachedInputTokens - old.cachedInputTokens
            val dCacheWrite = updated.cacheWriteTokens - old.cacheWriteTokens
            val dToolCalls = updated.toolCallCount - old.toolCallCount
            val dToolExecuted = updated.toolExecutedCount - old.toolExecutedCount

            if (dInput != 0) {
                totalInputTokens += dInput
                sessionIdToInputTokens[updated.sessionId] = (sessionIdToInputTokens[updated.sessionId] ?: 0) + dInput
                turnIdToInputTokens[updated.turnId] = (turnIdToInputTokens[updated.turnId] ?: 0) + dInput
                sourceToInputTokens[updated.source] = (sourceToInputTokens[updated.source] ?: 0) + dInput
            }
            if (dOutput != 0) {
                totalOutputTokens += dOutput
                sessionIdToOutputTokens[updated.sessionId] = (sessionIdToOutputTokens[updated.sessionId] ?: 0) + dOutput
                turnIdToOutputTokens[updated.turnId] = (turnIdToOutputTokens[updated.turnId] ?: 0) + dOutput
                sourceToOutputTokens[updated.source] = (sourceToOutputTokens[updated.source] ?: 0) + dOutput
            }
            if (dCached != 0) {
                totalCachedInputTokens += dCached
                sessionIdToCachedInputTokens[updated.sessionId] = (sessionIdToCachedInputTokens[updated.sessionId] ?: 0) + dCached
                turnIdToCachedInputTokens[updated.turnId] = (turnIdToCachedInputTokens[updated.turnId] ?: 0) + dCached
                sourceToCachedInputTokens[updated.source] = (sourceToCachedInputTokens[updated.source] ?: 0) + dCached
            }
            if (dCacheWrite != 0) {
                totalCacheWriteTokens += dCacheWrite
                sessionIdToCacheWriteTokens[updated.sessionId] = (sessionIdToCacheWriteTokens[updated.sessionId] ?: 0) + dCacheWrite
                turnIdToCacheWriteTokens[updated.turnId] = (turnIdToCacheWriteTokens[updated.turnId] ?: 0) + dCacheWrite
                sourceToCacheWriteTokens[updated.source] = (sourceToCacheWriteTokens[updated.source] ?: 0) + dCacheWrite
            }
            if (dToolCalls != 0) {
                totalToolCalls += dToolCalls
                sessionIdToToolCalls[updated.sessionId] = (sessionIdToToolCalls[updated.sessionId] ?: 0) + dToolCalls
            }
            if (dToolExecuted != 0) {
                totalToolExecuted += dToolExecuted
                sessionIdToToolExecuted[updated.sessionId] = (sessionIdToToolExecuted[updated.sessionId] ?: 0) + dToolExecuted
            }

            // 詳細記録に存在する場合は更新、pendingUsage から削除
            if (detailIdx >= 0) {
                requests[detailIdx] = updated
            }
            pendingUsage.remove(requestId)

            true
        }

    /** Snapshot of cumulative counters and a capped list of recent request details. */
    fun snapshot(): SessionMetrics = synchronized(lock) {
        SessionMetrics(
            requests = requests.toList(),
            totalInputTokens = totalInputTokens,
            totalOutputTokens = totalOutputTokens,
            totalCachedInputTokens = totalCachedInputTokens,
            totalCacheWriteTokens = totalCacheWriteTokens,
            apiCallCount = totalApiCalls,
            toolCallCount = totalToolCalls,
            toolExecutedCount = totalToolExecuted,
            retryCount = totalRetries,
            pendingOverflowCount = pendingOverflowCount,
            lostRequestCount = lostRequestCount,
            sessionIdToApiCalls = sessionIdToApiCalls.toMap(),
            sessionIdToInputTokens = sessionIdToInputTokens.toMap(),
            sessionIdToOutputTokens = sessionIdToOutputTokens.toMap(),
            sessionIdToCachedInputTokens = sessionIdToCachedInputTokens.toMap(),
            sessionIdToCacheWriteTokens = sessionIdToCacheWriteTokens.toMap(),
            sessionIdToToolCalls = sessionIdToToolCalls.toMap(),
            sessionIdToToolExecuted = sessionIdToToolExecuted.toMap(),
            sessionIdToRetries = sessionIdToRetries.toMap(),
            turnIdToApiCalls = turnIdToApiCalls.toMap(),
            turnIdToInputTokens = turnIdToInputTokens.toMap(),
            turnIdToOutputTokens = turnIdToOutputTokens.toMap(),
            turnIdToCachedInputTokens = turnIdToCachedInputTokens.toMap(),
            turnIdToCacheWriteTokens = turnIdToCacheWriteTokens.toMap(),
            turnIdToRetries = turnIdToRetries.toMap(),
            sourceToApiCalls = sourceToApiCalls.toMap(),
            sourceToInputTokens = sourceToInputTokens.toMap(),
            sourceToOutputTokens = sourceToOutputTokens.toMap(),
            sourceToCachedInputTokens = sourceToCachedInputTokens.toMap(),
            sourceToCacheWriteTokens = sourceToCacheWriteTokens.toMap(),
            sourceToRetries = sourceToRetries.toMap(),
        )
    }

    /** Total input tokens served from cache across all requests. */
    fun cachedInputTokens(): Int = synchronized(lock) { totalCachedInputTokens }

    /** Discards all accumulated requests and resets cumulative counters. Call at session boundaries. */
    fun clear() {
        synchronized(lock) {
            requests.clear()
            pendingUsage.clear()
            totalApiCalls = 0
            totalInputTokens = 0
            totalOutputTokens = 0
            totalCachedInputTokens = 0
            totalCacheWriteTokens = 0
            totalToolCalls = 0
            totalToolExecuted = 0
            totalRetries = 0
            pendingOverflowCount = 0
            lostRequestCount = 0
            sessionIdToApiCalls.clear()
            sessionIdToInputTokens.clear()
            sessionIdToOutputTokens.clear()
            sessionIdToCachedInputTokens.clear()
            sessionIdToCacheWriteTokens.clear()
            sessionIdToToolCalls.clear()
            sessionIdToToolExecuted.clear()
            sessionIdToRetries.clear()
            turnIdToApiCalls.clear()
            turnIdToInputTokens.clear()
            turnIdToOutputTokens.clear()
            turnIdToCachedInputTokens.clear()
            turnIdToCacheWriteTokens.clear()
            turnIdToRetries.clear()
            sourceToApiCalls.clear()
            sourceToInputTokens.clear()
            sourceToOutputTokens.clear()
            sourceToCachedInputTokens.clear()
            sourceToCacheWriteTokens.clear()
            sourceToRetries.clear()
        }
    }
}

/**
 * Aggregated session metrics for one agent turn.
 *
 * [apiCallCount] is the number of **provider call attempts** (each invocation
 * of [StreamRetrier.run] fires [onApiCall] once, including retries). It is NOT
 * the number of HTTP requests actually sent — that depends on provider
 * internals (FallbackProvider, RotatingKeyProvider, etc.) and is NOT measured
 * here. It is also NOT "tool calls + 1": one API response can carry multiple
 * tool calls, and those are executed in parallel before the next request.
 */
data class SessionMetrics(
    /** Recent request details, capped at 1000 entries. Older entries are evicted. */
    val requests: List<RequestMetrics>,
    /** Total input tokens across all requests (provider-reported Usage). */
    val totalInputTokens: Int,
    /** Total output tokens across all requests (provider-reported Usage). */
    val totalOutputTokens: Int,
    /** Total cached input tokens served from cache (provider-reported Usage). */
    val totalCachedInputTokens: Int,
    /** Total cache write tokens (provider-reported Usage, e.g. Anthropic cache creation). */
    val totalCacheWriteTokens: Int,
    /** Number of provider call attempts (each StreamRetrier.run invocation including retries). */
    val apiCallCount: Int,
    /** Total tool calls across all responses. */
    val toolCallCount: Int,
    /** Total tool executions across all responses. */
    val toolExecutedCount: Int,
    /** Number of retry attempts (requests where [RequestMetrics.retryable] is true). */
    val retryCount: Int,
    /** Number of times pendingUsage exceeded [MAX_PENDING] and oldest entries were evicted. */
    val pendingOverflowCount: Int,
    /** Number of requests whose token data was lost due to pendingUsage eviction. */
    val lostRequestCount: Int,

    // --- Per-sessionId breakdowns ---
    val sessionIdToApiCalls: Map<String, Int>,
    val sessionIdToInputTokens: Map<String, Int>,
    val sessionIdToOutputTokens: Map<String, Int>,
    val sessionIdToCachedInputTokens: Map<String, Int>,
    val sessionIdToCacheWriteTokens: Map<String, Int>,
    val sessionIdToToolCalls: Map<String, Int>,
    val sessionIdToToolExecuted: Map<String, Int>,
    val sessionIdToRetries: Map<String, Int>,

    // --- Per-turnId breakdowns ---
    val turnIdToApiCalls: Map<String, Int>,
    val turnIdToInputTokens: Map<String, Int>,
    val turnIdToOutputTokens: Map<String, Int>,
    val turnIdToCachedInputTokens: Map<String, Int>,
    val turnIdToCacheWriteTokens: Map<String, Int>,
    val turnIdToRetries: Map<String, Int>,

    // --- Per-source breakdowns ---
    val sourceToApiCalls: Map<String, Int>,
    val sourceToInputTokens: Map<String, Int>,
    val sourceToOutputTokens: Map<String, Int>,
    val sourceToCachedInputTokens: Map<String, Int>,
    val sourceToCacheWriteTokens: Map<String, Int>,
    val sourceToRetries: Map<String, Int>,
)
