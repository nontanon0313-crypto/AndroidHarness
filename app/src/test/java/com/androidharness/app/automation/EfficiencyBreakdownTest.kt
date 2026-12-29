package com.androidharness.app.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EfficiencyBreakdownTest {
    @Test fun origin() {
        assertTrue(EfficiencyBreakdown.isOwn("auto-895f3dee")); assertTrue(EfficiencyBreakdown.isOwn("selfdiag-12220800"))
        assertFalse(EfficiencyBreakdown.isOwn("T16A"))
    }

    @Test fun mainModel() {
        assertEquals("kilo-auto/free", EfficiencyBreakdown.mainModel("gpt-oss-20b=7077/1, kilo-auto/free=184752/5"))
        assertEquals(null, EfficiencyBreakdown.mainModel(null))
    }

    private fun ex(outcome: String, first: Boolean, tokens: Long, cat: String = "CODE") =
        com.androidharness.app.data.db.ExperienceEntity("e$tokens$outcome", "t", null, cat, "題", null, tokens, 1, 0, outcome, first, null, null, null, 0L)

    @Test fun tokenSplit() {
        val es = listOf(ex("SUCCESS", true, 100_000), ex("SUCCESS", false, 300_000), ex("FAIL", false, 200_000, "OTHER"))
        val s = EfficiencyBreakdown.tokenSplit(es)
        // 合格 2 件で割る：初回合格 50k・やり直した合格 150k・失敗 100k（足すと成功 1 件 300k）
        assertTrue(s, s.contains("初回合格の分 50k・やり直した合格の分 150k・失敗の分 100k"))
        assertTrue(s, s.contains("CODE 200k/2件"))
        assertFalse(s.contains("成功 1 件"))
        assertEquals("", EfficiencyBreakdown.tokenSplit(listOf(ex("FAIL", false, 1))))
    }
}
