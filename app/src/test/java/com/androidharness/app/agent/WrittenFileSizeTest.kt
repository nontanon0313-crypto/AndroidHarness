package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Test

/** write_file で書いたファイルの行数の数え方と、400 行・800 行の目安の振り分けを確かめる。 */
class WrittenFileSizeTest {
    @Test fun linesAreCounted() {
        assertEquals(0, WrittenFileSize.lineCount(""))
        assertEquals(1, WrittenFileSize.lineCount("a"))
        assertEquals(1, WrittenFileSize.lineCount("a\n"))
        assertEquals(2, WrittenFileSize.lineCount("a\nb"))
        assertEquals(3, WrittenFileSize.lineCount("a\n\nb\n"))
    }

    @Test fun keysFollowLimits() {
        val small = "x\n".repeat(400)
        val mid = "x\n".repeat(401)
        val big = "x\n".repeat(801)
        assertEquals(listOf(WrittenFileSize.WRITE_FILE), WrittenFileSize.keys(small))
        assertEquals(listOf(WrittenFileSize.WRITE_FILE, WrittenFileSize.WRITE_FILE_OVER_400), WrittenFileSize.keys(mid))
        assertEquals(
            listOf(WrittenFileSize.WRITE_FILE, WrittenFileSize.WRITE_FILE_OVER_400, WrittenFileSize.WRITE_FILE_OVER_800),
            WrittenFileSize.keys(big),
        )
    }
}
