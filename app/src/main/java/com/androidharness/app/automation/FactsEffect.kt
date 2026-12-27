package com.androidharness.app.automation

// 12/27 フェーズ 8 段階 4 の子 4：「確定した事実」の区切りを入れた作業と対照群（4 件に 1 件）の初回合格・トークン・分を比べ、
// 振り分けの段ごとの件数を出す（記録だけ。評価の outcome.factsEffect）。作業の id と題名・目的から決まるので、新しい保存は要らない。

import com.androidharness.app.agent.ConfirmedFacts
import com.androidharness.app.agent.QuestionTriage
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object FactsEffect {
    /** 区切りの入った版（05794e4）が端末に入った時刻（2026-12-27 04:56 JST）。これより前に作られた作業は比べない。 */
    const val SINCE = 1798314960000L

    /** 比べるのに要る形。経験（終わった回）と作業の題名・目的から作る。 */
    data class E(val taskId: String, val title: String, val purpose: String?, val createdAt: Long,
                 val success: Boolean, val firstPass: Boolean, val tokens: Long, val minutes: Long)

    data class Group(val n: Int, val success: Int, val firstPass: Int, val tokens: Long, val minutes: Long) {
        fun firstPassRate(): Double = if (n > 0) Math.round(1000.0 * firstPass / n) / 10.0 else 0.0
        fun successRate(): Double = if (n > 0) Math.round(1000.0 * success / n) / 10.0 else 0.0
        fun tokensPerSuccess(): Long? = if (success > 0) tokens / success else null
        fun minutesPerSuccess(): Double? = if (success > 0) Math.round(10.0 * minutes / success) / 10.0 else null
    }

    fun group(list: List<E>) = Group(list.size, list.count { it.success }, list.count { it.firstPass },
        list.sumOf { it.tokens }, list.sumOf { it.minutes })

    /** 区切りあり（given）と対照群（control）に分ける。作業が SINCE より前に作られたものは除く。 */
    fun split(list: List<E>, since: Long = SINCE): Pair<List<E>, List<E>> =
        list.filter { it.createdAt >= since }.partition { !ConfirmedFacts.isControl(it.taskId) }

    fun stageOf(e: E): QuestionTriage.Stage = QuestionTriage.triage(e.title + "\n" + e.purpose.orEmpty()).stage

    fun json(list: List<E>, since: Long = SINCE): JsonObject = buildJsonObject {
        val (given, control) = split(list, since)
        put("since", since)
        for ((name, g) in listOf("given" to group(given), "control" to group(control))) put(name, buildJsonObject {
            put("n", g.n); put("successRate", g.successRate()); put("firstPassRate", g.firstPassRate())
            g.tokensPerSuccess()?.let { put("tokensPerSuccess", it) }
            g.minutesPerSuccess()?.let { put("minutesPerSuccess", it) }
        })
        // 段ごと：区切りあり・対照群の件数と初回合格の割合（推論が大半なので、ほかの段は件数が少ない）。
        put("byStage", buildJsonObject {
            val stages = (given + control).groupBy(::stageOf)
            for ((stage, xs) in stages.entries.sortedByDescending { it.value.size }) {
                val (g, c) = xs.partition { !ConfirmedFacts.isControl(it.taskId) }
                val gg = group(g); val cc = group(c)
                put(stage.name, "区切りあり ${gg.n} 件・初回合格 ${gg.firstPassRate()}%／対照群 ${cc.n} 件・初回合格 ${cc.firstPassRate()}%")
            }
        })
    }
}
