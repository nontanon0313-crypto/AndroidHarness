package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VerifyRepeatTest {
    private val tmp = "合格: a.py / 不合格: コマンド「python3 scripts/export_emotion_csv.py /tmp/emotest 2>&1 && l」（PermissionError: [Errno 13] Permission denied: '/tmp/emotest'）"

    @Test fun brokenCheckStopsAtOnce() { assertNotNull(VerifyRepeat.decide(tmp, 1)) }

    @Test fun programUsingTmpIsFixableByWork() {
        assertNull(VerifyRepeat.decide("不合格: コマンド「python3 run.py」（Permission denied: '/tmp/x'）", 1))
    }

    @Test fun sameFailureTwiceStops() {
        val s = "不合格: コマンド「python3 -m unittest」（FAILED (failures=1)）"
        assertNull(VerifyRepeat.decide(s, 1)); assertNotNull(VerifyRepeat.decide(s, 2))
        assertEquals(VerifyRepeat.fingerprint("x 12 行目"), VerifyRepeat.fingerprint("x 345 行目"))
    }
}
