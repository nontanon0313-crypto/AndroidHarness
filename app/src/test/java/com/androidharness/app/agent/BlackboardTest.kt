package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlackboardTest {
    @Test fun mergeDedupesAndCaps() {
        var raw: String? = null
        for (i in 0 until Blackboard.MAX_NOTES + 5) raw = Blackboard.merge(raw, "完了：作業$i", 0L).joinToString("\n")
        val again = Blackboard.merge(raw, "完了：作業${Blackboard.MAX_NOTES + 4}", 0L)
        assertEquals(Blackboard.MAX_NOTES, again.size)
        assertEquals(1, again.count { it.endsWith("完了：作業${Blackboard.MAX_NOTES + 4}") })
    }

    @Test fun cleanFlattensAndCuts() {
        val c = Blackboard.clean("a\nb\tc" + "x".repeat(500))
        assertTrue(!c.contains('\n') && c.length <= Blackboard.MAX_CHARS)
    }

    @Test fun sectionEmptyWhenNoNotes() { assertEquals("", Blackboard.section(emptyList())) }
}
