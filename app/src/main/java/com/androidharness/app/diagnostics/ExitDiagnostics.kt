package com.androidharness.app.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File

/**
 * 前回までにアプリが「応答していません」（ANR）や異常で終わった記録を、OS から受け取って残す。
 * 推測で直さず、どのスレッドのどこで止まったかを測るため（12/14 実機の ANR）。
 * 残し先: filesDir/diagnostics/exit-<時刻>.txt（新しい 5 件まで）。
 */
object ExitDiagnostics {
    fun record(context: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        runCatching {
            val am = context.getSystemService(ActivityManager::class.java)
            val dir = File(context.filesDir, "diagnostics").apply { mkdirs() }
            val prefs = context.getSharedPreferences("exit_diagnostics", Context.MODE_PRIVATE)
            val last = prefs.getLong("last", 0L)
            val infos = am.getHistoricalProcessExitReasons(context.packageName, 0, 10)
                .filter { it.timestamp > last && it.reason in setOf(ApplicationExitInfo.REASON_ANR, ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE) }
            for (info in infos) {
                val trace = runCatching { info.traceInputStream?.bufferedReader()?.use { r -> r.readLines() } }.getOrNull().orEmpty()
                // 画面のスレッド（"main"）の部分を優先して残す。
                val mainStart = trace.indexOfFirst { it.startsWith("\"main\"") }
                val body = if (mainStart >= 0) trace.drop(mainStart).take(80) else trace.take(120)
                File(dir, "exit-${info.timestamp}.txt").writeText(
                    "reason=${info.reason} time=${info.timestamp} desc=${info.description}\n" + body.joinToString("\n"))
            }
            infos.maxOfOrNull { it.timestamp }?.let { prefs.edit().putLong("last", it).apply() }
            dir.listFiles { f -> f.name.startsWith("exit-") }?.sortedByDescending { it.name }?.drop(5)?.forEach { it.delete() }
        }
    }
}
