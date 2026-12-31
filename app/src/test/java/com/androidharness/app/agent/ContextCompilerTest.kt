package com.androidharness.app.agent

import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.Role
import com.androidharness.app.core.ToolCallData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextCompilerTest {
    private fun round(i: Int, path: String, body: String) = listOf(
        ChatMessage(Role.ASSISTANT, "手 $i", toolCalls = listOf(ToolCallData("c$i", "read_file", """{"path":"$path"}"""))),
        ChatMessage(Role.TOOL, body, toolCallId = "c$i", toolName = "read_file"),
    )
    private val big = "x".repeat(8000)

    @Test fun keepsRecentRoundsAndUserMessagesWhole() {
        val h = listOf(ChatMessage(Role.USER, "作業の指示 " + big)) + (1..6).flatMap { round(it, "f$it.py", big) }
        val r = ContextCompiler.compile(h, keepRounds = 3)
        assertEquals(h.size, r.messages.size)
        assertEquals(h[0].text, r.messages[0].text)
        assertEquals(big, r.messages.last().text)
        assertTrue(r.messages[2].text.length < ContextCompiler.TOOL_KEEP + 200)
        assertTrue(r.afterChars < r.beforeChars * 7 / 10)
    }

    @Test fun olderReadOfSameFileIsDropped() {
        val h = listOf(ChatMessage(Role.USER, "x")) + round(1, "a.py", "old ".repeat(100)) + (2..5).flatMap { round(it, "b$it.py", "y") } + round(6, "a.py", "new")
        val r = ContextCompiler.compile(h, keepRounds = 3)
        assertTrue(r.messages[2].text.startsWith("（同じ呼び出しを後でもう一度"))
        // 省略の文より短い古い結果は、置き換えると長くなるので残す。
        val s = listOf(ChatMessage(Role.USER, "x")) + round(1, "a.py", "old") + (2..5).flatMap { round(it, "b$it.py", "y") } + round(6, "a.py", "new")
        assertEquals("old", ContextCompiler.compile(s, keepRounds = 3).messages[2].text)
    }

    @Test fun pairsStayIntact() {
        val h = listOf(ChatMessage(Role.USER, "x")) + (1..6).flatMap { round(it, "f$it", big) }
        val r = ContextCompiler.compile(h)
        r.messages.forEachIndexed { i, m -> if (m.role == Role.TOOL) assertEquals(r.messages[i - 1].toolCalls.single().id, m.toolCallId) }
    }

    @Test fun longArgumentsAreShortenedButKeepKeys() {
        val s = ContextCompiler.shortArgs("""{"path":"a.py","content":"${"y".repeat(1000)}"}""")
        assertTrue(s, s.contains("\"path\":\"a.py\"") && s.contains("1000 文字"))
    }

    @Test fun shortHistoryIsUntouched() {
        val h = listOf(ChatMessage(Role.USER, "x")) + round(1, "a", big)
        assertEquals(h, ContextCompiler.compile(h).messages)
    }
}

class CompactToolsTest {
    @Test fun descriptionsAreRemovedButShapeIsKept() {
        val schema = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"type":"object","properties":{"path":{"type":"string","description":"long text"}},"required":["path"]}""") as kotlinx.serialization.json.JsonObject
        val t = ContextCompiler.compactTools(listOf(com.androidharness.app.llm.ToolSchema("read_file", "Reads a file. Long guidance...", schema))).single()
        assertEquals("", t.description)
        assertEquals("""{"type":"object","properties":{"path":{"type":"string"}},"required":["path"]}""", t.parametersJson.toString())
    }
}

class CompactToolsParamNamedDescriptionTest {
    @Test fun parameterNamedDescriptionIsKept() {
        val schema = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"type":"object","properties":{"description":{"type":"string","description":"x"}}}""") as kotlinx.serialization.json.JsonObject
        val t = ContextCompiler.compactTools(listOf(com.androidharness.app.llm.ToolSchema("todo", "d", schema))).single()
        org.junit.Assert.assertEquals("""{"type":"object","properties":{"description":{"type":"string"}}}""", t.parametersJson.toString())
    }
}
