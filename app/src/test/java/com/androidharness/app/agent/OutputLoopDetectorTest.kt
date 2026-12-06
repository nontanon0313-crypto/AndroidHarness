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
        assertTrue(r.reason.contains("conclusion") ||
                r.reason.contains("dominant-cycle") ||
                r.reason.contains("shell-cmd") ||
                r.reason.contains("half-text") ||
                r.reason.contains("char-ngram") ||
                r.reason.contains("toolish") ||
                r.reason.contains("raw-exact-line") ||
                r.reason.contains("raw-phrase") ||
                r.reason.contains("raw-unit") ||
                r.reason.contains("similar-") || r.reason.contains("line-repeat") || r.reason.contains("density") || r.reason.contains("prefix"))
        assertTrue(r.repeatCount >= 2)
    }

    @Test
    fun `short alternating cycle is detected`() {
        val a = "ステップAを実行します。"
        val b = "ステップBを確認します。"
        val raw = listOf(a, b, a, b, a, b).joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue(r.detected)
        assertTrue(
            r.reason.contains("conclusion") ||
                r.reason.contains("dominant-cycle") ||
                r.reason.contains("shell-cmd") ||
                r.reason.contains("half-text") ||
                r.reason.contains("char-ngram") ||
                r.reason.contains("toolish") ||
                r.reason.contains("raw-exact-line") ||
                r.reason.contains("raw-phrase") ||
                r.reason.contains("raw-unit") ||
                r.reason.contains("similar-") ||
                r.reason.contains("freq-line") ||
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
            r.reason.contains("conclusion") ||
                r.reason.contains("dominant-cycle") ||
                r.reason.contains("shell-cmd") ||
                r.reason.contains("half-text") ||
                r.reason.contains("char-ngram") ||
                r.reason.contains("toolish") ||
                r.reason.contains("raw-exact-line") ||
                r.reason.contains("raw-phrase") ||
                r.reason.contains("raw-unit") ||
                r.reason.contains("similar-") ||
                r.reason.contains("freq-line") ||
                r.reason.contains("line-cycle") ||
                r.reason.contains("low-uniqueness") ||
                r.reason.contains("prefix-density") ||
                r.reason.contains("density") ||
                r.reason.contains("conclusion") ||
                r.reason.contains("dominant-cycle") ||
                r.reason.contains("shell-cmd") ||
                r.reason.contains("half-text") ||
                r.reason.contains("char-ngram") ||
                r.reason.contains("toolish") ||
                r.reason.contains("raw-exact-line") ||
                r.reason.contains("raw-phrase") ||
                r.reason.contains("raw-unit") ||
                r.reason.contains("similar-") ||
                r.reason.contains("freq-line") ||
                r.reason.contains("planning-spam") ||
                r.reason.contains("line-repeat") ||
                r.reason.contains("near-dup"),
        )
    }

    @Test
    fun `low uniqueness long text is detected`() {
        // 同じ文言が多数含まれ、ユニーク率が低いテキスト。
        // 繰り返しは末尾に置く（検知器は trailing window / ratio の両方を見る）。
        // unique=11, total=30 → ratio≈0.37 ≤ UNIQUENESS_RATIO(0.40)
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
        val lines = variedLines + List(20) { repeatedLine }
        val raw = lines.joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected low-uniqueness or density, got reason=${r.reason}", r.detected)
        assertTrue(
            "unexpected reason=${r.reason}",
            r.reason.contains("low-uniqueness") ||
                r.reason.contains("conclusion") ||
                r.reason.contains("dominant-cycle") ||
                r.reason.contains("shell-cmd") ||
                r.reason.contains("half-text") ||
                r.reason.contains("char-ngram") ||
                r.reason.contains("toolish") ||
                r.reason.contains("raw-exact-line") ||
                r.reason.contains("raw-phrase") ||
                r.reason.contains("raw-unit") ||
                r.reason.contains("similar-") ||
                r.reason.contains("freq-line") ||
                r.reason.contains("exact-line-freq") ||
                r.reason.contains("line-repeat") ||
                r.reason.contains("near-dup") ||
                r.reason.contains("prefix") ||
                r.reason.contains("density") ||
                r.reason.contains("planning-spam"),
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
            r.reason.contains("conclusion") ||
                r.reason.contains("dominant-cycle") ||
                r.reason.contains("shell-cmd") ||
                r.reason.contains("half-text") ||
                r.reason.contains("char-ngram") ||
                r.reason.contains("toolish") ||
                r.reason.contains("raw-exact-line") ||
                r.reason.contains("raw-phrase") ||
                r.reason.contains("raw-unit") ||
                r.reason.contains("similar-") ||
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
            "unexpected reason=${r.reason}",
            r.reason.contains("block") ||
                r.reason.contains("freq-line") ||
                r.reason.contains("exact-line") ||
                r.reason.contains("raw-exact") ||
                r.reason.contains("raw-phrase") ||
                r.reason.contains("raw-unit") ||
                r.reason.contains("similar-") ||
                r.reason.contains("line-repeat") ||
                r.reason.contains("density") ||
                r.reason.contains("conclusion") ||
                r.reason.contains("dominant-cycle") ||
                r.reason.contains("shell-cmd") ||
                r.reason.contains("half-text") ||
                r.reason.contains("char-ngram"),
        )
    }

    /** 実害再現: 同じ du サイズ確認宣言の連発（pasted-text-3）。 */
    @Test
    fun `du -sh planning spam is detected early`() {
        val lines = mutableListOf<String>()
        repeat(12) {
            lines += "ソースコード関連のサイズを確認します。"
            lines += "`du -sh app/src/ gradle/ .github/ docs/` を実行します。"
            if (it % 3 == 0) lines += "ソースコード関連ディレクトリのサイズを確認します。"
        }
        val raw = lines.joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected planning/du loop, got reason=${r.reason}", r.detected)
        assertTrue(
            r.reason.contains("conclusion") ||
                r.reason.contains("dominant-cycle") ||
                r.reason.contains("shell-cmd") ||
                r.reason.contains("half-text") ||
                r.reason.contains("char-ngram") ||
                r.reason.contains("toolish") ||
                r.reason.contains("raw-exact-line") ||
                r.reason.contains("raw-phrase") ||
                r.reason.contains("raw-unit") ||
                r.reason.contains("similar-") ||
                r.reason.contains("freq-line") ||
                r.reason.contains("planning-spam") ||
                r.reason.contains("conclusion") ||
                r.reason.contains("dominant-cycle") ||
                r.reason.contains("shell-cmd") ||
                r.reason.contains("half-text") ||
                r.reason.contains("char-ngram") ||
                r.reason.contains("toolish") ||
                r.reason.contains("raw-exact-line") ||
                r.reason.contains("raw-phrase") ||
                r.reason.contains("raw-unit") ||
                r.reason.contains("similar-") ||
                r.reason.contains("freq-line") ||
                r.reason.contains("line-cycle") ||
                r.reason.contains("density") ||
                r.reason.contains("low-uniqueness") ||
                r.reason.contains("prefix"),
        )
    }

    /** 実害再現: AppContainer / workResumptionManager の同一探索宣言の連発（pasted-text-2）。 */
    @Test
    fun `AppContainer search planning spam is detected`() {
        val lines = mutableListOf<String>()
        repeat(10) {
            lines += "`HarnessApp.kt` で `workResumptionManager` と `class AppContainer` を検索します。"
            lines += "`AppContainer` クラスと `workResumptionManager` を検索します。"
            lines += "`WorkResumptionManager` の初期化経路を確認するため、検索を実行します。"
        }
        val raw = lines.joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected AppContainer search loop, got reason=${r.reason}", r.detected)
    }

    @Test
    fun `planning spam fires within first window not after flood`() {
        // 6 行の意図表明だけで検知できること（UI に数百行出る前に止める）
        val lines = (1..6).map { "ソースコード関連のサイズを確認します。" }
        val r = OutputLoopDetector.inspect(lines.joinToString("\n"))
        assertTrue("expected early detection, reason=${r.reason}", r.detected)
    }

    @Test
    fun `answersSimilar matches near-copy status reports`() {
        val a = "CI結果を待つ間、作業は完了しています。次はユーザーの結果共有を待ちます。"
        val b = "CI結果を待つ間、作業は完了しています。次はユーザーの結果共有を待ちます。\n追加の表。"
        assertTrue(OutputLoopDetector.answersSimilar(a, b))
        assertFalse(OutputLoopDetector.answersSimilar(a, "全く別の回答で、ビルドが成功しました。成果物を配置します。"))
    }


    /** 実害再現: @Database / @SkipQueryVerification 宣言の同一段落連発. */
    @Test
    fun `SkipQueryVerification planning spam is detected at third copy`() {
        val unit = "2つの `@Database` クラスがあります。`@SkipQueryVerification` を追加して `DatabaseVerifier` をスキップします。これは最小限の修正で、Harness で対応可能です。"
        val next = "まず `Database.kt` の `@Database` アノテーション部分を確認します。"
        val raw = (unit + "\n\n" + next + "\n\n").repeat(3)
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected Database annotation loop, got reason=${r.reason}", r.detected)
    }

    @Test
    fun `exact identical long line twice is detected`() {
        val line = "これは十分に長い同一ステータス行で、二回出たらループとみなします。"
        val raw = listOf(line, "他の行", line).joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected exact-line-freq, got ${r.reason}", r.detected)
        assertTrue(
            "unexpected reason=${r.reason}",
            r.reason.contains("exact-line") ||
                r.reason.contains("freq-line") ||
                r.reason.contains("raw-exact") ||
                r.reason.contains("line-repeat") ||
                r.reason.contains("cycle") ||
                r.reason.contains("similar-") ||
                r.reason.contains("density"),
        )
    }

    @Test
    fun `two identical planning paragraphs are detected`() {
        val unit = "ソースコード関連のサイズを確認します。問題がなければ次に進みます。"
        val raw = unit + "\n\n" + unit
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected paragraph or line freq, got ${r.reason}", r.detected)
    }

    /** 実害再現: HarnessDao 確認の言い換えサイクル（pasted-text-5）。13種以上の宣言が周期的に連発。 */
    @Test
    fun `HarnessDao paraphrase cycle is detected early`() {
        val units = listOf(
            "工程4の準備として、`HarnessDao` の既存メソッド定義を確認します。`Database.kt` の `HarnessDao` インターフェースを読みます。",
            "`HarnessDao` メソッド確認。",
            "工程4の準備として、`HarnessDao` の既存メソッドを確認します。",
            "工程4の準備。`HarnessDao` のメソッド定義を確認します。",
            "工程4の準備：`HarnessDao` の `claimWorkTask`、`markWorkTaskRunning`、`clearWorkTaskRunning`、`updateWorkTaskProgress` の定義を読みます。",
            "`HarnessDao` の `claimWorkTask` 等を確認。",
            "`HarnessDao` のメソッド定義を確認するため、`Database.kt` の `HarnessDao` インターフェースを読みます。",
            "`HarnessDao` インターフェースを読む。",
            "工程4の準備として、`HarnessDao` の既存メソッドを確認します。`Database.kt` の `HarnessDao` インターフェースを読みます。",
            "`HarnessDao` メソッドを確認。",
            "工程4の準備。`HarnessDao` の `claimWorkTask`、`markWorkTaskRunning`、`clearWorkTaskRunning`、`updateWorkTaskProgress` を確認します。",
            "工程4の準備：`HarnessDao` のメソッド定義を読みます。",
            "`Database.kt` の `HarnessDao` インターフェース内の `claimWorkTask`、`markWorkTaskRunning`、`clearWorkTaskRunning`、`updateWorkTaskProgress` を読みます。",
        )
        // 2周期で検知されること（3周期=39行まで待たない）
        val raw = (units + units).joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected HarnessDao paraphrase loop, got reason=${r.reason}", r.detected)
        assertTrue(
            "unexpected reason=${r.reason}",
            r.reason.contains("conclusion") ||
                r.reason.contains("dominant-cycle") ||
                r.reason.contains("shell-cmd") ||
                r.reason.contains("half-text") ||
                r.reason.contains("char-ngram") ||
                r.reason.contains("toolish") ||
                r.reason.contains("raw-exact-line") ||
                r.reason.contains("raw-phrase") ||
                r.reason.contains("raw-unit") ||
                r.reason.contains("similar-") ||
                r.reason.contains("freq-line") ||
                r.reason.contains("intent-") ||
                r.reason.contains("line-cycle") ||
                r.reason.contains("planning-spam") ||
                r.reason.contains("low-uniqueness") ||
                r.reason.contains("density") ||
                r.reason.contains("prefix"),
        )
    }


    /** 実害再現: 「実行します。」と edit_file 計画の言い換え連発（pasted-text-6）。 */
    @Test
    fun `edit_file planning and 実行します spam is detected early`() {
        val units = listOf(
            "実行します。",
            "`edit_file` で置き換え。",
            "`saveWorkTaskRetryCount` のオーバーライドブロックの直後に挿入。",
            "`old_string` は `saveWorkTaskRetryCount` のオーバーライドブロック。",
            "`new_string` は `saveWorkTaskRetryCount` + `saveWorkTaskRetryCountIfExpected`。",
            "RunFollowUpsTest.kt のタイムラインモックに `saveWorkTaskRetryCountIfExpected` を追加。",
        )
        val raw = (units + units + units).joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected edit_file/実行します loop, got reason=${r.reason}", r.detected)
        assertTrue(
            "unexpected reason=${r.reason}",
            r.reason.contains("conclusion") ||
                r.reason.contains("dominant-cycle") ||
                r.reason.contains("shell-cmd") ||
                r.reason.contains("half-text") ||
                r.reason.contains("char-ngram") ||
                r.reason.contains("toolish") ||
                r.reason.contains("raw-exact-line") ||
                r.reason.contains("raw-phrase") ||
                r.reason.contains("raw-unit") ||
                r.reason.contains("freq-line") ||
                r.reason.contains("conclusion") ||
                r.reason.contains("dominant-cycle") ||
                r.reason.contains("shell-cmd") ||
                r.reason.contains("half-text") ||
                r.reason.contains("char-ngram") ||
                r.reason.contains("toolish") ||
                r.reason.contains("raw-exact-line") ||
                r.reason.contains("raw-phrase") ||
                r.reason.contains("raw-unit") ||
                r.reason.contains("similar-") ||
                r.reason.contains("exact-line") ||
                r.reason.contains("planning") ||
                r.reason.contains("intent"),
        )
    }

    @Test
    fun `plain 実行します twice is enough to detect`() {
        val raw = "作業を続けます。\n実行します。\n次にテストを直します。\n実行します。\n"
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected raw-phrase or freq for 実行します, got reason=${r.reason}", r.detected)
    }


    /** 実害: 同一計画行が数百回（pasted-text-7）。2回で検知すること。 */
    @Test
    fun `identical long planning line twice is detected`() {
        val line = "失敗テストの修正を続行します。`WorkTimelineRepositoryTest.kt` の `FakeDao.acquireLease` 実装を確認するため、ファイルを読みます。"
        val raw = line + "\n" + line + "\n"
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected detect on 2x identical planning line, reason=${r.reason}", r.detected)
        assertTrue(r.repeatCount >= 2)
    }

    @Test
    fun `hundreds of identical planning lines detect at start of buffer`() {
        val line = "失敗テストの修正を続行します。ファイルを読みます。"
        val raw = (1..50).joinToString("\n") { line }
        val r = OutputLoopDetector.inspect(raw)
        assertTrue(r.detected)
        // strip で2回以下に抑えられること
        val stripped = OutputLoopDetector.strip(raw, maxRepeats = 2)
        val count = stripped.lines().count { it == line }
        assertTrue("strip should keep at most 2, got $count", count <= 2)
    }


    @Test
    fun `half text exact repeat is detected`() {
        val unit = "同じ作業宣言を二度繰り返す塊です。確認します。"
        val r = OutputLoopDetector.inspect(unit + unit)
        assertTrue("half-text expected, got ${r.reason}", r.detected)
    }

    @Test
    fun `char ngram contiguous spam is detected`() {
        val unit = "確認します"
        val raw = unit.repeat(6)
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("char-ngram expected, got ${r.reason}", r.detected)
    }

    @Test
    fun `toolish planning lines twice detected`() {
        val a = "失敗テストの修正を続行します。FakeDao.acquireLease を確認します。"
        val raw = a + "\n" + a
        val r = OutputLoopDetector.inspect(raw)
        assertTrue(r.detected)
    }

    @Test
    fun `near paraphrase planning still detected`() {
        val lines = listOf(
            "失敗テストの修正を続行します。ファイルを読みます。",
            "失敗テストの修正を続行します。実装を確認します。",
            "失敗テストの修正を続行します。該当部分を確認します。",
        )
        val r = OutputLoopDetector.inspect(lines.joinToString("\n"))
        assertTrue("paraphrase cycle expected, got ${r.reason}", r.detected)
    }


    /** 実害: git add 宣言 + 実行します 連打（パスの . / ゆれ含む pasted-text-8）。 */
    @Test
    fun `git add path slash-dot variants are treated as same and detected`() {
        val a = "`git add -f app/src/main/java/com/androidharness/app/tools/Tool.kt`"
        val b = "`git add -f app/src/main/java/com.androidharness/app/tools/Tool.kt`"
        val raw = listOf(
            "実行します。",
            a,
            "これを実行します。",
            b,
            "シェルで実行します。",
            a,
            "実行します。",
            b,
        ).joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected shell/git loop, got reason=${r.reason}", r.detected)
    }

    @Test
    fun `実行します twice alone is detected`() {
        val r = OutputLoopDetector.inspect("準備ができました。\n実行します。\n次へ。\n実行します。\n")
        assertTrue("expected raw-phrase 実行します, got ${r.reason}", r.detected)
    }


    /** 実害 pasted-text-9: 結論・判断仰ぎの言い換えループ */
    @Test
    fun `conclusion judgment loop is detected`() {
        val lines = listOf(
            "現在の状況を整理し、最終報告をまとめます。",
            "マスタープランの実装インフラはすべて完了しており、フェーズ2〜8の子タスク定義がないため、これ以上の実装は進められません。",
            "ただし、ユーザーに判断を仰ぐ必要があります。",
            "ただし、ユーザーに同じ定義を繰り返し要求しないでください。",
            "現在の状況を整理し、最終報告をまとめます。",
            "マスタープランの実装インフラはすべて完了しており、フェーズ2〜8の子タスク定義がないため、これ以上の実装は進められません。",
            "ただし、ユーザーに判断を仰ぐ必要があります。",
            "ただし、ユーザーに同じ定義を繰り返し要求しないでください。",
        )
        val r = OutputLoopDetector.inspect(lines.joinToString("\n"))
        assertTrue("expected conclusion loop, got ${r.reason}", r.detected)
    }

    @Test
    fun `conclusion answers are similar across paraphrase`() {
        val a = "マスタープランの実装は完了しています。ユーザーに判断を仰ぐ必要があります。最終報告をまとめます。"
        val b = "最終報告として、マスタープラン実装インフラは完了です。これ以上はユーザーに判断を仰ぐ必要があります。"
        assertTrue(OutputLoopDetector.answersSimilar(a, b))
        val fa = OutputLoopDetector.answerFingerprint(a)
        val fb = OutputLoopDetector.answerFingerprint(b)
        // 結論マーカーを含む指紋は concl: で始まる
        assertTrue(fa.startsWith("concl:") || fa == fb || OutputLoopDetector.answersSimilar(a, b))
    }

    @Test
    fun `判断を仰ぐ twice is detected`() {
        val raw = "作業を確認しました。\nただし、ユーザーに判断を仰ぐ必要があります。\n次の案です。\nただし、ユーザーに判断を仰ぐ必要があります。\n"
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected phrase detect, got ${r.reason}", r.detected)
    }

    // -------------------------------------------------------------------------
    // 2026-12-06 実害ログ回帰: Database.kt grep 確認ループ（交互 2 変種が数百回）
    // -------------------------------------------------------------------------

    /** 実害 pasted-text-2: 2 種類のほぼ同一「grep で検索します」が交互に連発 */
    @Test
    fun `Database kt grep alternating planning is detected at 4 lines`() {
        val a = "`Database.kt` に `lastSuccessAt` や `lastError` を更新する DAO メソッドがあるか確認するため、grep で検索します。"
        val b = "`Database.kt` の `lastSuccessAt` や `lastError` に関する DAO メソッドを確認するため、grep で検索します。"
        val raw = listOf(a, b, a, b).joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue(
            "expected alternating/consecutive/intent detection within 4 lines, got reason=${r.reason} detected=${r.detected}",
            r.detected,
        )
    }

    /** 同じパターンが 6 行でも確実に止まること */
    @Test
    fun `Database kt grep alternating planning is detected at 6 lines`() {
        val a = "`Database.kt` に `lastSuccessAt` や `lastError` を更新する DAO メソッドがあるか確認するため、grep で検索します。"
        val b = "`Database.kt` の `lastSuccessAt` や `lastError` に関する DAO メソッドを確認するため、grep で検索します。"
        val raw = listOf(a, b, a, b, a, b).joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected detect, got ${r.reason}", r.detected)
        assertTrue(
            "reason should indicate planning/intent/alternating, got ${r.reason}",
            r.reason.contains("alternating") ||
                r.reason.contains("consecutive-planning") ||
                r.reason.contains("intent-key") ||
                r.reason.contains("intent-cycle") ||
                r.reason.contains("intent-topic") ||
                r.reason.contains("planning") ||
                r.reason.contains("similar") ||
                r.reason.contains("line-") ||
                r.reason.contains("freq") ||
                r.reason.contains("raw-"),
        )
    }

    /** 同一文が連続 4 回（フィンガープリント同一）でも止まる */
    @Test
    fun `identical Database grep line four times is detected`() {
        val line = "`Database.kt` に `lastSuccessAt` や `lastError` を更新する DAO メソッドがあるか確認するため、grep で検索します。"
        val raw = listOf(line, line, line, line).joinToString("\n")
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected detect at 4 identical planning lines, got ${r.reason}", r.detected)
    }

    // -------------------------------------------------------------------------
    // 2026-12-06 実害ログ回帰: git add パス問題の宣言ループ
    // -------------------------------------------------------------------------

    /** 実害 pasted-text: 「正しいパスで git add -f を実行します」宣言の連発 */
    @Test
    fun `git add -f planning spam is detected early`() {
        val lines = listOf(
            "正しいパス（`com/androidharness`）を使用して実行します。",
            "`git add -f BUILD_PROCEDURE.md scripts/build_guard.sh app/src/main/java/com/androidharness/app/HarnessApp.kt` を実行します。",
            "シェルで実行します。",
            "`-f` オプション付き `git add` で `.gitignore` を無視してファイルをステージングします。",
            "`git add -f BUILD_PROCEDURE.md scripts/build_guard.sh app/src/main/java/com/androidharness/app/HarnessApp.kt` を実行します。",
            "シェルで実行します。",
            "正しいパスを使用して実行します。",
            "`git add -f BUILD_PROCEDURE.md` を実行します。",
        )
        val r = OutputLoopDetector.inspect(lines.joinToString("\n"))
        assertTrue(
            "expected git-add / execute planning spam detect, got ${r.reason}",
            r.detected,
        )
    }

    /** 「実行します」が 3 回以上あれば宣言だけで止まる */
    @Test
    fun `実行します three times without tool progress is detected`() {
        val raw = """
            正しいパスを確認して実行します。
            git add -f を正しいパスで実行します。
            シェルコマンドとして実行します。
        """.trimIndent()
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected 実行します / planning detect, got ${r.reason}", r.detected)
    }

    /** consecutive-planning: PLANNING_LINE にマッチする行が 4 連続 */
    @Test
    fun `four consecutive planning lines are detected`() {
        val lines = (1..4).map {
            "工程${it}の準備として Database.kt のメソッドを確認するため、grep で検索します。"
        }
        val r = OutputLoopDetector.inspect(lines.joinToString("\n"))
        assertTrue("expected consecutive-planning, got ${r.reason}", r.detected)
    }

    // -------------------------------------------------------------------------
    // 2026-12-07 実害: Room マイグレーション方針のメタ検討ループ
    // 「テストファイルを書き直します」が 192 回、最終決定が 29 回
    // -------------------------------------------------------------------------

    @Test
    fun `テストファイルを書き直します three times is detected`() {
        val raw = """
            現状のテストファイルを確認します。
            テストファイルを書き直します。
            FrameworkSQLiteOpenHelperFactory の null Context は不確実です。
            テストファイルを書き直します。
            CI でテストを実行して確認する必要があります。
            テストファイルを書き直します。
        """.trimIndent()
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected deliberation detect, got ${r.reason}", r.detected)
    }

    @Test
    fun `final decision oscillation is detected`() {
        val lines = listOf(
            "最終決定: JVM テストとして Migration を直接テストする。",
            "ただし null Context は不確実です。",
            "最終判断: Instrumentation Test に変更する。",
            "CI は testDebugUnitTest のみなので不可。",
            "最終決定: モック SupportSQLiteDatabase で検証する。",
            "これではデータ保持を検証できない。",
            "最終決定: ファイルベース DB で migrate を呼ぶ。",
        )
        val r = OutputLoopDetector.inspect(lines.joinToString("\n"))
        assertTrue("expected deliberation/conclusion oscillation, got ${r.reason}", r.detected)
    }

    @Test
    fun `migration test strategy deliberation mix is detected`() {
        val raw = """
            FrameworkSQLiteOpenHelperFactory を使用します。
            null Context でも動作する可能性があります。
            MigrationTestHelper は androidTest 用です。
            SupportSQLiteDatabase のモックを作成します。
            testImplementation に room-runtime を追加します。
            ユーザーに報告し、許可を求めます。
            FrameworkSQLiteOpenHelperFactory を使用します。
            null Context は不確実です。
            テストファイルを書き直します。
        """.trimIndent()
        val r = OutputLoopDetector.inspect(raw)
        assertTrue("expected deliberation-mix, got ${r.reason}", r.detected)
    }

    // -------------------------------------------------------------------------
    // 構造的検知（特定ブラックリスト文言を意図的に使わない）
    // フレーズ列挙だけでは拾えない言い換えでも止まること
    // -------------------------------------------------------------------------

    /**
     * 定型ブラックリスト句なし。同じ意図の言い換え「〜を確認します」が連続すれば止まる。
     * 内容の異なる手順の「します」連続は `normal varied text is not a loop` で非検知を保証。
     */
    @Test
    fun `form based consecutive します without blacklisted phrases is detected`() {
        val lines = listOf(
            "マイグレーション差分の有無を確認します。",
            "スキーマ側の差分有無を確認します。",
            "テーブル定義の差分を確認します。",
            "カラム追加の差分を確認します。",
            "インデックス定義の差分を確認します。",
        )
        val r = OutputLoopDetector.inspect(lines.joinToString("\n"))
        assertTrue(
            "expected form/intent planning (no fixed blacklist slogan), got ${r.reason}",
            r.detected,
        )
    }

    /** 決定の言い回しを変えても振動として止まる */
    @Test
    fun `decision form oscillation without fixed 最終決定 phrase is detected`() {
        val lines = listOf(
            "こちらを採用します。",
            "代替案の方が安全と判断します。",
            "やはり最初の方式に決定します。",
            "方針はモック検証に切り替えます。",
            "最終的にはファイル実体で確定します。",
        )
        val r = OutputLoopDetector.inspect(lines.joinToString("\n"))
        assertTrue("expected decision-form oscillation, got ${r.reason}", r.detected)
    }

    /** 宣言形態の密度が高いウィンドウ */
    @Test
    fun `high density of declarative form lines is detected`() {
        val body = (1..8).joinToString("\n") { i ->
            "手順${i}として関連モジュールを順に点検します。"
        }
        val r = OutputLoopDetector.inspect(body)
        assertTrue("expected form density or consecutive, got ${r.reason}", r.detected)
    }

    /**
     * 同一技術識別子が多数行に偏在（Robolectric 検討ループ等）。
     * 定型日本語フレーズに依存しない。
     */
    @Test
    fun `identifier cluster spam for repeated tech tokens is detected`() {
        val lines = (1..15).flatMap { i ->
            listOf(
                "案${i}: FrameworkSQLiteOpenHelperFactory を使う方法を検討する。",
                "JVM では Context が無いため Robolectric が候補になる。",
                "CI の testDebugUnitTest だけで回す前提を崩したくない。",
            )
        }
        val r = OutputLoopDetector.inspect(lines.joinToString("\n"))
        assertTrue(
            "expected id-cluster or deliberation, got ${r.reason}",
            r.detected,
        )
    }

}
