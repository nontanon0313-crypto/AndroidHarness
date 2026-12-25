package com.androidharness.app.llm

import org.junit.Assert.assertEquals
import org.junit.Test

class FallbackDeferTest {
    private val a = FallbackTarget("p1", "loopy")
    private val b = FallbackTarget("p2", "good-1")
    private val c = FallbackTarget("p3", "good-2")

    @Test fun proneModelsGoLastKeepingOrder() {
        assertEquals(listOf(b, c, a), FallbackDefer.order(listOf(a, b, c), setOf("loopy")))
    }

    @Test fun emptySetKeepsOrder() {
        assertEquals(listOf(a, b, c), FallbackDefer.order(listOf(a, b, c), emptySet()))
    }

    @Test fun allProneStillUsable() {
        assertEquals(listOf(a), FallbackDefer.order(listOf(a), setOf("loopy")))
    }
}
