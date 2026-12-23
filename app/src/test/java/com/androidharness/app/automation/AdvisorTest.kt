package com.androidharness.app.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvisorTest {
    @Test fun controlGroupIsAboutOneInFourAndStable() {
        val ids = (1..4000).map { "auto-%08x".format(it * 2654435761L and 0xffffffffL) }
        val share = ids.count { Advisor.control(it) } / ids.size.toDouble()
        assertTrue("share=$share", share in 0.2..0.3)
        assertEquals(Advisor.control("auto-abc"), Advisor.control("auto-abc"))
    }
}
