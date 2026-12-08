package com.androidharness.app.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamOutputGuardTest {

    @Test
    fun hardCapRejectsGrowthBeyondLimit() {
        val max = StreamOutputGuard.MAX_ANSWER_CHARS
        val buf = StringBuilder("a".repeat(max - 10))
        // 繰り返し文字ではなく、上限超過だけを見るためのユニーク寄りのデルタ
        val delta = (1..50).joinToString("") { "Z$it," }
        val g = StreamOutputGuard.accept(buf, delta, max)
        assertTrue("expected abort, got reason=${g.reason}", g.abort)
        assertTrue(g.locked)
        assertTrue(
            "accepted must not push past max: accepted=${g.accepted.length}",
            buf.length + g.accepted.length <= max,
        )
        assertTrue(g.accepted.length <= 10)
        // hard-cap が取れれば ideal。デルタ検査が先に刺さっても「これ以上伸ばさない」なら合格
        assertTrue(
            g.reason == null ||
                g.reason!!.startsWith("hard-cap") ||
                g.reason!!.contains("loop") ||
                g.reason!!.contains("cap") ||
                g.reason == "delta-loop",
        )
    }

    @Test
    fun hardCapWhenBufferAlreadyFullAcceptsNothing() {
        val max = StreamOutputGuard.MAX_ANSWER_CHARS
        val buf = StringBuilder("b".repeat(max))
        val g = StreamOutputGuard.accept(buf, "more-text-here", max)
        assertTrue(g.abort)
        assertTrue(g.locked)
        assertTrue(g.accepted.isEmpty())
    }

    @Test
    fun repeatedDeclarativeDeltaAborts() {
        val lines = (1..6).joinToString("\n") {
            "マイグレーション差分の有無を確認します。"
        }
        val g = StreamOutputGuard.accept("", lines, StreamOutputGuard.MAX_ANSWER_CHARS)
        assertTrue("expected abort on looped delta, got ${g.reason}", g.abort || g.locked)
    }

    @Test
    fun alreadyLockedDropsEverything() {
        val g = StreamOutputGuard.accept("hello", "world", alreadyLocked = true)
        assertTrue(g.locked)
        assertTrue(g.abort)
        assertTrue(g.accepted.isEmpty())
    }

    /** D-23: 実機で計画のツール呼び出しごと止めた思考（116 文字）とその続き。 */
    private val planThinking = "The user wants me to split the current task T5 into two subtasks using plan_subtasks:\n" +
        "1. A subtask that creates part1.txt with P1 on line 1\n" +
        "2. A subtask that creates part2.txt with P2 on line 1\n" +
        "Then end my turn. Each subtask needs a verification spec with file_line_equals.\n" +
        "Let me write the JSON for plan_subtasks now.\n"

    @Test
    fun thinkingWithNumberedPlanIsNotStopped() {
        var buf = StringBuilder()
        planThinking.chunked(7).forEach { delta ->
            val g = StreamOutputGuard.accept(buf, delta, StreamOutputGuard.MAX_THINKING_CHARS, runawayOnly = true)
            assertFalse("stopped at ${buf.length}: ${g.reason}", g.abort || g.locked)
            buf.append(g.accepted)
        }
    }

    @Test
    fun thinkingRunawayRepetitionIsStillStopped() {
        val loop = "I should check the file again before writing.\n".repeat(4)
        var buf = StringBuilder()
        var stopped = false
        for (delta in loop.chunked(9)) {
            val g = StreamOutputGuard.accept(buf, delta, StreamOutputGuard.MAX_THINKING_CHARS, runawayOnly = true)
            buf.append(g.accepted)
            if (g.abort) { stopped = true; break }
        }
        assertTrue("runaway thinking must stop", stopped)
    }

    @Test
    fun thinkingCycleOfLinesIsStopped() {
        val cycle = ("Option A: edit the file directly.\nOption B: create a subtask first.\n").repeat(3)
        assertTrue(OutputLoopDetector.inspectRunaway(cycle).detected)
    }

    @Test
    fun thinkingLongNormalReasoningPassesUnderTheCap() {
        val text = (1..40).joinToString("\n") { "Step $it: consider requirement number $it and how file$it.txt is verified." }
        assertTrue(text.length in 1_801 until StreamOutputGuard.MAX_THINKING_CHARS)
        assertFalse(OutputLoopDetector.inspectRunaway(text).detected)
        val g = StreamOutputGuard.accept(text.dropLast(10), text.takeLast(10), StreamOutputGuard.MAX_THINKING_CHARS, runawayOnly = true)
        assertFalse(g.reason, g.abort)
    }

    @Test
    fun normalShortTextPasses() {
        val g = StreamOutputGuard.accept(
            "作業を開始します。",
            "\n次にファイルを確認します。",
            StreamOutputGuard.MAX_ANSWER_CHARS,
        )
        assertFalse(g.abort)
        assertFalse(g.locked)
        assertTrue(g.accepted.isNotEmpty())
    }
}
