package com.androidharness.app.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryGateTest {
    @Test fun `20パーセント以下で充電していなければ止め、充電が始まるまで止めたまま`() {
        assertTrue(BatteryGate.decide(false, 20, false))
        assertFalse(BatteryGate.decide(false, 21, false))
        assertTrue(BatteryGate.decide(true, 23, false))   // 止めた後は少し上がっても止めたまま
        assertFalse(BatteryGate.decide(true, 15, true))   // 充電が始まったら再開
        assertFalse(BatteryGate.decide(false, 5, true))
    }
    @Test fun `電池で止めた中断は一時的な止まりとして回数を返す`() {
        assertTrue(TransientRefund.isTransient(BatteryGate.PAUSE_REASON))
    }
}
