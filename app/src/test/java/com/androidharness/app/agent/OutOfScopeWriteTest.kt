package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 作業の指示に名前の無いファイルへの書き込みの見分け方と、数える種類を確かめる。 */
class OutOfScopeWriteTest {
    private val scope = "題名：World 出力の検証。目的：world.py の出力を直す。確認：tests/test_world.py が通る"

    @Test fun nameInPromptIsInScope() {
        assertTrue(OutOfScopeWrite.inScope("/workspace/world.py", scope))
        assertTrue(OutOfScopeWrite.inScope("tests/TEST_WORLD.py", scope))
        assertFalse(OutOfScopeWrite.inScope("utils/common.py", scope))
    }

    @Test fun keysSplitWriteEditAndTask() {
        assertEquals(listOf(OutOfScopeWrite.SCOPE_WRITE), OutOfScopeWrite.keys("t1", "write_file", "world.py", scope))
        assertEquals(
            listOf(OutOfScopeWrite.SCOPE_WRITE, OutOfScopeWrite.SCOPE_EDIT_OUTSIDE, OutOfScopeWrite.SCOPE_OUTSIDE_TASK),
            OutOfScopeWrite.keys("t1", "edit_file", "lib/common.py", scope),
        )
        assertEquals(
            listOf(OutOfScopeWrite.SCOPE_WRITE, OutOfScopeWrite.SCOPE_WRITE_OUTSIDE, OutOfScopeWrite.SCOPE_OUTSIDE_TEST),
            OutOfScopeWrite.keys("t1", "write_file", "tests/test_extra.py", scope),
        )
    }

    @Test fun scratchOtherToolsAndNoTextAreSeparate() {
        assertEquals(emptyList<String>(), OutOfScopeWrite.keys("t2", "write_file", ".harness-scratch/a.txt", scope))
        assertEquals(emptyList<String>(), OutOfScopeWrite.keys("t2", "read_file", "x.py", scope))
        assertEquals(listOf(OutOfScopeWrite.SCOPE_NO_TEXT), OutOfScopeWrite.keys("t2", "write_file", "x.py", " "))
    }
}
