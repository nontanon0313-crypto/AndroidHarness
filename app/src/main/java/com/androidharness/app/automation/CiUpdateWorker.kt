package com.androidharness.app.automation

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.androidharness.app.HarnessApp
import kotlinx.coroutines.CancellationException

/**
 * nightly の後に、頼まれなくても新しい版を確かめて取ってくる（T2-5 の自動化）。
 *
 * 15 分ごとに最新の nightly を見て、成功していて端末と違う版なら APK を取り、インストールの通知を出す。
 * アプリを開くとインストール画面が出る。押すのは利用者。デバッグ版で GitHub が連携されているときだけ動く。
 */
class CiUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HarnessApp ?: return Result.success()
        return try {
            app.container.ciBuildResult.backgroundCheck()
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            // 通信の失敗などは次の回にもう一度見る。障害記録には残さない（定期的に積もるため）。
            Result.success()
        }
    }

    companion object {
        const val WORK_NAME = "ci-update-periodic"
        // Android の定期実行の最短間隔。ビルドは 15〜30 分で終わるので、終わってから最大 15 分で気づく（12/13 利用者指摘で 60→15）。
        const val INTERVAL_MINUTES = 15L

        fun schedulePeriodic(context: Context) {
            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    // 間隔を変えた版を入れたとき、前の間隔の予定を置き換える（KEEP だと 60 分のまま残る）。
                    ExistingPeriodicWorkPolicy.UPDATE,
                    PeriodicWorkRequest.Builder(CiUpdateWorker::class.java, INTERVAL_MINUTES, java.util.concurrent.TimeUnit.MINUTES)
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .build(),
                )
            }
        }
    }
}
