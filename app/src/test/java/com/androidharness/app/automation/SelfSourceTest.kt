package com.androidharness.app.automation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfSourceTest {
    @Test fun `main が変わったときだけ取り直す`() {
        val now = 100L * 60 * 60_000L
        assertTrue(SelfSource.due(null, "a", 0, now, false))               // まだ無い
        assertFalse(SelfSource.due("a", "a", 0, now, true))                // 同じ版
        assertFalse(SelfSource.due("a", "b", now - 60_000L, now, false))   // 6 時間たっていない
        assertTrue(SelfSource.due("a", "b", now - 60_000L, now, true))     // 作業の前に強制
        assertTrue(SelfSource.due("a", "b", now - 6 * 60 * 60_000L, now, false))
        assertFalse(SelfSource.due("a", null, 0, now, true))               // 版が取れない
    }
}
