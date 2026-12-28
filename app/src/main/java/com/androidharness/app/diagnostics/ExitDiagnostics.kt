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
 * 落ちた以外の終わり方（低メモリ・OS による停止・資源の使いすぎなど）も 1 行ずつ exit-other.txt に残す
 * （12/28 書き戻しが 95 分止まった原因を、省電力か OS の停止かで見分けるため。新しい 10 件まで）。
 */
object ExitDiagnostics {
    fun record(context: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        runCatching {
            val am = context.getSystemService(ActivityManager::class.java)
            val dir = File(context.filesDir, "diagnostics").apply { mkdirs() }
            val prefs = context.getSharedPreferences("exit_diagnostics", Context.MODE_PRIVATE)
            val last = prefs.getLong("last", 0L)
            val all = am.getHistoricalProcessExitReasons(context.packageName, 0, 10).filter { it.timestamp > last }
            val crashKinds = setOf(ApplicationExitInfo.REASON_ANR, ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE)
            val infos = all.filter { it.reason in crashKinds }
            val others = all.filter { it.reason !in crashKinds }.sortedBy { it.timestamp }
            if (others.isNotEmpty()) {
                val f = File(dir, "exit-other.txt")
                val fmt = java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN)
                val lines = (if (f.exists()) f.readLines() else emptyList()) + others.map { o ->
                    "${fmt.format(java.util.Date(o.timestamp))} ${reasonName(o.reason)}（reason=${o.reason}）重要度=${o.importance} pss=${o.pss / 1024}MB ${o.description.orEmpty().take(80)}"
                }
                f.writeText(lines.takeLast(10).joinToString("\n"))
            }
            for (info in infos) {
                val trace = runCatching { info.traceInputStream?.bufferedReader()?.use { r -> r.readLines() } }.getOrNull().orEmpty()
                // 画面のスレッド（"main"）の部分を優先して残す。
                val mainStart = trace.indexOfFirst { it.startsWith("\"main\"") }
                val body = if (mainStart >= 0) trace.drop(mainStart).take(80) else trace.take(120)
                File(dir, "exit-${info.timestamp}.txt").writeText(
                    "reason=${info.reason} time=${info.timestamp} desc=${info.description}\n" + body.joinToString("\n"))
            }
            all.maxOfOrNull { it.timestamp }?.let { prefs.edit().putLong("last", it).apply() }
            dir.listFiles { f -> f.name.startsWith("exit-") }?.sortedByDescending { it.name }?.drop(5)?.forEach { it.delete() }
        }
    }

    private fun reasonName(r: Int): String = when (r) {
        ApplicationExitInfo.REASON_EXIT_SELF -> "自分で終了"
        ApplicationExitInfo.REASON_SIGNALED -> "OS のシグナル"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "低メモリ"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "資源の使いすぎ"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "利用者・更新の操作"
        ApplicationExitInfo.REASON_USER_STOPPED -> "利用者が停止"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "依存先の終了"
        ApplicationExitInfo.REASON_OTHER -> "OS のその他"
        ApplicationExitInfo.REASON_FREEZER -> "凍結"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "権限の変更"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "起動の失敗"
        else -> "不明"
    }
}
