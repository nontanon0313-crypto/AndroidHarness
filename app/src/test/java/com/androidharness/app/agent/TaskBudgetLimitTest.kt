package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** T7-1: 自動実行の使用量の上限。止めた理由が判断待ちの判定に使う定数と一致すること。 */
class TaskBudgetLimitTest {

    private fun reasonOf(budget: TaskBudget): String? = try { budget.check(); null } catch (e: TaskPaused) { e.reasonText }

    @Test
    fun トークンの上限で止まり理由は上限の一覧に入る() {
        val b = TaskBudget(TaskLimits(tokens = WorkResumptionManager.TASK_TOKEN_LIMIT), 0, 0.0, 0, clock = { 0L })
        b.add((WorkResumptionManager.TASK_TOKEN_LIMIT - 1).toInt(), 0, null)
        assertEquals(null, reasonOf(b))
        b.add(1, 0, null)
        val r = reasonOf(b) ?: return fail("止まらなかった")
        assertTrue(r in TaskBudget.LIMIT_REASONS)
    }

    @Test
    fun 時間の上限で止まる() {
        var now = 0L
        val b = TaskBudget(TaskLimits(minutes = WorkResumptionManager.TASK_MINUTE_LIMIT), 0, 0.0, 0, clock = { now })
        now = WorkResumptionManager.TASK_MINUTE_LIMIT * 60_000 - 1
        assertEquals(null, reasonOf(b))
        now += 1
        assertEquals(TaskBudget.TIME_LIMIT, reasonOf(b))
    }
}
