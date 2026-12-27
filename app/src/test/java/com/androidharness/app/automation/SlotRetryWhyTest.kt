package com.androidharness.app.automation

// 再開待ちの理由の短い名前（SlotRetryWhy）の試験。
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SlotRetryWhyTest {
    @Test fun emptyIsNoReason() {
        assertEquals("理由なし", SlotRetryWhy.key(null))
        assertEquals("理由なし", SlotRetryWhy.key("  "))
    }

    @Test fun shortensWithoutSpacesOrColons() {
        val k = SlotRetryWhy.key("Token limit reached: 1200000 tokens")
        assertFalse(k.contains(' '))
        assertFalse(k.contains(':'))
        assertEquals("Token_limit_reache", k)
        assertEquals("子タスクの完了待ち（#_件）", SlotRetryWhy.key("子タスクの完了待ち（3 件）"))
    }

    @Test fun mergesIntoDailyNames() {
        val s = SlotSkipNames.merge("", listOf(SlotRetryWhy.key("混雑 503"), SlotRetryWhy.key("混雑 429")))
        assertEquals("混雑_#:2", s)
    }
}
