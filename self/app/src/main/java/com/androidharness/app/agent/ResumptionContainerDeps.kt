package com.androidharness.app.agent

// 再開処理の依存（WorkResumptionDeps）を本物の AppContainer につなぐ本番実装。WorkResumptionManager.kt から分けた（動きは同じ）。

import com.androidharness.app.AppContainer
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.WorkTaskEntity

/** AppContainer を [WorkResumptionDeps] に適配する本番実装。 */
internal class ContainerDeps(private val c: AppContainer) : WorkResumptionDeps {
    override suspend fun resetStaleInProgress() {
        // 12/23 13:51 事故：アプリの更新（インストール）でプロセスが終わるたびに、動いていた作業の再開の試行が 1 回ずつ消費され、
        // 更新が 3 回続いた作業が「再開が 3 回完了しなかった」として失敗になった（作業の中身や作業役の問題ではない）。
        // 起動時に「進行中」のまま残っていた作業（前のプロセスが途中で終わったもの）は、その回の試行を返す。
        runCatching {
            c.workTimeline.getUnfinishedWorkTasks().filter { it.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS && it.phase != null }
                .forEach { t ->
                    val n = c.workTimeline.getResumptionAttemptCount(t.id)
                    if (n > 0) c.workTimeline.saveResumptionAttemptCount(t.id, n - 1)
                }
        }
        // 同じ事故で失敗にされた作業（12/23 13:00 以降に「再開が N 回完了しなかった」で止めたもの）を 1 回だけ戻す。
        val p = c.appContext.getSharedPreferences("resume_fix", android.content.Context.MODE_PRIVATE)
        if (!p.getBoolean("revive_1223", false)) runCatching {
            val since = 1797998400000L // 2026-12-23 13:00 JST
            val stopped = c.dao.errorRecordsSince(since).filter { it.message.startsWith("再開が ") && it.taskId != null }.mapNotNull { it.taskId }.toSet()
            for (id in stopped) {
                val t = c.workTimeline.getWorkTask(id) ?: continue
                if (t.progressState != WorkTimelineRepository.TASK_STATE_FAILED) continue
                c.workTimeline.saveResumptionAttemptCount(id, 0)
                c.dao.insertWorkTask(t.copy(progressState = WorkTimelineRepository.TASK_STATE_PAUSED, retryCount = 0, resumptionAttemptCount = 0,
                    resumptionCircuitBreaker = null, retryAfter = null, completedAt = null, updatedAt = System.currentTimeMillis()))
            }
            p.edit().putBoolean("revive_1223", true).apply()
        }
        c.workTimeline.resetStaleInProgress()
    }
    override suspend fun resetStaleRunning() {
        c.workTimeline.resetStaleRunning()
        // 12/22 auto-ef0591da：前のプロセスで RUNNING のまま残ったコマンドの記録が「同じコマンドが既に実行中」で
        // 同じ作業のそのコマンドを止め続けた。起動時の戻し（定義はあったが呼ばれていなかった）をここで行う。
        // 結果未確定（EXIT_UNKNOWN）として扱うので、確かめずに繰り返さない決まりはそのまま。
        c.workTimeline.resetStaleTaskExecutions()
    }
    override suspend fun runnableTasks(): List<WorkTaskEntity> = c.workTimeline.getRunnableWorkTasks()
    override suspend fun recoverDeletedSessionStops(): List<String> =
        c.workTimeline.getUnfinishedWorkTasks()
            .filter { UserDecisionGate.isStoppedByUser(it) && it.sessionId != null && c.sessions.session(it.sessionId) == null }
            .onEach { t ->
                c.workTimeline.setWorkTaskInterruptionReason(t.id, "作業用チャットが削除されたため、新しいチャットで再開する")
                c.workTimeline.setWorkTaskRetryAfter(t.id, 0L)
            }
            .map { it.id }

    override suspend fun recoverOrphanedInProgress(now: Long): List<String> =
        c.workTimeline.getUnfinishedWorkTasks()
            .filter { WorkResumptionManager.isOrphanedInProgress(it, now) }
            .onEach { t ->
                c.workTimeline.setWorkTaskInterruptionReason(t.id, "実行が終わったのに「進行中」のまま残っていたため中断に戻した")
                c.workTimeline.updateWorkTaskProgress(t.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                // 状態の書き残しは作業の失敗ではないので、その回の再開の回数を返す（同じ作業で上限あり）。
                runCatching {
                    val n = c.workTimeline.getResumptionAttemptCount(t.id)
                    if (n > 0 && TransientRefund.takeOrphan(c.appContext, t.id)) c.workTimeline.saveResumptionAttemptCount(t.id, n - 1)
                }
            }
            .map { it.id }
    override suspend fun parentsWithActiveChildren(): Set<String> = c.workTimeline.getUnfinishedWorkTasks()
        .filter { it.progressState in WorkResumptionManager.ACTIVE_CHILD_STATES }
        .mapNotNull { it.parentId }
        .toSet()
    override suspend fun setRetryAfter(taskId: String, retryAfter: Long) =
        c.workTimeline.setWorkTaskRetryAfter(taskId, retryAfter)
    override suspend fun saveRetryCount(taskId: String, count: Int) =
        c.workTimeline.saveWorkTaskRetryCount(taskId, count)
    override suspend fun updateProgress(taskId: String, state: String) =
        c.workTimeline.updateWorkTaskProgress(taskId, state)
    override suspend fun getResumptionAttemptCount(taskId: String): Int =
        c.workTimeline.getResumptionAttemptCount(taskId)
    override suspend fun saveResumptionAttemptCount(taskId: String, count: Int) =
        c.workTimeline.saveResumptionAttemptCount(taskId, count)
    override suspend fun saveCircuitBreaker(taskId: String, state: String?) =
        c.workTimeline.saveResumptionCircuitBreaker(taskId, state)
    override suspend fun reclaimExpiredLeases(): Int = c.workTimeline.reclaimExpiredLeases()
    override suspend fun reclaimAllLeases(): Int = c.workTimeline.reclaimAllLeases()
    override suspend fun resetStaleResumptionInProgress(): Int =
        c.workTimeline.resetStaleResumptionInProgress()
}
