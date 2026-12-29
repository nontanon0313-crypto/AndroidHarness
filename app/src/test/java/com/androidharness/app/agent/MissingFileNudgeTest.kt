package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MissingFileNudgeTest {
    @Test fun listsOnlyMissingFileChecks() {
        val checks = listOf(
            "file_exists" to "a.py", "file_contains" to "b.md", "file_exists" to "a.py",
            "command" to "python3 c.py", "file_line_equals" to " ", "file_exists" to "dir",
        )
        val have = setOf("b.md", "dir")
        assertEquals(listOf("a.py"), MissingFileNudge.missing(checks) { it in have })
    }

    @Test fun errorsCountAsPresent() {
        assertTrue(MissingFileNudge.missing(listOf("file_exists" to "x")) { error("boom") }.isEmpty())
    }

    @Test fun commandFilesFromRunners() {
        assertEquals(listOf("tests/test_x.py"), MissingFileNudge.commandFiles("python3 -m unittest tests/test_x.py"))
        assertEquals(listOf("tests/test_y.py"), MissingFileNudge.commandFiles("python3 -m unittest -v tests.test_y"))
        assertEquals(listOf("run.py", "tools/a.sh"), MissingFileNudge.commandFiles("python3 ./run.py && bash tools/a.sh"))
        assertEquals(listOf("t/test_z.py"), MissingFileNudge.commandFiles("python3 -m pytest -q t/test_z.py::test_a"))
        assertTrue(MissingFileNudge.commandFiles("cd sim && python3 -m unittest test_a.py").isEmpty())
        assertTrue(MissingFileNudge.commandFiles("python3 -m unittest discover -s tests").isEmpty())
        assertTrue(MissingFileNudge.commandFiles("python3 -c \"import x\"").isEmpty())
        assertTrue(MissingFileNudge.commandFiles("python3 /abs/x.py ../y.py").isEmpty())
        assertTrue(MissingFileNudge.commandFiles("python3 -m unittest tests.test_a.TestA").isEmpty())
        assertTrue(MissingFileNudge.commandFiles(null).isEmpty())
    }

    @Test fun messageNamesPaths() {
        assertTrue("- tools/x.py" in MissingFileNudge.message(listOf("tools/x.py")))
    }

    @Test fun unresolvedImportsFindsLocalModulesInOtherFolders() {
        val files = mapOf(
            "tests/test_a.py" to "import os\nimport unittest\nfrom safe_log_reader import read\nfrom ai.log import x\nimport helper\n    import inner_only\n",
            "ai/safe_log_reader.py" to "", "ai/log.py" to "", "tests/helper.py" to "", "sim/inner_only.py" to "", "lib/os.py" to "",
        )
        val exists = { p: String -> p in files || files.keys.any { it.startsWith("$p/") } }
        val find = { n: String -> files.keys.filter { it.substringAfterLast('/') == n } }
        assertEquals(listOf("tests/test_a.py → safe_log_reader（ai/safe_log_reader.py にある）"),
            MissingFileNudge.unresolvedImports("python3 -m unittest tests/test_a.py", files::get, exists, find))
        // python3 x.py はファイルのフォルダから読むので、同じフォルダの helper は出ない。
        assertTrue(MissingFileNudge.unresolvedImports("python3 tests/test_a.py", { "import helper\nimport os" }, exists, find).isEmpty())
        assertTrue(MissingFileNudge.unresolvedImports("cd sim && python3 -m unittest t.py", files::get, exists, find).isEmpty())
    }

    @Test fun unresolvedImportsLooksInsideInlineCode() {
        val files = mapOf("battery_check.py" to "", "ai/token_limit_guard.py" to "", "ai/battery_check.py" to "")
        val exists = { p: String -> p in files }
        val find = { n: String -> files.keys.filter { it.substringAfterLast('/') == n } }
        assertEquals(listOf("-c → token_limit_guard（ai/token_limit_guard.py にある）"),
            MissingFileNudge.unresolvedImports("python3 -c \"import battery_check, token_limit_guard; print('guard ok')\"", files::get, exists, find))
        assertEquals(listOf("token_limit_guard"),
            MissingFileNudge.inlineImports("python3 -c 'import json; from token_limit_guard import x'"))
        assertTrue(MissingFileNudge.inlineImports("python3 -c \"import sys; sys.path.insert(0,'ai'); import token_limit_guard\"").isEmpty())
    }

    @Test fun unseenOutputsOnlyWhenTextNeverShown() {
        val checks = listOf(
            TaskVerificationCheck(type = "command", command = "python3 -c \"import t; print(t.f())\"", text = "morning"),
            TaskVerificationCheck(type = "command", command = "python3 a.py", text = "OK"),
            TaskVerificationCheck(type = "command", command = "python3 b.py"),
            TaskVerificationCheck(type = "file_contains", path = "x.md", text = "morning"),
        )
        val got = MissingFileNudge.unseenOutputs(checks, listOf("exit code: 0 stdout: OK", "朝の始まり"))
        assertEquals(listOf("python3 -c \"import t; print(t.f())\"" to "morning"), got)
        assertTrue(MissingFileNudge.unseenOutputs(checks, listOf("good morning OK")).isEmpty())
        assertTrue(MissingFileNudge.outputMessage(got).contains("「morning」"))
    }
}
