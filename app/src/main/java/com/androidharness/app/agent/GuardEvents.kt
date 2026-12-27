package com.androidharness.app.agent

import android.content.Context
import com.androidharness.app.data.db.GuardEventEntity
import com.androidharness.app.tools.ToolResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * 評価基盤（12/22）：禁止操作・無駄な試行の記録。
 * - ガードレールが拒んだ呼び出しを 1 件ずつ残す（種類・理由の要約・作業・モデル）。
 * - 拒否の後、同じ会話で成功した呼び出しが来たら「正しい手段へ移れた」として、そこまでの呼び出し回数を書く。
 * - 道具の呼び出しの総数を日ごとに数える（拒否の割合の分母）。
 * 記録だけで、AI は呼ばない。書き込みは裏で行い、道具の実行を遅らせない。
 */
object GuardEvents {
    @Volatile var appContext: Context? = null
    /** 書き込みは 1 本ずつ順に（拒否の記録より先に「移れた」の更新が走らないように）。 */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val taskOf = ConcurrentHashMap<String, String>()
    /** 会話ごとの「まだ移れていない拒否」の id と、その後の呼び出し回数。 */
    private val pending = ConcurrentHashMap<String, MutableList<Pair<String, Int>>>()

    /** その会話が受け持っている作業（無ければ null）。 */
    fun taskOf(sessionId: String): String? = taskOf[sessionId]

    fun bind(sessionId: String, taskId: String?) { if (taskId != null) taskOf[sessionId] = taskId }

    /** ガードレールの拒否の種類。拒否でなければ null。 */
    fun classify(result: ToolResult): String? = result.guard ?: if (!result.ok && result.output.trimStart().startsWith("Blocked:")) "SHELL_POLICY" else null

    /** 理由の要約：パス・引用・数字を落とし、80 字まで。同じ原因の再発を数える鍵。 */
    fun reasonKey(output: String): String = output.lineSequence().firstOrNull().orEmpty()
        .replace(Regex("「[^」]*」"), "「…」").replace(Regex("(?<![A-Za-z])(/|\\./|\\.\\./)?[\\w.-]+(/[\\w.-]+)+"), "…")
        .replace(Regex("[0-9a-f]{8,}"), "#").replace(Regex("[0-9]+"), "#").trim().take(80)

    private val WEB_TOOLS = setOf("web_search", "web_fetch", "research_collect", "http_request", "github_search", "github_file", "browser_read")

    fun observe(sessionId: String, tool: String, model: String?, result: ToolResult, now: Long = System.currentTimeMillis()) {
        val ctx = appContext
        val day = java.text.SimpleDateFormat("MM/dd", java.util.Locale.JAPAN).format(java.util.Date(now))
        ctx?.getSharedPreferences("guard_counts", Context.MODE_PRIVATE)?.let { p ->
            p.edit().putLong("calls_$day", p.getLong("calls_$day", 0L) + 1).apply { if (!p.contains("since")) putLong("since", now) }.apply()
        }
        // 12/28 利用者「情報収集能力も鍛えたい」：調べる道具の使われ方を数える（作業の中か・失敗か）。featureUsage の tool_<名前>・_task・_fail。
        if (tool in WEB_TOOLS) {
            com.androidharness.app.automation.FeatureUsage.hit("tool_$tool")
            if (taskOf[sessionId] != null) com.androidharness.app.automation.FeatureUsage.hit("tool_${tool}_task")
            if (!result.ok) com.androidharness.app.automation.FeatureUsage.hit("tool_${tool}_fail")
        }
        val kind = classify(result)
        val dao = com.androidharness.app.automation.KnowledgeBase.dao ?: return
        if (kind != null) {
            val id = java.util.UUID.randomUUID().toString()
            pending.getOrPut(sessionId) { mutableListOf() }.let { synchronized(it) { it += id to 0 } }
            scope.launch {
                runCatching { dao.insertGuardEvent(GuardEventEntity(id, now, sessionId, taskOf[sessionId], tool, kind, reasonKey(result.output), model, null, null)) }
            }
            return
        }
        val list = pending[sessionId] ?: return
        val done = synchronized(list) {
            for (i in list.indices) list[i] = list[i].first to list[i].second + 1
            if (result.ok) list.toList().also { list.clear() } else emptyList()
        }
        if (done.isNotEmpty()) scope.launch { for ((id, n) in done) runCatching { dao.setGuardRecovered(id, n, now) } }
    }

    /** 評価基盤：1 回分の実行を残す（裏で書く）。 */
    fun recordRun(taskId: String, sessionId: String, startedAt: Long, endedAt: Long, status: String, reason: String?, model: String?) {
        val dao = com.androidharness.app.automation.KnowledgeBase.dao ?: return
        scope.launch { runCatching { dao.insertRunEvent(com.androidharness.app.data.db.RunEventEntity("r-$sessionId-$startedAt", taskId, sessionId, startedAt, endedAt, status, reason, model)) } }
    }

    /** 記録を始めた時刻（最初の道具の呼び出し）。 */
    fun since(ctx: Context): Long? = ctx.getSharedPreferences("guard_counts", Context.MODE_PRIVATE).let { p -> if (p.contains("since")) p.getLong("since", 0L) else null }

    fun toolCallsByDay(ctx: Context): Map<String, Long> = ctx.getSharedPreferences("guard_counts", Context.MODE_PRIVATE).all
        .filterKeys { it.startsWith("calls_") }.mapNotNull { (k, v) -> (v as? Long)?.let { k.removePrefix("calls_") to it } }.toMap()
}
