package com.androidharness.app.automation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelScoutIndentTest {
    @Test fun keptIndentPasses() {
        assertTrue(ModelScout.indentKept(ModelScout.INDENT_SAMPLE))
        assertTrue(ModelScout.indentKept(ModelScout.INDENT_SAMPLE.replace("\n", "\r\n")))
        assertTrue(ModelScout.indentKept("def f(x):\n\tif x:\n\t\treturn 1\n\treturn 0"))
    }

    @Test fun collapsedIndentFails() {
        assertFalse(ModelScout.indentKept("def f(x):\n if x:\n return 1\n return 0"))
        assertFalse(ModelScout.indentKept("def f(x): if x: return 1 return 0"))
    }
}
