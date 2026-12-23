package com.androidharness.app.tools

import com.androidharness.app.agent.ContextHygiene
import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadToolOutputFilterTest {
    private val log = (1..500).joinToString("\n") { if (it == 250) "E   AssertionError: boom" else "line $it ok" }

    @Test fun grepReturnsOnlyMatchesWithContextAndNumbers() {
        val out = ReadToolOutputTool.grep(log, "assertionerror", 1)
        assertTrue(out, out.contains("250: E   AssertionError: boom"))
        assertTrue(out.contains("249- line 249 ok") && out.contains("251- line 251 ok"))
        assertTrue(!out.contains("line 10 ok"))
        assertTrue(out.endsWith("[1 matching lines of 500]"))
    }

    @Test fun lineRangeIsNumberedAndBounded() {
        val out = ReadToolOutputTool.lineRange(log, "10-12")
        assertEquals("10: line 10 ok\n11: line 11 ok\n12: line 12 ok\n[lines 10..12 of 500]", out)
    }

    @Test fun freshShellOutputIsCappedButOtherToolsAreNot() {
        val big = "x".repeat(30_000)
        val out = ContextHygiene.forModel(listOf(
            ChatMessage(Role.USER, "go"),
            ChatMessage(role = Role.TOOL, text = big, toolCallId = "s1", toolName = "shell"),
            ChatMessage(role = Role.TOOL, text = big, toolCallId = "r1", toolName = "read_file"),
        ))
        assertTrue(out[1].text.length < 9_000)
        assertTrue(out[1].text.contains("read_tool_output") && out[1].text.contains("pattern"))
        assertEquals(30_000, out[2].text.length)
    }
}
