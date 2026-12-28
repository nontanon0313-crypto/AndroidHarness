package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MissingFileNudgeTest {
    @Test fun listsOnlyMissingFileChecks() {
        val checks = listOf(
            "file_exists" to "a.py", "file_contains" to "b.md", "file_exists" to "a.py",
            "command" to "python3 c.py", "file_line_equals" to " ", "file_exists" to "dir",
        )
        val have = setOf("b.md", "dir")
        assertEquals(listOf("a.py"), MissingFileNudge.missing(checks) { it in have })
    }

    @Test fun errorsCountAsPresent() {
        assertTrue(MissingFileNudge.missing(listOf("file_exists" to "x")) { error("boom") }.isEmpty())
    }

    @Test fun messageNamesPaths() {
        assertTrue("- tools/x.py" in MissingFileNudge.message(listOf("tools/x.py")))
    }
}
