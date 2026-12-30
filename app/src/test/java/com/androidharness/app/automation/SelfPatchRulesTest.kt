package com.androidharness.app.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfPatchRulesTest {
    private fun diff(path: String, add: Int, del: Int = 0) = buildString {
        append("diff --git a/$path b/$path\n--- a/$path\n+++ b/$path\n@@ -1,1 +1,1 @@\n")
        repeat(add) { append("+x\n") }
        repeat(del) { append("-y\n") }
    }
    private val body = "変わること：作業が速くなる。確かめ方：初回合格が上がる。"

    @Test fun `小さい直しは通す`() {
        val v = SelfPatchRules.judge(diff("app/src/main/java/com/androidharness/app/agent/Foo.kt", 5, 2), body)
        assertTrue(v.reasons.toString(), v.ok)
        assertEquals(7, v.lines)
    }

    @Test fun `安全と測る仕組みに触れる直しは断る`() {
        assertFalse(SelfPatchRules.judge(diff("app/src/main/java/com/androidharness/app/workspace/WorkspaceToolRouting.kt", 1), body).ok)
        assertFalse(SelfPatchRules.judge(diff(".github/workflows/pr-build.yml", 1), body).ok)
        assertFalse(SelfPatchRules.judge(diff("app/src/main/java/com/androidharness/app/automation/Bench.kt", 1), body).ok)
        assertFalse(SelfPatchRules.judge(diff("scripts/anomaly_rules.json", 1), body).ok)
    }

    @Test fun `大きさと本文の決まり`() {
        assertFalse(SelfPatchRules.judge(diff("a/B.kt", 301), body).ok)
        val many = (1..11).joinToString("") { diff("src/F$it.kt", 1) }
        assertFalse(SelfPatchRules.judge(many, body).ok)
        assertFalse(SelfPatchRules.judge(diff("src/F.kt", 1), "変わること：だけ").ok)
        assertFalse(SelfPatchRules.judge("", body).ok)
    }

    @Test fun `新しいファイルも数える`() {
        val d = "diff --git a/n.kt b/n.kt\nnew file mode 100644\n--- /dev/null\n+++ b/n.kt\n@@ -0,0 +1,2 @@\n+a\n+b\n"
        val f = SelfPatchRules.parse(d)
        assertEquals(listOf(SelfPatchRules.FileChange("n.kt", 2, 0)), f)
    }
}
