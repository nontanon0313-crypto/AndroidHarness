package com.androidharness.app.automation

import org.junit.Assert.assertEquals
import org.junit.Test

class TermuxWatchdogTest {
    @Test fun pruneDropsOlderThanSevenDays() {
        val now = 100L * 24 * 60 * 60_000
        val lines = listOf("${now - 8L * 24 * 60 * 60_000}\t古い", "${now - 60_000}\t終了コード 0", "壊れた行")
        assertEquals(listOf("${now - 60_000}\t終了コード 0"), TermuxWatchdog.prune(lines, now))
    }
}
