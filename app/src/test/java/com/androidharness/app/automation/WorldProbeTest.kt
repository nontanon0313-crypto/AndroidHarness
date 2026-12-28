package com.androidharness.app.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldProbeTest {
    @Test fun `報告書のキーとメールは伏せる`() {
        assertEquals("k=＊伏せ字＊", WorldProbe.redact("k=sk-or-v1-abcdef12345"))
        assertEquals("＊伏せ字＊ に送る", WorldProbe.redact("me@example.com に送る"))
        assertEquals("world.py が入口", WorldProbe.redact("world.py が入口"))
    }
    @Test fun `調べる時期は版が変わったときか6時間たったとき`() {
        val now = 100L * 60 * 60_000L
        assertTrue(WorldProbe.due(0, now, now))
        assertFalse(WorldProbe.due(WorldProbe.VERSION, now - 60_000L, now))
        assertTrue(WorldProbe.due(WorldProbe.VERSION, now - 6 * 60 * 60_000L, now))
    }
}
