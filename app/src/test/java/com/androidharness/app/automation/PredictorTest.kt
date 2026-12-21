package com.androidharness.app.automation

import org.junit.Assert.assertEquals
import org.junit.Test

class PredictorTest {
    @Test fun quantiles() {
        val xs = listOf(10.0, 20.0, 30.0, 40.0, 50.0)
        assertEquals(30.0, Predictor.q(xs, 0.5), 1e-9)
        assertEquals(20.0, Predictor.q(xs, 0.25), 1e-9)
        assertEquals(40.0, Predictor.q(xs, 0.75), 1e-9)
    }
}
