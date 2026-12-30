package com.androidharness.app.automation

import org.junit.Assert.assertEquals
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
}
