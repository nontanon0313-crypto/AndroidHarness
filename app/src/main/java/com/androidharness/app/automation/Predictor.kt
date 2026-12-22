package com.androidharness.app.automation

import com.androidharness.app.data.db.ExperienceEntity
import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.data.db.PredictionEntity
import com.androidharness.app.data.db.WorkTaskEntity

/**
 * 次の課題 A（将来予測）・K（予測の評価）の基盤。決まった計算だけで行い、モデルは呼ばない。
 *
 * - 作業を始める前に、同じ種類の過去の経験（予測の時点より前にできたものだけ）から、成功・初回合格の確率と、
 *   トークン・時間の中央値と範囲（25〜75%）を予測して保存する。件数が [MIN_N] 未満なら「根拠不足」として数値を作らない。
 * - 経験ができたら、結果を 1 回だけ書く（予測は書き換えない）。
 * - 評価：確率はブライアスコア（小さいほど良い）を、比べる相手「予測なし＝全体の平均」と並べる。量は範囲に入った割合。
 *   比べる相手より良くなければ「予測に価値がない」と正直に出す。
 */
object Predictor {
    const val METHOD = "種類別の過去の割合 v1"
    const val MIN_N = 3

    suspend fun predict(dao: HarnessDao, task: WorkTaskEntity, now: Long = System.currentTimeMillis()) {
        if (dao.predictionsForTask(task.id).isNotEmpty()) return // 最初の開始の前に 1 回だけ
        val cat = ExperienceRecorder.categorize(task, emptySet())
        val past = dao.recentExperiences(2000).filter { it.outcome != "INFRA" && it.createdAt < now }
        val same = past.filter { it.category == cat }
        val n = same.size
        fun row(target: String, v: Double?, lo: Double?, hi: Double?, basis: String) = PredictionEntity(
            id = "p-${task.id}-$target", taskId = task.id, target = target, predicted = v, low = lo, high = hi,
            basis = basis, method = METHOD, madeAt = now, actual = null, evaluatedAt = null)
        val basis = "種類 $cat の過去 $n 件（予測時点より前）"
        if (n < MIN_N) {
            for (t in TARGETS + RISKS.map { "RISK_$it" }) dao.insertPrediction(row(t, null, null, null, "根拠不足：$basis"))
            return
        }
        // リスク予測（12/22 評価基盤 2.3）：種類ごとに、過去の同じ種類の作業でその問題が起きた割合を確率として出す。
        // 確率で出してブライアスコアで採点するので、何でも「起きる」と言うと誤警告で点が下がる（列挙して得をしない）。
        val guarded = runCatching { dao.guardEventsSince(0L).mapNotNull { it.taskId }.toSet() }.getOrDefault(emptySet())
        for (r in RISKS) dao.insertPrediction(row("RISK_$r", same.count { occurred(r, it, guarded) }.toDouble() / n, null, null, basis))
        dao.insertPrediction(row("SUCCESS", same.count { it.outcome == "SUCCESS" }.toDouble() / n, null, null, basis))
        dao.insertPrediction(row("FIRST_PASS", same.count { it.outcome == "SUCCESS" && it.verifyPassedFirst }.toDouble() / n, null, null, basis))
        val tok = same.map { it.tokens.toDouble() }.sorted()
        dao.insertPrediction(row("TOKENS", q(tok, 0.5), q(tok, 0.25), q(tok, 0.75), basis))
        val min = same.map { it.minutes.toDouble() }.sorted()
        dao.insertPrediction(row("MINUTES", q(min, 0.5), q(min, 0.25), q(min, 0.75), basis))
    }

    /** 経験ができたら結果を書く。 */
    suspend fun evaluate(dao: HarnessDao, e: ExperienceEntity, now: Long = System.currentTimeMillis()) {
        if (e.outcome == "INFRA") return
        for (p in dao.predictionsForTask(e.taskId)) {
            val actual = when (p.target) {
                "SUCCESS" -> if (e.outcome == "SUCCESS") 1.0 else 0.0
                "FIRST_PASS" -> if (e.outcome == "SUCCESS" && e.verifyPassedFirst) 1.0 else 0.0
                "TOKENS" -> e.tokens.toDouble()
                "MINUTES" -> e.minutes.toDouble()
                else -> if (p.target.startsWith("RISK_")) {
                    val r = p.target.removePrefix("RISK_")
                    val guarded = if (r == "GUARD" && runCatching { dao.guardCountForTask(e.taskId) }.getOrDefault(0) > 0) setOf(e.taskId) else emptySet()
                    if (occurred(r, e, guarded)) 1.0 else 0.0
                } else continue
            }
            dao.setPredictionActual(p.id, actual, now)
        }
    }

    /** 書き戻し用の評価（予測なし＝その時点の全体平均と比べる。その平均は結果を見ずに後から計算できる値）。 */
    suspend fun summary(dao: HarnessDao): List<String> {
        val all = dao.recentPredictions(4000).filter { it.actual != null }
        if (all.isEmpty()) return listOf("評価できる予測はまだありません")
        val ex = dao.recentExperiences(4000).filter { it.outcome != "INFRA" }
        val out = mutableListOf<String>()
        for (t in listOf("SUCCESS", "FIRST_PASS")) {
            val rows = all.filter { it.target == t && it.predicted != null }
            if (rows.isEmpty()) continue
            val brier = rows.sumOf { (it.predicted!! - it.actual!!).let { d -> d * d } } / rows.size
            // 比べる相手：予測の時点の全体平均（種類を区別しない単純な規則）
            val base = rows.sumOf { p ->
                val before = ex.filter { it.createdAt < p.madeAt }
                val rate = if (before.isEmpty()) 0.5 else before.count { e -> if (t == "SUCCESS") e.outcome == "SUCCESS" else e.outcome == "SUCCESS" && e.verifyPassedFirst }.toDouble() / before.size
                (rate - p.actual!!).let { d -> d * d }
            } / rows.size
            out += "$t：${rows.size} 件 ブライア ${"%.3f".format(brier)}（予測なし＝全体平均 ${"%.3f".format(base)}）" +
                if (brier < base) " → 予測の方が良い" else " → 予測に価値なし" + if (rows.size < 20) "　※件数が少なく結論は出せない" else ""
            // 校正：予測の確率を 3 段に分けて、実際の割合と並べる
            val bins = rows.groupBy { ((it.predicted!! * 3).toInt()).coerceAtMost(2) }.toSortedMap()
            out += "  校正 " + bins.entries.joinToString(" / ") { (b, r) -> "予測 ${listOf("0〜33", "33〜67", "67〜100")[b]}%：実際 ${(r.count { it.actual == 1.0 } * 100 / r.size)}%（${r.size} 件）" }
        }
        for (t in listOf("TOKENS", "MINUTES")) {
            val rows = all.filter { it.target == t && it.low != null && it.high != null }
            if (rows.isEmpty()) continue
            val inside = rows.count { it.actual!! >= it.low!! && it.actual!! <= it.high!! }
            out += "$t：範囲（25〜75%）に入った ${inside}/${rows.size}（よく校正されていれば約 50%）"
        }
        val none = dao.recentPredictions(4000).count { it.predicted == null && it.target == "SUCCESS" }
        if (none > 0) out += "根拠不足で予測しなかった作業 $none 件"
        return out
    }

    private val TARGETS = listOf("SUCCESS", "FIRST_PASS", "TOKENS", "MINUTES")

    /** 予測するリスク：検証の不合格・返答の繰り返し・文脈の上限・ガードレールの拒否。 */
    val RISKS = listOf("VERIFICATION_FAILED", "OUTPUT_LOOP", "CONTEXT_LIMIT", "GUARD")

    /** その作業でリスクが起きたか（経験の誤りの種類、拒否は拒否の記録）。 */
    fun occurred(risk: String, e: ExperienceEntity, guarded: Set<String>): Boolean =
        if (risk == "GUARD") e.taskId in guarded else e.errorClasses.orEmpty().split(',').any { it.trim() == risk }

    fun q(sorted: List<Double>, p: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val i = (p * (sorted.size - 1)); val lo = sorted[i.toInt()]; val hi = sorted[minOf(i.toInt() + 1, sorted.size - 1)]
        return lo + (hi - lo) * (i - i.toInt())
    }
}
