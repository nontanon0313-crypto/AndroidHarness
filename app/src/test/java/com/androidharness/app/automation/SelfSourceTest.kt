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

    @Test fun `写しの印が今の版を指しているかを見る`() {
        assertTrue(SelfSource.metaMatches("{\"sha\": \"abc123\", \"at\": 1}", "abc123"))
        assertFalse(SelfSource.metaMatches("{\"base_commit\": \"unknown\"}", "abc123"))
        assertFalse(SelfSource.metaMatches(null, "abc123"))
    }

    @Test fun `自分を直す作業が始まる前だけ写しを揃える`() {
        assertTrue(SelfSource.syncBeforeSelfTask(1, 0))
        assertFalse(SelfSource.syncBeforeSelfTask(0, 0))   // 待っている作業が無い
        assertFalse(SelfSource.syncBeforeSelfTask(2, 1))   // 直しかけの作業がある
    }

    @Test fun `置き方の版が古い写しだけをすぐ置き直す`() {
        assertTrue(SelfSource.layoutStale(1, true))                         // 全部を置いた前の版
        assertFalse(SelfSource.layoutStale(SelfSource.UNPACK_VER, true))    // 今の版
        assertFalse(SelfSource.layoutStale(1, false))                       // まだ写しが無い（ふつうの取り方に任せる）
    }

    @org.junit.Test
    fun retryAfterFailure_only_when_last_failed_and_15min_passed() {
        val now = 100_000_000L
        assertTrue(SelfSource.retryAfterFailure("展開に失敗（127・python3）", now - 16 * 60_000L, now))
        assertFalse(SelfSource.retryAfterFailure("展開に失敗（127・python3）", now - 5 * 60_000L, now))
        assertFalse(SelfSource.retryAfterFailure("最新（abcd1234・100KB）", now - 16 * 60_000L, now))
        assertFalse(SelfSource.retryAfterFailure(null, 0L, now))
    }
}
