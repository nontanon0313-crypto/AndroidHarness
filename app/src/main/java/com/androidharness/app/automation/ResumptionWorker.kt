package com.androidharness.app.automation

import android.content.Context
import androidx.work.*
import com.androidharness.app.HarnessApp
import com.androidharness.app.agent.WorkResumptionManager
import com.androidharness.app.data.ErrorClass
import com.androidharness.app.data.ErrorRecordRepository
import com.androidharness.app.data.ErrorStage
import kotlinx.coroutines.CancellationException

/**
 * 未完了タスクの自律再開をトリガーする WorkManager ワーカー。
 *
 * アプリ起動時・アプリ復帰時・API利用制限解除後などのバックグラウンド再開トリガーから
 * 呼び出され、[WorkResumptionManager.trigger] を実行する。実際のAI作業実行は
 * WorkResumptionManager / RunManager が担当し、本ワーカーはトリガー役に徹する。
 *
 * 注: [Result] は androidx.work.ListenableWorker.Result の継承スコープにある
 * ネストクラスで、トップレベルの androidx.work.Result は存在しない。
 * そのため AutomationWorker と同様に修飾なしの Result を使う。
 */
class ResumptionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HarnessApp ?: return Result.failure()
        if (!app.container.runtimePolicy.canRun()) return Result.failure()
        return try {
            // プロセス終了で残った期限切れ Lease や再開処理中フラグを回収する。
            app.container.workResumptionManager.recoverProcessState()
            app.container.workResumptionManager.trigger()
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            // 再開トリガーの失敗も障害として記録する（未解決のまま次回の再開対象になる）。
            runCatching {
                app.container.errorRecordRepository.recordFailure(
                    stage = ErrorStage.ENV,
                    errorClass = ErrorClass.EXCEPTION,
                    message = e.message ?: "Work resumption trigger failed",
                    stackTrace = e.stackTraceToString(),
                    dedupKey = "resumption-worker-failed",
                )
            }
            // WorkManager の再試行（Result.retry()）は DB の resumptionAttemptCount と
            // 二重加算するため無条件に返さない。再試行制御は WorkResumptionManager の
            // resumptionAttemptCount / サーキットブレーカーで一元管理する。
            Result.failure()
        }
    }

    companion object {
        const val WORK_NAME = "work-resumption"
    }
}
