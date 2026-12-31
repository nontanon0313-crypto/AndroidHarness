package com.androidharness.app.agent

import org.junit.Assert.assertTrue
import org.junit.Test

class LeanModeToolsTest {
    /** 絞った出力の案内（ContextHygiene）が指す道具を、軽量モードのモデルにも渡す。 */
    @Test
    fun leanModeOffersTheToolNamedInTheTruncationNotice() {
        assertTrue("read_tool_output" in LeanMode.CORE_TOOLS)
        assertTrue("calc" in LeanMode.CORE_TOOLS)
    }
}
