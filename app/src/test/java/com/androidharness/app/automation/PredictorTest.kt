package com.androidharness.app.automation

import com.androidharness.app.data.db.ExperienceEntity
import com.androidharness.app.data.db.PredictionEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class PredictorTest {
    @Test fun quantiles() {
        val xs = listOf(10.0, 20.0, 30.0, 40.0, 50.0)
        assertEquals(30.0, Predictor.q(xs, 0.5), 1e-9)
        assertEquals(20.0, Predictor.q(xs, 0.25), 1e-9)
        assertEquals(40.0, Predictor.q(xs, 0.75), 1e-9)
    }

    private fun ex(i: Int, cat: String, ok: Boolean) = ExperienceEntity(id = "e-$i", taskId = "t-$i", goalId = null,
        category = cat, title = "t$i", models = "m1=1/1", tokens = 1, minutes = 1, attempts = 0, outcome = if (ok) "SUCCESS" else "FAIL",
        verifyPassedFirst = ok, errorClasses = null, toolsUsed = null, knowledgeUsed = null, createdAt = i.toLong())

    @Test fun shrunkRateMovesSmallCategoryTowardOverall() {
        // 全体 90% 成功（CODE 18/20・OTHER 0/0）、種類 TEST は 1/2
        val recent = (0 until 80).map { ex(it, "CODE", it % 10 != 0) } + listOf(ex(100, "TEST", true), ex(101, "TEST", false))
        val prior = recent.count { it.outcome == "SUCCESS" }.toDouble() / recent.size
        val p = Predictor.shrunkRate(recent, "TEST") { it.outcome == "SUCCESS" }
        assertEquals((1 + Predictor.SHRINK_M * prior) / (2 + Predictor.SHRINK_M), p, 1e-9)
        // 件数が少ないので、種類の割合 0.5 より全体の割合に近い
        assert(p > 0.8)
        // 件数が無い種類は全体の割合そのもの
        assertEquals(prior, Predictor.shrunkRate(recent, "NONE") { it.outcome == "SUCCESS" }, 1e-9)
        assertEquals(0.5, Predictor.shrunkRate(emptyList(), "X") { true }, 1e-9)
    }

    @Test fun rateV4UsesSourceAndSimilarTitles() {
        val startOf = { x: ExperienceEntity -> "OTHER" }
        val sim = { a: String, b: String -> Learner.similarity(a, b) }
        // 自分で作った作業（auto-）は全部成功、渡された作業は全部失敗。題名はばらばら。
        val recent = (0 until 20).map { ex(it, "OTHER", true).copy(taskId = "auto-$it", title = "自作$it") } +
            (0 until 20).map { ex(100 + it, "OTHER", false).copy(taskId = "given-$it", title = "渡$it") }
        val own = Predictor.rateV4(recent, "auto-x", "まったく別の題名", "OTHER", 0.5, startOf, sim) { it.outcome == "SUCCESS" }
        val given = Predictor.rateV4(recent, "given-x", "まったく別の題名", "OTHER", 0.5, startOf, sim) { it.outcome == "SUCCESS" }
        assertEquals((20 + Predictor.SHRINK_M * 0.5) / (20 + Predictor.SHRINK_M), own, 1e-9)
        assertEquals((0 + Predictor.SHRINK_M * 0.5) / (20 + Predictor.SHRINK_M), given, 1e-9)
        // 似た題名の過去の作業が失敗していれば、同じ出どころでも下がる
        val withSimilar = recent + (0 until 5).map { ex(200 + it, "OTHER", false).copy(taskId = "auto-s$it", title = "世界モジュール統合テストの作成") }
        val p = Predictor.rateV4(withSimilar, "auto-y", "世界モジュール統合テストの作成2", "OTHER", 0.5, startOf, sim) { it.outcome == "SUCCESS" }
        val bySrc = (20 + Predictor.SHRINK_M * 0.5) / (25 + Predictor.SHRINK_M)
        assertEquals((0 + Predictor.SHRINK_M * bySrc) / (5 + Predictor.SHRINK_M), p, 1e-9)
        // 手がかりが無ければ base のまま
        assertEquals(0.7, Predictor.rateV4(emptyList(), "auto-z", "x", "OTHER", 0.7, startOf, sim) { true }, 1e-9)
    }

    @Test fun rateV5UsesChecksAndSiblings() {
        // 確認 1 件の作業は全部成功、確認 3 件以上は全部失敗。親 P の兄弟は全部失敗。
        val recent = (0 until 20).map { ex(it, "OTHER", true) } + (0 until 20).map { ex(100 + it, "OTHER", false) }
        val checksOf = { id: String -> if (id.removePrefix("t-").toInt() < 100) 1 else 5 }
        val noParent = { _: String -> null as String? }
        val one = Predictor.rateV5(recent, "x", null, 1, 0.5, noParent, checksOf) { it.outcome == "SUCCESS" }
        assertEquals((20 + Predictor.SHRINK_M * 0.5) / (20 + Predictor.SHRINK_M), one, 1e-9)
        val many = Predictor.rateV5(recent, "x", null, 4, 0.5, noParent, checksOf) { it.outcome == "SUCCESS" }
        assertEquals((0 + Predictor.SHRINK_M * 0.5) / (20 + Predictor.SHRINK_M), many, 1e-9)
        // 兄弟（t-0〜t-4 の親が P）が成功なら、さらに上がる。自分自身は数えない。
        val parentOf = { id: String -> if (id in setOf("t-0", "t-1", "t-2", "t-3", "t-4")) "P" else null }
        val sib = Predictor.rateV5(recent, "t-0", "P", 1, 0.5, parentOf, checksOf) { it.outcome == "SUCCESS" }
        assertEquals((4 + Predictor.SHRINK_M * one) / (4 + Predictor.SHRINK_M), sib, 1e-9)
        // 手がかりが無ければ base のまま
        assertEquals(0.7, Predictor.rateV5(emptyList(), "z", "P", 0, 0.7, parentOf, { null }) { true }, 1e-9)
    }

    @Test fun startCategoryIgnoresToolsUsed() {
        // 経験の種類は道具で CODE になっても、始める前の種類は題名だけで決まる（v3）
        val e = ex(1, "CODE", true).copy(title = "振り返りの要約を作る")
        assertEquals("OTHER", ExperienceRecorder.startCategory(e.taskId, e.title))
        assertEquals("CODE", ExperienceRecorder.startCategory("t", "run_ci.py を直す"))
        assertEquals("REVIEW", ExperienceRecorder.startCategory("review-pr-3", "x"))
        // catOf で数え方を変えられる：経験の種類では OTHER 0 件（全体の割合）、始める前の種類では OTHER 1/1
        val recent = listOf(e, ex(2, "CODE", false).copy(title = "a.py を直す"))
        val startOf = { x: ExperienceEntity -> ExperienceRecorder.startCategory(x.taskId, x.title) }
        assertEquals(0.5, Predictor.shrunkRate(recent, "OTHER") { it.outcome == "SUCCESS" }, 1e-9)
        assertEquals((1 + Predictor.SHRINK_M * 0.5) / (1 + Predictor.SHRINK_M), Predictor.shrunkRate(recent, "OTHER", startOf) { it.outcome == "SUCCESS" }, 1e-9)
    }

    @Test fun categoryBreakdownByBasis() {
        assertEquals("CODE", Predictor.categoryOf("直近 400 件のうち種類 CODE の 120 件を全体の割合へ縮めた（強さ 10）"))
        assertEquals("DATA", Predictor.categoryOf("種類 DATA の過去 5 件（予測時点より前）"))
        assertEquals("不明", Predictor.categoryOf("根拠不足"))
        fun pr(i: Int, cat: String, p: Double, a: Double) = PredictionEntity(id = "p$i", taskId = "t$i", target = "SUCCESS", predicted = p,
            low = null, high = null, basis = "直近 400 件のうち種類 $cat の 9 件", method = Predictor.METHOD_RATE, madeAt = 0L, actual = a, evaluatedAt = 1L)
        val rows = listOf(pr(1, "CODE", 0.8, 1.0), pr(2, "CODE", 0.8, 0.0), pr(3, "DATA", 0.5, 1.0))
        val line = Predictor.categoryBreakdown(rows, mapOf("p1" to 0.01, "p2" to 0.81, "p3" to 0.04))!!
        // CODE は 2 件でブライア (0.04+0.64)/2=0.34・予測なし 0.41・予測の平均 80%・実際 50%
        assert(line.startsWith("  種類別 CODE 2 件 外れ 0.340（平均と答えた場合 0.410）予測の平均 80%・実際 50%")) { line }
        assert(line.contains("DATA 1 件")) { line }
        assertEquals(null, Predictor.categoryBreakdown(emptyList(), emptyMap()))
    }

    @Test fun binCostJoinsExperienceByTask() {
        fun pr(i: Int, p: Double) = PredictionEntity(id = "p$i", taskId = "t-$i", target = "FIRST_PASS", predicted = p,
            low = null, high = null, basis = "", method = Predictor.METHOD_RATE_V4, madeAt = 0L, actual = 1.0, evaluatedAt = 1L)
        val exs = listOf(ex(1, "OTHER", false).copy(minutes = 60, tokens = 300_000, attempts = 2),
            ex(2, "OTHER", true).copy(minutes = 10, tokens = 100_000, attempts = 0))
        val line = Predictor.binCost(listOf(pr(1, 0.2), pr(2, 0.5), pr(3, 0.5)), exs)!!
        assertEquals("  段ごとの費用 予測 0〜33%：1 件 60 分・300k トークン・やり直し 2.0 回・失敗 100%（1 件） / 予測 33〜67%：1 件 10 分・100k トークン・やり直し 0.0 回・失敗 0%（1 件）", line)
        assertEquals(null, Predictor.binCost(listOf(pr(9, 0.5)), exs))
    }
}
