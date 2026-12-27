package com.androidharness.app.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallDecisionTest {
    private fun d(files: List<String>?, msgs: List<String> = emptyList(), running: Int = 10, waited: Long = 0) =
        CiBuildResultTool.installDecision(files, msgs, running, waited)

    @Test fun `テストと説明書だけの違いなら入れない`() {
        assertFalse(d(listOf("app/src/test/java/A.kt", "docs/autonomy/ROADMAP.md"), running = 0, waited = 10 * 60 * 60_000L).install)
    }

    @Test fun `急ぎの印があればすぐ入れる`() {
        assertTrue(d(listOf("app/src/main/java/X.kt"), listOf("fix: [急ぎ] 止まる不具合")).install)
    }

    @Test fun `データベースの形の変更はすぐ入れる`() {
        assertTrue(d(listOf("app/src/main/java/com/androidharness/app/data/db/Database.kt")).install)
    }

    @Test fun `急がない変更は作業が多いあいだ待つ`() {
        val r = d(listOf("app/src/main/java/X.kt"), running = 10, waited = 60 * 60_000L)
        assertFalse(r.install)
    }

    @Test fun `急がない変更も作業が少なければ入れる`() {
        assertTrue(d(listOf("app/src/main/java/X.kt"), running = 2).install)
    }

    @Test fun `効率化の印があれば1時間で入れる`() {
        val f = listOf("app/src/main/java/X.kt")
        assertFalse(d(f, listOf("fix: [効率] 枠が空く"), waited = 59 * 60_000L).install)
        assertTrue(d(f, listOf("fix: [効率] 枠が空く"), waited = 60 * 60_000L).install)
        assertFalse(d(f, listOf("fix: ふつう"), waited = 60 * 60_000L).install)
    }

    @Test fun `急がない変更も3時間たてば入れる`() {
        assertTrue(d(listOf("app/src/main/java/X.kt"), running = 15, waited = CiBuildResultTool.BATCH_MAX_WAIT_MS).install)
    }

    @Test fun `差分を確かめられないときは従来どおり入れる`() {
        assertEquals(true, d(null).install)
    }
}
