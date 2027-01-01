package com.androidharness.app.automation

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.androidharness.app.AgentService
import com.androidharness.app.R
import com.androidharness.app.RunResultNotifications
import java.util.Calendar
import java.util.TimeZone

/**
 * FX 自動売買のデモ運用（Termux の模擬の証券会社とボット）を起動・見張る定期実行（12/22 利用者の依頼）。
 *
 * 実行するのは決まった 1 つの命令だけ：
 *   cd ~/fx-research && python watchdog_sim.py >> data/watchdog.log 2>&1; echo "終了コード $?"
 * いつ：登録直後・端末の再起動後・ハーネスの起動後（前回から 10 分以上たっていれば）・平日（月〜金）の 8:00 と 9:45（日本時間）。
 * 結果：終了コードが 0 か 1 なら何もしない（2 回続けて異常のときは watchdog_sim.py 自身が通知する）。
 *   命令そのものが実行できなかった（Termux が応答しない・送れない・終了コードが 0・1 以外）ときだけ 5 分後に 1 回だけやり直し、
 *   それでもだめなら利用者に理由を添えて知らせ、次の予定まで待つ。
 * AI は呼ばない・作業キューに積まない・通信しない。Termux のファイルは作らない・書き換えない（ログへの追記は命令自身が行う）。
 */
object FxSimWatch {
    const val COMMAND = "cd ~/fx-research && python watchdog_sim.py >> data/watchdog.log 2>&1; echo \"終了コード \$?\""
    const val ACTION_RUN = "com.androidharness.app.FX_SIM_RUN"
    const val ACTION_CHECK = "com.androidharness.app.FX_SIM_CHECK"
    const val ACTION_RESULT = "com.androidharness.app.FX_SIM_RESULT"
    private const val RETRY_MS = 5 * 60_000L
    private const val NOTIFY_ID = 0x7E20
    private val JST = TimeZone.getTimeZone("Asia/Tokyo")
    /** 平日の実行時刻（時・分、日本時間）。 */
    val TIMES = listOf(8 to 0, 9 to 45)

    private fun prefs(c: Context) = c.getSharedPreferences("fx_sim_watch", Context.MODE_PRIVATE)

    /** 次の平日 8:00 / 9:45（日本時間）。純粋な計算（試験用）。 */
    fun nextTime(now: Long): Long {
        val cal = Calendar.getInstance(JST)
        for (d in 0..8) for ((h, m) in TIMES) {
            cal.timeInMillis = now; cal.add(Calendar.DAY_OF_YEAR, d)
            cal.set(Calendar.HOUR_OF_DAY, h); cal.set(Calendar.MINUTE, m); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) continue
            if (cal.timeInMillis > now + 1000) return cal.timeInMillis
        }
        return now + 24 * 60 * 60_000L
    }

    /** 命令の出力から終了コードを読む（bash -c の終了コードは echo のものなので、出力の「終了コード N」を見る）。 */
    fun parseCode(stdout: String?): Int? = stdout?.let { Regex("終了コード\\s*(\\d+)").findAll(it).lastOrNull()?.groupValues?.get(1)?.toIntOrNull() }

    /** ハーネスの起動時：前回から 10 分以上たっていれば 1 回実行し、次の定時を予約する。 */
    fun onAppStart(c: Context) {
        scheduleNext(c)
        if (System.currentTimeMillis() - prefs(c).getLong("last_sent", 0L) > 10 * 60_000L) run(c, if (prefs(c).contains("last_sent")) "ハーネスの起動後" else "登録", false)
    }

    fun scheduleNext(c: Context) = alarm(c, 0x7E21, nextTime(System.currentTimeMillis()), Intent(c, FxSimReceiver::class.java).setAction(ACTION_RUN).putExtra("why", "定時"))

    private fun alarm(c: Context, code: Int, at: Long, intent: Intent) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(c, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    /** 1 回実行する。retry は 5 分後のやり直しの回か。 */
    fun run(c: Context, why: String, retry: Boolean, now: Long = System.currentTimeMillis()) {
        val id = now.toString()
        prefs(c).edit().putLong("last_sent", now).putString("pending", id).apply()
        if (!TermuxWatchdog.termuxInstalled(c)) return failed(c, id, retry, "Termux が入っていない")
        if (!TermuxWatchdog.granted(c)) return failed(c, id, retry, "「Termux でコマンドを実行」の権限が許可されていない")
        val result = PendingIntent.getBroadcast(c, 0x7E22, Intent(c, FxSimReceiver::class.java).setAction(ACTION_RESULT)
            .putExtra("id", id).putExtra("retry", retry),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))
        val intent = Intent("com.termux.RUN_COMMAND").setClassName("com.termux", "com.termux.app.RunCommandService")
            .putExtra("com.termux.RUN_COMMAND_PATH", TermuxWatchdog.BASH)
            .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", COMMAND))
            .putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            .putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", result)
        val sent = runCatching { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(intent) else c.startService(intent) }
        if (sent.isFailure) return failed(c, id, retry, "Termux に命令を送れなかった（${sent.exceptionOrNull()?.message.orEmpty().take(100)}）")
        record(c, "実行（$why${if (retry) "・やり直し" else ""}）")
        // 5 分たっても結果が返らなければ「Termux が応答しない」とみなす。
        alarm(c, 0x7E23, now + RETRY_MS, Intent(c, FxSimReceiver::class.java).setAction(ACTION_CHECK).putExtra("id", id).putExtra("retry", retry))
    }

    fun onResult(c: Context, id: String, retry: Boolean, stdout: String?, errCode: Int?, errMsg: String?) {
        if (prefs(c).getString("pending", null) != id) return
        prefs(c).edit().remove("pending").apply()
        if (errCode != null && errCode != -1) return failed(c, id, retry, "Termux が実行できなかった（${errMsg.orEmpty().take(100)}）", alreadyCleared = true)
        val code = parseCode(stdout)
        when (code) {
            0, 1 -> { record(c, "終了コード $code"); c.getSystemService(NotificationManager::class.java)?.cancel(NOTIFY_ID) }
            null -> failed(c, id, retry, "結果に終了コードが無い（出力：${stdout.orEmpty().take(80)}）", alreadyCleared = true)
            else -> failed(c, id, retry, "終了コード $code（${if (code == 127) "python か fx-research が見つからない" else "0・1 以外"}）", alreadyCleared = true)
        }
    }

    fun onCheck(c: Context, id: String, retry: Boolean) {
        if (prefs(c).getString("pending", null) != id) return
        failed(c, id, retry, "Termux が 5 分たっても応答しない")
    }

    private fun failed(c: Context, id: String, retry: Boolean, why: String, alreadyCleared: Boolean = false) {
        if (!alreadyCleared) prefs(c).edit().remove("pending").apply()
        if (!retry) {
            record(c, "実行できなかった：$why → 5 分後にもう 1 回")
            alarm(c, 0x7E24, System.currentTimeMillis() + RETRY_MS, Intent(c, FxSimReceiver::class.java).setAction(ACTION_RUN)
                .putExtra("why", "失敗のやり直し").putExtra("retry", true))
        } else {
            record(c, "やり直しも実行できなかった：$why → 利用者に通知し、次の予定まで待つ")
            val now = System.currentTimeMillis()
            if (!TermuxWatchdog.permissionDefined(c)) {
                if (now - prefs(c).getLong("undefined_notified", 0L) < 24 * 60 * 60_000L) return
                prefs(c).edit().putLong("undefined_notified", now).apply()
            }
            val text = "FXデモの起動・見張りをTermuxで実行できません。\n理由：$why\nTermux を開いて、動いているか確かめてください。次は予定の時刻にまた試します。"
            val nm = c.getSystemService(NotificationManager::class.java) ?: return
            RunResultNotifications.createChannels(c, nm)
            val needPermission = !TermuxWatchdog.granted(c)
            nm.notify(NOTIFY_ID, Notification.Builder(c, AgentService.RESULTS_CHANNEL_ID).setContentTitle("FXデモの起動・見張りをTermuxで実行できません" + if (needPermission) "（押すと許可の画面）" else "")
                .setContentIntent(NotificationTaps.open(c, if (needPermission) NotificationTaps.OPEN_TERMUX_PERMISSION else NotificationTaps.OPEN_APP, 0x7E25))
                .setContentText(why).setStyle(Notification.BigTextStyle().bigText(text)).setSmallIcon(R.drawable.ic_launcher_monochrome).setAutoCancel(true).build())
        }
    }

    @Synchronized fun record(c: Context, what: String, now: Long = System.currentTimeMillis()) {
        val lines = TermuxWatchdog.prune(prefs(c).getString("log", "").orEmpty().lines().filter { it.isNotBlank() }, now) + "$now\t$what"
        prefs(c).edit().putString("log", lines.joinToString("\n")).apply()
    }

    fun log(c: Context): List<String> = prefs(c).getString("log", "").orEmpty().lines().filter { it.isNotBlank() }.map { l ->
        java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN).format(java.util.Date(l.substringBefore('\t').toLongOrNull() ?: 0L)) + " " + l.substringAfter('\t')
    }
}

/** 定時・やり直し・応答待ちの確認・Termux からの結果・端末の再起動。 */
class FxSimReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val retry = intent.getBooleanExtra("retry", false)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                FxSimWatch.scheduleNext(context)
                if (intent.action == Intent.ACTION_BOOT_COMPLETED) FxSimWatch.run(context, "端末の再起動後", false)
            }
            FxSimWatch.ACTION_RUN -> {
                if (intent.getStringExtra("why") == "定時") FxSimWatch.scheduleNext(context)
                FxSimWatch.run(context, intent.getStringExtra("why") ?: "定時", retry)
            }
            FxSimWatch.ACTION_CHECK -> FxSimWatch.onCheck(context, intent.getStringExtra("id").orEmpty(), retry)
            FxSimWatch.ACTION_RESULT -> {
                val b = intent.getBundleExtra("result")
                FxSimWatch.onResult(context, intent.getStringExtra("id").orEmpty(), retry, b?.getString("stdout"),
                    b?.takeIf { it.containsKey("err") }?.getInt("err"), b?.getString("errmsg"))
            }
        }
    }
}
