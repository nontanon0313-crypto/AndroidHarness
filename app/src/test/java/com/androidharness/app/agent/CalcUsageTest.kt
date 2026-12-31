package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalcUsageTest {
    @Test fun pythonArithmeticIsCalc() {
        assertEquals("python", CalcUsage.kind("python3 -c \"print(12*3)\""))
        assertEquals("python", CalcUsage.kind("python3 -c 'print(sum([1,2,3])/3)'"))
        assertEquals("python", CalcUsage.kind("cd x && python -c \"print(round(7 / 3, 2))\""))
    }

    @Test fun pythonNonArithmeticIsNotCalc() {
        assertNull(CalcUsage.kind("python3 -c \"print(repr(open('a').read()[:400]))\""))
        assertNull(CalcUsage.kind("python3 -c 'import json; json.load(open(\"x.json\"))'"))
        assertNull(CalcUsage.kind("python3 tests/test_a.py"))
    }

    @Test fun otherCalculators() {
        assertEquals("bc", CalcUsage.kind("echo '3.5*2' | bc -l"))
        assertEquals("expr", CalcUsage.kind("expr 4 + 5"))
        assertEquals("awk", CalcUsage.kind("awk 'BEGIN{print 10/4}'"))
        assertEquals("shell", CalcUsage.kind("echo $((60*24))"))
    }

    @Test fun ordinaryCommandsAreNotCalc() {
        assertNull(CalcUsage.kind("ls -la"))
        assertNull(CalcUsage.kind("grep -n abc file.txt | head -20"))
        assertNull(CalcUsage.kind("git log --oneline -3"))
        assertNull(CalcUsage.kind(""))
    }
    @Test fun hintOncePerTask() {
        org.junit.Assert.assertNotNull(CalcUsage.hintFor("t-hint", "python3 -c \"print(625/855*100)\""))
        org.junit.Assert.assertNull(CalcUsage.hintFor("t-hint", "python3 -c \"print(1+2)\""))
        org.junit.Assert.assertNull(CalcUsage.hintFor("t-hint2", "ls -la"))
    }
}
