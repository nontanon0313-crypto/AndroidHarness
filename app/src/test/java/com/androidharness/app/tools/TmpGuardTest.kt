package com.androidharness.app.tools

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TmpGuardTest {
    @Test fun blocksTmp() {
        assertNotNull(TmpGuard.reason("ls /tmp"))
        assertNotNull(TmpGuard.reason("python3 x.py /tmp/emotest && ls /tmp/emotest"))
        assertNotNull(TmpGuard.reason("export TMPDIR=/tmp"))
    }

    @Test fun allowsScratch() {
        assertNull(TmpGuard.reason("mkdir -p .harness-scratch && ls .harness-scratch"))
        assertNull(TmpGuard.reason("ls /data/local/tmp/androidharness-scratch"))
        assertNull(TmpGuard.reason("echo tmp"))
    }
}
