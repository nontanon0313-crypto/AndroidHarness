package com.androidharness.app.agent

import com.androidharness.app.core.ToolCallData
import com.androidharness.app.tools.ToolResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunStepsTest {
    private val known: (String) -> Boolean = { it in setOf("read_file", "shell", "write_file") }

    @Test fun omittedNeedsMeansPreviousStep() {
        val s = RunSteps.parse("""{"steps":[{"id":"a","tool":"read_file","args":"{\"path\":\"x\"}"},{"id":"b","tool":"shell","args":{"command":"ls"}},{"id":"c","tool":"read_file","args":"{}","needs":[]}]}""", known).getOrThrow()
        assertEquals(emptyList<String>(), s[0].needs)
        assertEquals(listOf("a"), s[1].needs)
        assertEquals(emptyList<String>(), s[2].needs)
        assertEquals("""{"command":"ls"}""", s[1].argsJson)
    }

    @Test fun rejectsUnknownDeniedAndForwardNeeds() {
        assertTrue(RunSteps.parse("""{"steps":[{"id":"a","tool":"nope","args":"{}"}]}""", known).isFailure)
        assertTrue(RunSteps.parse("""{"steps":[{"id":"a","tool":"task","args":"{}"}]}""", { true }).isFailure)
        assertTrue(RunSteps.parse("""{"steps":[{"id":"a","tool":"shell","args":"{}","needs":["b"]},{"id":"b","tool":"shell","args":"{}"}]}""", known).isFailure)
    }

    @Test fun failureSkipsOnlyDependents() = runBlocking {
        val steps = RunSteps.parse("""{"steps":[{"id":"a","tool":"shell","args":"{}"},{"id":"b","tool":"shell","args":"{}"},{"id":"c","tool":"read_file","args":"{}","needs":[]}]}""", known).getOrThrow()
        val ran = mutableListOf<String>()
        val r = RunSteps.run("call1", steps, { it.name == "read_file" }, { false }) { c: ToolCallData ->
            ran += c.id
            if (c.id == "call1.a") ToolResult(true, "boom\nexit code: 1") else ToolResult(true, "fine")
        }
        assertFalse(r.ok)
        assertEquals(listOf("call1.a", "call1.c"), ran)
        assertTrue(r.output.startsWith("run_steps: 1/3 ok, failed a, skipped b"))
    }

    @Test fun expectTextMustAppear() {
        val s = RunSteps.Step("a", "shell", "{}", emptyList(), "BUILD SUCCESSFUL")
        assertFalse(RunSteps.succeeded(s, ToolResult(true, "exit code: 0")))
        assertTrue(RunSteps.succeeded(s, ToolResult(true, "BUILD SUCCESSFUL\nexit code: 0")))
    }
}
