// 役割：知識を「語句（実体）」に結び付けて引く索引。作業に出てくる語句について知っている知識を、文字の似かたではなく同じ語句を持つかで探す（モデルは使わない）。
package com.androidharness.app.automation

import com.androidharness.app.data.db.KnowledgeEntity
import kotlin.math.ln

/**
 * 12/31 利用者「語句が似ているかどうかは判断基準ではない。その語句について関連した知識を持っているかどうか。
 * 例えば『佐藤さん』と言われた時に紐付く知識があるか」。
 *
 * 語句の取り出しは決まった規則だけ：ファイル名・英字の名前（関数・コマンド・誤りの種類・モデル名）、カタカナの語、漢字の語、
 * 「」で囲んだ語、人名（○○さん・様・氏）。知識の本文と条件から取り出した語句 → 知識の索引を作り、作業の題名・目的・途中で出た
 * 誤りの語句で引く。たくさんの知識に出る語（「作業」「修正」など）は手がかりにならないので、出る割合が多いものは使わない。
 * 1 段目で当たった知識の珍しい語句から、もう 1 段だけたどる（例：「再開」→ 再開の知識に出る「リース」→ リースの知識）。
 */
object TermIndex {
    private val ASCII = Regex("""[A-Za-z_][A-Za-z0-9_]*(?:[./-][A-Za-z0-9_]+)*""")
    private val KATAKANA = Regex("""[ァ-ヶー]{2,}""")
    private val KANJI = Regex("""[一-龥々]{2,8}""")
    private val QUOTED = Regex("""「([^」]{1,30})」""")
    private val PERSON = Regex("""([一-龥ァ-ヶA-Za-z]{1,6})(?:さん|様|氏|くん|ちゃん)""")
    private val STOP_ASCII = setOf("the", "and", "for", "with", "not", "this", "that", "from", "are", "was", "use", "can")

    /** 文から語句を取り出す（小文字にそろえる）。 */
    fun terms(text: String): Set<String> {
        val out = mutableSetOf<String>()
        ASCII.findAll(text).forEach { m -> m.value.lowercase().trim('.', '-', '/').takeIf { it.length >= 3 && it !in STOP_ASCII }?.let(out::add) }
        KATAKANA.findAll(text).forEach { out += it.value }
        KANJI.findAll(text).forEach { out += it.value }
        QUOTED.findAll(text).forEach { m -> m.groupValues[1].trim().takeIf { it.length >= 2 }?.let { out += it.lowercase() } }
        PERSON.findAll(text).forEach { out += it.groupValues[1] + "さん" }
        return out
    }

    data class Index(val byTerm: Map<String, List<String>>, val termsOf: Map<String, Set<String>>, val size: Int, val sig: Long) {
        /** 珍しさ（出る知識が少ないほど大きい）。出る割合が 3% を超える語は 0（手がかりにならない）。 */
        fun weight(term: String): Double {
            val df = byTerm[term]?.size ?: return 0.0
            if (size == 0 || df > maxOf(3, size * 3 / 100)) return 0.0
            return ln(1.0 + size.toDouble() / df)
        }
    }

    @Volatile private var cache: Index? = null

    fun index(all: List<KnowledgeEntity>): Index {
        val sig = all.size * 1_000_003L + (all.maxOfOrNull { it.updatedAt } ?: 0L)
        cache?.takeIf { it.sig == sig }?.let { return it }
        val termsOf = all.associate { k -> k.id to terms(k.text + " " + k.conditions.substringAfter(' ', "")) }
        val byTerm = HashMap<String, MutableList<String>>()
        for ((id, ts) in termsOf) for (t in ts) byTerm.getOrPut(t) { mutableListOf() } += id
        return Index(byTerm, termsOf, all.size, sig).also { cache = it }
    }

    /**
     * 作業の語句で知識を引く：知識 id → 点数。1 段目は語句の珍しさの和、2 段目は 1 段目の上位の知識の珍しい語句から半分の重みで。
     * 戻りの 2 つ目は、1 段目に当たった語句（記録用）。
     */
    fun lookup(idx: Index, queryTerms: Set<String>, firstMax: Int = 12, secondTerms: Int = 3): Pair<Map<String, Double>, List<String>> {
        val score = HashMap<String, Double>()
        val used = queryTerms.filter { idx.weight(it) > 0 }
        for (t in used) { val w = idx.weight(t); idx.byTerm[t].orEmpty().forEach { score[it] = (score[it] ?: 0.0) + w } }
        val first = score.entries.sortedByDescending { it.value }.take(firstMax).map { it.key }
        val hop = first.flatMap { id -> idx.termsOf[id].orEmpty().filter { it !in queryTerms }.sortedByDescending { idx.weight(it) }.take(secondTerms) }.toSet()
        for (t in hop) { val w = idx.weight(t) / 2; idx.byTerm[t].orEmpty().forEach { if (it !in score) score[it] = (score[it] ?: 0.0) + w } }
        return score to used
    }
}
