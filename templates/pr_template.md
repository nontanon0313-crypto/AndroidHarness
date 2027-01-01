<!--
PRテンプレート: 自律的なコード修正がPRとして提出されるとき、人間がレビューしやすいよう
「修正理由」「影響範囲」「検証結果」を自動記述するためのひな形。
このファイルを複製し、{{...}} のプレースホルダを自動生成の値で置き換えて使う。
> 引用ルール: レビューア向けなので各見出しは必ずこの順（修正理由 → 影響範囲 → 検証結果）で残す。
-->

# PR: {{PR_TITLE}}

- PR番号: {{PR_NUMBER}}
- ブランチ: {{SOURCE_BRANCH}} → {{TARGET_BRANCH}}
- 作成日時: {{CREATED_AT}}
- 作成者: 自律修正エージェント（自動生成）

## 修正理由

<!-- なぜこの修正が必要だったのか。バグ報告・失敗ログ・検証エラーなど、修正の動機を記述する。 -->

- 修正の动机: {{FIX_REASON_SUMMARY}}
- 検出経路: {{DETECTION_SOURCE}}（例: 夜間CI失敗 / 検証スクリプトのテスト失敗 / コードスキャンの指摘）
- 関連する失敗・issue: {{ISSUE_OR_FAILURE_REF}}
- 再現条件: {{REPRO_CONDITIONS}}

### 失敗時の症状（自動収集）

```text
{{FAILURE_OUTPUT_SNIPPET}}
```

## 影響範囲

<!-- この修正がどのファイル・どの機能に影響するか。差分から自動抽出して記入する。 -->

- 変更ファイル数: {{CHANGED_FILES_COUNT}}
- 追加/削除行数: +{{ADDITIONS}} / -{{DELETIONS}}

| ファイル | 変更種別 | 変更の概要 |
| --- | --- | --- |
| {{CHANGED_FILE}} | {{CHANGE_TYPE}}（修正/追加/削除） | {{CHANGE_SUMMARY}} |

- 直接影響を受けるモジュール: {{AFFECTED_MODULES}}
- 依存関係から間接影響がありうるモジュール: {{INDIRECT_IMPACT}}（impact_scan 等の解析結果を転記）
- 破壊的変更の有無: {{BREAKING_CHANGE}}（ありの場合は後述の「レビュー時の注意点」に明記）
- データ移行・設定変更の要否: {{MIGRATION_NEEDED}}

## 検証結果

<!-- 修正後に実行した検証コマンドと結果。未実行の項目は「未実施」と明記し、推測で合格と書かない。 -->

- 検証実施日時: {{VERIFIED_AT}}
- 検証環境: {{VERIFICATION_ENV}}（OS / 実行ユーザー / 主要ツールバージョン）
- 総合判定: {{OVERALL_VERDICT}}（✅ 合格 / ⚠️ 条件付き合格 / ❌ 不合格）

### 実行した検証

| 検証項目 | コマンド | 結果 | 備考 |
| --- | --- | --- | --- |
| {{CHECK_ITEM}} | `{{VERIFY_COMMAND}}` | {{CHECK_RESULT}} | {{CHECK_NOTE}} |

### 回帰テスト

- 対象テスト: {{REGRESSION_TEST_TARGETS}}
- 結果: {{REGRESSION_RESULT}}（例: 42/42 成功、新旧比較での差分なし）

### 未実施・未検証の項目

- {{UNVERIFIED_ITEMS}}（なければ「なし」と書く。空白のままにしない）

## レビュー時の注意点

<!-- 人間が特に確認してほしい点。自動生成では書けない=contextual info をレビューアが追記する。 -->

- {{REVIEW_NOTES}}

## 修正の取り消し方法

- このPRを revert する場合: `git revert {{MERGE_COMMIT_SHA}}`
- 影響范围的な戻し先: {{REVERT_BASE_COMMIT}}

---
<details>
<summary>原始データ（自動生成ログ）</summary>

- 差分の要約: {{DIFF_SUMMARY_PATH}}
- 検証ログ: {{VERIFY_LOG_PATH}}
- 影響範囲スキャン結果: {{IMPACT_SCAN_RESULT_PATH}}

</details>
