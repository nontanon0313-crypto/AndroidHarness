package com.androidharness.app.agent

import com.androidharness.app.data.db.WorkTaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** T4-4: 解決できない問題で利用者の判断を待つタスクの判定。 */
class UserDecisionGateTest {

    private fun task(state: String, retryAfter: Long?, reason: String?) = WorkTaskEntity(
        id = "t", title = "T", progressState = state, createdAt = 0, updatedAt = 0,
        retryAfter = retryAfter, interruptionReason = reason,
    )

    @Test
    fun 判断待ちは理由と無期限の再開時刻の両方で判定する() {
        val reason = UserDecisionGate.waitingReason("push が workflow 権限不足で拒否", "トークンに workflow 権限を付ける")
        assertEquals("利用者の判断待ち: push が workflow 権限不足で拒否 / 必要な対応: トークンに workflow 権限を付ける", reason)
        assertTrue(UserDecisionGate.isWaiting(task("進行中", Long.MAX_VALUE, reason)))
        assertFalse(UserDecisionGate.isWaiting(task("進行中", 1000L, reason)))
        assertFalse(UserDecisionGate.isWaiting(task("中断", Long.MAX_VALUE, "利用者が停止")))
        assertFalse(UserDecisionGate.isWaiting(task("中断", Long.MAX_VALUE, null)))
    }

    @Test
    fun 利用者が再開を指示できるのは止めたタスクか失敗したタスクだけ() {
        assertTrue(UserDecisionGate.isResumableByUser(task("中断", Long.MAX_VALUE, null)))
        assertTrue(UserDecisionGate.isResumableByUser(task("失敗", null, "x")))
        assertFalse(UserDecisionGate.isResumableByUser(task("中断", 5000L, "検証失敗")))
        assertFalse(UserDecisionGate.isResumableByUser(task("進行中", Long.MAX_VALUE, null)))
        assertFalse(UserDecisionGate.isResumableByUser(task("完了", null, null)))
    }

    @Test
    fun 再開時は止めた理由と利用者の指示を両方残す() {
        assertEquals("前回止めた理由: A / 利用者の指示: B を使う", UserDecisionGate.resumedReason("A", " B を使う "))
        assertEquals("利用者の指示: B", UserDecisionGate.resumedReason(null, "B"))
    }

    @Test
    fun 長い理由は切り詰める() {
        val r = UserDecisionGate.waitingReason("x".repeat(1000), "y".repeat(1000))
        assertTrue(r.length < 900)
    }

    @Test
    fun 会話には判断待ちのタスクと再開の方法を載せる() {
        val reason = UserDecisionGate.waitingReason("夕食のメニューが分からない", "メニューを教える")
        val block = UserDecisionGate.pendingBlock(listOf(
            WorkTaskEntity(id = "T8C", title = "判断待ち試験3", progressState = "中断", createdAt = 0, updatedAt = 0,
                retryAfter = Long.MAX_VALUE, interruptionReason = reason),
        ))
        assertTrue(block.contains("- T8C「判断待ち試験3」: 夕食のメニューが分からない / 必要な対応: メニューを教える"))
        assertTrue(block.contains("resume_work_task"))
        assertEquals("", UserDecisionGate.pendingBlock(emptyList()))
    }

    @Test
    fun 利用者が止めたタスクも会話に載せる() {
        val stopped = task("中断", Long.MAX_VALUE, "利用者が停止")
        assertTrue(UserDecisionGate.isStoppedByUser(stopped))
        assertFalse(UserDecisionGate.isStoppedByUser(task("中断", 5000L, "検証失敗")))
        assertFalse(UserDecisionGate.isStoppedByUser(task("中断", Long.MAX_VALUE, UserDecisionGate.waitingReason("a", "b"))))
        assertTrue(UserDecisionGate.pendingBlock(listOf(stopped)).contains("- t「T」: 利用者が止めました"))
    }
}
