package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.data.db.HarnessDao
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 実行の順番の見える化と、順番の変化の記録（12/24 利用者）。
 * 書き戻しのたびに [Prioritizer.plan] で今の順番を作り、前回と比べて順位が 2 以上動いた作業を、理由つきで記録する（最新 100 件）。
 * 実際に次に始める作業も同じ [Prioritizer.plan] の順番で選ばれる（WorkTimelineRepository.getRunnableWorkTasks）。
 */
object PriorityLog {
    private fun prefs(c: Context) = c.getSharedPreferences("priority_log", Context.MODE_PRIVATE)
    private val jst = java.time.ZoneId.of("Asia/Tokyo")
    private fun hm(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(jst).let { "%02d/%02d %02d:%02d".format(it.monthValue, it.dayOfMonth, it.hour, it.minute) }

    suspend fun snapshot(context: Context, dao: HarnessDao): JsonObject {
        val now = System.currentTimeMillis()
        val plan = Prioritizer.plan(dao.getAllWorkTasks(), dao.allTaskMeta().associateBy { it.taskId }, now)
        // 12/24：順番に「失敗」「進行中」の作業まで並び、失敗が上位を占めていた（実際に始めるのは未着手・中断だけ：WorkResumptionManager.RESUMABLE_STATES）。
        val work = plan.runnable.filter { it.task.phase != null && it.task.progressState in com.androidharness.app.agent.WorkResumptionManager.RESUMABLE_STATES }
        val p = prefs(context)
        val prev = p.getString("order", "").orEmpty().split(',').filter { it.isNotBlank() }
        val order = work.map { it.task.id }
        val log = p.getString("log", "").orEmpty().lines().filter { it.isNotBlank() }.toMutableList()
        order.forEachIndexed { i, id ->
            val j = prev.indexOf(id)
            if (j >= 0 && kotlin.math.abs(j - i) >= 2) {
                val r = work[i]
                log += "${hm(now)}\t${r.task.title.take(40)}\t${j + 1}位→${i + 1}位\t${r.reason}"
            }
        }
        p.edit().putString("order", order.joinToString(",")).putString("log", log.takeLast(100).joinToString("\n")).apply()
        return buildJsonObject {
            put("evaluatedAt", hm(now))
            put("note", "上から順に次に始める（実行中は止めない）。順番はモデルを使わない規則で毎回計算：元の点＋後ろで待つ作業の分＋待ち時間＋利用者の作業−やり直し")
            put("order", buildJsonArray {
                work.take(30).forEachIndexed { i, r ->
                    add(JsonPrimitive("${i + 1}. [${r.task.progressState}] ${r.task.title.take(50)}（%.2f：${r.reason}）".format(r.effective)))
                }
            })
            put("blocked", buildJsonArray {
                plan.blocked.filter { it.task.phase != null && it.task.progressState !in setOf("完了", "失敗", "却下") }.take(30)
                    .forEach { add(JsonPrimitive("[${it.task.progressState}] ${it.task.title.take(50)}：${it.reason}")) }
            })
            put("changes", buildJsonArray { log.takeLast(20).reversed().forEach { add(JsonPrimitive(it.replace('\t', ' '))) } })
        }
    }
}
