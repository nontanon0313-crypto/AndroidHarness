package com.androidharness.app.automation

import com.androidharness.app.data.db.KnowledgeEntity
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * フェーズ 8 段階 1（DETERMINISTIC_PLAN.md「現状の照合と方式の決定」）の子 1：知識の内訳を読むだけで集計する。
 * モデルは使わない。中身の形（定義・計算・手順・推測）は文字の目印だけで当てる粗い分け方で、
 * 確定知識の層へ移せそうな量（定義・計算）と、使用が一部の知識に偏っていないかを見るためのもの。
 */
object KnowledgeProfile {
    private val calcMark = Regex("""\d\s*[+\-*/×÷]\s*\d|\d\s*[=＝]\s*\d|合計|平均|割合|計算|[0-9]+\s*%""")
    private val defMark = Regex("""とは|の意味|と呼ぶ|を指す|の定義|＝「|は「[^」]{1,40}」のこと""")
    private val procMark = Regex("""手順|まず|次に|→|してから|の順""")

    /** 中身の形。順番に当てて最初に合ったもの。 */
    fun shape(k: KnowledgeEntity): String = when {
        defMark.containsMatchIn(k.text) -> "DEFINITION"
        calcMark.containsMatchIn(k.text) -> "CALCULATION"
        k.type == "PROCEDURE" || procMark.containsMatchIn(k.text) -> "PROCEDURE"
        k.source == "INFERRED" -> "GUESS"
        else -> "OTHER"
    }

    fun build(all: List<KnowledgeEntity>): JsonObject = buildJsonObject {
        val active = all.filter { it.status == "ACTIVE" && it.supersededBy == null }
        put("total", all.size)
        put("active", active.size)
        put("byTypeSourceStatus", buildJsonObject {
            all.groupingBy { "${it.type}/${it.source}/${it.status}" }.eachCount()
                .entries.sortedByDescending { it.value }.forEach { put(it.key, it.value) }
        })
        put("activeByShape", buildJsonObject {
            active.groupingBy { shape(it) }.eachCount().entries.sortedByDescending { it.value }.forEach { put(it.key, it.value) }
        })
        put("activeByConfidence", buildJsonObject {
            fun band(c: Double) = when { c < 0.4 -> "0.0-0.4"; c < 0.7 -> "0.4-0.7"; c < 0.9 -> "0.7-0.9"; else -> "0.9-1.0" }
            active.groupingBy { band(it.confidence) }.eachCount().entries.sortedBy { it.key }.forEach { put(it.key, it.value) }
        })
        val totalUses = active.sumOf { it.uses.toLong() }
        val byUses = active.sortedByDescending { it.uses }
        put("activeUsed", active.count { it.uses > 0 })
        put("totalUses", totalUses)
        put("top10UseShare", if (totalUses == 0L) 0.0 else Math.round(byUses.take(10).sumOf { it.uses.toLong() } * 1000.0 / totalUses) / 10.0)
        put("topUsed", buildJsonArray {
            byUses.take(20).forEach { k ->
                add(JsonPrimitive("${k.id} ${k.type} ${shape(k)} c=${"%.2f".format(k.confidence)} ${k.successesWhenUsed}/${k.uses} ${k.text.take(80)}"))
            }
        })
        put("examplesByShape", buildJsonObject {
            for (s in listOf("DEFINITION", "CALCULATION")) put(s, buildJsonArray {
                active.filter { shape(it) == s }.sortedByDescending { it.uses }.take(5).forEach { add(JsonPrimitive("${it.id} ${it.text.take(100)}")) }
            })
        })
    }
}
