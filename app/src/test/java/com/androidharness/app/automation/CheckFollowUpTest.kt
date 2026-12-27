package com.androidharness.app.automation

import org.junit.Assert.assertEquals
import org.junit.Test

/** ファイルの有無だけの確認で完了した作業の、作り直し・依存の失敗の数え方を確かめる。 */
class CheckFollowUpTest {
    private fun t(id: String, title: String, state: String, created: Long, done: Long? = null, dep: String? = null) =
        CheckFollowUp.T(id, title, state, created, done, dep)

    @Test fun titleKeyIgnoresDigitsAndPunctuation() {
        assertEquals(CheckFollowUp.key("run_ci.sh の最小実装（5分）"), CheckFollowUp.key("run_ci.sh 最小実装 分"))
    }

    @Test fun countsRemadeAndDependentFailures() {
        val all = listOf(
            t("a", "記憶フォルダ作成", "完了", 1, 10),
            t("a2", "記憶フォルダ作成", "失敗", 20),
            t("b", "集計スクリプト", "完了", 1, 10),
            t("c", "集計の試験", "失敗", 11, dep = "b"),
            t("d", "別の作業", "完了", 1, 10),
            t("d0", "別の作業", "完了", 0, 5),
        )
        val (fo, other) = CheckFollowUp.compare(mapOf("a" to true, "b" to true, "d" to false), all, "失敗")
        assertEquals(2, fo.n)
        assertEquals(1, fo.remade)
        assertEquals(1, fo.remadeFailed)
        assertEquals(1, fo.withDependents)
        assertEquals(1, fo.dependentFailed)
        assertEquals(50.0, fo.rate(fo.remade, fo.n), 0.01)
        assertEquals(1, other.n)
        assertEquals(0, other.remade) // 完了より前に作られた同じ題名は作り直しに数えない
    }

    @Test fun classifiesFileOnlyChecksByKind() {
        assertEquals("コード", CheckFollowUp.fileKind("sim/world.py"))
        assertEquals("データ", CheckFollowUp.fileKind("agents.json"))
        assertEquals("文書", CheckFollowUp.fileKind("docs/README.md"))
        assertEquals("その他", CheckFollowUp.fileKind("memory"))
        val n = CheckFollowUp.byKind(listOf(listOf("a.md", "b.py"), listOf("c.json"), listOf("d.txt"), listOf("tests")))
        assertEquals(mapOf("コード" to 1, "データ" to 1, "文書" to 1, "その他" to 1), n)
    }
}
