package com.androidharness.app.agent

import com.androidharness.app.data.db.WorkTaskEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** T8B: 実行が終わったのに「進行中」のまま残ったタスクの判定。 */
class OrphanedInProgressTest {

    private val now = 10_000_000L
    private val grace = WorkResumptionManager.ORPHAN_GRACE_MS

    private fun task(state: String = "進行中", lease: String? = null, run: String? = null, updated: Long = now - grace) =
        WorkTaskEntity(id = "t", title = "T", progressState = state, createdAt = 0, updatedAt = updated,
            leaseOwnerId = lease, runState = run)

    @Test
    fun Leaseも実行中マーカーも無い進行中は取り残し() {
        assertTrue(WorkResumptionManager.isOrphanedInProgress(task(), now))
    }

    @Test
    fun 実行中のタスクは取り残しにしない() {
        assertFalse(WorkResumptionManager.isOrphanedInProgress(task(lease = "session-1"), now))
        assertFalse(WorkResumptionManager.isOrphanedInProgress(task(run = "running"), now))
    }

    @Test
    fun 後処理の途中を誤検知しないよう猶予を置く() {
        assertFalse(WorkResumptionManager.isOrphanedInProgress(task(updated = now - grace + 1), now))
    }

    @Test
    fun 進行中以外は対象外() {
        listOf("未着手", "中断", "完了", "失敗").forEach {
            assertFalse(WorkResumptionManager.isOrphanedInProgress(task(state = it), now))
        }
    }
}
