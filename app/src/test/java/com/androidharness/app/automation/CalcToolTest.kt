package com.androidharness.app.automation

import org.junit.Assert.assertTrue
import org.junit.Test

class CalcToolTest {
    @Test fun percentChange() {
        val r = CalcTool.run("(a - b) / b * 100", "a=625,b=855", 1, "HALF_UP", "")
        assertTrue(r, r.startsWith("答え -26.9"))
    }

    @Test fun zeroDivisionIsError() {
        val r = runCatching { CalcTool.run("a / b", "a=1,b=0", 2, "HALF_UP", "") }
        assertTrue(r.isFailure)
    }

    @Test fun missingRoundingIsError() {
        assertTrue(runCatching { CalcTool.run("1 + 1", "", null, "HALF_UP", "") }.isFailure)
    }

    @Test fun daysBetween() {
        val r = CalcTool.run("days_between(2026-12-01,2026-12-31)", "", null, "", "")
        assertTrue(r, r.startsWith("答え 30"))
    }
}
