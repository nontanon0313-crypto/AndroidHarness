package com.androidharness.app.automation

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.PeriodicWorkRequest
import androidx.work.workDataOf
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.androidharness.app.HarnessApp
import kotlinx.coroutines.CancellationException

/**
 * nightly の後に、頼まれなくても新しい版を確かめて取ってくる（T2-5 の自動化）。
 *
 * 15 分ごとに最新の nightly を見て、成功していて端末と違う版なら APK を取り、インストールの通知を出す。
 * ビルドが走っているのを見つけたら、終わるまで 2 分ごとに見に行く（終わってから最大 2 分で通知。12/13 利用者指摘）。
 * アプリを開くとインストール画面が出る。押すのは利用者。デバッグ版で GitHub が連携されているときだけ動く。
 */
class CiUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HarnessApp ?: return Result.success()
        // 12/29 04:32 定期点検：23:05〜03:06 に端末は作業を続けていたのに書き戻しが止まり、見回り（Housekeeping）の間隔も 124 分空いた。
        // 書き戻しはこの回の最後にあり、作るのに 4〜5 分かかる。どの段で時間がかかり、どの段で止められたかを測る。
        // ciStep_<段>＝段ごとの秒、ciStopped_<段>＝その段の途中で Android に止められた回数。
        // 各段は runCatching で止められたこと（CancellationException）も飲み込むので、段の終わりに isStopped を見て数える。
        var stopNoted = false
        val t0 = System.currentTimeMillis()
        suspend fun <T> st(name: String, block: suspend () -> T): T {
            val s0 = System.currentTimeMillis()
            try { return block() } finally {
                (System.currentTimeMillis() - s0).let { if (it >= 1_000L) FeatureUsage.time("ciStep_$name", it) }
                if (isStopped && !stopNoted) {
                    stopNoted = true
                    FeatureUsage.hit("ciStopped_$name")
                    FeatureUsage.time("ciStoppedAfter", System.currentTimeMillis() - t0)
                }
            }
        }
        return try {
            // 12/23：更新の確認を最初に行う（後ろの処理が長引くと確認まで進まず、修正版が入らなかった）。
            val ci = app.container.ciBuildResult
            // 12/25：定期・追いかけ・すぐの 3 つの名前の回が同時に動くと、2 つが同じ版を取りに行き、
            // 取得の始めに互いの書きかけ（ci-*）を消し合って両方とも入らなかった（05:07・05:08 に「入れる」が 2 回で、その後の記録なし）。
            // 更新の確認は 1 つずつにし、重なった回は飛ばす（次の回でまた見る）。
            if (INSTALL_LOCK.tryLock()) {
                try { st("update") { runCatching { ci.backgroundCheck() } } } finally { INSTALL_LOCK.unlock() }
            } else {
                SilentInstaller.note(applicationContext, "更新の確認が別の回と重なったので、この回は飛ばした")
            }
            // main に置かれた新しい作業タスクを拾う（自動ループ）。失敗しても CI の確認は続ける。
            st("inbox") { runCatching { app.container.taskInbox.sync() } }
            st("review") { runCatching { app.container.reviewWatcher.scan() } }
            st("supervision") { runCatching { app.container.supervision.tick() } }
            // 12/29 05:32 定期点検：段ごとの時間の記録で、経験の記録（平均 352 秒）と振り返り（平均 162 秒）の後の
            // 書き戻しが 605 秒目に Android に止められていた（ciStopped_report）。見回りと書き戻しを重い段より前に動かす。
            // 見回り：止まりの検知と立て直し、利用者が直すべき問題だけの通知、1 日 1 回の掃除（12/18）。
            st("housekeeping") { runCatching { com.androidharness.app.automation.Housekeeping(app).tick() } }
            // 12/29 08:32 定期点検：書き戻しの作成が 330〜1243 秒かかり、この回の中では 15 回止められた（ciStopped_report）。
            // 待たずにアプリの中で作らせる（作っている最中なら飛ばす）。
            st("report") { runCatching { app.container.resultsReporter.reportDetached() } }
            // 01/02：生存通知の繰り返しが 12 分以上動いていなければ、この回から代わりに送る（書き戻しとは別）。
            st("heartbeat") { runCatching { com.androidharness.app.automation.Heartbeat.beatIfLoopLate(applicationContext) } }
            // 次世代 B：完了・失敗した作業タスクを経験として記録する（モデルは使わない）。
            st("experience") { runCatching { app.container.experienceRecorder.sweep() } }
            // 次世代 C：経験を 1 件振り返って知識にする（モデル 1 回。電池が少ないときは休む）。
            st("learner") { runCatching { app.container.learner.step() } }
            // 記憶 M5・次世代 D：1 日 1 回の自己点検（探し方の評価と調整、苦手の発見と振り返りの作業）。
            st("selfCheck") { runCatching { com.androidharness.app.automation.SelfCheck(app).maybeRun() } }
            // 次世代 E：長期目標の登録と、やることの発見（1 日 1 回と、手が空いたとき。端末の負荷で抑える）。
            st("discovery") { runCatching { com.androidharness.app.automation.Discovery(app).apply { ensureLongGoal(); maybeRun() } } }
            val round = inputData.getInt(KEY_ROUND, 0)
            if (round < MAX_FOLLOW_UPS && ci.buildRunning()) scheduleFollowUp(applicationContext, round + 1)
            if (!isStopped) FeatureUsage.time("ciStepAll", System.currentTimeMillis() - t0)
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            // 通信の失敗などは次の回にもう一度見る。障害記録には残さない（定期的に積もるため）。
            Result.success()
        }
    }

    companion object {
        /** 更新の確認（APK の取得とインストール）を同時に 1 つだけにする。 */
        private val INSTALL_LOCK = kotlinx.coroutines.sync.Mutex()
        const val WORK_NAME = "ci-update-periodic"
        // Android の定期実行の最短間隔。ビルドは 15〜30 分で終わるので、終わってから最大 15 分で気づく（12/13 利用者指摘で 60→15）。
        const val INTERVAL_MINUTES = 15L

        const val FOLLOW_UP_NAME = "ci-update-follow-up"
        const val FOLLOW_UP_MINUTES = 2L
        // 2 分 × 30 回 = 60 分。ビルドが待ちのまま止まっても、見に行き続けない。
        const val MAX_FOLLOW_UPS = 30
        private const val KEY_ROUND = "round"

        /**
         * ビルド中の追いかけ。追いかけの回からは、今の回の後に続けて積む（実行中の自分を取り消さない）。
         * 定期の回（round=1）からは、追いかけが既にあれば何もしない（二重に追いかけない）。
         */
        fun scheduleFollowUp(context: Context, round: Int) {
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    FOLLOW_UP_NAME,
                    if (round > 1) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP,
                    OneTimeWorkRequest.Builder(CiUpdateWorker::class.java)
                        .setInitialDelay(FOLLOW_UP_MINUTES, java.util.concurrent.TimeUnit.MINUTES)
                        .setInputData(workDataOf(KEY_ROUND to round))
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .build(),
                )
            }
        }

        fun scheduleSoon(context: Context) {
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork("ci-update-soon", ExistingWorkPolicy.KEEP,
                    OneTimeWorkRequest.Builder(CiUpdateWorker::class.java).setInitialDelay(1, java.util.concurrent.TimeUnit.MINUTES).build())
            }
        }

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
