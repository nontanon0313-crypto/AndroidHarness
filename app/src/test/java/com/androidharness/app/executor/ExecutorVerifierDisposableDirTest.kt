package com.androidharness.app.executor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExecutorVerifierDisposableDirTest {
    @Test fun skipsScratchAndPycache() {
        assertTrue(ExecutorVerifier.isDisposableDir(".harness-scratch"))
        assertTrue(ExecutorVerifier.isDisposableDir("./.harness-scratch/"))
        assertTrue(ExecutorVerifier.isDisposableDir("__pycache__"))
        assertTrue(ExecutorVerifier.isDisposableDir("emotion/__pycache__"))
    }

    @Test fun keepsOrdinaryDirs() {
        assertFalse(ExecutorVerifier.isDisposableDir("src"))
        assertFalse(ExecutorVerifier.isDisposableDir(".git"))
        assertFalse(ExecutorVerifier.isDisposableDir("sub/.harness-scratch"))
        assertFalse(ExecutorVerifier.isDisposableDir("coverage_html"))
    }
}
