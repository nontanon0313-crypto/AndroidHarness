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
}
