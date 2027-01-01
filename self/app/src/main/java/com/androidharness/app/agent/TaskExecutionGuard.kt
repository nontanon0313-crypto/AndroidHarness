package com.androidharness.app.agent

import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.BgProcessStore
import com.androidharness.app.data.db.TaskExecutionEntity
import com.androidharness.app.core.JstTimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * ツール実行直前のガードのインターフェース。
 * テスト用Fake実装と本番実装の共通契約を定義する。
 */
interface TaskExecutionGuardApi {
    /** 実行直前のガードチェックを実行する。 */
    suspend fun checkBeforeExecute(
        workTaskId: String,
        commandFingerprint: String,
        workContextFingerprint: String,
        retryReason: String?,
        currentFailureReason: String? = null,
    ): TaskExecutionGuard.CheckResult

    /** 実行終了後の状態更新。 */
    suspend fun recordExecutionEnd(
        taskExecutionId: String,
        exitCode: Int?,
        exitCodeSource: String = WorkTimelineRepository.ExitCodeSource.ACTUAL,
        finishedAt: Long? = null,
        lastResult: String? = null,
        lastFailureReason: String? = null,
    )

    /** 失敗時の記録。 */
    suspend fun recordExecutionFailure(
        taskExecutionId: String,
        failureReason: String,
        lastResult: String? = null,
    )

    /** ブロック時の記録。 */
    suspend fun recordExecutionBlock(
        taskExecutionId: String,
        blockedReason: String,
        nextAction: String?,
    )

    /** 実行中に出力があった際の最終出力時刻更新。 */
    suspend fun recordExecutionOutput(
        taskExecutionId: String,
        outputRef: String? = null,
        monotonicElapsedMs: Long = 0,
    )
}

/**
 * ツール実行直前のガード。
 *
 * AIがツール（shell等）を呼び出す際に、Harness側で再実行可否を判定する。
 * ブロックした場合は実行を行わず、ブロック理由と次に必要な処理をAIに返す。
 *
 * 責務：
 * 1. 実行中のタスクを重複起動させない。
 * 2. 結果未確定のタスクは、既存プロセス・保存済み結果を確認するまで再実行させない。
 * 3. 同一の失敗を同じ条件で繰り返す場合は再実行をブロックする。
 * 4. 再実行を許可する場合は、前回と異なる条件または再実行が必要な根拠を記録する。
 * 5. ループを検知した場合は自動停止し、原因調査へ切り替える。
 * 6. 停止したタスクをAIが理由なく再開できないようにする。
 *
 * BgProcessStore とは taskExecutionId で一意に紐付けし、複数プロセス並行時も取り違えない。
 */
class TaskExecutionGuard(
    private val timeline: WorkTimelineRepository,
    private val bgStore: BgProcessStore,
) : TaskExecutionGuardApi {

    /**
     * ツール実行前のガードチェック。
     *
     * @param workTaskId 親となる作業タスク ID
     * @param commandFingerprint コマンド・ツール・引数・作業ディレクトリなどの実行操作同一性
     * @param workContextFingerprint 対象ファイル・ソース変更状態などの作業環境同一性
     * @param retryReason AIが生成した再実行根拠（null の場合は理由なし再実行としてブロック）
     * @param currentFailureReason 直近の失敗理由（ループ検知用）
     * @return 実行を許可する場合は taskExecutionId、拒否する場合は null とブロック理由
     */
    data class CheckResult(
        /** 実行を許可する場合、作成された TaskExecution ID。拒否時は null。 */
        val taskExecutionId: String?,
        /** 拒否理由。許可時は null。 */
        val blockedReason: String?,
        /** 次に必要な処理。 */
        val nextAction: String?,
        /** 既存の TaskExecution（実行中や結果未確定の場合に返す）。 */
        val existingExecution: TaskExecutionEntity?,
    )

    /**
     * 実行直前のガードチェックを実行する。
     * 許可された場合、RUNNING 状態の TaskExecution が作成され、taskExecutionId が返される。
     */
    override suspend fun checkBeforeExecute(
        workTaskId: String,
        commandFingerprint: String,
        workContextFingerprint: String,
        retryReason: String?,
        currentFailureReason: String?,
    ): CheckResult = withContext(Dispatchers.IO) {

        // 1. ループ検知：同一コマンド・同じ作業環境・同じ失敗の繰り返し
        val loop = timeline.detectLoop(commandFingerprint, workContextFingerprint, currentFailureReason)
        if (loop.isLoop) {
            return@withContext CheckResult(
                taskExecutionId = null,
                blockedReason = loop.blockedReason,
                nextAction = loop.nextAction,
                existingExecution = loop.recentExecutions.lastOrNull(),
            )
        }

        // 2. 再実行判定：retryReason だけで許可せず、条件変化を検証
        val decision = timeline.decideReexecution(commandFingerprint, workContextFingerprint, retryReason)
        if (!decision.allowed) {
            return@withContext CheckResult(
                taskExecutionId = null,
                blockedReason = decision.blockedReason,
                nextAction = decision.nextAction,
                existingExecution = timeline.getLatestTaskExecutionByFingerprintAndContext(
                    commandFingerprint, workContextFingerprint,
                ),
            )
        }

        // 3. 通過：RUNNING 状態の TaskExecution を作成
        val id = java.util.UUID.randomUUID().toString()
        timeline.createTaskExecution(
            id = id,
            workTaskId = workTaskId,
            commandFingerprint = commandFingerprint,
            workContextFingerprint = workContextFingerprint,
        )
        return@withContext CheckResult(
            taskExecutionId = id,
            blockedReason = null,
            nextAction = "実行を開始してください。",
            existingExecution = null,
        )
    }

    /**
     * 実行終了後の状態更新。
     * プロセス終了コード・終了時刻・termination を同じ TaskExecution に反映する。
     * taskExecutionId で一意に紐付けするため、複数プロセス並行でも取り違えない。
     */
    override suspend fun recordExecutionEnd(
        taskExecutionId: String,
        exitCode: Int?,
        exitCodeSource: String,
        finishedAt: Long?,
        lastResult: String?,
        lastFailureReason: String?,
    ) {
        val now = JstTimeUtils.nowEpochMillis()
        val current = timeline.getTaskExecutionState(taskExecutionId) ?: return

        val executionState = when {
            exitCode == null -> WorkTimelineRepository.TaskExecutionState.EXIT_UNKNOWN
            exitCode == 0 -> WorkTimelineRepository.TaskExecutionState.FINISHED
            else -> WorkTimelineRepository.TaskExecutionState.FAILED
        }

        timeline.updateTaskExecutionState(
            id = taskExecutionId,
            executionState = executionState,
            exitCode = exitCode,
            exitCodeSource = exitCodeSource,
            finishedAt = finishedAt ?: now,
            lastResult = lastResult,
            lastFailureReason = lastFailureReason,
        )

        timeline.recordExecutionEvent(
            taskExecutionId = taskExecutionId,
            eventType = WorkTimelineRepository.ExecutionEventType.END,
            detail = "コマンド実行終了: exitCode=$exitCode, state=$executionState",
            monotonicElapsedMs = current.elapsedTimeMs,
        )
    }

    /**
     * 実行中に出力があった際の最終出力時刻更新。
     * 無出力時間（silentDurationMs）は最新の計測情報から算出する。
     */
    override suspend fun recordExecutionOutput(
        taskExecutionId: String,
        outputRef: String?,
        monotonicElapsedMs: Long,
    ) {
        val now = JstTimeUtils.nowEpochMillis()
        timeline.updateTaskExecutionState(
            id = taskExecutionId,
            lastOutputAt = now,
        )
        timeline.recordExecutionEvent(
            taskExecutionId = taskExecutionId,
            eventType = WorkTimelineRepository.ExecutionEventType.OUTPUT,
            detail = "コマンド出力を検知",
            outputRef = outputRef,
            monotonicElapsedMs = monotonicElapsedMs,
        )
    }

    /**
     * 失敗時の記録。
     */
    override suspend fun recordExecutionFailure(
        taskExecutionId: String,
        failureReason: String,
        lastResult: String?,
    ) {
        val now = JstTimeUtils.nowEpochMillis()
        timeline.updateTaskExecutionState(
            id = taskExecutionId,
            executionState = WorkTimelineRepository.TaskExecutionState.FAILED,
            lastFailureReason = failureReason,
            lastResult = lastResult,
        )
        timeline.recordExecutionEvent(
            taskExecutionId = taskExecutionId,
            eventType = WorkTimelineRepository.ExecutionEventType.FAILURE,
            detail = "コマンド実行失敗: $failureReason",
            monotonicElapsedMs = 0,
        )
    }

    /**
     * ブロック時の記録。
     */
    override suspend fun recordExecutionBlock(
        taskExecutionId: String,
        blockedReason: String,
        nextAction: String?,
    ) {
        val now = JstTimeUtils.nowEpochMillis()
        timeline.updateTaskExecutionState(
            id = taskExecutionId,
            executionState = WorkTimelineRepository.TaskExecutionState.BLOCKED,
            blockedReason = blockedReason,
            nextAction = nextAction,
        )
        timeline.recordExecutionEvent(
            taskExecutionId = taskExecutionId,
            eventType = WorkTimelineRepository.ExecutionEventType.BLOCK,
            detail = "コマンド実行ブロック: $blockedReason",
            monotonicElapsedMs = 0,
        )
    }
}
