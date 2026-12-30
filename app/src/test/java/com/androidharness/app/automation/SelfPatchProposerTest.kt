package com.androidharness.app.automation

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfPatchProposerTest {
    private val path = "app/src/main/java/com/androidharness/app/agent/Foo.kt"
    private val diff = "diff --git a/$path b/$path\n--- a/$path\n+++ b/$path\n@@ -1,1 +1,2 @@\n x\n+y\n"
    private val body = "変わること：速くなる。確かめ方：初回合格が上がる。"

    @Test fun `差分と送るファイルが一致すれば通す`() {
        assertTrue(SelfPatchProposer.check(diff, body, mapOf(path to "x\ny\n")).ok)
    }

    @Test fun `差分に無いファイルや場所の誤りは断る`() {
        assertFalse(SelfPatchProposer.check(diff, body, mapOf(path to "x", "scripts/anomalies.py" to "")).ok)
        assertFalse(SelfPatchProposer.check(diff, body, emptyMap()).ok)
        val up = "../x.kt"
        assertFalse(SelfPatchProposer.check("diff --git a/$up b/$up\n+++ b/$up\n+a\n", body, mapOf(up to "a")).ok)
    }

    @Test fun `枝の名前と木の形`() {
        assertEquals("self-patch/goal-1-x", SelfPatchProposer.branchName("Goal 1/x"))
        val t = SelfPatchProposer.treeJson("T", mapOf("b.kt" to "z", "a.kt" to null))
        assertTrue(t, t.contains("\"base_tree\":\"T\""))
        assertTrue(t, t.indexOf("a.kt") < t.indexOf("b.kt"))
        assertTrue(t, t.contains("\"sha\":null"))
    }

    @Test fun `断ったら外へ何も出さない・通れば提案まで出す`() = runBlocking {
        val calls = mutableListOf<String>()
        val gh = SelfPatchProposer.GitHubCall { m, p, _ ->
            calls += "$m $p"
            when {
                p.contains("/git/commits/") -> """{"tree":{"sha":"T0"}}"""
                p.endsWith("/git/trees") -> """{"sha":"T1"}"""
                p.endsWith("/git/commits") -> """{"sha":"C1"}"""
                p.endsWith("/git/refs") -> """{"ref":"x"}"""
                p.endsWith("/pulls") -> """{"html_url":"https://example/pr/1"}"""
                else -> null
            }
        }
        val refused = SelfPatchProposer.propose(gh, "o/r", "B", "id", "t", "本文なし", diff, mapOf(path to "x"))
        assertFalse(refused.ok)
        assertTrue(calls.isEmpty())
        val ok = SelfPatchProposer.propose(gh, "o/r", "B", "id", "t", body, diff, mapOf(path to "x\ny\n"))
        assertTrue(ok.message, ok.ok)
        assertEquals("https://example/pr/1", ok.url)
        assertEquals(5, calls.size)
    }

    @Test fun `自分を直す作業と提案の数をまとめる`() {
        val log = listOf(
            "12/30 22:58 trial-2 提案を出した（1 ファイル・4 行） https://x/pull/2",
            "12/30 22:57 trial-2 self/ の写しが壊れていた（ファイル 2 個）ので取り直した",
            "12/30 20:00 t 断った：安全の仕組みのファイル／大きすぎる",
        )
        val o = SelfPatchProposer.summary(listOf("完了", "未着手", "完了"), log)
        assertEquals("3 件（完了 2・未着手 1）", o["tasks"].toString().trim('"'))
        assertEquals("1", o["proposed"].toString())
        assertEquals("2", o["refused"].toString())
        assertTrue(o["reasons"].toString(), o["reasons"].toString().contains("安全の仕組みのファイル:1"))
        assertTrue(o["reasons"].toString(), o["reasons"].toString().contains("self/ の写しが壊れていた:1"))
    }
}
