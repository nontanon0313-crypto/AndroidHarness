package com.androidharness.app.agent

import java.math.RoundingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CalcTest {
    private val r0 = Calc.Rounding(0, RoundingMode.HALF_UP)
    private val r2 = Calc.Rounding(2, RoundingMode.HALF_UP)

    private fun err(block: () -> Unit): String {
        try {
            block()
        } catch (e: Calc.CalcError) {
            return e.message ?: ""
        }
        fail("CalcError にならなかった")
        return ""
    }

    @Test fun arithmetic() {
        assertEquals("36", Calc.eval("12 * 3", emptyMap(), r0).plain())
        assertEquals("14", Calc.eval("2 + 3 * 4", emptyMap(), r0).plain())
        assertEquals("20", Calc.eval("(2 + 3) * 4", emptyMap(), r0).plain())
        assertEquals("-1.50", Calc.eval("-3 / 2", emptyMap(), r2).plain())
        assertEquals("1", Calc.eval("7 % 3", emptyMap(), r0).plain())
        assertEquals("36", Calc.eval("12 × 3", emptyMap(), r0).plain())
        assertEquals("4", Calc.eval("12 ÷ 3", emptyMap(), r0).plain())
    }

    @Test fun decimalHasNoBinaryError() {
        assertEquals("0.30", Calc.eval("0.1 + 0.2", emptyMap(), r2).plain())
        assertEquals("0.3", Calc.eval("0.1 + 0.2", emptyMap(), Calc.Rounding(1, RoundingMode.UNNECESSARY)).plain())
    }

    @Test fun roundingIsExplicit() {
        assertEquals("2.68", Calc.eval("2.675", emptyMap(), Calc.Rounding(2, RoundingMode.HALF_UP)).plain())
        assertEquals("2.67", Calc.eval("2.675", emptyMap(), Calc.Rounding(2, RoundingMode.DOWN)).plain())
        assertEquals("2", Calc.eval("2.5", emptyMap(), Calc.Rounding(0, RoundingMode.HALF_EVEN)).plain())
        assertEquals("0.33", Calc.eval("1 / 3", emptyMap(), r2).plain())
        val r = Calc.eval("1 / 3", emptyMap(), r2)
        assertEquals("小数 2 桁・HALF_UP", r.rounding)
        err { Calc.Rounding(-1, RoundingMode.HALF_UP) }
    }

    @Test fun zeroDivisionIsError() {
        assertTrue(err { Calc.eval("1 / 0", emptyMap(), r2) }.contains("ゼロ除算"))
        assertTrue(err { Calc.eval("5 % (2 - 2)", emptyMap(), r2) }.contains("ゼロ除算"))
        assertTrue(err { Calc.eval("a / b", mapOf("a" to "3", "b" to "0"), r2) }.contains("ゼロ除算"))
    }

    @Test fun inputsAndMissingInput() {
        val r = Calc.eval("a / b * 100", mapOf("a" to "3", "b" to "8"), Calc.Rounding(1, RoundingMode.HALF_UP))
        assertEquals("37.5", r.plain())
        assertEquals(mapOf("a" to "3", "b" to "8"), r.inputs)
        assertTrue(r.text().contains("式 a / b * 100"))
        assertTrue(err { Calc.eval("a + c", mapOf("a" to "1"), r0) }.contains("入力の欠け: c"))
        assertTrue(err { Calc.eval("a", mapOf("a" to "abc"), r0) }.contains("数ではない"))
        assertEquals("-2", Calc.eval("a", mapOf("a" to "-2"), r0).plain())
    }

    @Test fun units() {
        val t = Calc.eval("2h + 30min", emptyMap(), r0, to = "min")
        assertEquals("150", t.plain())
        assertEquals("min", t.unit)
        assertEquals("9000", Calc.eval("2h + 30min", emptyMap(), r0).plain())
        assertEquals("s", Calc.eval("2h + 30min", emptyMap(), r0).unit)
        assertEquals("1.50", Calc.eval("1500 KB", emptyMap(), r2, to = "MB").plain())
        assertEquals("4", Calc.eval("2h / 30min", emptyMap(), r0).plain())
        assertNull(Calc.eval("2h / 30min", emptyMap(), r0).unit)
        assertEquals("45", Calc.eval("t * 3", mapOf("t" to "15min"), r0, to = "min").plain())
        assertTrue(err { Calc.eval("2h + 3", emptyMap(), r0) }.contains("単位の不一致"))
        assertTrue(err { Calc.eval("2h + 1MB", emptyMap(), r0) }.contains("単位の不一致"))
        assertTrue(err { Calc.eval("3 / 2h", emptyMap(), r0) }.contains("単位の不一致"))
        assertTrue(err { Calc.eval("2h * 2h", emptyMap(), r0) }.contains("単位どうし"))
        assertTrue(err { Calc.eval("2h", emptyMap(), r0, to = "MB") }.contains("単位の不一致"))
        assertTrue(err { Calc.eval("2", emptyMap(), r0, to = "min") }.contains("単位の不一致"))
    }

    @Test fun aggregates() {
        assertEquals("10", Calc.eval("sum(1, 2, 3, 4)", emptyMap(), r0).plain())
        assertEquals("2.50", Calc.eval("mean(1, 2, 3, 4)", emptyMap(), r2).plain())
        assertEquals("2.5", Calc.eval("median(4, 1, 3, 2)", emptyMap(), Calc.Rounding(1, RoundingMode.HALF_UP)).plain())
        assertEquals("3", Calc.eval("median(5, 1, 3)", emptyMap(), r0).plain())
        assertEquals("1", Calc.eval("min(3, 1, 2)", emptyMap(), r0).plain())
        assertEquals("3", Calc.eval("max(3, 1, 2)", emptyMap(), r0).plain())
        assertEquals("3", Calc.eval("count(3, 1, 2)", emptyMap(), r0).plain())
        assertEquals("90", Calc.eval("sum(1h, 30min)", emptyMap(), r0, to = "min").plain())
        assertTrue(err { Calc.eval("sum(1h, 3)", emptyMap(), r0) }.contains("単位の不一致"))
        assertTrue(err { Calc.eval("foo(1)", emptyMap(), r0) }.contains("知らない関数"))
    }

    @Test fun malformedAndOverflow() {
        err { Calc.eval("", emptyMap(), r0) }
        err { Calc.eval("(1 + 2", emptyMap(), r0) }
        err { Calc.eval("1 +", emptyMap(), r0) }
        err { Calc.eval("1 2", emptyMap(), r0) }
        err { Calc.eval("2 ^ 3", emptyMap(), r0) }
        assertTrue(err { Calc.eval("100000000000000000000 * 100000000000000000000", emptyMap(), r0) }.contains("桁あふれ"))
    }

    @Test fun registeredFormulas() {
        val r = Calc.formula("成功率", mapOf("成功件数" to "522", "試行件数" to "584"), Calc.Rounding(1, RoundingMode.HALF_UP))
        assertEquals("89.4", r.plain())
        assertEquals("%", r.unit)
        assertTrue(r.expression.startsWith("成功率 = "))
        val m = Calc.formula("1分あたり", mapOf("量" to "139017168", "時間" to "6486min"), r0)
        assertEquals("21433", m.plain())
        assertTrue(err { Calc.formula("成功率", mapOf("成功件数" to "1"), r0) }.contains("入力の欠け: 試行件数"))
        assertTrue(err { Calc.formula("1分あたり", mapOf("量" to "10", "時間" to "5"), r0) }.contains("単位の不一致"))
        assertTrue(err { Calc.formula("ない式", emptyMap(), r0) }.contains("登録されていない"))
    }

    @Test fun dates() {
        assertEquals("6", Calc.daysBetween("2026-12-20", "2026-12-26").plain())
        assertEquals("-6", Calc.daysBetween("2026-12-26", "2026-12-20").plain())
        assertEquals("365", Calc.daysBetween("2026-01-01", "2027-01-01").plain())
        assertEquals("90", Calc.minutesBetween("2026-12-26T10:00", "2026-12-26T11:30").plain())
        assertEquals("土", Calc.weekday("2026-12-26"))
        assertEquals("金", Calc.weekday("2027-01-01"))
        assertTrue(err { Calc.daysBetween("12/26", "2026-12-26") }.contains("日付の形"))
    }
}
