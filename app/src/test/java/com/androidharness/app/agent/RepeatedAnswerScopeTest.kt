package com.androidharness.app.agent

import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** D-17: 新しいユーザー指示への正当な類似報告を「繰り返し」と誤判定しないこと。 */
class RepeatedAnswerScopeTest {

    private val report = "user_version 35\ncount 8\n('24ede8920430421295c2f6d20fde6c40', None, None, '中断', 2)"

    private fun user(turn: String) = ChatMessage(role = Role.USER, text = "確認して", turnId = turn, id = "$turn-user")
    private fun assistant(text: String, turn: String?) = ChatMessage(role = Role.ASSISTANT, text = text, turnId = turn)

    @Test
    fun similarAnswerFromEarlierTurnIsNotRepeated() {
        val working = listOf(user("t1"), assistant(report, "t1"), user("t2"))
        assertFalse(RepeatedAnswerScope.isRepeated(report, working, "t2"))
    }

    @Test
    fun similarAnswerInSameTurnIsRepeated() {
        val working = listOf(user("t2"), assistant(report, "t2"))
        assertTrue(RepeatedAnswerScope.isRepeated(report, working, "t2"))
    }

    @Test
    fun unsavedAnswerWithoutTurnIdIsCompared() {
        // 実行中にまだ保存されていない回答（turnId なし）も同じターンとして比較する。
        val working = listOf(user("t2"), assistant(report, null))
        assertTrue(RepeatedAnswerScope.isRepeated(report, working, "t2"))
    }

    @Test
    fun differentAnswerInSameTurnIsNotRepeated() {
        val working = listOf(user("t2"), assistant("全く別の回答で、ビルドが成功しました。成果物を配置します。", "t2"))
        assertFalse(RepeatedAnswerScope.isRepeated(report, working, "t2"))
    }

    @Test
    fun blankAnswerIsNeverRepeated() {
        assertFalse(RepeatedAnswerScope.isRepeated("  ", listOf(assistant(report, "t2")), "t2"))
    }

    @Test
    fun priorsAreLimitedToCurrentTurnAndMax() {
        val working = buildList {
            add(assistant("old", "t1"))
            repeat(10) { add(assistant("a$it", "t2")) }
        }
        val priors = RepeatedAnswerScope.priors(working, "t2")
        assertEquals(RepeatedAnswerScope.MAX_PRIORS, priors.size)
        assertTrue(priors.all { it.turnId == "t2" })
        assertEquals("a9", priors.first().text)
    }

    private fun nudge() = ChatMessage(role = Role.USER, text = RepeatedAnswerScope.NUDGE_HEAD + "この作業の完了の確認が見る次のファイルが…")
    private fun tool() = ChatMessage(role = Role.TOOL, text = "ok", toolCallId = "c1", toolName = "write_file")

    @Test
    fun sameSummaryAfterNudgeAndToolsIsNotRepeated() {
        val working = listOf(user("t2"), assistant(report, null), nudge(), tool())
        assertEquals(RepeatedAnswerScope.Kind.AFTER_NUDGE_WORKED, RepeatedAnswerScope.classify(report, working, "t2"))
        assertFalse(RepeatedAnswerScope.isRepeated(report, working, "t2"))
    }

    @Test
    fun sameSummaryAfterNudgeWithoutToolsIsRepeated() {
        val working = listOf(user("t2"), assistant(report, null), nudge())
        assertEquals(RepeatedAnswerScope.Kind.AFTER_NUDGE_IDLE, RepeatedAnswerScope.classify(report, working, "t2"))
        assertTrue(RepeatedAnswerScope.isRepeated(report, working, "t2"))
    }

    @Test
    fun plainRepeatIsStillRepeated() {
        val working = listOf(user("t2"), assistant(report, null), nudge(), tool(), assistant(report, "t2"))
        assertEquals(RepeatedAnswerScope.Kind.REPEAT, RepeatedAnswerScope.classify(report, working, "t2"))
    }

    @Test
    fun workedAfterNudgeNeedsToolAfterLastNudge() {
        assertTrue(RepeatedAnswerScope.workedAfterNudge(listOf(user("t2"), assistant(report, null), nudge(), tool())))
        assertFalse(RepeatedAnswerScope.workedAfterNudge(listOf(user("t2"), tool(), nudge())))
        assertFalse(RepeatedAnswerScope.workedAfterNudge(listOf(user("t2"), assistant(report, null), tool())))
    }

    @Test
    fun repeatContextNamesWhatFollowedThePrior() {
        assertEquals("consecutive_tools0", RepeatedAnswerScope.repeatContext(report, listOf(user("t2"), assistant(report, null)), "t2"))
        assertEquals("tool_tools1-3", RepeatedAnswerScope.repeatContext(report, listOf(user("t2"), assistant(report, null), tool(), tool()), "t2"))
        val force = ChatMessage(role = Role.USER, text = ActionLedger.FORCE_ACT_MESSAGE)
        assertEquals("forceAct_tools0", RepeatedAnswerScope.repeatContext(report, listOf(user("t2"), assistant(report, null), force), "t2"))
        assertEquals("none", RepeatedAnswerScope.repeatContext(report, listOf(user("t2")), "t2"))
    }

    @Test
    fun sameSummaryAfterToolsIsKept() {
        // 道具を呼ぶときに添えた文と同じまとめを、道具を使った後に最後の答えとして書いた → 止めない。
        val working = listOf(user("t2"), assistant(report, null), tool(), tool())
        assertEquals(RepeatedAnswerScope.Kind.AFTER_TOOLS_WORKED, RepeatedAnswerScope.classify(report, working, "t2"))
        assertFalse(RepeatedAnswerScope.isRepeated(report, working, "t2"))
        // 最後の答えのすぐ後にまた同じ答え（間に何も無い）は今まで通り止める。
        val again = listOf(user("t2"), assistant(report, null), tool(), assistant(report, "t2"))
        assertEquals(RepeatedAnswerScope.Kind.REPEAT, RepeatedAnswerScope.classify(report, again, "t2"))
    }
}
