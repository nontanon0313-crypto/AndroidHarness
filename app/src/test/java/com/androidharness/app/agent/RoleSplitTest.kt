package com.androidharness.app.agent

import org.junit.Assert.assertTrue
import org.junit.Test

class RoleSplitTest {
    @Test fun armsAreAboutThirdsAndIndependentOfContextCompiler() {
        val ids = (0 until 6000).map { "task-$it" }
        val counts = ids.groupingBy { ExecArm.of(it) }.eachCount()
        assertTrue(counts.keys == setOf(0, 1, 2))
        counts.values.forEach { assertTrue(it in 1700..2300) }
        val both = ids.count { RoleSplit.inGroup(it) && ContextCompiler.inGroup(it) }
        assertTrue(both in 800..1200)
    }

    @Test fun plannerOnlyGetsPlanAndDelegate() {
        assertTrue(RoleSplit.PLANNER_TOOLS == setOf("task", "todo_write"))
    }
}
