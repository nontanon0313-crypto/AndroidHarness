package com.androidharness.app.data.env

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTierExecEnvTest {
    @Test fun appFilesDirGivesDataDirs() {
        val v = AppTierExecEnv.vars("/data/user/0/com.androidharness.verifier/files")
        assertEquals("/data/user/0/com.androidharness.verifier", v["TERMUX_APP__DATA_DIR"])
        assertEquals("/data/data/com.androidharness.verifier", v["TERMUX_APP__LEGACY_DATA_DIR"])
    }

    @Test fun legacyPathAlsoWorks() {
        assertEquals("/data/data/com.androidharness.executor2", AppTierExecEnv.vars("/data/data/com.androidharness.executor2/files/")["TERMUX_APP__DATA_DIR"])
    }

    @Test fun shellTierBaseGivesNothing() {
        assertTrue(AppTierExecEnv.vars("/data/local/tmp/androidharness").isEmpty())
    }
}
