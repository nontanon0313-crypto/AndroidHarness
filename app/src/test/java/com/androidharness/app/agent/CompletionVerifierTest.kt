package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** T2-1 / T2-2: 完了条件をプログラムで確かめる検証仕様のテスト。 */
class CompletionVerifierTest {

    private fun reader(files: Map<String, String>): (String) -> String? = { files[it] }

    private val lineSpec =
        """{"checks":[{"type":"file_line_equals","path":"resume_check.txt","line":1,"text":"RESUME-OK"}]}"""

    @Test
    fun freeTextIsNotASpec() {
        assertNull(CompletionVerifier.parse("cat resume_check.txt で1行目を確認する。"))
        assertNull(CompletionVerifier.parse(null))
        assertNull(CompletionVerifier.parse("   "))
    }

    @Test
    fun wrongTypedValuesAreStillReadable() {
        // E-1h-4：作業探しの確認に数の text や文字の line が入っても読める（以前は null で「検証仕様がない」失敗）。
        val spec = CompletionVerifier.parse("""{"checks":[{"type":"command","command":"python3 a.py","text":0},{"type":"file_line_equals","path":"a.txt","line":"2","text":"x"}]}""")
        assertNotNull(spec)
        assertEquals("0", spec!!.checks[0].text)
        assertEquals(2, spec.checks[1].line)
    }

    @Test
    fun brokenOrEmptyJsonIsNotASpec() {
        assertNull(CompletionVerifier.parse("""{"checks":[]}"""))
        assertNull(CompletionVerifier.parse("""{"checks":[{"type":"file_exists"}"""))
    }

    @Test
    fun lineEqualsPassesOnExactFirstLine() {
        val spec = assertNotNullSpec(lineSpec)
        val r = CompletionVerifier.verify(spec, reader(mapOf("resume_check.txt" to "RESUME-OK\n")))
        assertTrue(r.summary(), r.passed)
    }

    @Test
    fun lineEqualsIgnoresTrailingWhitespaceAndCrLf() {
        val spec = assertNotNullSpec(lineSpec)
        assertTrue(CompletionVerifier.verify(spec, reader(mapOf("resume_check.txt" to "RESUME-OK  \r\nnext"))).passed)
    }

    @Test
    fun lineEqualsFailsOnDifferentContent() {
        val spec = assertNotNullSpec(lineSpec)
        val r = CompletionVerifier.verify(spec, reader(mapOf("resume_check.txt" to "resume-ok\n")))
        assertFalse(r.passed)
        assertTrue(r.summary(), r.summary().contains("不合格"))
    }

    @Test
    fun missingFileFails() {
        val spec = assertNotNullSpec(lineSpec)
        val r = CompletionVerifier.verify(spec, reader(emptyMap()))
        assertFalse(r.passed)
        assertTrue(r.summary(), r.summary().contains("ファイルがありません"))
    }

    @Test
    fun allChecksMustPass() {
        val spec = assertNotNullSpec(
            """{"checks":[{"type":"file_exists","path":"a.txt"},{"type":"file_contains","path":"b.txt","text":"done"}]}""")
        assertTrue(CompletionVerifier.verify(spec, reader(mapOf("a.txt" to "", "b.txt" to "all done"))).passed)
        val partial = CompletionVerifier.verify(spec, reader(mapOf("a.txt" to "")))
        assertFalse(partial.passed)
        assertEquals(2, partial.details.size)
    }

    @Test
    fun unknownTypeAndMissingFieldsFail() {
        val unknown = assertNotNullSpec("""{"checks":[{"type":"command","path":"x"}]}""")
        assertFalse(CompletionVerifier.verify(unknown, reader(mapOf("x" to "y"))).passed)
        val noText = assertNotNullSpec("""{"checks":[{"type":"file_contains","path":"x"}]}""")
        assertFalse(CompletionVerifier.verify(noText, reader(mapOf("x" to "y"))).passed)
        val noLine = assertNotNullSpec("""{"checks":[{"type":"file_line_equals","path":"x","text":"y"}]}""")
        assertFalse(CompletionVerifier.verify(noLine, reader(mapOf("x" to "y"))).passed)
    }

    @Test
    fun readerExceptionCountsAsMissingFile() {
        val spec = assertNotNullSpec("""{"checks":[{"type":"file_exists","path":"../escape"}]}""")
        assertFalse(CompletionVerifier.verify(spec) { throw IllegalArgumentException("escape") }.passed)
    }

    @Test
    fun describeListsEveryCheck() {
        val spec = assertNotNullSpec(lineSpec)
        assertEquals("- resume_check.txt の 1 行目が「RESUME-OK」と一致する", CompletionVerifier.describe(spec))
    }

    private fun assertNotNullSpec(raw: String): TaskVerificationSpec =
        CompletionVerifier.parse(raw).also { assertNotNull(raw, it) }!!

    // --- T2-4: コマンドの確認 ---

    private fun cmdSpec(command: String, text: String? = null) = TaskVerificationSpec(
        checks = listOf(TaskVerificationCheck(type = "command", command = command, text = text)),
    )

    @Test
    fun コマンドが成功し出力に語を含めば合格() = kotlinx.coroutines.runBlocking {
        val r = CompletionVerifier.verifyWithCommands(cmdSpec("python3 check.py", "MISMATCH=0"), { null }) {
            VerificationCommandRun(true, "exit code: 0\nstdout (JSON string): \"MISMATCH=0\"")
        }
        org.junit.Assert.assertTrue(r.summary(), r.passed)
    }

    @Test
    fun コマンドの失敗や出力の不一致は不合格() = kotlinx.coroutines.runBlocking {
        val failed = CompletionVerifier.verifyWithCommands(cmdSpec("python3 check.py"), { null }) {
            VerificationCommandRun(false, "exit code: 1")
        }
        org.junit.Assert.assertFalse(failed.passed)
        org.junit.Assert.assertTrue(failed.summary().contains("コマンドが失敗しました"))
        val mismatch = CompletionVerifier.verifyWithCommands(cmdSpec("python3 check.py", "MISMATCH=0"), { null }) {
            VerificationCommandRun(true, "MISMATCH=17")
        }
        org.junit.Assert.assertFalse(mismatch.passed)
        org.junit.Assert.assertTrue(mismatch.summary().contains("出力に「MISMATCH=0」を含みません"))
    }

    @Test
    fun 実行用アプリの場所の直書きには案内を付ける() = kotlinx.coroutines.runBlocking {
        val r = CompletionVerifier.verifyWithCommands(cmdSpec("bash run.sh"), { null }) {
            VerificationCommandRun(false, "exit code: 1\nstderr: error: unable to open file \"/data/user/0/com.androidharness.executor/files/linux/bin/python3\"")
        }
        org.junit.Assert.assertFalse(r.passed)
        org.junit.Assert.assertTrue(r.summary(), r.summary().contains("コマンド名で呼び"))
        org.junit.Assert.assertEquals("", CompletionVerifier.executorPathHint("exit code: 1"))
    }

    @Test
    fun 失敗した試験の要点が末尾に無ければ前に付ける() = kotlinx.coroutines.runBlocking {
        val noise = (1..20).joinToString("\n") { "EventBus handler error: event='emotion_changed' handler='faulty_subscriber' RuntimeError: boom" }
        val out = "exit code: 1\ntest_a (test_x.T) ... ok\ntest_b (test_x.T) ... ERROR\n" +
            "======================================================================\nERROR: test_b (test_x.T)\n" +
            "Traceback (most recent call last):\n  File \"tests/test_x.py\", line 9, in test_b\nKeyError: 'mood'\n" +
            "Ran 2 tests in 0.010s\n\nFAILED (errors=1)\n" + noise + "\nResult: {'for': 4}"
        val r = CompletionVerifier.verifyWithCommands(cmdSpec("python3 -m unittest discover -v 2>&1", "OK"), { null }) {
            VerificationCommandRun(false, out)
        }
        org.junit.Assert.assertFalse(r.passed)
        val s = r.summary()
        org.junit.Assert.assertTrue(s, s.contains("要点: ERROR: test_b (test_x.T) / KeyError: 'mood' / Ran 2 tests in 0.010s / FAILED (errors=1) / 末尾: "))
        org.junit.Assert.assertTrue(s, s.endsWith("Result: {'for': 4}）"))
        org.junit.Assert.assertEquals("", CompletionVerifier.failureKeyLines("exit code: 1\nFAILED (errors=1)", "exit code: 1\nFAILED (errors=1)"))
        org.junit.Assert.assertEquals("", CompletionVerifier.failureKeyLines("exit code: 1\nnothing here", ""))
    }

    @Test
    fun 前の確認が不合格なら残りのコマンドは頼まない() = kotlinx.coroutines.runBlocking {
        var calls = 0
        val spec = TaskVerificationSpec(checks = listOf(
            TaskVerificationCheck(type = "command", command = "python3 a.py"),
            TaskVerificationCheck(type = "file_exists", path = "missing.txt"),
            TaskVerificationCheck(type = "command", command = "python3 b.py"),
        ))
        val r = CompletionVerifier.verifyWithCommands(spec, { null }) { calls++; VerificationCommandRun(true, "ok") }
        org.junit.Assert.assertFalse(r.passed)
        org.junit.Assert.assertEquals(0, calls)
        org.junit.Assert.assertEquals(2, r.details.count { CompletionVerifier.SKIPPED_COMMAND in it })
        val two = TaskVerificationSpec(checks = listOf(
            TaskVerificationCheck(type = "command", command = "python3 a.py"),
            TaskVerificationCheck(type = "command", command = "python3 b.py"),
        ))
        calls = 0
        val r2 = CompletionVerifier.verifyWithCommands(two, { null }) { calls++; VerificationCommandRun(false, "exit code: 1") }
        org.junit.Assert.assertFalse(r2.passed)
        org.junit.Assert.assertEquals(1, calls)
        calls = 0
        org.junit.Assert.assertTrue(CompletionVerifier.verifyWithCommands(two, { null }) { calls++; VerificationCommandRun(true, "ok") }.passed)
        org.junit.Assert.assertEquals(2, calls)
    }

    @Test
    fun 実行環境がなければコマンドの確認は不合格() = kotlinx.coroutines.runBlocking {
        org.junit.Assert.assertFalse(CompletionVerifier.verifyWithCommands(cmdSpec("true"), { null }, null).passed)
        org.junit.Assert.assertFalse(CompletionVerifier.verify(cmdSpec("true")) { null }.passed)
    }

    @Test
    fun コマンドの確認をJSONから読める() {
        val spec = CompletionVerifier.parse("""{"checks":[{"type":"command","command":"python3 -c 'print(1)'","text":"1"}]}""")
        org.junit.Assert.assertEquals("python3 -c 'print(1)'", spec!!.checks[0].command)
        org.junit.Assert.assertEquals("", spec.checks[0].path)
        org.junit.Assert.assertTrue(CompletionVerifier.describe(spec).contains("が成功する（出力に「1」を含む）"))
    }

    @Test
    fun missingFileHintNamesSameNameElsewhere() {
        val spec = CompletionVerifier.parse(
            """{"checks":[{"type":"file_exists","path":"world/perception.py"},{"type":"file_exists","path":"tasks/a.md"},{"type":"file_exists","path":"ok.txt"}]}""",
        )!!
        val raw = CompletionVerifier.verify(spec, reader(mapOf("ok.txt" to "x")))
        val (hinted, counts) = CompletionVerifier.addMissingFileHints(raw, spec) { name ->
            if (name == "perception.py") listOf("src/world/perception.py") else emptyList()
        }
        assertFalse(hinted.passed)
        assertTrue(hinted.details[0].contains("src/world/perception.py"))
        assertTrue(hinted.details[0].contains("ファイルがありません"))
        assertEquals("不合格: tasks/a.md（ファイルがありません）", hinted.details[1])
        assertEquals("合格: ok.txt", hinted.details[2])
        assertEquals(1 to 1, counts)
    }

    @Test
    fun moduleMissingHintNamesWhereTheModuleIs() {
        val spec = CompletionVerifier.parse("""{"checks":[{"type":"command","command":"python3 -c 'import run_log'"}]}""")!!
        val raw = TaskVerificationResult(false, listOf("不合格: コマンド「python3 -c 'import run_log'」（ModuleNotFoundError: No module named 'run_log'）"))
        val (hinted, counts) = CompletionVerifier.addMissingFileHints(raw, spec) { name ->
            if (name == "run_log.py") listOf("self/run_log.py") else emptyList()
        }
        assertTrue(hinted.details[0].contains("self/run_log.py"))
        assertEquals(0 to 0, counts)
    }

    @Test
    fun fileExistsPassesForExistingDirectory() {
        val spec = assertNotNullSpec(
            """{"checks":[{"type":"file_exists","path":"memory"},{"type":"file_exists","path":"tests"},{"type":"file_contains","path":"memory","text":"x"}]}"""
        )
        val dirs = setOf("memory")
        val r = CompletionVerifier.verifyWithDirs(spec, reader(emptyMap())) { it in dirs }
        assertFalse(r.passed)
        assertEquals("合格: memory", r.details[0])
        assertEquals("不合格: tests（ファイルがありません）", r.details[1])
        assertTrue(r.details[2].contains("フォルダです"))
        assertEquals(1, CompletionVerifier.dirExistsPasses(spec) { it in dirs })
        // 既定（フォルダを見ない）は従来どおり不合格。
        assertEquals("不合格: memory（ファイルがありません）", CompletionVerifier.verify(spec, reader(emptyMap())).details[0])
    }
}
