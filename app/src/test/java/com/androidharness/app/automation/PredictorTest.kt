package com.androidharness.app.automation

import com.androidharness.app.data.db.ExperienceEntity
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
}
