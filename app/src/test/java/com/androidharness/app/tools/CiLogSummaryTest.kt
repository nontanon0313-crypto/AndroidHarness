package com.androidharness.app.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** T2-5 / B-4: CI のログから失敗の原因の行だけを抜き出す。 */
class CiLogSummaryTest {

    private fun ts(s: String) = "2026-12-11T09:00:00.1234567Z $s"

    @Test
    fun コンパイルエラーと失敗タスクとWhatWentWrongを抜き出す() {
        val log = (List(500) { ts("> Task :app:compileX UP-TO-DATE") } + listOf(
            ts("e: file:///home/runner/work/app/src/main/java/A.kt:12:5 Unresolved reference 'foo'."),
            ts("> Task :app:compileDebugKotlin FAILED"),
            ts("FAILURE: Build failed with an exception."),
            ts("* What went wrong:"),
            ts("Execution failed for task ':app:compileDebugKotlin'."),
            ts("> A failure occurred while executing org.jetbrains.kotlin.compilerRunner.GradleCompilerRunnerWithWorkers\$GradleKotlinCompilerWorkAction"),
            ts("   > Compilation error. See log for more details"),
            ts(""),
            ts("* Try:"),
            ts("##[error]Process completed with exit code 1."),
        )).joinToString("\n")
        val r = CiLogSummary.extract(log)
        assertEquals("e: file:///home/runner/work/app/src/main/java/A.kt:12:5 Unresolved reference 'foo'.", r[0])
        assertTrue(r.contains("> Task :app:compileDebugKotlin FAILED"))
        assertTrue(r.contains("Execution failed for task ':app:compileDebugKotlin'."))
        assertTrue(r.contains("##[error]Process completed with exit code 1."))
        assertTrue(r.none { it.contains("UP-TO-DATE") || it == "* Try:" })
    }

    @Test
    fun 失敗したテストと直後の理由を抜き出す() {
        val log = listOf(
            ts("com.x.FooTest > bar FAILED"),
            ts("    java.lang.AssertionError: expected:<1> but was:<2>"),
            ts("        at org.junit.Assert.fail(Assert.java:89)"),
            ts("BUILD FAILED in 3m"),
        ).joinToString("\n")
        val r = CiLogSummary.extract(log)
        assertEquals("com.x.FooTest > bar FAILED", r[0])
        assertEquals("java.lang.AssertionError: expected:<1> but was:<2>", r[1])
    }

    @Test
    fun 見つからなければ末尾を返し長さを制限する() {
        val log = List(100) { ts("line $it " + "x".repeat(300)) }.joinToString("\n")
        val r = CiLogSummary.extract(log)
        assertEquals(15, r.size)
        assertTrue(r.all { it.length <= CiLogSummary.MAX_LINE_CHARS + 1 })
        assertTrue(r.last().startsWith("line 99"))
    }

    @Test
    fun 色の制御文字と時刻を除く() {
        assertEquals("e: boom", CiLogSummary.clean(ts("\u001B[31me: boom\u001B[0m")))
    }
}
