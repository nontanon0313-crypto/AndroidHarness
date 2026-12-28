package com.androidharness.app.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransientRefundTest {
    @Test fun transientStopsAreRefunded() {
        assertTrue(TransientRefund.isTransient("This model is currently experiencing high demand. Please try again later."))
        assertTrue(TransientRefund.isTransient("実行用アプリが応答しません（stat tasks/goal-rsi/harness.json）"))
        assertTrue(TransientRefund.isTransient("Software caused connection abort"))
        assertTrue(TransientRefund.isTransient("stream was reset: CANCEL"))
        assertTrue(TransientRefund.isTransient("Read error: ssl=0x7b2a: Failure in SSL library, usually a protocol error"))
        assertTrue(TransientRefund.isTransient("Nvidia: Unable to resolve host \"integrate.api.nvidia.com\": No address associated with hostname"))
        assertTrue(TransientRefund.isTransient("Model hit the token limit before producing output."))
        assertTrue(TransientRefund.isTransient("Stream stalled - no data received for 90s (timed out)"))
        assertTrue(TransientRefund.isTransient("Model stopped after reasoning without producing an answer."))
    }

    @Test fun contentStopsAreNotRefunded() {
        assertFalse(TransientRefund.isTransient("output_loop_aborted"))
        assertFalse(TransientRefund.isTransient("repeated_status_answer_suppressed"))
        assertFalse(TransientRefund.isTransient(TaskBudget.TOKEN_LIMIT))
        assertFalse(TransientRefund.isTransient("tool call validation failed"))
        assertFalse(TransientRefund.isTransient("HTTP 400 bad request"))
    }
}
