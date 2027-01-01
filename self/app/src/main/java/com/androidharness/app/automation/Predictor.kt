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
    /** 成功・初回合格の方式（12/25）：v1 は全期間の種類別の割合で、成功率が上がった今は低く出すぎた（予測 33〜67% の実際が 91%）。 */
    const val METHOD_RATE = "始める前の種類で直近の割合を縮める v3"
    /** v2（12/25 03:35〜）：経験の種類（使った道具で決まる）で割合を出し、OTHER で予測 79%・実際 57% と外れた。評価の表示のため名前だけ残す。 */
    const val METHOD_RATE_V2 = "直近の種類別割合を全体で縮める v2"
    /** トークン・時間の範囲の方式（12/25）：v1 は全期間の種類別で、時間の範囲（25〜75%）に 66% が入り広すぎた。 */
    const val METHOD_RANGE = "直近の種類別の範囲 v2"
    /** 範囲を作る同じ種類の直近の経験の数（新しい順）。 */
    const val RANGE_N = 60
    const val MIN_N = 3
    /** 直近とみなす経験の数（新しい順）。 */
    const val RECENT_N = 400
    /** 全体の割合へ縮める強さ（仮の件数）。種類の件数が少ないほど全体の割合に近づく。 */
    const val SHRINK_M = 10.0
    /**
     * 成功・初回合格の方式 v4（12/26 フェーズ 9「成功するかの予測を役に立つようにする」の子 1）：v3 は 454 件中 398 件が種類 OTHER で
     * 見分けが付かず、外れの大きさが平均と答えた場合と同じだった（SUCCESS 0.097 対 0.096・FIRST_PASS 0.242 対 0.245）。
     * 始める前に分かる手がかりを 2 つ足す：作業の出どころ（自分で作った・渡された。12/26 の初回合格 48% 対 17%）と、
     * 題名の似た過去の作業（文字の 2 つ組の重なり [SIM_MIN] 以上の上位 [SIM_K] 件）。v3 の値を出発点に段階的に縮める。
     * v3 と並べて記録するだけで、外れの大きさが平均より 1 割以上小さくなる（目標達成）までは判断に使わない。
     */
    const val METHOD_RATE_V4 = "出どころと似た題名で縮める v4"
    const val SIM_MIN = 0.3
    const val SIM_K = 20
    /**
     * 方式 v5（12/27 フェーズ 9 の子 2）：v4 は 362 件で SUCCESS 8%・FIRST_PASS 5% 小さいだけで目標（1 割）に届かない。
     * v4 の値を出発点に、確認の数の段（0・1・2・3 以上）と、同じ親の作業（兄弟）の結果へ順に縮める。v4 と並べて記録するだけで判断には使わない。
     */
    const val METHOD_RATE_V5 = "確認の数と同じ親の結果で縮める v5"

    /** 確認の数の段（0・1・2・3 以上）。 */
    fun checkBucket(n: Int): Int = n.coerceIn(0, 3)

    /**
     * v5 の確率。base は v4 の確率。過去の経験を確認の数の段が同じものの割合へ縮め、さらに同じ親（parentId が同じで null でない）の割合へ縮める。
     * 手がかりの件数が 0 ならひとつ前の値のまま。
     */
    fun rateV5(recent: List<ExperienceEntity>, taskId: String, parentId: String?, checks: Int, base: Double,
               parentOf: (String) -> String?, checksOf: (String) -> Int?, hit: (ExperienceEntity) -> Boolean): Double {
        val b = checkBucket(checks)
        val sameChecks = recent.filter { e -> checksOf(e.taskId)?.let { checkBucket(it) == b } == true }
        val byChecks = (sameChecks.count(hit) + SHRINK_M * base) / (sameChecks.size + SHRINK_M)
        if (parentId == null) return byChecks
        val siblings = recent.filter { it.taskId != taskId && parentOf(it.taskId) == parentId }
        return (siblings.count(hit) + SHRINK_M * byChecks) / (siblings.size + SHRINK_M)
    }

    /**
     * v4 の確率。base は v3 の確率。同じ出どころで同じ始める前の種類の割合を base へ縮め、さらに題名の似た過去の作業の割合をそれへ縮める。
     * 手がかりの件数が 0 ならひとつ前の値のまま。
     */
    fun rateV4(recent: List<ExperienceEntity>, taskId: String, title: String, startCat: String, base: Double,
               startOf: (ExperienceEntity) -> String, sim: (String, String) -> Double, hit: (ExperienceEntity) -> Boolean): Double {
        val own = EfficiencyBreakdown.isOwn(taskId)
        val src = recent.filter { EfficiencyBreakdown.isOwn(it.taskId) == own && startOf(it) == startCat }
        val bySrc = (src.count(hit) + SHRINK_M * base) / (src.size + SHRINK_M)
        val similar = recent.asSequence().map { it to sim(title, it.title) }.filter { it.second >= SIM_MIN }
            .sortedByDescending { it.second }.take(SIM_K).map { it.first }.toList()
        return (similar.count(hit) + SHRINK_M * bySrc) / (similar.size + SHRINK_M)
    }

    /** 直近の経験での種類別の割合を、直近の全体の割合へ縮めた確率。recent は新しい順でなくてよい。 */
    fun shrunkRate(recent: List<ExperienceEntity>, cat: String, catOf: (ExperienceEntity) -> String = { it.category },
                   hit: (ExperienceEntity) -> Boolean): Double {
        if (recent.isEmpty()) return 0.5
        val prior = recent.count(hit).toDouble() / recent.size
        val same = recent.filter { catOf(it) == cat }
        return (same.count(hit) + SHRINK_M * prior) / (same.size + SHRINK_M)
    }

    suspend fun predict(dao: HarnessDao, task: WorkTaskEntity, now: Long = System.currentTimeMillis()) {
        if (dao.predictionsForTask(task.id).isNotEmpty()) return // 最初の開始の前に 1 回だけ
        val cat = ExperienceRecorder.categorize(task, emptySet())
        val past = dao.recentExperiences(2000).filter { it.outcome != "INFRA" && it.createdAt < now }
        val same = past.filter { it.category == cat }
        val n = same.size
        fun row(target: String, v: Double?, lo: Double?, hi: Double?, basis: String, method: String = METHOD) = PredictionEntity(
            id = "p-${task.id}-$target", taskId = task.id, target = target, predicted = v, low = lo, high = hi,
            basis = basis, method = method, madeAt = now, actual = null, evaluatedAt = null)
        val basis = "種類 $cat の過去 $n 件（予測時点より前）"
        if (n < MIN_N) {
            for (t in TARGETS + RISKS.map { "RISK_$it" }) dao.insertPrediction(row(t, null, null, null, "根拠不足：$basis"))
            return
        }
        val recent = past.take(RECENT_N) // recentExperiences は新しい順
        // 確率は始める前の種類（題名だけ）で、今の作業と過去の経験を同じ規則に当てて数える（v3）。
        val startCat = ExperienceRecorder.startCategory(task.id, task.title)
        val startOf = { e: ExperienceEntity -> ExperienceRecorder.startCategory(e.taskId, e.title) }
        val rateBasis = "直近 ${recent.size} 件のうち種類 $startCat の ${recent.count { startOf(it) == startCat }} 件を全体の割合へ縮めた（始める前の種類・強さ ${SHRINK_M.toInt()}）"
        // リスク予測（12/22 評価基盤 2.3）：確率で出してブライアスコアで採点するので、何でも「起きる」と言うと誤警告で点が下がる。
        // 12/25 19:35（P3 の子 2）：v1 は今の作業を道具なしの種類で、過去を道具で決まる種類で数えていた（種類が食い違う）うえ全期間の割合で、
        // 予測の上位 20% の発生率が全体の 0.84〜1.29 倍しかなく対策を当てる閾値が無かった。成功と同じ v3（始める前の種類・直近 400 件を全体へ縮める）にそろえる。
        val guarded = runCatching { dao.guardEventsSince(0L).mapNotNull { it.taskId }.toSet() }.getOrDefault(emptySet())
        for (r in RISKS) dao.insertPrediction(row("RISK_$r", shrunkRate(recent, startCat, startOf) { occurred(r, it, guarded) }, null, null, rateBasis, METHOD_RATE))
        dao.insertPrediction(row("SUCCESS", shrunkRate(recent, startCat, startOf) { it.outcome == "SUCCESS" }, null, null, rateBasis, METHOD_RATE))
        val firstHit = { e: ExperienceEntity -> e.outcome == "SUCCESS" && e.verifyPassedFirst }
        val succV3 = shrunkRate(recent, startCat, startOf) { it.outcome == "SUCCESS" }
        val firstV3 = shrunkRate(recent, startCat, startOf, firstHit)
        dao.insertPrediction(row("FIRST_PASS", firstV3, null, null, rateBasis, METHOD_RATE))
        // v4 は同じ対象（SUCCESS・FIRST_PASS）を別の id で並べて記録する。評価（summary）は方式ごとに分けて出る。
        val sim = { a: String, b: String -> Learner.similarity(a, b) }
        val v4Basis = "$rateBasis・出どころ ${if (EfficiencyBreakdown.isOwn(task.id)) "自分で作った" else "渡された"}・似た題名（重なり ${SIM_MIN} 以上の上位 $SIM_K 件）で縮めた"
        dao.insertPrediction(row("SUCCESS", rateV4(recent, task.id, task.title, startCat, succV3, startOf, sim) { it.outcome == "SUCCESS" }, null, null, v4Basis, METHOD_RATE_V4).copy(id = "p-${task.id}-SUCCESS-v4"))
        val succV4 = rateV4(recent, task.id, task.title, startCat, succV3, startOf, sim) { it.outcome == "SUCCESS" }
        val firstV4 = rateV4(recent, task.id, task.title, startCat, firstV3, startOf, sim, firstHit)
        dao.insertPrediction(row("FIRST_PASS", firstV4, null, null, v4Basis, METHOD_RATE_V4).copy(id = "p-${task.id}-FIRST_PASS-v4"))
        // v5（記録だけ）：過去の作業の親と確認の数は作業の表から引く。表が読めなければ v5 は記録しない。
        runCatching {
            val tasks = dao.getAllWorkTasks().associateBy { it.id }
            val checksOf = { id: String -> tasks[id]?.let { com.androidharness.app.agent.CompletionVerifier.parse(it.verificationMethod)?.checks?.size ?: 0 } }
            val parentOf = { id: String -> tasks[id]?.parentId }
            val checks = com.androidharness.app.agent.CompletionVerifier.parse(task.verificationMethod)?.checks?.size ?: 0
            val v5Basis = "$v4Basis・確認 ${checkBucket(checks)}${if (checks >= 3) " 以上" else ""} 件の段・同じ親の結果で縮めた"
            dao.insertPrediction(row("SUCCESS", rateV5(recent, task.id, task.parentId, checks, succV4, parentOf, checksOf) { it.outcome == "SUCCESS" }, null, null, v5Basis, METHOD_RATE_V5).copy(id = "p-${task.id}-SUCCESS-v5"))
            dao.insertPrediction(row("FIRST_PASS", rateV5(recent, task.id, task.parentId, checks, firstV4, parentOf, checksOf, firstHit), null, null, v5Basis, METHOD_RATE_V5).copy(id = "p-${task.id}-FIRST_PASS-v5"))
        }
        // 範囲は同じ種類の直近 RANGE_N 件だけで作る（past は新しい順）。今の作業の大きさに近い分布で範囲を狭める。
        val sameRecent = same.take(RANGE_N)
        val rangeBasis = "種類 $cat の直近 ${sameRecent.size} 件（全 $n 件・予測時点より前）"
        val tok = sameRecent.map { it.tokens.toDouble() }.sorted()
        dao.insertPrediction(row("TOKENS", q(tok, 0.5), q(tok, 0.25), q(tok, 0.75), rangeBasis, METHOD_RANGE))
        val min = sameRecent.map { it.minutes.toDouble() }.sorted()
        dao.insertPrediction(row("MINUTES", q(min, 0.5), q(min, 0.25), q(min, 0.75), rangeBasis, METHOD_RANGE))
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
        for (t in listOf("SUCCESS", "FIRST_PASS")) for ((method, rows) in all.filter { it.target == t && it.predicted != null }.groupBy { it.method }) {
            if (rows.isEmpty()) continue
            val label = if (method == METHOD) "" else "［${method}］"
            val brier = rows.sumOf { (it.predicted!! - it.actual!!).let { d -> d * d } } / rows.size
            // 比べる相手：予測の時点の全体平均（種類を区別しない単純な規則）
            val baseOf = rows.associate { p ->
                val before = ex.filter { it.createdAt < p.madeAt }
                val rate = if (before.isEmpty()) 0.5 else before.count { e -> if (t == "SUCCESS") e.outcome == "SUCCESS" else e.outcome == "SUCCESS" && e.verifyPassedFirst }.toDouble() / before.size
                p.id to (rate - p.actual!!).let { d -> d * d }
            }
            val base = baseOf.values.sum() / rows.size
            // 12/26 利用者「予測しない方が成功率が高いと出ている」と読めた：比べる相手は「毎回、全体の平均と答える」だけの予測で、
            // 予測をすると成功率が下がるという意味ではない。外れの大きさの比べ方と、目標（平均より 1 割以上小さい）をそのまま書く。
            val gain = if (base > 0) (base - brier) / base * 100 else 0.0
            out += "$t$label：${rows.size} 件 外れの大きさ ${"%.3f".format(brier)}（毎回平均と答えた場合 ${"%.3f".format(base)}・${if (gain >= 0) "%.0f%% 小さい".format(gain) else "%.0f%% 大きい".format(-gain)}）" +
                (if (gain >= 10) " → 予測は役に立っている（目標達成：平均より 1 割以上小さい）" else if (gain > 0) " → 予測はわずかに当たっているが目標未達（平均より 1 割以上小さくする）"
                 else " → 予測は役に立っていない（平均と答えるのと同じかそれ以下）") + if (rows.size < 20) "　※件数が少なく結論は出せない" else ""
            // 校正：予測の確率を 3 段に分けて、実際の割合と並べる
            val bins = rows.groupBy { ((it.predicted!! * 3).toInt()).coerceAtMost(2) }.toSortedMap()
            out += "  校正 " + bins.entries.joinToString(" / ") { (b, r) -> "予測 ${listOf("0〜33", "33〜67", "67〜100")[b]}%：実際 ${(r.count { it.actual == 1.0 } * 100 / r.size)}%（${r.size} 件）" }
            // 種類別の内訳（12/25 予測 v2 の原因調べ）：どの種類で外れが大きいか（件数・ブライア・予測なし・予測の平均・実際の割合）
            if (method != METHOD) categoryBreakdown(rows, baseOf)?.let { out += it }
            // 12/26 フェーズ 9 の子 3 の準備：v4 の初回合格が低い段の作業が、実際にどれだけ時間・トークン・やり直しを使ったか（記録だけ）。
            // どの判断（始める前に分ける・始めるモデルを変える）に予測を使えば 1 日の合格数が増えるかを、推測でなく数字で選ぶ。
            if (method == METHOD_RATE_V4 || method == METHOD_RATE_V5) binCost(rows, ex)?.let { out += it }
        }
        for (t in listOf("TOKENS", "MINUTES")) {
            for ((method, rows) in all.filter { it.target == t && it.low != null && it.high != null }.groupBy { it.method }) {
                val label = if (method == METHOD) "" else "［${method}］"
                val inside = rows.count { it.actual!! >= it.low!! && it.actual!! <= it.high!! }
                out += "$t$label：範囲（25〜75%）に入った ${inside}/${rows.size}（よく校正されていれば約 50%）"
            }
        }
        val none = dao.recentPredictions(4000).count { it.predicted == null && it.target == "SUCCESS" }
        if (none > 0) out += "根拠不足で予測しなかった作業 $none 件"
        return out
    }

    /**
     * 予測の 3 段ごとに、その作業の経験（同じ taskId の最新）の 1 件あたりの分・トークン・やり直しの回数・失敗の割合を 1 行にする。
     * 経験が見つかった予測が無ければ null。
     */
    fun binCost(rows: List<PredictionEntity>, ex: List<ExperienceEntity>): String? {
        val byTask = ex.groupBy { it.taskId }.mapValues { (_, v) -> v.maxBy { it.createdAt } }
        val joined = rows.mapNotNull { p -> byTask[p.taskId]?.let { p to it } }
        if (joined.isEmpty()) return null
        val bins = joined.groupBy { ((it.first.predicted!! * 3).toInt()).coerceAtMost(2) }.toSortedMap()
        return "  段ごとの費用 " + bins.entries.joinToString(" / ") { (b, r) ->
            val n = r.size
            "予測 ${listOf("0〜33", "33〜67", "67〜100")[b]}%：1 件 ${r.sumOf { it.second.minutes } / n} 分・${"%.0f".format(r.sumOf { it.second.tokens } / n / 1000.0)}k トークン・" +
                "やり直し ${"%.1f".format(r.sumOf { it.second.attempts }.toDouble() / n)} 回・失敗 ${r.count { it.second.outcome != "SUCCESS" } * 100 / n}%（$n 件）"
        }
    }

    /** 予測の根拠の文から種類を取り出す（「…種類 CODE の …」）。 */
    fun categoryOf(basis: String): String = Regex("種類 (\\S+) の").find(basis)?.groupValues?.get(1) ?: "不明"

    /** 種類ごとの外れの内訳を 1 行にする（件数の多い順に 6 種類まで）。baseOf は予測の id → 予測なしの二乗誤差。 */
    fun categoryBreakdown(rows: List<PredictionEntity>, baseOf: Map<String, Double>): String? {
        if (rows.isEmpty()) return null
        val parts = rows.groupBy { categoryOf(it.basis) }.entries.sortedByDescending { it.value.size }.take(6).map { (cat, r) ->
            val b = r.sumOf { (it.predicted!! - it.actual!!).let { d -> d * d } } / r.size
            val nb = r.sumOf { baseOf[it.id] ?: 0.0 } / r.size
            val avgP = r.sumOf { it.predicted!! } / r.size * 100
            val act = r.count { it.actual == 1.0 } * 100.0 / r.size
            "$cat ${r.size} 件 外れ ${"%.3f".format(b)}（平均と答えた場合 ${"%.3f".format(nb)}）予測の平均 ${"%.0f".format(avgP)}%・実際 ${"%.0f".format(act)}%"
        }
        return "  種類別 " + parts.joinToString(" / ")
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
