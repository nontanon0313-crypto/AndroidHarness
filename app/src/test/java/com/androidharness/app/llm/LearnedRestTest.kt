package com.androidharness.app.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 12/31 利用者「サボってるモデルをなるべく作らないこと」：1 回だけ測った周期では休ませる長さを決めない。 */
class LearnedRestTest {
    private val min = 60_000L

    @Test fun oneMeasurementIsNotUsed() =
        assertNull(ModelCooldown.learnedRest(ModelCooldown.Learned(1032 * min, 3251 * min, 1), 0))

    @Test fun noLearnedIsNotUsed() = assertNull(ModelCooldown.learnedRest(null, 0))

    @Test fun twoMeasurementsUseTheMiddleMinusElapsed() =
        assertEquals(50 * min, ModelCooldown.learnedRest(ModelCooldown.Learned(40 * min, 80 * min, 2), 10 * min))

    @Test fun atLeastOneMinute() =
        assertEquals(min, ModelCooldown.learnedRest(ModelCooldown.Learned(10 * min, 20 * min, 3), 60 * min))
}

class GeminiForeignSignatureTest {
    private val day = 24 * 60 * 60_000L

    @Test fun longBenchedGeminiIsReleasedOnce() {
        val now = 1_798_000_000_000L
        val until = mapOf("g|gemini-3.7-flash" to now + 29 * day, "g|gemma-4-31b-it" to now + 20 * day,
            "o|kilo-auto/free" to now + 29 * day, "g|gemini-3.5-flash" to now + 60_000L)
        assertEquals(setOf("g|gemini-3.7-flash", "g|gemma-4-31b-it"), ModelCooldown.releasable(until, now).toSet())
    }

    @Test fun foreignToolCallGetsSkipSignatureOnFirstCallOnly() {
        val c = ProviderConfig("g", "Gemini", ProviderType.GEMINI, "https://generativelanguage.googleapis.com/v1beta", "gemini-3-flash-preview")
        val p = GeminiProvider(okhttp3.OkHttpClient(), ProviderFactory.json)
        val msg = com.androidharness.app.core.ChatMessage(com.androidharness.app.core.Role.ASSISTANT, toolCalls = listOf(
            com.androidharness.app.core.ToolCallData("a", "read_file", "{}"), com.androidharness.app.core.ToolCallData("b", "read_file", "{}")))
        val parts = p.serializeMessages(listOf(msg), c).single()["parts"].toString()
        assertEquals(1, Regex("skip_thought_signature_validator").findAll(parts).count())
    }
}

class WrongBenchTest {
    private val h = 60 * 60_000L
    private val now = 1_798_000_000_000L
    @Test fun longBenchIsWrongWhenProbeWorks() = org.junit.Assert.assertTrue(ModelCooldown.wrongBench(now + 700 * h, "直らない失敗：token status is unavailable", now))
    @Test fun dailyResetIsKept() = org.junit.Assert.assertFalse(ModelCooldown.wrongBench(now + 20 * h, "", now))
    @Test fun paidIsKept() = org.junit.Assert.assertFalse(ModelCooldown.wrongBench(now + 700 * h, "直らない失敗：requires more credits", now))
}

class ShortReasonTest {
    @Test fun jsonMessageIsKept() {
        val r = ModelCooldown.shortReason("使えない失敗：HTTP 400: {\n   \"error\": {\n     \"code\": 400,\n     \"message\": \"Requests ending with a model turn are not supported\"")
        assertEquals("使えない失敗：HTTP 400：Requests ending with a model turn are not supported", r)
    }
    @Test fun plainIsFlattened() = assertEquals("上限 a b", ModelCooldown.shortReason("上限\n a\tb"))
}
