package com.androidharness.app.agent

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileLocksTest {
    @Test fun anotherSessionCannotWriteSameFile() {
        FileLocks.releaseAll("a"); FileLocks.releaseAll("b")
        assertNull(FileLocks.acquire("p1", listOf("./world.py"), "a", 0))
        assertEquals("a", FileLocks.acquire("p1", listOf("world.py"), "b", 1000))
        assertNull(FileLocks.acquire("p1", listOf("emotion.py"), "b", 1000))
        assertNull(FileLocks.acquire("p2", listOf("world.py"), "b", 1000))
        assertNull(FileLocks.acquire("p1", listOf("world.py"), "b", FileLocks.TTL + 1))
        FileLocks.releaseAll("b")
        assertNull(FileLocks.acquire("p1", listOf("world.py"), "a", FileLocks.TTL + 2))
    }

    @Test fun patchTargets() {
        val args = buildJsonObject { put("patch", JsonPrimitive("*** Begin Patch\n*** Update File: a/b.py\n@@\n*** Add File: c.py\n*** End Patch")) }
        assertEquals(listOf("a/b.py", "c.py"), FileLocks.targets("apply_patch", args))
    }
}
