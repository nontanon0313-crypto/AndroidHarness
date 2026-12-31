package com.androidharness.app.agent

import org.junit.Assert.assertTrue
import org.junit.Test

class RoleSplitTest {
    @Test fun groupIsIndependentOfContextCompilerGroup() {
        val ids = (0 until 4000).map { "task-$it" }
        val both = ids.count { RoleSplit.inGroup(it) && ContextCompiler.inGroup(it) }
        val split = ids.count { RoleSplit.inGroup(it) }
        assertTrue(split in 1700..2300)
        assertTrue(both in 800..1200)
    }

    @Test fun plannerOnlyGetsPlanAndDelegate() {
        assertTrue(RoleSplit.PLANNER_TOOLS == setOf("task", "todo_write"))
    }
}
