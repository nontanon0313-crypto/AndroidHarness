package com.androidharness.app.llm

import org.junit.Assert.assertTrue
import org.junit.Test

/** 12/30：休み中にまた途切れても、休みを縮めない（長い休みの途中で 5 分に戻さない）。 */
class CoolWhileCoolingTest {
    @Test fun failureWhileCoolingDoesNotShortenLongCool() {
        val p = "test-cool-while"; val m = "m-${System.nanoTime()}"
        ModelCooldown.cool(p, m, 60 * 60_000L)
        val end = ModelCooldown.cooling().entries.first { it.key.contains(m) }.value
        ModelCooldown.cool(p, m, 5 * 60_000L)
        val after = ModelCooldown.cooling().entries.first { it.key.contains(m) }.value
        assertTrue(after >= end)
        assertTrue(ModelCooldown.isCooling(p, m))
    }
}
