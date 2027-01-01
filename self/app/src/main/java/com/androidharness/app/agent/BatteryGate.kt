// 役割：電池が 20% 以下で充電していないときは作業を一時停止し、充電が始まったら再開する（実行中の作業は中断にし、新しい作業を始めない）。
package com.androidharness.app.agent

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

/**
 * 12/28 利用者「電池が 20% 以下の時は活動を一時停止させたい。充電されたら再開させてくれ」「緊急で入れてね」。
 * ・止める：電池 20% 以下 かつ 充電していない。止めたら、充電が始まるまで止めたまま（20% を少し超えても再開しない）。
 * ・再開：充電が始まったとき（電源につながった）。
 * 止めている間：実行中の作業は次の区切りで「中断」にする（TaskBudget.check が [PAUSE_REASON] で止める。一時的な止まりとして再開の回数は返す）、
 * 作業の再開・作業探し・定期の作業は始めない。
 */
object BatteryGate {
    const val THRESHOLD = 20
    const val PAUSE_REASON = "電池が少ないので一時停止（電池 20% 以下で充電していない。充電が始まったら再開）"
    @Volatile var appContext: Context? = null
    @Volatile private var lastCheck = 0L
    @Volatile private var pausedCache = false

    /** 純粋な判定（試験用）：今止めているか・電池の割合・充電中か から、次に止めるか。 */
    fun decide(pausedNow: Boolean, percent: Int, charging: Boolean): Boolean = when {
        charging -> false
        percent in 0..THRESHOLD -> true
        else -> pausedNow
    }

    /** 止めているか（30 秒に 1 回だけ電池を読む）。 */
    fun paused(now: Long = System.currentTimeMillis()): Boolean {
        val c = appContext ?: return false
        if (now - lastCheck < 30_000L) return pausedCache
        lastCheck = now
        return runCatching {
            val i: Intent = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return pausedCache
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val pct = if (level < 0 || scale <= 0) -1 else level * 100 / scale
            val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = plugged || status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val p = c.getSharedPreferences("battery_gate", Context.MODE_PRIVATE)
            val before = p.getBoolean("paused", false)
            val next = decide(before, pct, charging)
            if (next != before) {
                p.edit().putBoolean("paused", next).apply()
                com.androidharness.app.automation.FeatureUsage.hit(if (next) "batteryPause" else "batteryResume")
                if (!next) runCatching { com.androidharness.app.automation.ResumptionWorker.scheduleNow(c) }
            }
            pausedCache = next
            next
        }.getOrDefault(pausedCache)
    }

    /** 電源につながったらすぐ確かめて再開する（アプリが動いている間の受け取り）。 */
    fun register(c: Context) {
        appContext = c.applicationContext
        runCatching {
            val r = object : android.content.BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) { lastCheck = 0L; paused() }
            }
            val f = IntentFilter().apply { addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED); addAction(Intent.ACTION_BATTERY_LOW) }
            if (android.os.Build.VERSION.SDK_INT >= 33) c.applicationContext.registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED)
            else c.applicationContext.registerReceiver(r, f)
        }
        paused()
    }
}
