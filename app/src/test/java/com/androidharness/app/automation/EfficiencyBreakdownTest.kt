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
}
