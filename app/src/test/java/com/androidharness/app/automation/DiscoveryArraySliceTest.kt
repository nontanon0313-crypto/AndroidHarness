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
