package com.androidharness.app.agent

import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.Role
import com.androidharness.app.core.ToolCallData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** B-1: ループ停止時の流れの要約（会話の中身を残さず形だけ）。 */
class LoopStopSummaryTest {

    private val say = "まず、Gradle Wrapperの状態を確認します。"

    @Test
    fun 返答をまたいだ宣言だけのループを数える() {
        val msgs = listOf(
            ChatMessage(role = Role.USER, text = "古い依頼", turnId = "t0"),
            ChatMessage(role = Role.ASSISTANT, text = "古い返答", turnId = "t0"),
            ChatMessage(role = Role.USER, text = "検証して", turnId = "t1"),
            ChatMessage(role = Role.ASSISTANT, text = say, turnId = "t1"),
            ChatMessage(role = Role.ASSISTANT, text = say, turnId = "t2"),
            ChatMessage(role = Role.ASSISTANT, text = "ローカル検証を実行可能な範囲で実施します。\n$say", turnId = "t3"),
        )
        assertEquals("AI返答3(ツール付0) ツール結果0(エラー0) ターン3 最多行x3: $say", LoopStopSummary.describe(msgs))
    }

    @Test
    fun ツール呼び出しと結果を数える() {
        val call = ToolCallData(id = "a", name = "shell", argumentsJson = "{}")
        val msgs = listOf(
            ChatMessage(role = Role.USER, text = "やって"),
            ChatMessage(role = Role.ASSISTANT, text = say, toolCalls = listOf(call)),
            ChatMessage(role = Role.TOOL, text = "失敗", toolCallId = "a", toolName = "shell", isError = true),
        )
        assertTrue(LoopStopSummary.describe(msgs).startsWith("AI返答1(ツール付1) ツール結果1(エラー1) ターン0"))
    }

    @Test
    fun ループ停止の理由だけを対象にする() {
        assertTrue(LoopStopSummary.isLoopStop("output_loop_aborted"))
        assertTrue(LoopStopSummary.isLoopStop("repeated_status_answer_suppressed"))
        assertFalse(LoopStopSummary.isLoopStop(null))
        assertFalse(LoopStopSummary.isLoopStop("empty_answer"))
    }

    @Test
    fun loopStopPathSeparatesSwitchedAndStartModels() {
        val r = "repeated_status_answer_suppressed: AI返答3"
        assertEquals(null, LoopStopSummary.loopStopPath("Token limit reached", "a", "b", false))
        assertEquals(null, LoopStopSummary.loopStopPath(null, "a", "a", false))
        assertEquals(com.androidharness.app.automation.FeatureUsage.LOOP_STOP_SWITCHED_MODEL, LoopStopSummary.loopStopPath(r, "a", "b", true))
        assertEquals(com.androidharness.app.automation.FeatureUsage.LOOP_STOP_START_MODEL_FOLLOW_UP, LoopStopSummary.loopStopPath(r, "a", "a", true))
        assertEquals(com.androidharness.app.automation.FeatureUsage.LOOP_STOP_START_MODEL_NEW, LoopStopSummary.loopStopPath("output_loop_aborted", "a", "a", false))
    }

    @Test
    fun 打ち切りの文はどの種類でも再開の対象になる() {
        assertTrue(LoopStopSummary.containsLoopStop("tool_call_signature_repeat"))
        assertTrue(LoopStopSummary.containsLoopStop("output_loop_session_killed"))
        assertTrue(LoopStopSummary.containsLoopStop("repeated_status_answer_suppressed: AI返答3"))
        assertFalse(LoopStopSummary.containsLoopStop("Token limit reached"))
        assertFalse(LoopStopSummary.containsLoopStop(null))
        assertFalse(TransientRefund.isTransient("tool_call_signature_repeat"))
    }
}
