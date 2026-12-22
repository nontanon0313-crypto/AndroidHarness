package com.androidharness.app.agent

import com.androidharness.app.tools.ToolResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuardEventsTest {
    @Test fun classify() {
        assertEquals("TMP", GuardEvents.classify(ToolResult(false, "x", guard = "TMP")))
        assertEquals("SHELL_POLICY", GuardEvents.classify(ToolResult(false, "Blocked: fork bomb is never allowed.")))
        assertNull(GuardEvents.classify(ToolResult(false, "No such file")))
        assertNull(GuardEvents.classify(ToolResult(true, "Blocked: but ok")))
    }

    @Test fun reasonKeyDropsPathsAndNumbers() {
        assertEquals(GuardEvents.reasonKey("別の作業（会話 1a2b3c4d）が src/a.py を編集中です。"),
            GuardEvents.reasonKey("別の作業（会話 9f8e7d6c）が tests/b/c.py を編集中です。"))
    }
}
