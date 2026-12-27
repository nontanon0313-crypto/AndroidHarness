package com.androidharness.app.automation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class CodeVolumeTest {
    private fun m(tool: String, args: String) = CodeVolume.measure(tool, Json.parseToJsonElement(args).jsonObject)

    @Test fun `書き込みの種類ごとに行数を数える`() {
        assertEquals(3 to mapOf("a.py" to (3 to true)), m("write_file", """{"path":"a.py","content":"x\ny\nz\n"}"""))
        assertEquals(2 to mapOf("a.py" to (1 to false)), m("edit_file", """{"path":"a.py","old_string":"x","new_string":"x\ny"}"""))
        assertEquals(3 to mapOf("b.py" to (2 to false)), m("multi_edit", """{"path":"b.py","edits":[{"old_string":"a","new_string":"a\nb"},{"old_string":"c","new_string":"d"}]}"""))
        val p = m("apply_patch", """{"patch":"--- a/c.py\n+++ b/c.py\n@@ -1,2 +1,3 @@\n x\n-y\n+y2\n+z\n"}""")
        assertEquals(2, p.first); assertEquals(1, p.second["c.py"]!!.first)
        assertEquals(0 to emptyMap<String, Pair<Int, Boolean>>(), m("read_file", """{"path":"a.py"}"""))
    }
}
