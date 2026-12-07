package com.androidharness.app.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamOutputGuardTest {

    @Test
    fun hardCapRejectsGrowthBeyondLimit() {
        val buf = StringBuilder("x".repeat(StreamOutputGuard.MAX_ANSWER_CHARS - 10))
        val g = StreamOutputGuard.accept(buf, "y".repeat(50), StreamOutputGuard.MAX_ANSWER_CHARS)
        assertTrue(g.abort)
        assertTrue(g.locked)
        assertTrue(g.reason!!.startsWith("hard-cap"))
        assertTrue(g.accepted.length <= 10)
    }

    @Test
    fun repeatedDeclarativeDeltaAborts() {
        val lines = (1..6).joinToString("\n") {
            "マイグレーション差分の有無を確認します。"
        }
        val g = StreamOutputGuard.accept("", lines, StreamOutputGuard.MAX_ANSWER_CHARS)
        // デルタ自体がループなら abort
        assertTrue("expected abort on looped delta, got ${g.reason}", g.abort || g.locked)
    }

    @Test
    fun alreadyLockedDropsEverything() {
        val g = StreamOutputGuard.accept("hello", "world", alreadyLocked = true)
        assertTrue(g.locked)
        assertTrue(g.abort)
        assertTrue(g.accepted.isEmpty())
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
