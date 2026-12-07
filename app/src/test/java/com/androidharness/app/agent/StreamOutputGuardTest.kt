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
