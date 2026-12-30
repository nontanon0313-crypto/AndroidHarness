package com.androidharness.app.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfPatchToolTest {
    @Test fun lineCountIgnoresTrailingNewline() {
        assertEquals(0, SelfPatchTool.lineCount(null))
        assertEquals(2, SelfPatchTool.lineCount("a\nb\n"))
        assertEquals(2, SelfPatchTool.lineCount("a\nb"))
    }

    @Test fun mismatchFindsHiddenRewrite() {
        val ch = listOf(SelfPatchRules.FileChange("x.kt", 1, 0), SelfPatchRules.FileChange("new.kt", 2, 0))
        val base = mapOf("x.kt" to "a\nb\n", "new.kt" to null)
        assertEquals(emptyList<String>(), SelfPatchTool.mismatched(ch, base, mapOf("x.kt" to "a\nb\nc\n", "new.kt" to "1\n2\n")))
        assertEquals(listOf("x.kt"), SelfPatchTool.mismatched(ch, base, mapOf("x.kt" to "a\nb\nc\nd\ne\n", "new.kt" to "1\n2\n")))
    }

    @Test fun baseTextsStripsTopFolder() {
        val bytes = java.io.ByteArrayOutputStream().also { o ->
            java.util.zip.ZipOutputStream(o).use { z ->
                z.putNextEntry(java.util.zip.ZipEntry("o-r-sha/")); z.closeEntry()
                z.putNextEntry(java.util.zip.ZipEntry("o-r-sha/app/x.kt")); z.write("hi\n".toByteArray()); z.closeEntry()
            }
        }.toByteArray()
        val got = SelfPatchTool.baseTexts(bytes.inputStream(), setOf("app/x.kt", "gone.kt"))
        assertEquals("hi\n", got["app/x.kt"]); assertEquals(null, got["gone.kt"])
    }

    @Test fun nudgesOnceOnlyForSelfTasksWithoutProposal() {
        val sp = "x\n- 目的: [自分の直し] 確認の不合格を減らす\n"
        assertTrue(SelfPatchTool.needsNudge(sp, listOf("ok"), 0))
        assertFalse(SelfPatchTool.needsNudge(sp, listOf("SELF_PATCH 断った：…"), 0))
        assertFalse(SelfPatchTool.needsNudge(sp, emptyList(), 1))
        assertFalse(SelfPatchTool.needsNudge("- 目的: 別の作業", emptyList(), 0))
    }
}
