package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HandoffTest {
    private fun call(id: String, name: String, args: String) =
        Handoff.Msg("assistant", "", """[{"id":"$id","name":"$name","argumentsJson":${kotlinx.serialization.json.JsonPrimitive(args)}}]""", null, null, false)
    private fun result(id: String, name: String, text: String, err: Boolean = false) = Handoff.Msg("tool", text, "[]", id, name, err)

    @Test fun collectsWrittenReadAndFailedCommands() {
        val out = Handoff.build(listOf(
            call("1", "read_file", """{"path":"a.py"}"""), result("1", "read_file", "x"),
            call("2", "write_file", """{"path":"b.py","content":"y"}"""), result("2", "write_file", "ok"),
            call("3", "shell", """{"command":"python3 -m unittest t.py"}"""),
            result("3", "shell", "exit code: 1 stdout (JSON string): \"Traceback\\nNameError: name 'foo' is not defined\""),
            call("4", "shell", """{"command":"ls"}"""), result("4", "shell", "exit code: 0 stdout: a"),
        ))
        assertTrue(out, out.contains("書き換えたファイル：b.py"))
        assertTrue(out, out.contains("読んだファイル（書き換えていなければ読み直さなくてよい）：a.py"))
        assertTrue(out, out.contains("python3 -m unittest t.py → 終了コード 1：NameError: name 'foo' is not defined"))
        assertTrue(out, !out.contains("・ls"))
    }

    @Test fun laterSuccessClearsEarlierFailureOfSameCommand() {
        val out = Handoff.build(listOf(
            call("1", "shell", """{"command":"make"}"""), result("1", "shell", "exit code: 2 error"),
            call("2", "shell", """{"command":"make"}"""), result("2", "shell", "exit code: 0 ok"),
        ))
        assertEquals("", out)
    }
}
