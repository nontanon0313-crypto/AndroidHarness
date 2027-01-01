package com.androidharness.app.data

import com.androidharness.app.data.db.OversizedRowHealer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 01/01：CursorWindow の失敗を見分け、待って続ける分岐へ回す印の試験。 */
class OversizedRowHealerTest {
    @Test fun detectsCursorWindowErrorInCauseChain() {
        val e = RuntimeException("wrapped", IllegalStateException("Couldn't read row 519, col 0 from CursorWindow.  Make sure the Cursor is initialized"))
        assertTrue(OversizedRowHealer.isOversizedRowError(e))
        assertFalse(OversizedRowHealer.isOversizedRowError(RuntimeException("timeout")))
    }

    @Test fun reasonTextRoutesToResume() {
        assertTrue(OversizedRowHealer.isOversizedRowText("${OversizedRowHealer.MARK}（場所 X.y:1・切った欄 なし）"))
        assertTrue(OversizedRowHealer.isOversizedRowText("Couldn't read row 0, col 0 from CursorWindow"))
        assertFalse(OversizedRowHealer.isOversizedRowText("HTTP 400"))
    }
}
