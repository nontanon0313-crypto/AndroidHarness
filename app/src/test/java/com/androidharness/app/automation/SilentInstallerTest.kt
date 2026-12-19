package com.androidharness.app.automation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SilentInstallerTest {
    @Test fun safetyChangesNeedManualInstall() {
        assertTrue(SilentInstaller.touchesSafety(listOf("executor/src/main/java/com/androidharness/executor/ExecutorService.kt")))
        assertTrue(SilentInstaller.touchesSafety(listOf("app/src/main/AndroidManifest.xml")))
        assertTrue(SilentInstaller.touchesSafety(listOf("app/src/main/java/com/androidharness/app/tools/WorkspaceToolRouting.kt")))
        assertTrue(SilentInstaller.touchesSafety(listOf(".github/workflows/nightly.yml")))
        assertFalse(SilentInstaller.touchesSafety(listOf("app/src/main/java/com/androidharness/app/automation/Knowledge.kt", "docs/autonomy/PROJECT_STATE.md")))
    }
}
