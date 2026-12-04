package com.androidharness.app.agent

import com.androidharness.app.data.WorkTimelineRepository
import java.util.UUID

/** One completion can advance only its own chat, once, unless a user has stopped or replaced it. */
internal class RunFollowUps(
    private val controls: TaskControlStore,
    /** DB の work_tasks.retryCount と autoContinueAttempts を同期するためのリポジトリ（null 可）。 */
    private val timeline: WorkTimelineRepository? = null,
) {
    data class End(
        val sessionId: String,
        val runId: String,
        val finishedNotification: Boolean,
        val recoverableInterruption: Boolean,
    )

    sealed interface Action {
        data class Send(val prompt: QueuedPrompt) : Action
        data object Continue : Action
    }

    private data class Run(val id: String, var handled: Boolean = false)
    private val runs = mutableMapOf<String, Run>()

    @Synchronized fun begin(sessionId: String): String = UUID.randomUUID().toString().also { runs[sessionId] = Run(it) }
    @Synchronized fun advance(sessionId: String, previousRunId: String): String? =
        if (runs[sessionId]?.id == previousRunId) begin(sessionId) else null
    @Synchronized fun isCurrent(sessionId: String, runId: String): Boolean = runs[sessionId]?.id == runId
    @Synchronized fun stop(sessionId: String) { runs.remove(sessionId) }
    @Synchronized fun stopAll() { runs.clear() }

    /**
     * Called only after the job finishes, under the run-start mutex. Re-read edits and settings here.
     *
     * autoContinueAttempts は TaskControlStore（UI表示用）と work_tasks.retryCount（DB、唯一の正）の
     * 両方を同期させる。二重加算を防ぐため、DB の retryCount を基準に次回値を計算する。
     *
     * 同期は [synchronized(this)] に統一し、[Mutex] との混在を避ける。
     * suspended 関数（DBアクセス等）は synchronized ブロックの外で呼び出す。
     */
    suspend fun next(end: End): Action? {
        // Phase 1: 対象Runの特定と handled フラグ設定を synchronized で保護（suspend関数は呼ばない）。
        val targetRunId = synchronized(this) {
            val current = runs[end.sessionId] ?: return null
            if (current.id != end.runId || current.handled) return null
            current.handled = true
            current.id
        }
        val saved = synchronized(this) { controls.flow(end.sessionId).value }

        try {
            // finishedNotification による即時送り出し（suspend関数を呼ばないためそのまま実行）。
            if (end.finishedNotification && saved.status == "idle") {
                return saved.queue.firstOrNull()?.let { Action.Send(it) }
            }
            if (!end.recoverableInterruption || saved.status !in listOf("paused", "interrupted") || !saved.autoContinue) {
                synchronized(this) {
                    if (runs[end.sessionId]?.id == targetRunId) {
                        runs.remove(end.sessionId)
                    }
                }
                return null
            }

            // Phase 2: DBアクセス（suspend関数）。synchronizedブロックの外で実行。
            val taskId = end.sessionId.let { timeline?.getWorkTaskBySessionId(it) }?.id
            // 指摘5: DBアクセス中に状態が古くなる可能性があるため、直前に最新状態を再取得する。
            val currentSaved = controls.flow(end.sessionId).value
            val dbRetryCount = taskId?.let { timeline?.getWorkTask(it)?.retryCount } ?: currentSaved.autoContinueAttempts
            val currentAttempts = maxOf(currentSaved.autoContinueAttempts, dbRetryCount)
            val limit = currentSaved.autoContinueLimit.coerceAtLeast(1)
            if (currentAttempts >= limit) {
                synchronized(this) {
                    if (runs[end.sessionId]?.id == targetRunId) {
                        runs.remove(end.sessionId)
                    }
                }
                return null
            }
            val nextCount = currentAttempts + 1
            // 指摘6: DB の retryCount と TaskControlStore の autoContinueAttempts を同期して更新し二重加算を防ぐ。
            // taskId と timeline が両方存在する場合のみ条件付き更新を実行。それ以外は TaskControlStore のみ更新。
            if (taskId != null && timeline != null) {
                val updated = timeline.saveWorkTaskRetryCountIfExpected(taskId, dbRetryCount, nextCount)
                if (!updated) {
                    // 他のスレッドで retryCount が更新済み。二重加算を防ぐため中断する。
                    synchronized(this) {
                        if (runs[end.sessionId]?.id == targetRunId) {
                            runs.remove(end.sessionId)
                        }
                    }
                    return null
                }
            }
            controls.update(end.sessionId) { it.copy(autoContinueAttempts = nextCount) }

            synchronized(this) {
                if (runs[end.sessionId]?.id == targetRunId) {
                    runs.remove(end.sessionId)
                }
            }
            return Action.Continue
        } catch (e: Exception) {
            // 指摘4: handled フラグをリセットし、後続の next() が実行可能にする。
            synchronized(this) {
                runs[end.sessionId]?.let { if (it.id == targetRunId) it.handled = false }
            }
            throw e
        }
    }
}
