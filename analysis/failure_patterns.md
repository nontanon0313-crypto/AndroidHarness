役割: CODE/DATA業務の失敗ログをカテゴリ分類し、次回の修正方針のヒントとして再利用するリスト。

# 既存の失敗パターンの分類とタグ付け

生成日: 2027-01-02（JST）。対象: ワークスペース内の CODE/DATA 業務失敗ログ。

## 1. データソースと集計基準

| ソース | 形式 | 採用した失敗レコード | 失敗判定フィールド |
|---|---|---|---|
| sample_failure_logs.jsonl | JSONL | 12件（T-001〜T-012） | error_type（全行が失敗記録） |
| logs/verification_failures.json | JSON | 2件（VF-52404, VF-53259） | status=="FAILED" / exit_code!=0 |
| logs/history.jsonl | JSONL | 5件（attempt 2〜6） | rc!=0（127/3/7） |
| failure_log.txt | テキスト | 6件（実効行のみ） | 2列目の種別トークン |
| failure_template.json | JSON | 0件（カテゴリ定義のみ・参照用） | — |
| self/reports/failure_patterns.json | JSON | 0件（既存集計。重複のため二重計上しない） | — |

合計: **25件の失敗レコード**

### 除外記録（過剰計上防止）

- logs/history.jsonl: rc=0 の2件（attempt 1, 7）は成功記録のため除外。
- failure_log.txt: 行6「TIMEOUT OLD - should be excluded」、行8（タイムスタンプ無し garbage line）、行9（2020年の OLD_TYPE）の3行を除外。
- out/pipeline_log.txt / out/coverage*.json / logs/diff_generation/*: 成功記録のみ。失敗レコードなし。
- self/reports/failure_patterns.json: sample_failure_logs.jsonl 12件＋failure_log.txt サンプル9件（除外行含む）の既存集計。重複を避けるため本集計には含めない。

## 2. カテゴリ別分類リスト

### 2.1 構文エラー（SyntaxError）— 1件

| ID | ソース | 内容 | タグ |
|---|---|---|---|
| VF-52404 | logs/verification_failures.json | example_fail.py 行3 `return x +` で SyntaxError: invalid syntax | syntax:syntax_error |

**修正方針のヒント**: ログに file/line があるため該当行を直接特定できる。実行・コミット前に `python3 -m py_compile <file>`（または syntax_checker.py）で事前検出する。

### 2.2 実行時例外（EXCEPTION）— 4件

| ID | ソース | 例外クラス | 内容 | タグ |
|---|---|---|---|---|
| T-004 | sample_failure_logs.jsonl | ZeroDivisionError | calc.py:42 ゼロ除算 | runtime:zero_division |
| T-005 | sample_failure_logs.jsonl | FileNotFoundError | loader.py:17 config.json 不存在 | runtime:file_not_found |
| T-006 | sample_failure_logs.jsonl | KeyError | protocol.py:88 キー 'memory_used' 欠落 | runtime:key_error |
| VF-53259 | logs/verification_failures.json | ModuleNotFoundError | 実在しないモジュールの import | runtime:import_missing |

**修正方針のヒント**: いずれも traceback_file/line が記録されているので行特定から着手。ZeroDivisionError は除算ガード、FileNotFoundError はパス・設定ファイル存在確認、KeyError はキー存在チェック（dict.get / デフォルト値）、ModuleNotFoundError は import 表記と依存のインストール確認。

### 2.3 検証失敗・テスト失敗 — 8件

検証仕様不一致（sample_failure_logs.jsonl, error_type=VERIFICATION_FAILED）:

| ID | ソース | 内容 | タグ |
|---|---|---|---|
| T-001 | sample_failure_logs.jsonl | expected 'OK' / actual 'NG'（verify.py） | verify:command_output |
| T-002 | sample_failure_logs.jsonl | file_exists: sample.txt 不存在 | verify:file_exists |
| T-003 | sample_failure_logs.jsonl | timeout: sleep 100 に対し 30s 上限 | verify:timeout |

コマンド実行失敗（logs/history.jsonl, rc!=0）:

| attempt | rc | 内容 | タグ |
|---|---|---|---|
| 2〜4 | 127 ×3 | command not found: コマンド全体がクォートされ shell が解決できない | cmd:env_missing |
| 5 | 3 | `exit 3`（自己テストの意図された終了コード） | cmd:exit_code |
| 6 | 7 | `echo … && exit 7`（自己テストの意図された終了コード） | cmd:exit_code |

**修正方針のヒント**: 検証不一致は expected/actual の差分確認を優先。file_exists は検証前にファイル作成を、timeout はコマンド分割または上限見直しを行う。rc=127 はコマンド全体をクォートしない（直接実行または bash -c を正しく使う）。rc=3/7 は自己テストの意図された終了コードであり、実障害ではない点に注意。

### 2.4 API/通信エラー（API_ERROR）— 3件

| ID | ソース | 内容 | タグ |
|---|---|---|---|
| T-007 | sample_failure_logs.jsonl | HTTP 429 rate limit（retry_after 60s, provider nvidia） | api:rate_limit |
| T-008 | sample_failure_logs.jsonl | HTTP 500 upstream internal server error | api:server_error |
| T-009 | sample_failure_logs.jsonl | Connection reset after 30s（status_code null） | api:connection_reset |

**修正方針のヒント**: 429 は retry_after_seconds を尊重してバックオフ待機后再試行。500 は稍待って再試行またはモデル/エンドポイント切替。接続リセットは再試行ロジック（self/tools/retry_logic.py の max_retries）で吸収。

### 2.5 タイムアウト・IO・パースエラー — 6件（failure_log.txt）

| 種別 | 件数 | 内容 | タグ |
|---|---|---|---|
| TIMEOUT | 3 | connection reset after 30s / upstream slow / deadlock detected | io:timeout |
| IO_ERROR | 2 | disk read failed /（OLD? within window 行） | io:error |
| PARSE_ERROR | 1 | bad json payload | io:parse_error |

**修正方針のヒント**: TIMEOUT は上流遅延・デッドロック確認とコマンドへの明示的 timeout 付与。IO_ERROR はストレージ確認と再試行。PARSE_ERROR は処理前の入力 JSON バリデーション（json.loads を try で囲む、スキーマ検証）。

### 2.6 タスク達成失敗・出力ループ（TASK_FAILED / OUTPUT_LOOP）— 3件

| ID | ソース | 内容 | タグ |
|---|---|---|---|
| T-010 | sample_failure_logs.jsonl | 完了条件未達: sample.txt 作成失敗（phase 9, attempts 3, last_error EXCEPTION） | task:condition_unmet |
| T-011 | sample_failure_logs.jsonl | 完了条件未達: 検証仕様なし（phase 1, attempts 1） | task:no_verification_spec |
| T-012 | sample_failure_logs.jsonl | 返答の繰り返しで打ち切り: output_loop_aborted（phase 9, attempts 2, last_error OUTPUT_LOOP） | task:output_loop |

**修正方針のヒント**: TASK_FAILED は EXCEPTION や OUTPUT_LOOP の下流症状であることが多いため、先に根本原因（2.2 / 2.3）を解消する。検証仕様なし（T-011）はタスク計画時に verificationMethod の checks を必ず定義する。output_loop は同一出力・同一コマンドの反復を避け、アプローチを変える。

## 3. カテゴリ別件数サマリ

| カテゴリ | 件数 | 比率 |
|---|---|---|
| 構文エラー | 1 | 4% |
| 実行時例外 | 4 | 16% |
| 検証失敗・テスト失敗 | 8 | 32% |
| API/通信エラー | 3 | 12% |
| タイムアウト・IO・パース | 6 | 24% |
| タスク達成失敗・出力ループ | 3 | 12% |
| **合計** | **25** | 100% |

## 4. 次回の修正方針への共通ヒント

1. **行特定を優先**: 全ログに file/line、rc、exit_code がある。まず該当行を特定してから修正に入る。
2. **事前チェックで予防**: py_compile（構文エラー）、ファイル存在確認（file_exists 失敗）で実行前検出できる。
3. **API エラーは再試行で吸収**: 429 は retry_after 尊重、その他は retry_logic.py の max_retries で対応。
4. **TASK_FAILED は根本原因を先に直す**: EXCEPTION / OUTPUT_LOOP が下流症状のことが多く、完成条件だけ直しても再発する。
5. **分類パターンはログ実書式に合わせる**: failure_template.json の usage に従い、UNKNOWN が増えたら self/failure_patterns.py のパターンをログ実書式に合わせて更新する。

## 5. 分類タグ一覧（再集計用）

syntax:syntax_error / runtime:zero_division / runtime:file_not_found / runtime:key_error / runtime:import_missing / verify:command_output / verify:file_exists / verify:timeout / cmd:env_missing / cmd:exit_code / api:rate_limit / api:server_error / api:connection_reset / io:timeout / io:error / io:parse_error / task:condition_unmet / task:no_verification_spec / task:output_loop
