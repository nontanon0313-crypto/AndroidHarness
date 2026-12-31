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

    private val noise = Regex("""[0-9０-９]+|[\s、。，．,.:：;；・／/()（）「」［］\[\]{}<>＜＞=＝\-—_'"`|]+""")

    /**
     * 子 2（段階 1）：同じ問いの繰り返し。同じ定義・計算・判定を何度も覚え直しているものを、
     * 種類＋数字と記号を除いた本文の先頭 60 字でまとめて数える（状態を問わず全件）。
     * 回数が多いものほど、確定知識（定義・計算の登録簿）へ移すと推論を削れる候補になる。
     */
    fun repeatKey(k: KnowledgeEntity): String = k.type + "|" + k.text.lowercase().replace(noise, "").take(60)

    fun repeats(all: List<KnowledgeEntity>, limit: Int = 20): JsonObject = buildJsonObject {
        val groups = all.groupBy { repeatKey(it) }.filterValues { it.size >= 2 }
        put("groups", groups.size)
        put("entries", groups.values.sumOf { it.size })
        put("byShape", buildJsonObject {
            groups.values.groupingBy { shape(it.first()) }.fold(0) { a, g -> a + g.size }
                .entries.sortedByDescending { it.value }.forEach { put(it.key, it.value) }
        })
        put("top", buildJsonArray {
            groups.values.sortedWith(compareByDescending<List<KnowledgeEntity>> { it.size }.thenByDescending { g -> g.sumOf { it.uses } })
                .take(limit).forEach { g ->
                    val f = g.maxByOrNull { it.updatedAt }!!
                    add(JsonPrimitive("${g.size} 件 使用 ${g.sumOf { it.uses }} ${f.type} ${shape(f)} 有効 ${g.count { it.status == "ACTIVE" }} ${f.id} ${f.text.take(80)}"))
                }
        })
    }

    /** 知識の誤適用：使った回のうち作業が合格しなかった割合（uses − successesWhenUsed）。状態別・形別（使う知識だけ）。 */
    fun misapply(all: List<KnowledgeEntity>): JsonObject = buildJsonObject {
        fun row(list: List<KnowledgeEntity>) = buildJsonObject {
            val uses = list.sumOf { it.uses.toLong() }
            val miss = list.sumOf { (it.uses - it.successesWhenUsed).coerceAtLeast(0).toLong() }
            put("uses", uses)
            put("missed", miss)
            put("rate", if (uses == 0L) 0.0 else Math.round(miss * 1000.0 / uses) / 10.0)
        }
        put("all", row(all))
        put("byStatus", buildJsonObject { all.groupBy { it.status }.toSortedMap().forEach { (s, l) -> put(s, row(l)) } })
        val active = all.filter { it.status == "ACTIVE" && it.supersededBy == null }
        put("activeByShape", buildJsonObject { active.groupBy { shape(it) }.toSortedMap().forEach { (s, l) -> put(s, row(l)) } })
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
        put("misapply", misapply(all))
        put("repeats", repeats(all))
        put("examplesByShape", buildJsonObject {
            for (s in listOf("DEFINITION", "CALCULATION")) put(s, buildJsonArray {
                active.filter { shape(it) == s }.sortedByDescending { it.uses }.take(5).forEach { add(JsonPrimitive("${it.id} ${it.text.take(100)}")) }
            })
        })
    }
}
