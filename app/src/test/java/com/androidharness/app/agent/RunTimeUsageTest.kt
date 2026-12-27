package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 作業の回の経過の内訳（道具・再試行の待ち・返事待ち）の数え方。 */
class RunTimeUsageTest {
    private fun keys(e: List<Pair<String, Long?>>) = e.map { it.first }.toSet()

    @Test
    fun 完了した回を道具と再試行と返事待ちに分ける() {
        val e = RunTimeUsage.entries(true, 600_000, 100_000, 5, 120_000, 2, 30_000)
        val m = e.toMap()
        assertEquals(600_000L, m[RunTimeUsage.RUN])
        assertEquals(100_000L, m[RunTimeUsage.TOOL])
        assertEquals(120_000L, m[RunTimeUsage.RETRY_WAIT])
        assertEquals(380_000L, m[RunTimeUsage.MODEL])
        assertTrue(RunTimeUsage.MODEL_MOSTLY in keys(e))
        assertTrue(RunTimeUsage.RETRY_HEAVY in keys(e))
        assertTrue(RunTimeUsage.SLOW_MODEL in keys(e))
    }

    @Test
    fun 中断した回は経過だけ数える() {
        assertEquals(listOf(RunTimeUsage.PAUSED_RUN), keys(RunTimeUsage.entries(false, 1_000, 0, 0, 0, 0, 0)).toList())
    }

    @Test
    fun 道具と待ちの合計が経過を超えても経過で切る() {
        val m = RunTimeUsage.entries(true, 1_000, 5_000, 3, 4_000, 1, 0).toMap()
        assertEquals(1_000L, m[RunTimeUsage.TOOL])
        assertEquals(0L, m[RunTimeUsage.RETRY_WAIT])
        assertEquals(0L, m[RunTimeUsage.MODEL])
    }

    @Test
    fun 経過が無ければ数えない() {
        assertEquals(0, RunTimeUsage.entries(true, 0, 0, 0, 0, 0, 0).size)
    }

    @Test
    fun 予算は回の終わりに一度だけ内訳を残す() {
        var now = 0L
        val b = TaskBudget(TaskLimits(), 100, 0.0, 0, clock = { now })
        b.add(10, 20, null)
        b.addTool(1_000)
        b.addRetryWait(500)
        now = 10_000
        assertEquals(30L, b.runTokens())
        b.noteRunEnd(true, b.runTokens())
        b.noteRunEnd(true, b.runTokens())
    }
}
