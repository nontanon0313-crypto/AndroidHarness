# 差分生成エンジン仕様書（R&D / 自律修正用）

自律的なコード修正（self-patch）を安全に適用するための差分生成エンジンの仕様定義書。
差分の作り方・適用方法・失敗時の復旧方法を1つのパイプラインとして定義する。

- 作成: 2027-01-01
- 状態: 草稿（v0.1）
- 対象ファイル群: `diff_generator.py`, `diff_normalize.py`, `diff_validator.py`（self/ シム経由）,
  `verify_patch.py`, `git_safety_check.py`, `patch_branch_committer.py`, `diff_logger.py`

## 1. 目的と範囲

### 1.1 目的

自律エージェント（本ハーネス）が `self/` やリポジトリのコードを修正する際に、
「修正前のテキスト」と「修正後のテキスト」から統一的な差分（unified diff）を生成し、
それを検証した上で安全に適用・コミットし、失敗時は復旧できるようにする。

### 1.2 範囲

| 項目 | 内容 |
|------|------|
| 入力 | 修正前テキスト（old）、修正後テキスト（new）、対象ファイルパス |
| 出力 | Unified Diff 形式の差分テキスト、検証結果、git 適用結果 |
| 対象リポジトリ | `self/` 下およびワークスペース内の python ソース |
| 非対象 | 外部サービスへのパブリッシュ、バイナリファイル、ロックファイルの自動解決 |

## 2. 用語定義

| 用語 | 定義 |
|------|------|
| 差分生成 | old / new から unified diff テキストを作る処理 |
| 適用 | 差分をファイルへ反映し、検証まで通す一連の操作 |
| 復旧 | 適用失敗時に前回の既知安全状態へファイルと git 状態を戻す処理 |
| 安全状態 | `git_safety_check.is_repo_clean() == True` を満たす状態 |

## 3. 差分生成

### 3.1 形式

標準の Unified Diff（git 互換）を使う。ヘッダと hunk 記法は次のとおり。

```
--- <old_name>
+++ <new_name>
@@ -old_start,old_count +new_start,new_count @@
 未変更行
-削除行
+追加行
```

- 行数は 1 のとき `,1` を省略する（git スタイル）。
- old と new が同一の場合は空文字列（差分なし）を返す。

### 3.2 実装

`diff_generator.py` の `generate_unified_diff(old, new, old_name, new_name, context=3)`。

- `difflib.SequenceMatcher` で行単位の一致列を求め、
  `context`（既定 3）行の前後コンテキストを hunk として展開する。
- 行末改行を必ず保証する（`_split_lines` が `\n` で終える）。
- 外部ライブラリに依存しない。

### 3.3 正規化

生成・保存・適用の前に、`diff_normalize.py` で差分テキストを整える。

| 処理 | 内容 |
|------|------|
| 改行統一 | CRLF / 単独 CR を LF に変換 |
| 行末空白除去 | 各行末尾の半角・全角空白・タブを除去（インデントは保持） |
| 末尾改行保証 | 空でない差分は末尾に `\n` 1 個 |
| 行数不変検証 | `normalize_and_verify` で前後の `count_lines()` が一致することを確認 |

正規化で行数が変わる場合は正規化を失敗として扱わないで処理を停止し、
原因（改行コードの混在や壊れた差分）を `diff_logger` に記録する。

### 3.4 検証

`diff_validator.py`（後方互換シム経由）の `validate(diff_text)` を通す。

- 差分形式の整合性（`---` / `+++` / `@@` の存在、hunk 内部の行整合）を確認。
- 検証失敗時は適用に進めず、`diff_logger.record_diff_result(status="failure", reason=...)`
  に記録する。

### 3.5 生成手順（手順書）

1. old / new テキストを UTF-8 文字列として準備。
2. `generate_unified_diff(old, new, old_name=<ファイル名>, new_name=<ファイル名>)` で差分を生成。
3. `diff_normalize.normalize_and_verify(diff_text)` で正規化＋行数不変を確認。
4. `diff_validator.validate(normalized_diff)` で形式検証。
5. 成功なら `diff_logger.record_diff_result(status="success", diff_text=normalized_diff, ...)`。
   失敗なら `status="failure"` と理由を記録し、次のセクションの復旧手順へ。

## 4. 差分適用

### 4.1 適用前の安全確認

適用前に必ずリポジトリの安全を確認する（`git_safety_check.py`）。

```
is_repo_clean(repo_path) == False
→ 未コミット変更があるため、そのまま適用すると復旧点が崩れる。
→ 処理を停止し、既存変更のコミットまたは破棄を呼び出し側（エージェント）が判断。
```

- リポジトリ外（`.git` なし）はクリーン扱いで通す。
- git 実行不能時は安全確認不能として False を返し、適用しない。

### 4.2 適用方法

1. 差分を一時ファイル（`.harness-scratch/` 配下）に書き出す。
2. `git apply --check` でドライラン（失敗したら適用せず終了）。
3. 問題がなければ `git apply` で適用。
4. 適用後、対象ファイルに対し `verify_patch.py` を実行する。
   - `check_syntax`: `ast.parse` による構文検査。
   - `try_import`: モジュール読み込み試行。
   - 構文エラーなら適用を差し戻す（セクション 5）。
5. 問題がなければ `patch_branch_committer.build_commands` で
   `feature/self-patch-YYYYMMDD` ブランチを作成し、対象ファイルをコミットする。

### 4.3 適用禁止範囲（ルール）

- `.git/`（履歴）、`logs/`（実行ログ）、`diff_dataset/`（固定サンプル）は対象にしない。
- 進行中ファイル（他タスクが編集しているファイル）への同時適用は禁止。
- ブランチ操作は `git_brancher` 系または `patch_branch_committer` 経由のみ。

## 5. 失敗時の復旧

### 5.1 失敗ケース分類

| ケース | 検出箇所 | 復旧方法 |
|--------|---------|---------|
| 差分検証失敗 | §3.4 | ファイル書き込み前なのでファイルは変化なし。ログ記録のみ |
| `git apply --check` 失敗 | §4.2-2 | 差分と現ファイルの乖離。old テキストの再取得から差分を再生成 |
| `git apply` 部分適用 | §4.2-3 | §5.2 の git 復旧手順 |
| 構文エラー | §4.2-4 | §5.2 の git 復旧手順 |
| import 失敗（依存未解決） | §4.2-4 | 構文エラーと区別。依存問題として報告し、復旧は §5.2 |

### 5.2 git 復旧手順（部分適用・破損時）

差分適用後にリポジトリが破損した場合の復旧は次の順で行う。

1. `git status --porcelain` で変更ファイルの一覧を取得。
2. `git checkout -- <破損ファイル>` で該当ファイルだけ安全状態へ戻す
   （他の変更を残す場合のみ個別に）。
3. 全破損の場合は `git reset --hard <適用前の HEAD>`。
4. `is_repo_clean()` で確認し、安全状態を再確認。
5. `diff_logger.record_diff_result(status="failure", reason="apply-failed-restored", ...)`
   に復旧結果を記録。

> 原則: 適用前のコミット（または安全状態）が存在しない状態で
> 部分適用を放置しない。常に復旧後の安全確認とログ記録を行う。

### 5.3 再試行と停止

- 差分の再生成＋再適用は最大 3 回まで（`diff_logger` の `attempts` に記録）。
- 3 回連続失敗したら、原因を `failure_reasons` に分類してログに集計し、
  エージェントは停止して `request_user_decision` で利用者に判断を仰ぐ。
- 同じ差分の同じ失敗の繰り返し（出力ループ）は禁止。

## 6. ログ・監査

- 全差分生成・適用・復旧の結果は `diff_logger.record_diff_result` で
  JSONL（`logs/diff_generation.log.jsonl`）に追記する。
- 記録項目: タイムスタンプ、patch_id、対象ファイル、差分本文、
  成功/失敗、理由、試行回数。
- `summarize_log` で失敗理由ごとの件数を集計し、
  再発防止ルールの材料にする。

## 7. 制約・将来拡張

- 1 ファイル 400 行以下の構成を維持する（ファイル先頭に役割 1 行記載）。
- 外部依存ライブラリを import しない（`difflib` は標準ライブラリ）。
- 将来: AST ベースの差分（文法単位）への拡張、パッチの衝突検出強化。

## 8. 検証チェックリスト

| # | チェック項目 | 通し方 |
|---|------------|--------|
| 1 | 差分生成 | `diff_generator_test.py` / `test_diff_generator.py` 実行 |
| 2 | 正規化・行数不変 | `python3 diff_normalize.py --check <差分ファイル>` |
| 3 | 形式検証 | `python3 -c "import diff_validator; print(diff_validator.validate(open('x.patch').read()))"` |
| 4 | 構文検証 | `python3 verify_patch.py <対象.py>` の `syntax_ok` 確認 |
| 5 | 安全確認 | `python3 git_safety_check.py` の終了コード 0/1 |
