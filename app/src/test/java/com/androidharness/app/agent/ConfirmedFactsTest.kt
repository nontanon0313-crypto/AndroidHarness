package com.androidharness.app.agent

// ConfirmedFacts（確定した事実の区切り）の試験：対照群・今の日時・定義の取り込み・振り分けの段。

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmedFactsTest {
    private val now = 1798311120000L // 2026-12-27 03:52 JST（日曜）

    private fun nonControlId(): String = (1..100).map { "t$it" }.first { !ConfirmedFacts.isControl(it) }
    private fun controlId(): String = (1..100).map { "t$it" }.first { ConfirmedFacts.isControl(it) }

    @Test fun nowLineIsJst() {
        assertEquals("- 今の日時（JST）：2026-12-27（日） 03:52", ConfirmedFacts.nowLine(now))
    }

    @Test fun blockHasHeaderNowAndDefinitions() {
        val defs = Definitions.briefForTask("x", "確認用アプリの点検", null).ifBlank { "用語の定義（登録済み・確定）:\n- 確認用アプリ：判定側の別アプリ\n" }
        val r = ConfirmedFacts.forTask(nonControlId(), "確認用アプリの点検", null, defs, now)
        assertFalse(r.control)
        assertTrue(r.block.startsWith(ConfirmedFacts.HEADER))
        assertTrue(r.block.contains("今の日時（JST）：2026-12-27"))
        assertTrue(r.block.contains("- 確認用アプリ："))
        assertFalse(r.block.contains("用語の定義（登録済み・確定）"))
    }

    @Test fun controlGetsNoBlockButStage() {
        val r = ConfirmedFacts.forTask(controlId(), "「確認用アプリ」とは何か", null, "", now)
        assertTrue(r.control)
        assertEquals("", r.block)
        assertEquals(QuestionTriage.Stage.DIRECT, r.stage)
    }

    @Test fun controlShareIsAboutQuarter() {
        val n = (1..4000).count { ConfirmedFacts.isControl("task-$it") }
        assertTrue("$n", n in 800..1200)
    }

    @Test fun stageFollowsTriage() {
        assertEquals(QuestionTriage.Stage.TOOL, ConfirmedFacts.forTask("a", "最後に失敗した作業の誤りの文", null, "", now).stage)
        assertEquals(QuestionTriage.Stage.INFERENCE, ConfirmedFacts.forTask("b", "失敗の原因を調べる", "なぜ止まるか", "", now).stage)
    }

    @Test fun pinnedNowKeepsFirstWithinSixHours() {
        assertEquals(1000L, ConfirmedFacts.pinnedNow(null, 1000L))
        assertEquals(1000L, ConfirmedFacts.pinnedNow(1000L, 1000L + 60_000L))
        val late = 1000L + ConfirmedFacts.PIN_MILLIS + 1
        assertEquals(late, ConfirmedFacts.pinnedNow(1000L, late))
        assertEquals(500L, ConfirmedFacts.pinnedNow(1000L, 500L))
    }
}
