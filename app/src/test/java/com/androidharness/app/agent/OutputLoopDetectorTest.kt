package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Agent 側 OutputLoopDetector のユニットテスト。
 *
 * ストリーム出力のループ（同一行連発・長い周期・低ユニーク率・プレフィックス密度など）
 * を、特定の文言に依存せず広く検知できることを検証する。
 */
class OutputLoopDetectorTest {

    @Test
    fun `identical line spam is detected`() {
        val line = "進捗：テスト実行中です。"
        val raw = (1..5).joinToString("\n") { line }
        val r = OutputLoopDetector.inspect(raw)
        assertTrue(r.detected)
        assertTrue(r.reason.contains("line-repeat") || r.reason.contains("density") || r.reason.contains("prefix"))
        assertTrue(r.repeatCount >= 3)
    }

    @Test
    fun `short alternating cycle is detected`() {
        val a = "ステップAを実行します。"
        val b = "ステップBを確認します。"
        val raw = listOf(a, b, a, b, a, b).joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue(r.detected)
        assertTrue(
            r.reason.contains("line-cycle") ||
                r.reason.contains("density") ||
                r.reason.contains("low-uniqueness") ||
                r.reason.contains("prefix"),
        )
    }

    @Test
    fun `longer cycle of similar instructions is detected`() {
        // 実害のあったパターンに近い: 数種類の指示文が周期的に繰り返される
        val units = listOf(
            "ステージ 6 の  git add  処理を修正します。",
            " git add \"\${REPO_ROOT}/\${p}\"  →  git add \"\$p\" 。",
            "ステージ 6 のコードを編集します。",
            "ステージ 6 の  git add  処理を修正します。絶対パスを相対パスに変更します。",
            "ステージ 6 のコードブロックを編集して、 git add \"\${REPO_ROOT}/\${p}\"  を  git add \"\$p\"  に変更します。",
        )
        val raw = (units + units + units + units).joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected loop for longer cycle, got reason=${r.reason}", r.detected)
        assertTrue(
            r.reason.contains("line-cycle") ||
                r.reason.contains("low-uniqueness") ||
                r.reason.contains("prefix-density") ||
                r.reason.contains("density"),
        )
    }

    @Test
    fun `low uniqueness long text is detected`() {
        // 同じ文言が多数含まれ、ユニーク率が低いテキスト
        val repeatedLine = "同じ方針で再試行します。"
        val variedLines = listOf(
            "別のタスクを実行中です。",
            "ネットワーク接続を確認しています。",
            "キャッシュをクリアしています。",
            "設定ファイルを読み込んでいます。",
            "ログを出力しています。",
            "データベースに接続しています。",
            "ファイルをアップロードしています。",
            "レスポンスを待っています。",
            "処理をキューに入れています。",
            "メモリを解放しています。",
        )
        val lines = List(10) { repeatedLine } + variedLines
        val raw = lines.joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue(r.detected)
        assertTrue(
            r.reason.contains("low-uniqueness") ||
                r.reason.contains("near-dup") ||
                r.reason.contains("prefix") ||
                r.reason.contains("density"),
        )
    }

    @Test
    fun `prefix density of status lines is detected`() {
        val raw = (1..12).joinToString("\n") { i ->
            "進捗：テスト実行中（ケース$i）"
        }
        val r = OutputLoopDetector.inspect(raw)
        assertTrue(r.detected)
        assertTrue(
            r.reason.contains("prefix") ||
                r.reason.contains("near-dup") ||
                r.reason.contains("density") ||
                r.reason.contains("low-uniqueness"),
        )
    }

    @Test
    fun `normal varied text is not a loop`() {
        val raw = """
            まず scripts/build_guard.sh のステージ6を確認します。
            git add は相対パスで行う必要があります。
            許可リスト内のファイルだけを明示的に stage します。
            その後コミットメッセージを付けて commit します。
            最後に currentStage を進めます。
            問題がなければステージ7の push に進みます。
            ワークフローの起動は別ステージで扱います。
            成果物の検証も手順どおり行います。
            以上が今回の修正方針です。
            実装に移ります。
        """.trimIndent()
        val r = OutputLoopDetector.inspect(raw)
        assertFalse("normal text should not be flagged: ${r.reason}", r.detected)
    }

    @Test
    fun `strip keeps limited repeats`() {
        val line = "同じ行です。"
        val raw = (1..6).joinToString("\n") { line }
        val stripped = OutputLoopDetector.strip(raw, maxRepeats = 2)
        val remaining = stripped.split('\n').filter { it.isNotBlank() }
        // 最大2回分程度に収まっていること
        assertTrue(remaining.size <= 3)
        assertTrue(stripped.length < raw.length)
    }

    @Test
    fun `short non-repeating text is not a loop`() {
        val r = OutputLoopDetector.inspect("短い正常な一文です。")
        assertFalse(r.detected)
    }

    @Test
    fun `exact trailing block is detected`() {
        val unit = "ブロック単位の繰り返しテキストです。\n"
        val raw = unit.repeat(4)
        val r = OutputLoopDetector.inspect(raw)
        assertTrue(r.detected)
        assertTrue(
            r.reason.contains("block") ||
                r.reason.contains("line-repeat") ||
                r.reason.contains("density"),
        )
    }
}
