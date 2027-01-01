package com.androidharness.app.data.env

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

/** python の subprocess.py に書き込まれた Termux の sh を /system/bin/sh に直す（01/02 os.popen の必ず不合格）。 */
class TermuxPythonShellTest {
    @Test
    fun replacesTermuxShell() {
        val src = "        unix_shell = '/data/data/com.termux/files/usr/bin/sh'\n"
        assertEquals("        unix_shell = '/system/bin/sh'\n", TermuxPythonShell.patchText(src))
    }

    @Test
    fun leavesCleanTextAlone() {
        assertNull(TermuxPythonShell.patchText("unix_shell = '/system/bin/sh'"))
    }

    @Test
    fun repairsOnlySubprocessUnderPython() {
        val prefix = Files.createTempDirectory("px").toFile()
        val lib = java.io.File(prefix, "lib/python3.14").apply { mkdirs() }
        java.io.File(lib, "subprocess.py").writeText("x = '/data/data/com.termux/files/usr/bin/sh'")
        java.io.File(lib, "other.py").writeText("x = '/data/data/com.termux/files/usr/bin/sh'")
        assertEquals(1, TermuxPythonShell.repair(prefix))
        assertEquals("x = '/system/bin/sh'", java.io.File(lib, "subprocess.py").readText())
        assertEquals(0, TermuxPythonShell.repair(prefix))
        prefix.deleteRecursively()
    }
}
