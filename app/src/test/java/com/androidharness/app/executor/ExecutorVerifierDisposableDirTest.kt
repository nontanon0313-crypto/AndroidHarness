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

    @Test fun detectsNestedRepoOnlyBelowRoot() {
        assertTrue(ExecutorVerifier.isNestedRepo("remote-clone", listOf("remote-clone/.git", "remote-clone/README.md")))
        assertTrue(ExecutorVerifier.isNestedRepo("a/push-repo/", listOf("a/push-repo/.git")))
        assertFalse(ExecutorVerifier.isNestedRepo(".", listOf(".git", "src")))
        assertFalse(ExecutorVerifier.isNestedRepo("src", listOf("src/main.py", "src/.gitignore")))
    }
}
