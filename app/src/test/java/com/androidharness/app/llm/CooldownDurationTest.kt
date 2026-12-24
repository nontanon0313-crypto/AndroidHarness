package com.androidharness.app.llm

import org.junit.Assert.assertEquals
import org.junit.Test

class CooldownDurationTest {
    private val now = 1_798_000_000_000L // 2026-12-23 ごろ（UTC）
    private val day = 24 * 60 * 60_000L

    @Test fun retryAfterWins() = assertEquals(120_000L, ModelCooldown.durationFor("whatever per day", 120, "", now))

    @Test fun dailyLimitWaitsUntilUtcMidnight() {
        val d = ModelCooldown.durationFor("429 Rate limit exceeded: free-models-per-day", null, "x:free", now)
        assertEquals(0L, (now + d - 60_000L) % day)
    }

    @Test fun geminiDailyWaitsUntilPacificMidnight() {
        val d = ModelCooldown.durationFor("Quota exceeded ... requests per day (RPD)", null, "gemini-3.5-flash", now)
        assertEquals(8 * 3_600_000L, (now + d - 60_000L) % day)
    }

    @Test fun perMinuteIsOneMinute() = assertEquals(60_000L, ModelCooldown.durationFor("Rate limit reached ... requests per minute (RPM)", null, "", now))

    @Test fun explicitRetryTextIsParsed() = assertEquals(90_000L, ModelCooldown.durationFor("please try again in 1.5m", null, "", now))

    @Test fun unknownIsDefault() = assertEquals(ModelCooldown.DEFAULT_MS, ModelCooldown.durationFor("429 too many", null, "", now))

    @Test fun fiveHourWindowIsParsed() = assertEquals(5 * 3_600_000L, ModelCooldown.durationFor("You have reached your 5-hour usage limit", null, "", now))

    @Test fun perFiveHoursIsParsed() = assertEquals(5 * 3_600_000L, ModelCooldown.durationFor("limit: 50 requests per 5 hours", null, "", now))

    @Test fun recoveryCycleIsMeasuredPerModel() {
        ModelCooldown.limited("p", "m-cycle", "429 too many", null)
        Thread.sleep(20)
        ModelCooldown.succeeded("p", "m-cycle")
        val l = ModelCooldown.learnedCycles()["p|m-cycle"]!!
        assertEquals(1, l.n)
        assertEquals(0L, l.loMs)
        assertEquals(true, l.hiMs >= 20)
        assertEquals(false, ModelCooldown.isCooling("p", "m-cycle"))
    }

    @org.junit.Test fun permanentErrors() {
        org.junit.Assert.assertTrue(ModelCooldown.permanent("HTTP 401: {\"error\":{\"message\":\"This token status is unavailable\"}}"))
        org.junit.Assert.assertTrue(ModelCooldown.permanent("OpenRouter: HTTP 402: This request requires more credits, or fewer max_tokens"))
        org.junit.Assert.assertTrue(ModelCooldown.permanent("Gemini: Function call is missing a thought_signature in functionCall parts"))
        org.junit.Assert.assertFalse(ModelCooldown.permanent("HTTP 429: You've hit the rate limit"))
    }
}
