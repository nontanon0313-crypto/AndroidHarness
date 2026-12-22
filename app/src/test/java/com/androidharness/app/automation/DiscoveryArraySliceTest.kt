package com.androidharness.app.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiscoveryArraySliceTest {
    @Test fun whole() { assertEquals("""[{"a":1}]""", Discovery.arraySlice("""前置き [{"a":1}] 後""")) }

    @Test fun truncatedKeepsCompleteObjects() {
        assertEquals("""[{"t":"a}b"},{"t":"c"}]""", Discovery.arraySlice("""[{"t":"a}b"},{"t":"c"},{"t":"途中"""))
    }

    @Test fun nothing() { assertNull(Discovery.arraySlice("提案なし")); assertNull(Discovery.arraySlice("""[{"t":"途中""")) }
}

class DiscoveryObjectsTest {
    @org.junit.Test fun salvageReadableObjects() {
        val bad = """[{"title":"a","x":1},{"title":"壊れ "引用" ","x":2},{"title":"c"}]"""
        org.junit.Assert.assertEquals(listOf("\"a\"", "\"c\""), Discovery.objectsOf(bad).map { it["title"].toString() })
    }
}
