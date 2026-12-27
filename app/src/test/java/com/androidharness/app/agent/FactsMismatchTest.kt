package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 最後の返事の日付と今の年の食い違いの数え方。 */
class FactsMismatchTest {
    @Test
    fun 今の年と違う年の日付を拾う() {
        val text = "作成日：2024-05-01。更新 2026/12/27。期限 2025年1月3日。"
        assertEquals(listOf("2024-05-01", "2025年1月3日"), FactsMismatch.mismatchedDates(text, 2026))
    }

    @Test
    fun 年だけ_年月だけ_長い数字は数えない() {
        val text = "2024 年の論文。2025-03 版。id 120240501 と 2024-13-01。"
        assertTrue(FactsMismatch.mismatchedDates(text, 2026).isEmpty())
    }

    @Test
    fun 今の年は日本時間で決める() {
        // 2026-12-31T15:30:00Z は日本時間で 2027-01-01 00:30
        assertEquals(2027, FactsMismatch.currentYear(1798731000000L))
    }
}
