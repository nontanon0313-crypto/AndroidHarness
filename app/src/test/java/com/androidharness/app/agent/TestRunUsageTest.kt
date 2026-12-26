package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 試験の命令の見分けと、同じ作業での再実行・長い実行の数え方を確かめる。 */
class TestRunUsageTest {
    @Test fun testCommandsAreDetected() {
        assertTrue(TestRunUsage.isTest("pytest -q"))
        assertTrue(TestRunUsage.isTest("cd proj && python3 -m pytest tests/"))
        assertTrue(TestRunUsage.isTest("python3 -m unittest discover"))
        assertTrue(TestRunUsage.isTest("python3 tests/test_parser.py"))
        assertTrue(TestRunUsage.isTest("python parser_test.py"))
        assertTrue(TestRunUsage.isTest("bash scripts/test_all.sh"))
        assertTrue(TestRunUsage.isTest("./run_test.sh"))
        assertTrue(TestRunUsage.isTest("npm test"))
        assertTrue(TestRunUsage.isTest("npm run test -- --watch=false"))
        assertTrue(TestRunUsage.isTest("node --test"))
        assertTrue(TestRunUsage.isTest("./gradlew testDebugUnitTest"))
    }

    @Test fun ordinaryCommandsAreNotTests() {
        assertFalse(TestRunUsage.isTest("ls -la tests/"))
        assertFalse(TestRunUsage.isTest("cat tests/test_parser.py"))
        assertFalse(TestRunUsage.isTest("python3 main.py"))
        assertFalse(TestRunUsage.isTest("grep -rn pytest ."))
        assertFalse(TestRunUsage.isTest("python3 -c \"print(1+1)\""))
        assertFalse(TestRunUsage.isTest(""))
    }

    @Test fun rerunsAreCountedPerTask() {
        val t = "task-rerun-${System.nanoTime()}"
        assertEquals(listOf(TestRunUsage.TEST_RUN), TestRunUsage.keys(t, "pytest -q", 1_000, true))
        assertEquals(listOf(TestRunUsage.TEST_RUN, TestRunUsage.TEST_RUN_FAIL, TestRunUsage.TEST_RERUN),
            TestRunUsage.keys(t, "pytest -q tests/test_a.py", 1_000, false))
        assertEquals(listOf(TestRunUsage.TEST_RUN, TestRunUsage.TEST_RERUN, TestRunUsage.TEST_RERUN_SAME,
            TestRunUsage.TEST_RERUN_TASK3, TestRunUsage.TEST_RUN_LONG),
            TestRunUsage.keys(t, "pytest   -q", TestRunUsage.LONG_MS, true))
        // 別の作業は 1 回目から数え直す
        assertEquals(listOf(TestRunUsage.TEST_RUN), TestRunUsage.keys("$t-other", "pytest -q", 1_000, true))
        assertEquals(emptyList<String>(), TestRunUsage.keys(t, "ls", 1_000, true))
    }
}
