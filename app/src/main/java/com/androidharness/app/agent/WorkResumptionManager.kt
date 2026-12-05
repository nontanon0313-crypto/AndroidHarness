package com.androidharness.app.agent

import com.androidharness.app.AppContainer
import com.androidharness.app.core.JstTimeUtils
import com.androidharness.app.data.ErrorRecordRepository
import com.androidharness.app.data.ErrorStage
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 再開処理が依存する最小限の操作。
 *
 * 実際の AppContainer を直接 constructor に取ると単体テストが書けないため、
 * 状態操作だけをこのインターフェースに切り出す。本番は [ContainerDeps]、
 * テストはフェイク実装を使う。
 */
interface WorkResumptionDeps {
    /** プロセス終了で残った "進行中" を "中断" に戻す。 */
    suspend fun resetStaleInProgress()
    /** プロセス終了で残った実行中マーカーを解除する。 */
    suspend fun resetStaleRunning()
    /** 再開候補のタスク（未完了・依存解決済み）。 */
    suspend fun runnableTasks(): List<WorkTaskEntity>
    /** 原子的に実行権を取得する。false = 既に実行中/完了/待機中。 */
    suspend fun claim(taskId: String): Boolean
    /** 実行中マーカーを立てる。false = 既に別の実行が進行中。 */
    suspend fun markRunning(taskId: String): Boolean
    /** 実行中マーカーを解除する。 */
    suspend fun clearRunning(taskId: String)
    /** 再試行可能時刻を記録する。 */
    suspend fun setRetryAfter(taskId: String, retryAfter: Long)
    /** 通算再試行回数を永続化する。 */
    suspend fun saveRetryCount(taskId: String, count: Int)
    /** 進捗状態を更新する。 */
    suspend fun updateProgress(taskId: String, state: String)

    // ===== Lease 制御（工程4〜5） =====
    /** Lease を取得する。所有者が null または期限切れの場合のみ成功。 */
    suspend fun acquireLease(taskId: String, ownerId: String): Boolean
    /** Lease を解放する。所有者ID が一致する場合のみ解放。 */
    suspend fun releaseLease(taskId: String, ownerId: String): Boolean
    /** 再開処理実行中フラグを設定する。所有者ID が一致する場合のみ設定。 */
    suspend fun setResumptionInProgress(taskId: String, ownerId: String, inProgress: Boolean): Boolean
    /** 再開試行回数を取得する。 */
    suspend fun getResumptionAttemptCount(taskId: String): Int
    /** 再開試行回数を永続化する。 */
    suspend fun saveResumptionAttemptCount(taskId: String, count: Int)
    /** サーキットブレーカー状態を取得する（"open"/"closed"/"half-open" / null）。 */
    suspend fun getCircuitBreaker(taskId: String): String?
    /** サーキットブレーカー状態を永続化する。 */
    suspend fun saveCircuitBreaker(taskId: String, state: String?)
    /** open 状態から half-open に移行すべきかをクールダウン時間で判定する。 */
    suspend fun shouldTransitionToHalfOpen(taskId: String, now: Long): Boolean

    // ===== プロセス終了後の復旧 =====
    /** 期限切れ Lease をすべて回収する。 */
    suspend fun reclaimExpiredLeases(): Int
    /** プロセス終了後で残った再開処理中フラグをリセットする。 */
    suspend fun resetStaleResumptionInProgress(): Int
}

/** [WorkResumptionManager.resumeTask] の結果。 */
enum class ResumeOutcome {
    /** 完了条件を満たして終了した。 */
    COMPLETED,
    /** 一時中断した（理由に応じて待機して再開する）。 */
    PAUSED,
    /** 再開できなかった（再試行回数を消費する）。 */
    FAILED,
}

/**
 * 未完了の [WorkTaskEntity] を検出し、保存済み状態からAI作業を自律的に再開する。
 *
 * 二重再開の防止は 2 層で行う。
 * 1. プロセス内: [lock] 直列化 + [resuming] セット（同一インスタンスの並行呼び出し）
 * 2. DB: [WorkResumptionDeps.claim] / [WorkResumptionDeps.markRunning]（プロセス再起動を跨ぐ）
 *
 * 実行中マーカーの解除（[WorkResumptionDeps.resetStaleRunning]）は
 * [recoverProcessState] で起動時に 1 回だけ行う。トリガーごとに解除すると
 * 実行中のタスクのマーカーが消え、二重再開を許してしまう。
 */
class WorkResumptionManager(
    private val deps: WorkResumptionDeps,
    private val classify: suspend (WorkTaskEntity) -> InterruptionReason,
    private val resumeTask: suspend (WorkTaskEntity, InterruptionReason) -> ResumeOutcome,
    /**
     * 障害記録・回路遮断器。null の場合は記録・抑制判定を行わず従来どおり動作する。
     * 連続失敗の抑制（無限ループ防止）と復旧後の検証に使う。
     */
    private val errorRecorder: ErrorRecordRepository? = null,
    /** このインスタンス固有のLease所有者ID。プロセス再起動で変更される。 */
    private val ownerId: String = java.util.UUID.randomUUID().toString(),
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val resuming = mutableSetOf<String>()
    private val circuitBreaker = errorRecorder?.let { RecoveryCircuitBreaker(it) }

    /** アプリ起動時に呼ぶ。プロセス状態の復旧と初回再開を非同期に開始する。 */
    fun onAppStart() {
        scope.launch {
            try {
                recoverProcessState()
            } catch (e: Exception) {
                // 起動時の復旧失敗は致命としない。
            }
        }
        scope.launch {
            try {
                detectAndResume()
            } catch (e: Exception) {
                // 起動時の再開失敗は致命としない。
            }
        }
    }

    /** プロセス再起動を跨いで残った実行中状態を初期状態に戻す（起動時に 1 回だけ呼ぶ）。 */
    suspend fun recoverProcessState() {
        deps.resetStaleInProgress()
        deps.resetStaleRunning()
        // プロセス終了で残った期限切れ Lease を回収し、再開処理中フラグをリセットする。
        deps.reclaimExpiredLeases()
        deps.resetStaleResumptionInProgress()
    }

    suspend fun detectAndResume(): List<String> = lock.withLock {
        val now = JstTimeUtils.nowEpochMillis()
        val tasks = deps.runnableTasks()
            .filter { it.phase != null }
            .filter { it.progressState != WorkTimelineRepository.TASK_STATE_FAILED }
            .filter { it.retryAfter == null || it.retryAfter <= now }
        val resumed = mutableListOf<String>()
        for (task in tasks) {
            if (!resuming.add(task.id)) continue
            // 1 件のタスクで例外が起きても、残りの再開対象は処理を続ける。
            try {
                val reason = classify(task)
                if (reason == InterruptionReason.USER_PAUSED) continue

                // サーキットブレーカー状態を DB から取得。
                val cbState = deps.getCircuitBreaker(task.id)
                // open → half-open へ移行したかを追跡（cbState は取得時点の値のままなので別途保持）。
                var transitionedToHalfOpen = false
                when {
                    cbState == CIRCUIT_BREAKER_OPEN -> {
                        // open 状態ならクールダウン確認。経過していれば half-open へ移行し
                        // 1 回限定の再試行を許可する。経過していなければ抑止。
                        if (deps.shouldTransitionToHalfOpen(task.id, now)) {
                            deps.saveCircuitBreaker(task.id, CIRCUIT_BREAKER_HALF_OPEN)
                            transitionedToHalfOpen = true
                        } else {
                            deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_FAILED)
                            runCatching {
                                errorRecorder?.recordFailure(
                                    stage = ErrorStage.RUN,
                                    errorClass = interruptionReasonToErrorClass(reason),
                                    message = "サーキットブレーカー OPEN により自動再開を抑制しました: ${reason.label}",
                                    taskId = task.id,
                                    dedupKey = "resume-circuit-open|${task.id}",
                                )
                            }
                            continue
                        }
                    }
                    cbState == CIRCUIT_BREAKER_HALF_OPEN -> {
                        // half-open は 1 回限定の再試行を許可。次の失敗で open に戻す。
                        // 以降の処理で outcome に応じて状態を遷移させる。
                        transitionedToHalfOpen = true
                    }
                }

                // resumptionAttemptCount は DB を唯一の正とし、プロセス再起動でリセットされない。
                val attempts = deps.getResumptionAttemptCount(task.id)
                if (attempts >= MAX_RETRY && !transitionedToHalfOpen) {
                    // 上限到達でサーキットブレーカーを開く。
                    deps.saveCircuitBreaker(task.id, CIRCUIT_BREAKER_OPEN)
                    deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_FAILED)
                    continue
                }

                // Lease を取得。失敗すれば同じタスクの再開処理は開始しない（二重起動防止）。
                // acquireLease は progressState を「進行中」へ原子的に遷移させるため、
                // 旧 claimWorkTask（未着手/中断のみ）を続けて呼ぶと必ず失敗する。Lease が実行権そのもの。
                if (!deps.acquireLease(task.id, ownerId)) continue

                // 再開処理進行中フラグを設定。
                deps.setResumptionInProgress(task.id, ownerId, true)

                // 試行回数を事前に加算し永続化（再開失敗時もカウントを消費）。
                val nextAttempts = attempts + 1
                deps.saveResumptionAttemptCount(task.id, nextAttempts)

                // 実行中マーカーで二重再開を防ぐ。
                if (!deps.markRunning(task.id)) {
                    deps.clearRunning(task.id)
                    deps.setResumptionInProgress(task.id, ownerId, false)
                    deps.releaseLease(task.id, ownerId)
                    deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                    continue
                }

                val outcome = try {
                    resumeTask(task, reason)
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    ResumeOutcome.FAILED
                }
                // 実行中マーカーは成否にかかわらず解除する。
                deps.clearRunning(task.id)

                when (outcome) {
                    ResumeOutcome.COMPLETED -> {
                        resumed.add(task.id)
                        deps.saveRetryCount(task.id, 0)
                        deps.saveResumptionAttemptCount(task.id, 0)
                        deps.saveCircuitBreaker(task.id, CIRCUIT_BREAKER_CLOSED)
                        deps.setResumptionInProgress(task.id, ownerId, false)
                        deps.releaseLease(task.id, ownerId)
                        deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_COMPLETED)
                        runCatching {
                            errorRecorder?.markResolved(
                                id = "resume|${task.id}",
                                resolution = "completed",
                            )
                        }
                    }
                    ResumeOutcome.PAUSED -> {
                        val waitMs = waitMillisFor(reason)
                        if (waitMs > 0L) deps.setRetryAfter(task.id, JstTimeUtils.nowEpochMillis() + waitMs)
                        deps.setResumptionInProgress(task.id, ownerId, false)
                        deps.releaseLease(task.id, ownerId)
                        deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                        runCatching {
                            errorRecorder?.recordFailure(
                                stage = ErrorStage.RUN,
                                errorClass = interruptionReasonToErrorClass(reason),
                                message = "タスク再開が中断しました: ${reason.label}",
                                taskId = task.id,
                                dedupKey = "resume-paused|${task.id}|${JstTimeUtils.nowEpochMillis() / 60_000}",
                            )
                        }
                    }
                    ResumeOutcome.FAILED -> {
                        deps.setResumptionInProgress(task.id, ownerId, false)
                        deps.releaseLease(task.id, ownerId)
                        deps.saveRetryCount(task.id, nextAttempts)
                        // 試行回数上限到達時、または half-open からの失敗時はサーキットブレーカーを開く。
                        if (nextAttempts >= MAX_RETRY || transitionedToHalfOpen) {
                            deps.saveCircuitBreaker(task.id, CIRCUIT_BREAKER_OPEN)
                            deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_FAILED)
                        } else {
                            deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                        }
                        runCatching {
                            errorRecorder?.recordFailure(
                                stage = ErrorStage.RUN,
                                errorClass = interruptionReasonToErrorClass(reason),
                                message = "タスク再開に失敗しました: ${reason.label}（${nextAttempts} 回目）",
                                taskId = task.id,
                                dedupKey = "resume-failed|${task.id}|$nextAttempts",
                            )
                        }
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                // 想定外の例外でも 1 件でバッチ全体を止めない。
                runCatching { deps.clearRunning(task.id) }
                runCatching { deps.setResumptionInProgress(task.id, ownerId, false) }
                runCatching { deps.releaseLease(task.id, ownerId) }
                runCatching { deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED) }
            } finally {
                resuming.remove(task.id)
            }
        }
        resumed
    }

    suspend fun trigger(): List<String> = detectAndResume()

    companion object {
        /** 再試行の上限。DB に保存された通算回数と比較する。 */
        const val MAX_RETRY = 3

        /** サーキットブレーカー状態。 */
        const val CIRCUIT_BREAKER_OPEN = "open"
        const val CIRCUIT_BREAKER_HALF_OPEN = "half-open"
        const val CIRCUIT_BREAKER_CLOSED = "closed"

        /** API 利用制限（クォータ/レート制限）時の待機時間。 */
        const val QUOTA_WAIT_MS = 5 * 60 * 1000L

        /** 一時的な失敗（通信・コンテキスト上限など）時の待機時間。 */
        const val TRANSIENT_WAIT_MS = 60 * 1000L

        /** 分類結果に対応する待機時間。USER_PAUSED は自動再開しないため 0。 */
        fun waitMillisFor(reason: InterruptionReason): Long = when (reason) {
            InterruptionReason.API_QUOTA -> QUOTA_WAIT_MS
            InterruptionReason.CONTEXT_LIMIT,
            InterruptionReason.NETWORK_ERROR,
            InterruptionReason.MODEL_PROVIDER_ERROR,
            InterruptionReason.PROCESS_DEATH,
            InterruptionReason.UNEXPECTED_FAILURE -> TRANSIENT_WAIT_MS
            InterruptionReason.USER_PAUSED -> 0L
        }

        /** AppContainer から本番用の依存を組み立てる。 */
        fun fromContainer(c: AppContainer): WorkResumptionManager = WorkResumptionManager(
            deps = ContainerDeps(c),
            classify = { task -> classifyInterruptionText(interruptionText(c, task)) },
            resumeTask = { task, reason -> resumeTaskWithContainer(c, task, reason) },
            errorRecorder = c.errorRecordRepository,
        )

        /** 中断理由の判定に使うテキストを組み立てる。 */
        private suspend fun interruptionText(c: AppContainer, task: WorkTaskEntity): String = buildString {
            task.sessionId?.let { sid ->
                val state = c.workTimeline.getWorkState(sid)
                state?.pauseReason?.let { append(it); append(" | ") }
                val rec = c.runManager.controls.flow(sid).value
                append("status=${rec.status} reason=${rec.reason ?: "-"} autoContinue=${rec.autoContinue}")
            }
        }

        /** タスクを実際に再開する（本番用）。状態の更新は [WorkResumptionManager] 側で行う。 */
        private suspend fun resumeTaskWithContainer(
            c: AppContainer,
            task: WorkTaskEntity,
            reason: InterruptionReason,
        ): ResumeOutcome {
            // コンテキスト上限では既存セッションを再利用すると同じ上限に再到達するため、
            // 新規セッションを作成して必要な状態のみを復元する。
            val forceNewSession = (reason == InterruptionReason.CONTEXT_LIMIT) || (task.sessionId == null)
            val sid: String = try {
                if (forceNewSession) {
                    val newSid = c.sessions.createSession(task.title, projectId = c.workspace.currentProjectOnce().id)
                    c.workTimeline.associateWorkTaskSession(task.id, newSid)
                    newSid
                } else {
                    task.sessionId!!
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                return ResumeOutcome.FAILED
            }

            // セッションが再開可能か（TaskControlStore）を確認し、resume フラグを決定する。
            val resume = !forceNewSession && task.sessionId != null &&
                c.runManager.controls.flow(sid).value.resumable

            val configs = c.providers.providers.first()
            val config = configs.firstOrNull() ?: return ResumeOutcome.FAILED
            val apiKey = c.providers.harnessApiKey(listOf(config))
            val settings = c.settings.settings.first()

            return try {
                c.runManager.startRun(
                    sessionId = sid,
                    text = buildResumptionPrompt(task, reason),
                    imageRefs = emptyList(),
                    config = config,
                    apiKey = apiKey,
                    permissionMode = settings.permissionMode,
                    mode = AgentMode.ACT,
                    maxOutputTokens = settings.maxOutputTokens,
                    maxContextTokens = settings.maxContextTokens,
                    thinking = settings.thinkingLevel,
                    maxIterations = settings.maxIterations,
                    resume = resume,
                    notifyOnFinish = false,
                    taskId = task.id,
                )
                val rec = c.runManager.controls.flow(sid).value
                if (rec.completed) ResumeOutcome.COMPLETED else ResumeOutcome.PAUSED
            } catch (e: Exception) {
                // 一時的な失敗（起動不能等）は "中断" として残し、次回の再試行で再拾いする。
                ResumeOutcome.FAILED
            }
        }

        private fun buildResumptionPrompt(task: WorkTaskEntity, reason: InterruptionReason): String {
            val sb = StringBuilder()
            sb.append("【自律作業再開】\n")
            sb.append("タスク: ").append(task.title).append("\n")
            task.purpose?.let { sb.append("目的: ").append(it).append("\n") }
            task.completionCondition?.let { sb.append("完了条件: ").append(it).append("\n") }
            sb.append("中断理由: ").append(reason.label).append("\n")
            sb.append("保存済みの判断・イベント・状態を参照し、残りの作業を完了させてください。\n")
            sb.append("完了条件を満たしたら作業を終了してください。")
            return sb.toString()
        }
    }
}

/** AppContainer を [WorkResumptionDeps] に適配する本番実装。 */
private class ContainerDeps(private val c: AppContainer) : WorkResumptionDeps {
    override suspend fun resetStaleInProgress() = c.workTimeline.resetStaleInProgress()
    override suspend fun resetStaleRunning() = c.workTimeline.resetStaleRunning()
    override suspend fun runnableTasks(): List<WorkTaskEntity> = c.workTimeline.getRunnableWorkTasks()
    override suspend fun claim(taskId: String): Boolean = c.workTimeline.claimWorkTask(taskId)
    override suspend fun markRunning(taskId: String): Boolean = c.workTimeline.markWorkTaskRunning(taskId)
    override suspend fun clearRunning(taskId: String) = c.workTimeline.clearWorkTaskRunning(taskId)
    override suspend fun setRetryAfter(taskId: String, retryAfter: Long) =
        c.workTimeline.setWorkTaskRetryAfter(taskId, retryAfter)
    override suspend fun saveRetryCount(taskId: String, count: Int) =
        c.workTimeline.saveWorkTaskRetryCount(taskId, count)
    override suspend fun updateProgress(taskId: String, state: String) =
        c.workTimeline.updateWorkTaskProgress(taskId, state)

    // ===== Lease 制御（工程4〜5） =====
    override suspend fun acquireLease(taskId: String, ownerId: String): Boolean =
        c.workTimeline.acquireLease(taskId, ownerId)
    override suspend fun releaseLease(taskId: String, ownerId: String): Boolean =
        c.workTimeline.releaseLease(taskId, ownerId)
    override suspend fun setResumptionInProgress(taskId: String, ownerId: String, inProgress: Boolean): Boolean =
        c.workTimeline.setResumptionInProgress(taskId, ownerId, inProgress)
    override suspend fun getResumptionAttemptCount(taskId: String): Int =
        c.workTimeline.getResumptionAttemptCount(taskId)
    override suspend fun saveResumptionAttemptCount(taskId: String, count: Int) =
        c.workTimeline.saveResumptionAttemptCount(taskId, count)
    override suspend fun getCircuitBreaker(taskId: String): String? =
        c.workTimeline.getResumptionCircuitBreaker(taskId)
    override suspend fun saveCircuitBreaker(taskId: String, state: String?) =
        c.workTimeline.saveResumptionCircuitBreaker(taskId, state)
    override suspend fun shouldTransitionToHalfOpen(taskId: String, now: Long): Boolean =
        c.workTimeline.shouldTransitionToHalfOpen(taskId, now)

    override suspend fun reclaimExpiredLeases(): Int = c.workTimeline.reclaimExpiredLeases()
    override suspend fun resetStaleResumptionInProgress(): Int =
        c.workTimeline.resetStaleResumptionInProgress()
}

/**
 * 中断理由の判定。
 *
 * 順序が重要:
 * - USER_PAUSED は最も具体的な語だけで判定する（"pause" の部分一致は誤判定が多い）。
 * - API_QUOTA は CONTEXT_LIMIT より先に判定する。"rate limit" は "limit" を含むため、
 *   CONTEXT_LIMIT を先に評価すると API_QUOTA に到達せず、5 分の待機が 1 分になる。
 */
internal fun classifyInterruptionText(rawText: String): InterruptionReason {
    val lower = rawText.lowercase()
    return when {
        lower.contains("ユーザー") || lower.contains("user paused") || lower.contains("user stopped") ||
            lower.contains("ユーザーによる一時停止") -> InterruptionReason.USER_PAUSED
        lower.contains("クォータ") || lower.contains("quota") || lower.contains("レート") ||
            lower.contains("rate limit") || lower.contains("rate_limit") || lower.contains("429") ||
            lower.contains("too many requests") -> InterruptionReason.API_QUOTA
        lower.contains("コンテキスト") || lower.contains("context") || lower.contains("上限") ->
            InterruptionReason.CONTEXT_LIMIT
        lower.contains("通信") || lower.contains("network") || lower.contains("接続") || lower.contains("connection") ||
            lower.contains("timeout") -> InterruptionReason.NETWORK_ERROR
        lower.contains("モデル") || lower.contains("provider") || lower.contains("プロバイダ") || lower.contains("llm") ->
            InterruptionReason.MODEL_PROVIDER_ERROR
        lower.contains("interrupted") || lower.contains("プロセス終了") || lower.contains("process death") ->
            InterruptionReason.PROCESS_DEATH
        else -> InterruptionReason.UNEXPECTED_FAILURE
    }
}

enum class InterruptionReason(
    val label: String,
    val autoReopen: Boolean,
    val permanent: Boolean,
) {
    CONTEXT_LIMIT("コンテキスト上限", autoReopen = true, permanent = false),
    API_QUOTA("API利用制限・クォータ超過", autoReopen = true, permanent = false),
    NETWORK_ERROR("通信エラー", autoReopen = true, permanent = false),
    MODEL_PROVIDER_ERROR("モデル・Providerエラー", autoReopen = true, permanent = false),
    PROCESS_DEATH("アプリプロセス終了", autoReopen = true, permanent = false),
    USER_PAUSED("ユーザーによる一時停止", autoReopen = false, permanent = false),
    UNEXPECTED_FAILURE("実行中の予期しない失敗", autoReopen = true, permanent = false),
}
