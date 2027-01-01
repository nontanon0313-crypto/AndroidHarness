# 役割: コード修正後にAIが単体テスト・統合テストを生成するための、入力と出力の形式を定義したテンプレート

このテンプレートは、コード修正後に実行すべき検証用テストケースをAIが機械可読な形で生成しやすくするために使う。
Markdown と JSON の 2 形式で定義する。どちらも同じフィールド構成を持ち、どちらか一方だけ埋めてもよい。

## 1. 使い方の概要

1. コード修正の内容を確認する（差分プレビュー、提案書など）。
2. 修正に対する期待動作を表すテストケースを、このテンプレートの形式で記述する。
3. テストケースを `self/test/cases/` 配下に保存する（例: `self/test/cases/<タスクID>.json`）。
4. `self/test/runner.py` を実行して全テストケースを評価し、結果を `verification_format_sample.json` のスキーマに従って保存する。

命名規則:

- ファイル名: タスク ID を小文字ハイフン区切りにする（例: `T23A-calc-add.json`）。
- テストケース ID: `<タスクID>-<連番>`（例: `T23A-01`）。

## 2. Markdown テンプレート（人間が読んで確認用）

以下のブロックをコピーして、角括弧の中身を埋める。

```markdown
# テストケース: <テストケースID>

## 基本情報
- タスクID: <例: T23A>
- 対象ファイル: <例: calc.py>
- 種別: unit | integration
- 修正内容の要約: <1〜2行>
- 作成日時: <ISO 8601, 例: 2027-01-02T01:30:00+09:00>

## 入力
| 項目 | 型 | 値 | 備考 |
|------|----|----|------|
| <引数名> | <int/str/bool/...] | <値> | <境界値・エッジケースか> |

## 期待される出力
- 実行コマンド: <例: python3 calc.py>
- 期待終了コード: <例: 0>
- 期待標準出力（完全一致）: |
    <行をそのまま書く>
- 期待標準出力（部分一致でよい場合）: <例: "42">
- 期待ファイル出力: <ファイルパス> に <内容> が含まれる

## エッジケース
- <例: 負の数の入力で ValueError>
- <例: 空文字列入力で "" を返す>

## 合否判定方法
- [ ] 終了コードが期待値と一致する
- [ ] 標準出力が期待値と一致する
- [ ] ファイル出力が期待値と一致する
```

## 3. JSON テンプレート（機械可読・生成用）

以下のスキーマに従って 1 ファイル 1 テストケースを記述する。配列 `test_cases` に複数件を入れてよい。

```json
{
  "role": "AI生成テストケースのスキーマ定義",
  "schema_version": "1.0",
  "test_case_fields": {
    "case_id": { "type": "string", "description": "テストケースID（例: T23A-01）" },
    "task_id": { "type": "string", "description": "対応するマスタープランのタスクID" },
    "target_file": { "type": "string", "description": "テスト対象のファイルパス" },
    "kind": { "type": "string", "enum": ["unit", "integration"], "description": "unit=単体テスト, integration=統合テスト" },
    "summary": { "type": "string", "description": "修正内容・テストの狙い（1〜2行）" },
    "inputs": {
      "type": "array",
      "description": "入力 1 件 1 エントリ",
      "item_fields": {
        "name": { "type": "string", "description": "入力名（引数名またはコマンド引数名）" },
        "type": { "type": "string", "enum": ["int", "str", "bool", "list", "dict", "null"], "description": "型の名前" },
        "value": { "description": "実際の値。JSON スカラーまたはリスト・オブジェクト" },
        "edge_case": { "type": "boolean", "description": "境界値・エッジケースの場合 true" }
      }
    },
    "expected": {
      "command": { "type": "string", "description": "実行コマンド（例: python3 calc.py）" },
      "exit_code": { "type": "integer", "description": "期待する終了コード。通常 0" },
      "stdout_exact": { "type": "string|null", "description": "標準出力の完全一致。部分一致のみの場合は null" },
      "stdout_contains": { "type": "string|null", "description": "標準出力に含まれるべき部分文字列" },
      "output_file": {
        "type": "object|null",
        "fields": {
          "path": { "type": "string", "description": "出力ファイルのパス" },
          "contains": { "type": "string", "description": "ファイルに含まれるべき内容" }
        },
        "description": "ファイル出力の期待値。なければ null"
      }
    },
    "checks": {
      "type": "array",
      "description": "完了判定チェック。verification_format_sample.json の check_type と同じ種別を使う",
      "item": {
        "check_type": { "type": "string", "enum": ["file_exists", "file_contains", "file_line_equals", "command_output_contains", "command_exit_code"] },
        "target": { "type": "string" },
        "expected": { "type": "string|null" }
      }
    }
  },
  "test_cases": [
    {
      "case_id": "T23A-01",
      "task_id": "T23A",
      "target_file": "calc.py",
      "kind": "unit",
      "summary": "足し算関数 add の正常系: 正の整数 2 と 40 の和が 42 になる",
      "inputs": [
        { "name": "a", "type": "int", "value": 2, "edge_case": false },
        { "name": "b", "type": "int", "value": 40, "edge_case": false }
      ],
      "expected": {
        "command": "python3 calc.py",
        "exit_code": 0,
        "stdout_exact": "2 + 40 = 42\n",
        "stdout_contains": "42",
        "output_file": { "path": "r23a.txt", "contains": "42" }
      },
      "checks": [
        { "check_type": "command_exit_code", "target": "python3 calc.py", "expected": "0" },
        { "check_type": "file_contains", "target": "r23a.txt", "expected": "42" }
      ]
    },
    {
      "case_id": "T23A-02",
      "task_id": "T23A",
      "target_file": "calc.py",
      "kind": "unit",
      "summary": "足し算関数 add のエッジケース: 負数と 0 の和",
      "inputs": [
        { "name": "a", "type": "int", "value": -5, "edge_case": true },
        { "name": "b", "type": "int", "value": 0, "edge_case": true }
      ],
      "expected": {
        "command": "python3 calc.py",
        "exit_code": 0,
        "stdout_exact": null,
        "stdout_contains": "-5",
        "output_file": null
      },
      "checks": [
        { "check_type": "command_output_contains", "target": "python3 calc.py", "expected": "-5" }
      ]
    }
  ]
}
```

## 4. フィールド規則（AI が生成するときに守ること）

1. `case_id` はファイル内で一意でなければならない。
2. `kind` が `unit` のときは `inputs` に 1 件以上、`integration` のときは実行コマンド 1 本以上を含める。
3. 正常系 1 件に対し、エッジケース（境界値・不正入力）を最低 1 件用意する。
4. `stdout_exact` と `stdout_contains` の両方を埋める場合、評価は `stdout_contains` を優先してよいが、完全一致が保証できる場合は `stdout_exact` を使う。
5. `checks` の `check_type` は `verification_format_sample.json` のスキーマと揃える。
6. 期待終了コードが 0 以外の場合（異常系）、`summary` にその理由を書く。
7. テスト結果は `verification_format_sample.json` の `run_results` フォーマットで保存する。

## 5. 実行と結果保存

- 実行: `bash -c 'cd self && python3 test/runner.py'`
- 結果保存先: `self/reports/` 配下、または `verification_format_sample.json` と同じスキーマの JSON。
- 合否: 全 `checks` が `passed: true` の場合のみ `PASSED`。1 つでも false なら `FAILED`。
