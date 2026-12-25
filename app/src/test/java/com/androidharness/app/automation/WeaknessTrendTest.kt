package com.androidharness.app.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class WeaknessTrendTest {
    private val fmt = SimpleDateFormat("MM/dd HH:mm", Locale.JAPAN).apply { timeZone = TimeZone.getTimeZone("UTC") }

    @Test fun keepsFirstAndUpdatesLast() {
        val t0 = 0L
        val t1 = 60 * 60_000L
        var s = WeaknessTrend.update("", listOf("中断：Token limit reached" to 36, "失敗：EXCEPTION" to 26), t0)
        s = WeaknessTrend.update(s, listOf("中断：Token limit reached" to 30), t1)
        val e = WeaknessTrend.parse(s).associateBy { it.key }
        assertEquals(36, e.getValue("中断：Token limit reached").firstCount)
        assertEquals(30, e.getValue("中断：Token limit reached").lastCount)
        assertEquals(26, e.getValue("失敗：EXCEPTION").lastCount)
        val r = WeaknessTrend.report(s, fmt)
        assertEquals("中断：Token limit reached：初回 01/01 00:00 に 36 → 最後 01/01 01:00 に 30（-6）", r[0])
        assertTrue(r[1].endsWith("（1 回だけ）"))
    }

    @Test fun dropsOldAndBadLines() {
        val old = "古い\t0\t5\t0\t5\n壊れた行"
        val s = WeaknessTrend.update(old, listOf("新しい" to 1), 4L * 24 * 60 * 60_000L)
        assertEquals(listOf("新しい"), WeaknessTrend.parse(s).map { it.key })
    }
}
