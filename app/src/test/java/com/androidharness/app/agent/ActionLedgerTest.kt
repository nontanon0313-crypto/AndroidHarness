package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionLedgerTest {

    @Test
    fun planOnlyRoundsForceActThenKill() {
        val ledger = ActionLedger(maxPlanOnlyRounds = 2, maxPlanOnlyBeforeKill = 3)

        assertEquals(ActionLedger.Intervention.None, ledger.onRoundEnd(true, emptySet(), false))
        val second = ledger.onRoundEnd(true, emptySet(), false)
        assertTrue(second is ActionLedger.Intervention.ForceAct)
        val third = ledger.onRoundEnd(true, emptySet(), false)
        assertTrue(third is ActionLedger.Intervention.KillSession)
    }

    @Test
    fun toolCallResetsPlanOnlyCounter() {
        val ledger = ActionLedger(maxPlanOnlyRounds = 2, maxPlanOnlyBeforeKill = 3)
        ledger.onRoundEnd(true, emptySet(), false)
        ledger.onRoundEnd(true, emptySet(), false)
        val afterTool = ledger.onRoundEnd(true, setOf("shell"), true)
        assertEquals(ActionLedger.Intervention.None, afterTool)
        assertEquals(0, ledger.planOnlyRounds)
    }

    @Test
    fun streamAbortFlagIsStickyUntilCleared() {
        val ledger = ActionLedger()
        ledger.onStreamAbort("hard-cap")
        assertTrue(ledger.streamAbortRequested)
        assertEquals("hard-cap", ledger.streamAbortReason)
        ledger.clearStreamAbort()
        assertTrue(!ledger.streamAbortRequested)
    }
}
