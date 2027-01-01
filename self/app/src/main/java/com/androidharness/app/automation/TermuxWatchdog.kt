package com.androidharness.app.automation

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.androidharness.app.AgentService
import com.androidharness.app.R
import com.androidharness.app.RunResultNotifications

/**
 * Termux の見張り役を 1 時間ごとに呼ぶ（12/22 利用者の依頼：株・CFD の売買通知とニュースの記録が Android に止められ、
 * 数日止まったことが 2 回あった）。
 *
 * - WorkManager の定期実行から Termux の RUN_COMMAND を直接送るだけ。AI は呼ばない・作業キューにも積まない・通信もしない。
 *   WorkManager の予定は端末を再起動しても、アプリを閉じていても続く。
 * - 結果（終了コード）は Termux から [TermuxWatchdogReceiver] に返ってくる。終了コード 1、または RUN_COMMAND 自体の失敗の
 *   ときだけ利用者に知らせる（0 のときは知らせない）。
 * - 実行の記録（時刻・終了コード）を残し、7 日より古いものは消す。
 */
// 12/23：F-Droid 版の Termux に入れ替えた後、Android に RUN_COMMAND の権限を認識させるための更新。
object TermuxWatchdog {
    const val WORK_NAME = "termux_watchdog"
    const val PERMISSION = "com.termux.permission.RUN_COMMAND"
    const val BASH = "/data/data/com.termux/files/usr/bin/bash"
    const val SCRIPT = "/data/data/com.termux/files/home/stock-research/watchdog.sh"
    const val ACTION_RESULT = "com.androidharness.app.TERMUX_WATCHDOG_RESULT"
    private const val KEEP_MS = 7 * 24 * 60 * 60_000L
    private const val NOTIFY_ID = 0x7E00
    const val HELP = "株・CFDの通知の見張り役が、Termux の処理を動かし直せませんでした。Termux を開いて bash ~/stock-research/watchdog.sh を実行してください。"

    /** Termux の版・入れ元と、権限の定義を記録する（12/22：権限が設定画面に無い。原因を推測でなく記録で確かめる）。 */
    fun diagnose(context: Context) {
        val p = prefs(context)
        val ver = runCatching { context.packageManager.getPackageInfo("com.termux", 0).let { "${it.versionName}（${if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else @Suppress("DEPRECATION") it.versionCode.toLong()}）" } }.getOrDefault("入っていない")
        val from = runCatching { if (Build.VERSION.SDK_INT >= 30) context.packageManager.getInstallSourceInfo("com.termux").installingPackageName else
            @Suppress("DEPRECATION") context.packageManager.getInstallerPackageName("com.termux") }.getOrNull() ?: "不明"
        val line = "診断：Termux $ver・入れ元 $from・${permissionInfo(context)}・許可 ${if (granted(context)) "あり" else "なし"}"
        if (p.getString("last_diag", null) != line) { record(context, System.currentTimeMillis(), line, null); p.edit().putString("last_diag", line).apply() }
    }

    fun schedule(context: Context) {
        runCatching { diagnose(context) }
        runCatching {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequest.Builder(TermuxWatchdogWorker::class.java, 1, java.util.concurrent.TimeUnit.HOURS).build())
        }
    }

    fun granted(context: Context) = context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** 権限の定義（保護の種類）。許可の画面が出ない原因を調べるため。 */
    fun permissionInfo(context: Context): String = runCatching {
        val pi = context.packageManager.getPermissionInfo(PERMISSION, 0)
        val level = if (Build.VERSION.SDK_INT >= 28) pi.protection else pi.protectionLevel and 0xf
        "保護 ${when (level) { 0 -> "normal"; 1 -> "dangerous"; 2 -> "signature"; else -> level.toString() }}・定義 ${pi.packageName}"
    }.getOrElse { "権限の定義が見つからない（${it.javaClass.simpleName}）" }

    /** この端末の Termux が RUN_COMMAND の権限を用意しているか（Google Play 版には無い）。 */
    fun permissionDefined(context: Context) = runCatching { context.packageManager.getPermissionInfo(PERMISSION, 0); true }.getOrDefault(false)

    fun termuxInstalled(context: Context) = runCatching { context.packageManager.getPackageInfo("com.termux", 0); true }.getOrDefault(false)

    /** 1 回分を送る。送れなかったら理由を返す（null は送れた）。 */
    fun runOnce(context: Context, now: Long = System.currentTimeMillis()): String? {
        if (!termuxInstalled(context)) return fail(context, now, "Termux が入っていない")
        if (!granted(context)) return fail(context, now, "「Termux でコマンドを実行」の権限が許可されていない")
        val result = PendingIntent.getBroadcast(context, 0x7E01,
            Intent(context, TermuxWatchdogReceiver::class.java).setAction(ACTION_RESULT).putExtra("sentAt", now),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))
        val intent = Intent("com.termux.RUN_COMMAND").setClassName("com.termux", "com.termux.app.RunCommandService")
            .putExtra("com.termux.RUN_COMMAND_PATH", BASH)
            .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf(SCRIPT))
            .putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home/stock-research")
            .putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            .putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", result)
        return runCatching {
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
            record(context, now, "送った", null)
            null
        }.getOrElse { fail(context, now, "RUN_COMMAND を送れなかった（${it.javaClass.simpleName}: ${it.message.orEmpty().take(120)}）") }
    }

    private fun fail(context: Context, now: Long, why: String): String {
        record(context, now, "失敗：$why", null)
        // 12/22：Termux の入れ替え（Google Play 版 → F-Droid 版）が終わるまで、権限が無いことの通知は 1 日 1 回まで。
        if (permissionDefined(context) || now - prefs(context).getLong("undefined_notified", 0L) > 24 * 60 * 60_000L) {
            if (!permissionDefined(context)) prefs(context).edit().putLong("undefined_notified", now).apply()
            notifyUser(context, "$HELP\n（理由：$why）")
        }
        return why
    }

    /** Termux から返ってきた結果。 */
    fun onResult(context: Context, exitCode: Int?, errCode: Int?, errMsg: String?, stderr: String?, now: Long = System.currentTimeMillis()) {
        val failedToRun = errCode != null && errCode != -1  // Termux の errCode は成功時 -1（Activity.RESULT_OK）
        record(context, now, when {
            failedToRun -> "失敗：Termux が実行できなかった（${errMsg.orEmpty().take(120)}）"
            else -> "終了コード $exitCode"
        }, if (failedToRun) null else exitCode)
        if (failedToRun) notifyUser(context, "$HELP\n（理由：Termux が実行できなかった ${errMsg.orEmpty().take(100)}）")
        else if (exitCode == 1) notifyUser(context, HELP + (stderr?.takeIf { it.isNotBlank() }?.let { "\n（見張り役の出力：${it.take(200)}）" } ?: ""))
        else if (exitCode == 0) context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFY_ID)
    }

    private fun prefs(c: Context) = c.getSharedPreferences("termux_watchdog", Context.MODE_PRIVATE)

    /** 記録：1 行「時刻<TAB>内容」。7 日より古い行は書くたびに消す。 */
    @Synchronized fun record(c: Context, now: Long, what: String, exitCode: Int?) {
        val lines = prune(prefs(c).getString("log", "").orEmpty().lines().filter { it.isNotBlank() }, now) + "$now\t$what"
        prefs(c).edit().putString("log", lines.joinToString("\n")).apply {
            if (exitCode != null) putInt("last_exit", exitCode)
        }.putLong("last_at", now).apply()
    }

    fun prune(lines: List<String>, now: Long): List<String> =
        lines.filter { l -> l.substringBefore('\t').toLongOrNull()?.let { now - it <= KEEP_MS } == true }.takeLast(500)

    fun log(c: Context): List<String> = prefs(c).getString("log", "").orEmpty().lines().filter { it.isNotBlank() }.map { l ->
        val t = l.substringBefore('\t').toLongOrNull() ?: 0L
        java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN).format(java.util.Date(t)) + " " + l.substringAfter('\t')
    }

    private fun notifyUser(c: Context, text: String) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        RunResultNotifications.createChannels(c, nm)
        val needPermission = !granted(c)
        nm.notify(NOTIFY_ID, Notification.Builder(c, AgentService.RESULTS_CHANNEL_ID)
            .setContentTitle(if (needPermission) "株・CFD の見張り役：Termux の許可が必要です（押すと許可の画面）" else "株・CFD の見張り役：動かし直せませんでした")
            .setContentText(text.replace('\n', ' ').take(180))
            .setContentIntent(NotificationTaps.open(c, if (needPermission) NotificationTaps.OPEN_TERMUX_PERMISSION else NotificationTaps.OPEN_APP, 0x7E02))
            .setStyle(Notification.BigTextStyle().bigText(text)).setSmallIcon(R.drawable.ic_launcher_monochrome).setAutoCancel(true).build())
    }
}

class TermuxWatchdogWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result { TermuxWatchdog.runOnce(applicationContext); return Result.success() }
}

/** Termux からの結果（RUN_COMMAND の PendingIntent）。 */
class TermuxWatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TermuxWatchdog.ACTION_RESULT) return
        val b = intent.getBundleExtra("result")
        TermuxWatchdog.onResult(context,
            exitCode = b?.takeIf { it.containsKey("exitCode") }?.getInt("exitCode"),
            errCode = b?.takeIf { it.containsKey("err") }?.getInt("err"),
            errMsg = b?.getString("errmsg"), stderr = b?.getString("stderr"))
    }
}
