package com.androidharness.app.agent

import com.androidharness.app.data.db.WorkTaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskFilesTest {
    private fun t(title: String, v: String?) = WorkTaskEntity(id = "x", title = title, verificationMethod = v, progressState = "未着手", createdAt = 0, updatedAt = 0)

    @Test fun outputsFromChecksAndTitle() {
        val a = t("World.step の実装", """{"checks":[{"type":"file_contains","path":"world/engine.py","text":"def step"},{"type":"command","command":"python3 -m unittest tests/test_engine.py"}]}""")
        assertEquals(setOf("engine.py"), TaskFiles.of(a))
        val b = t("engine.py にリセットを追加", null)
        assertTrue(TaskFiles.of(a).any { it in TaskFiles.of(b) })
        assertTrue(TaskFiles.of(t("README を読む", null)).isEmpty())
    }
}
