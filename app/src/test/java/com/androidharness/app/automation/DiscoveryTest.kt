package com.androidharness.app.automation

import com.androidharness.app.data.db.TaskMetaEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryTest {
    @Test fun fingerprintIgnoresNumbersAndPunctuation() {
        assertEquals(Discovery.fingerprint("T30A ledger の作業：合計を書く"), Discovery.fingerprint("T31A ledger の作業、合計を書く"))
    }

    @Test fun priorityPrefersValuableCheapUnderGoal() {
        val good = TaskMetaEntity("a", "TASK", "DISCOVERY", 0.9, 0.6, 0.2, 0.1, null, 0)
        val poor = TaskMetaEntity("b", "TASK", "DISCOVERY", 0.3, 0.2, 0.8, 0.6, null, 0)
        assertTrue(Discovery.score(good, true) > Discovery.score(poor, true))
        assertTrue(Discovery.score(good, true) > Discovery.score(good, false))
        assertEquals(0.5, Discovery.score(null, false), 1e-9)
    }

    @Test fun causeGroupsSameFailure() {
        val a = "タスク「World クラスとシミュレーションループ実装」: 回復できない停止: output_loop_aborted"
        val b = "タスク「感情状態データクラスの実装」: 回復できない停止: output_loop_aborted"
        val f = SelfDiagnosisCause.of(a)
        assertEquals(f, SelfDiagnosisCause.of(b))
        assertEquals("output_loop_aborted", f)
    }
}
