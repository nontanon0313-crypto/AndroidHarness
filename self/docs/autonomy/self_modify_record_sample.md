<!-- 役割: 修正記録フォーマットの記入例（直近の失敗 1 件の実例） -->
# 修正記録の記入例：SYNTAX_ERROR の実例

## 記録例

- **種別**: fix（不具合対処）
- **日付**: 2027-01-02（JST）
- **対象**: self/tests/debug_log.txt に記録された検証失敗（コマンド `python3 -c import nonexistent_module_xyz`）
- **読んだコード**: self/エラー解析ログ出力.py（失敗ログの生成・分類ロジック `classify_failure()`、ログフォーマット `debug_log.txt` の構造）
- **失敗内容**: exit=1 / CLASSIFICATION: SYNTAX_ERROR / CMD: `python3 -c import nonexistent_module_xyz`（2027-01-01T17:47:45+0000）
- **読んで疑ったこと**:
  1. `python3 -c` に渡した引数がクォートされずシェルに分割されている可能性
  2. `-c` のスクリプト自体の構文ミス
  3. モジュール欠損（`nonexistent_module_xyz` は存在しない）
- **疑った原因**: `-c` 引数がシェルに分割され、Python には `import` だけが渡されていた
- **直し方**: `-c` の引数をクォートしてコマンドラインを1行に戻す
  - 修正前: `python3 -c import nonexistent_module_xyz` → SyntaxError exit=1
  - 修正後: `python3 -c "import nonexistent_module_xyz"` → SyntaxError は消え、ModuleNotFoundError(No module named 'nonexistent_module_xyz')（exit=1、モジュール不在が期待通りに出る＝解析の原因が解消）
- **確かめた方法**:
  1. 修正前コマンドを実行 → `SyntaxError: Expected one or more names after 'import'` を確認（exit=1）
  2. 修正後コマンドを実行 → `ModuleNotFoundError: No module named 'nonexistent_module_xyz'` を確認（exit=1、構文エラーは解消）
  3. ログファイル `self/tests/debug_log.txt` は手編集せず、上記結果をこの記入例に記録
- **結果**: 失敗原因（構文エラー）はクォート不足が原因と確定。失敗記録フォーマット（コマンド・時間・失敗の3項目）に従って記録を完了
- **確認コマンド例**: `python3 -c "import <モジュール>"` のようにクォートすることが重要

## 学んだこと

- `python3 -c` の引数はクォートしないとシェルに分割され、Python には一部の単語しか渡らなくなる。
- エラー分類は「構文エラー」と「実行時例外」を切り分けることで、原因の違いを正しく把握できる。
- 速すぎる推測は避け、まず実際のコマンドを実行して失敗を再現してから考えるのが確実。
- 失敗ログは手編集をせず、記録は別のファイル（この記入例）に残す。ログの追記は `エラー解析ログ出力.py` が行う。
