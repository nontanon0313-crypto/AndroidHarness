package com.androidharness.app.automation

import com.androidharness.app.data.db.TaskMetaEntity
import com.androidharness.app.data.db.WorkTaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrioritizerTest {
    private val now = 100 * 3_600_000L
    private fun t(id: String, state: String = "未着手", deps: String? = null, created: Long = now, retry: Int = 0) =
        WorkTaskEntity(id = id, parentId = "g", phase = 9, title = id, progressState = state, dependsOn = deps, createdAt = created, updatedAt = created, retryCount = retry)
    private fun m(id: String, v: Double, origin: String = "DISCOVERY") = TaskMetaEntity(id, "TASK", origin, v, 0.5, 0.3, 0.1, null, 0)
    private val goal = WorkTaskEntity(id = "g", phase = null, title = "goal", progressState = "進行中", createdAt = 0, updatedAt = 0)

    @Test fun dependencyRaisesTheTaskThatUnblocksAnImportantOne() {
        // A（重要・B 待ち）、B（低い・動ける）、C（中・動ける）→ B が C より先
        val all = listOf(goal, t("A", deps = "B"), t("B"), t("C"))
        val metas = mapOf("A" to m("A", 1.0), "B" to m("B", 0.2), "C" to m("C", 0.6)).let { it }
        val p = Prioritizer.plan(all, metas, now)
        val order = p.runnable.filter { it.task.phase != null }.map { it.task.id }
        assertEquals(listOf("B", "C"), order)
        assertTrue(p.blocked.any { it.task.id == "A" && "完了待ち" in it.reason })
    }

    @Test fun longWaitingTaskIsNotStarved() {
        val all = listOf(goal, t("old", created = now - 30 * 3_600_000L), t("new"))
        val p = Prioritizer.plan(all, mapOf("old" to m("old", 0.5), "new" to m("new", 0.7)), now)
        assertEquals("old", p.runnable.first { it.task.phase != null }.task.id)
    }

    @Test fun userTaskComesFirstAndRetriesSinkSlightly() {
        val all = listOf(goal, t("u"), t("a"), t("r", retry = 3))
        val p = Prioritizer.plan(all, mapOf("u" to m("u", 0.4, "USER"), "a" to m("a", 0.6), "r" to m("r", 0.6)), now)
        assertEquals(listOf("u", "a", "r"), p.runnable.filter { it.task.phase != null }.map { it.task.id })
    }

    @Test fun benchProblemIsNotLeftBehindDiscoveredTasks() {
        val all = listOf(t("bench-x"), t("a"), t("b"))
        val p = Prioritizer.plan(all, mapOf("bench-x" to m("bench-x", 0.3, Bench.KIND), "a" to m("a", 0.9), "b" to m("b", 0.8)), now)
        assertEquals("bench-x", p.runnable.first().task.id)
    }

    @Test fun deadDependencyAndCycleAreReportedNotRunnable() {
        val all = listOf(goal, t("f", state = "失敗"), t("x", deps = "f"), t("c1", deps = "c2"), t("c2", deps = "c1"))
        val p = Prioritizer.plan(all, emptyMap(), now)
        assertTrue(p.blocked.single { it.task.id == "x" }.deadDependency)
        assertTrue(p.blocked.filter { it.cycle }.map { it.task.id }.toSet() == setOf("c1", "c2"))
        assertTrue(p.runnable.none { it.task.id in setOf("x", "c1", "c2") })
    }

    @Test fun improvementAndGoalCheckGoFirst() {
        val all = listOf(goal, t("work"), t("imp"), t("goalcheck-x-1"))
        val metas = mapOf("work" to m("work", 0.8), "imp" to TaskMetaEntity("imp", "IMPROVEMENT", "DISCOVERY", 0.6, 0.5, 0.3, 0.1, null, 0),
            "goalcheck-x-1" to m("goalcheck-x-1", 0.6))
        val order = Prioritizer.plan(all, metas, now).runnable.filter { it.task.phase != null }.map { it.task.id }
        assertEquals("work", order.last())
    }
}
