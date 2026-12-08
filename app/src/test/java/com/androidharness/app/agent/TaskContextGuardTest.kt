package com.androidharness.app.agent

import com.androidharness.app.data.db.WorkTaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** T3-3 / B-6 / B-7: 必読資料の強制とタスク情報の注入。 */
class TaskContextGuardTest {

    private val required = listOf("AGENTS.md", "docs/BUILD_PROCEDURE.md")

    @Test
    fun writeToolsAreBlockedUntilAllRequiredReadsAreDone() {
        val reason = TaskContextGuard.blockReason("shell", toolIsReadOnly = false, required, emptySet())
        assertNotNull(reason)
        assertTrue(reason!!, reason.contains("AGENTS.md") && reason.contains("docs/BUILD_PROCEDURE.md"))
        val partial = TaskContextGuard.blockReason("write_file", false, required, setOf("AGENTS.md"))
        assertNotNull(partial)
        assertTrue(!partial!!.contains("- AGENTS.md"))
        assertNull(TaskContextGuard.blockReason("shell", false, required, setOf("AGENTS.md", "docs/BUILD_PROCEDURE.md")))
    }

    @Test
    fun readOnlyToolsAreNeverBlocked() {
        assertNull(TaskContextGuard.blockReason("read_file", toolIsReadOnly = true, required, emptySet()))
        assertNull(TaskContextGuard.blockReason("grep", toolIsReadOnly = true, required, emptySet()))
    }

    @Test
    fun noRequiredReadsMeansNoBlock() {
        assertNull(TaskContextGuard.blockReason("shell", false, emptyList(), emptySet()))
    }

    @Test
    fun pathVariantsAreNormalized() {
        assertTrue(TaskContextGuard.missingReads(listOf("./AGENTS.md", "docs\\A.md"), setOf("AGENTS.md", "/docs/A.md")).isEmpty())
    }

    @Test
    fun onlySuccessfulReadFileOfARequiredPathCounts() {
        assertEquals("AGENTS.md", TaskContextGuard.readPathIfRequired("read_file", true, "./AGENTS.md", required))
        assertNull(TaskContextGuard.readPathIfRequired("read_file", false, "AGENTS.md", required))
        assertNull(TaskContextGuard.readPathIfRequired("read_file", true, "README.md", required))
        assertNull(TaskContextGuard.readPathIfRequired("shell", true, "AGENTS.md", required))
        assertNull(TaskContextGuard.readPathIfRequired("read_file", true, null, required))
    }

    @Test
    fun specParsesRequiredReads() {
        val spec = CompletionVerifier.parse(
            """{"checks":[{"type":"file_exists","path":"a.txt"}],"requiredReads":["AGENTS.md"]}""")
        assertEquals(listOf("AGENTS.md"), spec!!.requiredReads)
        assertEquals(emptyList<String>(),
            CompletionVerifier.parse("""{"checks":[{"type":"file_exists","path":"a.txt"}]}""")!!.requiredReads)
    }

    @Test
    fun contextBlockCarriesTaskSpecReadsAndPreviousResult() {
        val task = WorkTaskEntity(
            id = "t", title = "資料確認タスク", purpose = "a.txt を作る", completionCondition = "a.txt がある",
            progressState = "中断", createdAt = 0, updatedAt = 0, interruptionReason = "検証失敗: 不合格: a.txt（ファイルがありません）",
        )
        val spec = CompletionVerifier.parse(
            """{"checks":[{"type":"file_exists","path":"a.txt"}],"requiredReads":["AGENTS.md"]}""")
        val block = TaskContextGuard.contextBlock(task, spec)
        listOf("資料確認タスク", "a.txt を作る", "a.txt が存在する", "AGENTS.md", "検証失敗").forEach {
            assertTrue("missing: $it\n$block", block.contains(it))
        }
    }
}
