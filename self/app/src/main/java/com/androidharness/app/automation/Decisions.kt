package com.androidharness.app.automation

import com.androidharness.app.data.db.KnowledgeEntity

/**
 * 記憶の設計 M4：判断の記録（判断記憶）。何を選び、他に何があり、なぜ選び、何を前提にしたかを、
 * 起きた事実（source = OBSERVED）として残し、後から結果（その判断の後の成績）を書き足す。
 * 作業タスクの文脈には入れない（type = DECISION は検索の対象外）。自己点検（M5）と、同じ判断をし直すときの材料にする。
 */
object Decisions {
    const val TYPE = "DECISION"

    suspend fun record(kind: String, chosen: String, alternatives: List<String>, reason: String, premise: String,
                       validDays: Long, subject: String = chosen) {
        val d = KnowledgeBase.dao ?: return
        val now = System.currentTimeMillis()
        val text = "［$kind］選んだもの=$chosen／他の候補=${alternatives.take(6).joinToString("・").ifEmpty { "なし" }}／理由=$reason／前提=$premise"
        runCatching {
            d.upsertKnowledge(KnowledgeEntity(id = "d-" + kind.hashCode().toUInt().toString(16) + "-" + now, type = TYPE,
                text = KnowledgeBase.redact(text).take(600), conditions = "$kind $subject", evidence = "", source = "OBSERVED",
                confidence = 1.0, uses = 0, successesWhenUsed = 0, lastUsedAt = null, status = "ACTIVE", createdAt = now,
                updatedAt = now, lastVerifiedAt = now, validUntil = now + validDays * 86_400_000L,
                env = com.androidharness.app.BuildConfig.GIT_SHA))
        }
    }

    /**
     * 判断の結果を書き足す（決まった計算。モデル不要）。
     * モデルの選択：判断の後にできた経験のうち、そのモデルを主に使ったものの件数と初回合格を uses・successesWhenUsed に入れる。
     */
    suspend fun evaluate() {
        val d = KnowledgeBase.dao ?: return
        val decisions = d.allKnowledge(5000).filter { it.type == TYPE && it.conditions.startsWith("モデルの選択 ") }
        if (decisions.isEmpty()) return
        val ex = d.recentExperiences(2000).filter { it.outcome != "INFRA" }
        for (k in decisions) {
            val model = k.conditions.removePrefix("モデルの選択 ").trim()
            val after = ex.filter { it.createdAt >= k.createdAt && it.models.orEmpty().substringBefore('=').substringBefore(',').trim() == model }
            val good = after.count { it.outcome == "SUCCESS" && it.verifyPassedFirst }
            if (after.size != k.uses || good != k.successesWhenUsed)
                d.upsertKnowledge(k.copy(uses = after.size, successesWhenUsed = good, updatedAt = System.currentTimeMillis()))
        }
    }
}
