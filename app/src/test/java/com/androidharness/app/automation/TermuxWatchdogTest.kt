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

class FxSimWatchTest {
    private val jst = java.util.TimeZone.getTimeZone("Asia/Tokyo")
    private fun t(y: Int, mo: Int, d: Int, h: Int, mi: Int) = java.util.Calendar.getInstance(jst).apply { clear(); set(y, mo - 1, d, h, mi) }.timeInMillis

    @org.junit.Test fun nextWeekdayTimes() {
        // 2026/12/22 は火曜
        org.junit.Assert.assertEquals(t(2026, 12, 23, 8, 0), FxSimWatch.nextTime(t(2026, 12, 22, 17, 0)))
        org.junit.Assert.assertEquals(t(2026, 12, 23, 9, 45), FxSimWatch.nextTime(t(2026, 12, 23, 8, 0)))
        // 金曜の 10 時の次は月曜の 8 時
        org.junit.Assert.assertEquals(t(2026, 12, 28, 8, 0), FxSimWatch.nextTime(t(2026, 12, 25, 10, 0)))
    }

    @org.junit.Test fun parseCode() {
        org.junit.Assert.assertEquals(1, FxSimWatch.parseCode("終了コード 1\n"))
        org.junit.Assert.assertEquals(127, FxSimWatch.parseCode("bash: python: not found\n終了コード 127"))
        org.junit.Assert.assertEquals(null, FxSimWatch.parseCode(""))
    }
}
