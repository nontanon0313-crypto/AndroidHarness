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
                // 再試行回数は DB に保持するため、プロセス再起動で上限がリセットされない。
                val attempts = task.retryCount
                if (attempts >= MAX_RETRY) {
                    deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_FAILED)
                    continue
                }
                // 回路遮断器：同一タスク・同一分類の連続失敗が上限に達したら自動復旧を抑制する。
                val errorClass = interruptionReasonToErrorClass(reason)
                if (circuitBreaker?.isSuppressed(task.id, errorClass) == true) {
                    deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_FAILED)
                    val hint = RecoveryPolicies.forErrorClass(errorClass).userActionHint
                    runCatching {
                        errorRecorder?.recordFailure(
                            stage = ErrorStage.RUN,
                            errorClass = errorClass,
                            message = "連続失敗により自動復旧を抑制しました: ${reason.label}",
                            taskId = task.id,
                            dedupKey = "resume-suppressed|${task.id}|$errorClass",
                        )
                    }
                    continue
                }
                // 原子的に実行権を取得（DBレベルの二重実行防止）
                if (!deps.claim(task.id)) continue
                // 実行中マーカーで二重再開を防ぐ（プロセス再起動時は起動時に解除済み）。
                if (!deps.markRunning(task.id)) {
                    // 既に別の実行が進行中。状態を元に戻して次へ。
                    deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                    continue
                }
                val outcome = try {
                    resumeTask(task, reason)
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    // このタスクだけ失敗しても他は継続する。
                    ResumeOutcome.FAILED
                }
                // 実行中マーカーは成否にかかわらず解除する。
                deps.clearRunning(task.id)
                when (outcome) {
                    ResumeOutcome.COMPLETED -> {
                        resumed.add(task.id)
                        deps.saveRetryCount(task.id, 0)
                        deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_COMPLETED)
                        // 復旧後の検証：タスクが完了状態で再開不能なら未検証として記録する。
                        val verify = circuitBreaker?.verify(task.id, taskResumable = false)
                        runCatching {
                            errorRecorder?.markResolved(
                                id = "resume|${task.id}",
                                resolution = "completed",
                            )
                        }
                    }
                    ResumeOutcome.PAUSED -> {
                        // 分類結果に応じた待機時間を適用する（API制限=5分、その他=1分）。
                        val waitMs = waitMillisFor(reason)
                        if (waitMs > 0L) deps.setRetryAfter(task.id, JstTimeUtils.nowEpochMillis() + waitMs)
                        deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                        // 中断は「未解決の障害」として記録し、連続失敗カウントに含める。
                        runCatching {
                            errorRecorder?.recordFailure(
                                stage = ErrorStage.RUN,
                                errorClass = errorClass,
                                message = "タスク再開が中断しました: ${reason.label}",
                                taskId = task.id,
                                dedupKey = "resume-paused|${task.id}|${JstTimeUtils.nowEpochMillis() / 60_000}",
                            )
                        }
                    }
                    ResumeOutcome.FAILED -> {
                        deps.saveRetryCount(task.id, attempts + 1)
                        deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                        runCatching {
                            errorRecorder?.recordFailure(
                                stage = ErrorStage.RUN,
                                errorClass = errorClass,
                                message = "タスク再開に失敗しました: ${reason.label}（${attempts + 1} 回目）",
                                taskId = task.id,
                                dedupKey = "resume-failed|${task.id}|${attempts + 1}",
                            )
                        }
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                // 想定外の例外でも 1 件でバッチ全体を止めない。
                runCatching { deps.clearRunning(task.id) }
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
