package com.androidharness.app.ui.progress

import com.androidharness.app.data.db.RunEventEntity
import com.androidharness.app.data.db.TaskMetaEntity
import com.androidharness.app.data.db.WorkTaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskProgressModelTest {
    private val now = 1_800_000_000_000L
    private fun t(id: String, parent: String?, state: String, phase: Int? = 1, deps: String? = null, upd: Long = now) =
        WorkTaskEntity(id = id, parentId = parent, phase = phase, title = id, progressState = state, dependsOn = deps, createdAt = 0, updatedAt = upd)

    private fun input(tasks: List<WorkTaskEntity>, order: List<String> = emptyList()) = TaskProgressModel.Input(now, tasks,
        mapOf("goal" to TaskMetaEntity("goal", "GOAL_MID", "o", 0.5, 0.5, 0.5, 0.5, null, 0L)), order, emptyList(), emptyList(), emptyList())

    @Test fun leavesOnlyNoDoubleCount() {
        val v = TaskProgressModel.build(input(listOf(t("goal", null, "進行中", phase = null), t("a", "goal", "完了"), t("b", "goal", "未着手"),
            t("c", "goal", "却下"), t("d", "goal", "失敗"))))
        assertEquals(3, v.total); assertEquals(1, v.done); assertEquals(1, v.rejected)
        assertEquals(33.3, v.percent!!, 0.1)
        assertEquals(1, v.roots.size); assertEquals(1, v.roots[0].done); assertEquals(3, v.roots[0].total)
    }

    @Test fun blockedByDependencyAndUnknownEta() {
        val v = TaskProgressModel.build(input(listOf(t("goal", null, "進行中", phase = null), t("a", "goal", "未着手"), t("b", "goal", "未着手", deps = "a")), order = listOf("b", "a")))
        assertTrue(v.next.first { it.task.id == "b" }.blocker!!.startsWith("先行作業待ち"))
        assertNull(v.next.first { it.task.id == "a" }.blocker)
        assertNull(v.eta.at)
        assertTrue(v.stalls.any { it.kind == "先行作業待ち" && it.task.id == "b" })
    }

    @Test fun parallelFactor() {
        val r = listOf(RunEventEntity("1", "a", "s", 0, 100, "completed", null, null), RunEventEntity("2", "b", "s2", 50, 150, "completed", null, null))
        assertEquals(200.0 / 150, TaskProgressModel.parallelFactor(r)!!, 1e-9)
    }
}
