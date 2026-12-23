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
        val allowed = app.container.runtimePolicy.canRun()
        // 結果の書き戻しで、再開の判定がいつ動いて実行できたかを見るため（12/14：未着手のまま動かなかった）。
        applicationContext.getSharedPreferences("resumption_worker", android.content.Context.MODE_PRIVATE).edit()
            .putLong("last_run", System.currentTimeMillis()).putBoolean("last_allowed", allowed).apply()
        if (!allowed) return Result.failure()
        return try {
            // プロセス終了で残った期限切れ Lease や再開処理中フラグを回収する。
            app.container.workResumptionManager.recoverProcessState()
            app.container.workResumptionManager.trigger()
            // 12/24：作業が終わって枠が空いたら、15 分の見回りを待たずに次の作業を探す（間隔と件数の判定は maybeRun の中）。
            runCatching { Discovery(app).maybeRun() }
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
        /** 一定間隔で再開判定を行う定期ワーク（アプリを操作しなくても未完了タスクを拾う）。 */
        const val PERIODIC_WORK_NAME = "work-resumption-periodic"
        /** タスクの実行系列が終わった直後の再開判定（次のタスクへの連続実行）。 */
        const val NOW_WORK_NAME = "work-resumption-now"
        /** 再開可能時刻に合わせた再開判定。名前に目標の分を含め、同じ時刻の重複だけをまとめる。 */
        const val WAKE_WORK_PREFIX = "work-resumption-wake-"
        const val PERIODIC_INTERVAL_MINUTES = 15L

        fun schedulePeriodic(context: Context) {
            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequest.Builder(
                        ResumptionWorker::class.java, PERIODIC_INTERVAL_MINUTES, java.util.concurrent.TimeUnit.MINUTES,
                    ).build(),
                )
            }
        }

        /**
         * すぐに再開判定を行う。実行中の判定があればその後ろに続けて実行する
         * （REPLACE だと実行中のワーカー自身を取り消してしまうため使わない）。
         */
        fun scheduleNow(context: Context) {
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    NOW_WORK_NAME,
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    OneTimeWorkRequest.Builder(ResumptionWorker::class.java).build(),
                )
            }
        }

        /** [delayMs] 後に再開判定を行う。 */
        fun scheduleWake(context: Context, delayMs: Long) {
            val delay = delayMs.coerceAtLeast(0L)
            val targetMinute = (System.currentTimeMillis() + delay) / 60_000L
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    WAKE_WORK_PREFIX + targetMinute,
                    ExistingWorkPolicy.KEEP,
                    OneTimeWorkRequest.Builder(ResumptionWorker::class.java)
                        // 分の切り捨て分だけ早く起きないよう 1 秒足す。
                        .setInitialDelay(delay + 1_000L, java.util.concurrent.TimeUnit.MILLISECONDS)
                        .build(),
                )
            }
        }
    }
}
