package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OutcomeRecorderTest {
    @Test fun levelsAreSeparated() {
        val spec = TaskVerificationSpec(listOf(TaskVerificationCheck("file_exists", "a.py"), TaskVerificationCheck("command", command = "python3 a.py")))
        val r = TaskVerificationResult(false, listOf("合格: a.py", "不合格: コマンド「python3 a.py」（失敗）"))
        val e = OutcomeRecorder.build("t1", "s1", "m", spec, r, false, 5L)
        assertEquals(true, e.selfReported); assertEquals(true, e.implConfirmed); assertEquals(false, e.verified)
        assertNull(e.purposeConfirmed); assertEquals(1, e.checksPassed); assertEquals(2, e.checksTotal)
        val onlyCmd = OutcomeRecorder.build("t1", null, null, TaskVerificationSpec(listOf(TaskVerificationCheck("command", command = "x"))),
            TaskVerificationResult(true, listOf("合格: x")), false, 6L)
        assertNull(onlyCmd.implConfirmed)
    }
}
