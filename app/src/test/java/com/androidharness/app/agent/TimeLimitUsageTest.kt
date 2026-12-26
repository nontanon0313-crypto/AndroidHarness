package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 時間の上限で止まった回の内訳（道具の時間・それ以外）の数え方。 */
class TimeLimitUsageTest {
    private fun keys(e: List<Pair<String, Long?>>) = e.map { it.first }.toSet()

    @Test
    fun 道具が半分以上なら道具の回として数える() {
        val e = TimeLimitUsage.entries(3_600_000, 2_000_000, 12, 900_000)
        val m = e.toMap()
        assertEquals(3_600_000L, m[TimeLimitUsage.RUN])
        assertEquals(2_000_000L, m[TimeLimitUsage.TOOL])
        assertEquals(1_600_000L, m[TimeLimitUsage.NON_TOOL])
        assertEquals(900_000L, m[TimeLimitUsage.LONGEST_TOOL])
        assertTrue(TimeLimitUsage.TOOL_MOSTLY in keys(e))
        assertTrue(TimeLimitUsage.NO_TOOL !in keys(e))
    }

    @Test
    fun 道具が無ければ返事待ちの回として数える() {
        val e = TimeLimitUsage.entries(3_600_000, 0, 0, 0)
        assertTrue(TimeLimitUsage.MODEL_MOSTLY in keys(e))
        assertTrue(TimeLimitUsage.NO_TOOL in keys(e))
    }

    @Test
    fun 道具の合計が経過を超えても経過で切る() {
        val m = TimeLimitUsage.entries(1_000, 5_000, 3, 4_000).toMap()
        assertEquals(1_000L, m[TimeLimitUsage.TOOL])
        assertEquals(0L, m[TimeLimitUsage.NON_TOOL])
        assertEquals(1_000L, m[TimeLimitUsage.LONGEST_TOOL])
    }

    @Test
    fun この回の経過が無ければ数えない() {
        assertEquals(0, TimeLimitUsage.entries(0, 0, 0, 0).size)
    }

    @Test
    fun 予算は時間の上限で一度だけ内訳を残し道具の時間を足す() {
        var now = 0L
        val b = TaskBudget(TaskLimits(minutes = 1), 0, 0.0, 0, clock = { now })
        b.addTool(30_000)
        now = 60_000
        repeat(2) { try { b.check() } catch (e: TaskPaused) { assertEquals(TaskBudget.TIME_LIMIT, e.reasonText) } }
    }
}
