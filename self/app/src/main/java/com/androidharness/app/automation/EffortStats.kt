// 役割：始める前に見積もった難しさが当たっているか、モデルごとにかけた時間・回数で合格がどう変わるかを数える（記録だけ・動作は変えない）。
package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.data.db.ExperienceEntity
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 12/29 利用者「弱いモデルでも時間をかければできるのか分からない」「難易度を推定するべき」。
 * ・byLevel：始める前に見積もった難しさ（最初に見積もった値）ごとの完了・1 回目の合格。見積もりが当たっていれば難しいほど下がる。
 * ・byModel：主に使ったモデルごとに、かけた時間（10 分未満・10〜30・30〜60・60 分以上）と再開・やり直しの回数（0・1・2・3 以上）での完了の割合。
 */
object EffortStats {
    private const val PREFS = "task_difficulty"

    /** 最初に見積もった難しさを残す（やり直しで上がった値で上書きしない）。 */
    fun noteLevel(c: Context, taskId: String, level: Int) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.contains(taskId)) return
        val e = p.edit()
        if (p.all.size > 5000) p.all.keys.take(1000).forEach { e.remove(it) }
        e.putInt(taskId, level).apply()
    }

    fun minutesBucket(m: Long): String = when { m < 10 -> "10分未満"; m < 30 -> "10〜30分"; m < 60 -> "30〜60分"; else -> "60分以上" }
    fun attemptsBucket(a: Int): String = if (a >= 3) "3回以上" else "${a}回"

    private fun rate(es: List<ExperienceEntity>) = buildJsonObject {
        put("n", es.size)
        put("success", if (es.isEmpty()) 0 else es.count { it.outcome == "SUCCESS" } * 100 / es.size)
        put("first", if (es.isEmpty()) 0 else es.count { it.outcome == "SUCCESS" && it.verifyPassedFirst } * 100 / es.size)
    }

    suspend fun snapshot(c: Context, dao: com.androidharness.app.data.db.HarnessDao, now: Long = System.currentTimeMillis()): JsonObject {
        val ex = runCatching { dao.recentExperiences(4000) }.getOrDefault(emptyList())
            .filter { it.outcome != "INFRA" && now - it.createdAt <= 3 * 24 * 60 * 60_000L }
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return buildJsonObject {
            put("days", 3)
            put("byLevel", buildJsonObject {
                ex.groupBy { if (p.contains(it.taskId)) p.getInt(it.taskId, 0).toString() else "見積もり前" }.toSortedMap().forEach { (k, v) -> put(k, rate(v)) }
            })
            put("byModel", buildJsonArray {
                ex.groupBy { EfficiencyBreakdown.mainModel(it.models) ?: "不明" }.entries.sortedByDescending { it.value.size }.take(12).forEach { (m, v) ->
                    add(buildJsonObject {
                        put("model", m); put("n", v.size)
                        put("byMinutes", buildJsonObject { v.groupBy { minutesBucket(it.minutes) }.forEach { (k, g) -> put(k, rate(g)) } })
                        put("byAttempts", buildJsonObject { v.groupBy { attemptsBucket(it.attempts) }.forEach { (k, g) -> put(k, rate(g)) } })
                    })
                }
            })
        }
    }
}
