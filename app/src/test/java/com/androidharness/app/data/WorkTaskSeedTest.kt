package com.androidharness.app.data

import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.coroutines.runBlocking
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 起動時のタスク登録（seed）が既存行を変更しないことを確認する。
 *
 * REPLACE（insertWorkTask）は親行を削除→挿入するため、外部キー CASCADE で
 * 子タスクが全削除される。seed は IGNORE 専用 DAO だけを呼ぶ必要がある。
 */
class WorkTaskSeedTest {

    private val masterId = "24ede8920430421295c2f6d20fde6c40"

    /** insertWorkTaskIfAbsent 以外の DAO 呼び出しは失敗させる。 */
    private fun dao(rows: MutableMap<String, WorkTaskEntity>, calls: MutableList<String>): HarnessDao =
        Proxy.newProxyInstance(HarnessDao::class.java.classLoader, arrayOf(HarnessDao::class.java)) { _, method, args ->
            calls += method.name
            when (method.name) {
                "insertWorkTaskIfAbsent" -> {
                    val task = args!![0] as WorkTaskEntity
                    if (rows.containsKey(task.id)) -1L else { rows[task.id] = task; rows.size.toLong() }
                }
                else -> throw AssertionError("想定外の DAO 呼び出し: ${method.name}")
            }
        } as HarnessDao

    private fun existing(id: String, state: String, parentId: String? = null) = WorkTaskEntity(
        id = id, parentId = parentId, phase = null, title = "既存", progressState = state,
        createdAt = 1L, updatedAt = 2L, completedAt = 3L, retryAfter = 4L, sessionId = "s-1",
    )

    @Test
    fun seedDoesNotTouchExistingParentRow() = runBlocking {
        val before = existing(masterId, WorkTimelineRepository.TASK_STATE_COMPLETED)
        val rows = mutableMapOf(masterId to before)
        val calls = mutableListOf<String>()
        val repo = WorkTimelineRepository(dao(rows, calls))

        val inserted = repo.seedWorkTask(
            id = masterId, title = "上書きされてはいけない",
            progressState = WorkTimelineRepository.TASK_STATE_IN_PROGRESS,
        )

        assertFalse(inserted)
        assertEquals(before, rows[masterId])
        assertEquals(listOf("insertWorkTaskIfAbsent"), calls)
    }

    @Test
    fun seedInsertsMissingRow() = runBlocking {
        val rows = mutableMapOf<String, WorkTaskEntity>()
        val calls = mutableListOf<String>()
        val repo = WorkTimelineRepository(dao(rows, calls))

        val inserted = repo.seedWorkTask(
            id = "child-1", parentId = masterId, phase = 1, title = "新規",
            progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED, dependsOn = "a,b",
        )

        assertTrue(inserted)
        val row = rows.getValue("child-1")
        assertEquals(masterId, row.parentId)
        assertEquals(1, row.phase)
        assertEquals(WorkTimelineRepository.TASK_STATE_NOT_STARTED, row.progressState)
        assertEquals("a,b", row.dependsOn)
        assertEquals(listOf("insertWorkTaskIfAbsent"), calls)
    }

    @Test
    fun seedBasicRuleKeepsSameShapeAsInsertBasicRule() = runBlocking {
        val rows = mutableMapOf<String, WorkTaskEntity>()
        val calls = mutableListOf<String>()
        val repo = WorkTimelineRepository(dao(rows, calls))

        assertTrue(repo.seedBasicRule(id = "basic-rule-001", title = "出力ループの禁止", content = "本文", phase = 1))
        assertFalse(repo.seedBasicRule(id = "basic-rule-001", title = "変更後", content = "変更後", phase = 1))

        val row = rows.getValue("basic-rule-001")
        assertEquals(masterId, row.parentId)
        assertEquals("出力ループの禁止", row.title)
        assertEquals("本文", row.purpose)
        assertEquals(WorkTimelineRepository.TASK_STATE_COMPLETED, row.progressState)
        assertEquals(listOf("insertWorkTaskIfAbsent", "insertWorkTaskIfAbsent"), calls)
    }
}
