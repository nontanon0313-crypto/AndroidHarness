---
id: parts
title: 部品と役割
category: 仕様
order: 2
files: []
docs: []
features:
---
# 部品と役割

#### .github/workflows
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| duplicate_imports.yml | （説明なし） |

#### ai
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| apply_log.py | 適用履歴の追記ログ（apply_log）を管理するユーティリティ |
| autoflow_config.py | autoflow_config.py: 自動適用の設定JSONを読み込み・スキーマ検証・正規化するローダ |
| check_test_imports.py | check_test_imports.py: tests/test_*.py を compileall し、ast で抽出した import 文を ai/stubs込みで試行して PASS/TOTAL |
| data_input_validator.py | ai/data_input_validator.py |
| diff_size.py | diff_size.py: PRのunified diffから追加・削除・合計変更行数を数える計測ユーティリティ（門番のdiffサイズ上限チェック用） |
| fix_queue.py | 修正候補キュー（JSONファイル）の管理モジュール |
| fix_size_classifier.py | 役割: 差分テキストの変更行数から修正サイズを分類する関数 |
| model_fallback_order.json | （説明なし） |
| profit_schedule_ref.py | 役割: 利益最大化スケジューリング（0-1 ナップサック型 DP）の参照実装 |
| review_logger.py | 自動レビューの結果をJSON形式で記録するモジュール |
| rollback_apply.py | ロールバックスクリプト: 指定されたコミットハッシュを revert し、ログを記録します |
| rollback_verify.py | Rollback 後のリポジトリ状態を snapshot（git HEAD hash + SHA-256 チェックサムリスト）と照合する。 |
| safety_engine.py | 役割: 安全ルールを読み込み diff の安全判定を行い、判定理由をログへ残す |
| scan_test_imports.py | scan_test_imports.py: tests/test_*.py の import を ast.parse で走査し、解決できないモジュールの JSON (missing_modules)  |
| self_modify_safety_check.py | 安全性チェックスクリプト: Python ファイルの構文チェック（py_compile 使用） |
| smoke_test_post_apply.py | 役割: 適用後のスモークテストスクリプト |
| sub_git_diff_check.py | 役割: git diff から差分を抽出し、危険パターンや特定ファイルへの変更を検知して安全かどうかを判定する |
| syntax_checker.py | 自己コード修正の適用前に Python ファイルが構文エラーを含まないかを ast で事前検証する |
| token_budget_report.py | トークン消費をタスク種別(CODE/DATA/GIT/RESEARCH)別に集計し1行ずつ出力するスクリプト（集計 report と1行追記 append_1line の2関数） |
| triage_firstpass.py | 役割: selfcheck-data-20261231 JSON を読み、初回不合格の作業を「失敗種別 × 対象サイズ」の 2 軸で分類し、小さくすべき閾値を ai/triage_firstpass_ |
| triage_firstpass_report.json | （説明なし） |
| turn_budget.py | ターン内のツール呼び出し件数をカウントし、上限の70%超過をwarn_overspending()で検知する簡易トラッカー |
| utils.py | 役割: self/ai/utils.py の再エクスポート（実体は self/ai/utils.py にある） |
| verify_helper.py | 検証コマンド実行前の target_path 事前チェック補助 |

#### ai/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| config_sample.json | （説明なし） |

#### ai/stubs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | ai/stubs: 欠落モジュールのインポート用スタブ置き場（実装なし） |
| interruption_classifier.py | interruption_classifier.py: self.interruption_classifier のスタブ（実装なし） |
| path_guard.py | path_guard.py: tools.rsi.path_guard のスタブ（tests/test_path_guard.py 用・実装なし） |
| pr_duplicate_check.py | pr_duplicate_check.py: self.tools.pr_duplicate_check のスタブ（実装なし） |
| repetition_detector.py | repetition_detector.py: self/utils/repetition_detector のトップレベル名用スタブ（tests/test_repetition_detector.p |

#### ai/stubs/helpers
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| file_existence_helper.py | file_existence_helper.py: helpers.file_existence_helper のスタブ（tests/test_missing_file.py 用・実装なし） |
| missing_file_exception.py | missing_file_exception.py: helpers.missing_file_exception のスタブ（tests/test_missing_file.py 用・実装なし） |

#### ai/stubs/self/autonomy
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| proposal_fingerprint.py | proposal_fingerprint.py: self.autonomy.proposal_fingerprint のスタブ（tests/test_proposal_fingerprint.py  |

#### ai/stubs/self/tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| proposal_history.py | proposal_history.py: self.tools.proposal_history のスタブ（tests/test_proposal_history.py 用・実装なし） |

#### ai/stubs/self/tools/rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| evidence_markdown.py | evidence_markdown.py: self.tools.rsi.evidence_markdown のスタブ（tests/test_evidence_markdown.py 用・実装なし） |

#### ai/stubs/tools/rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| path_guard.py | path_guard.py: tools.rsi.path_guard のスタブ（tests/test_path_guard.py 用・実装なし） |

#### ai/test_pr_cases
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| safe_comment.diff | （説明なし） |
| safe_message.diff | （説明なし） |

#### ai_data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| exceptions.log | （説明なし） |

#### executor:/tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| case_converter.py | snake_case と camelCase の相互変換を行う公開関数（snake_to_camel / camel_to_snake） |
| list_goal_files.py | 役割: 目標フォルダ（このスクリプトがあるディレクトリ）直下のファイル一覧を出力し、必須ファイルの不足を警告する |
| reopen_fail_patterns.md | 再開失敗（自動再開の停止）パターン整理メモ |

#### executor:/tasks/goal-rsi/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_case_converter.py | case_converter.py の snake_to_camel / camel_to_snake の通常ケースを検証する単体テスト |

#### fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| snapshot_dummy.json | （説明なし） |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| central.log | （説明なし） |
| diff.log | （説明なし） |
| test_logger.log | （説明なし） |

#### output
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| report.html | （説明なし） |

#### review_logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test.json | （説明なし） |

#### samples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| validation_items.json | （説明なし） |

#### scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| bench_delta.py | ベンチマーク差分計算スクリプト。旧ベンチマークJSONと新ベンチマークJSONを受け取り、指標ごとの差分と5%悪化フラグを出力する。 |
| diff_extractor.py | 役割: 新旧ディレクトリから差分を抽出し、詳細ログを logs/diff.log に書き出す |
| interruption_classifier.py | （説明なし） |
| notify_apply.py | notify_apply.py - Simple notification for apply results |
| syntax_gate.py | syntax gate: check all .py files for valid Python syntax |
| test_notify_apply.py | test_notify_apply.py - Verify notify() prints success and failure messages |

#### src/analyzer/data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample.log | （説明なし） |

#### src/analyzer/reports
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| summary.md | （説明なし） |

#### tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| reopen_fail_patterns.md | 再開失敗（自動再開の停止）パターン整理メモ |

#### tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | Role: tests package marker (empty; makes tests/ importable as a package) |
| execution_time_baseline.json | （説明なし） |
| fixture_manifest.py | 回帰テスト用固定データファイルのSHA256マニフェストを生成・照合し、ドリフトを検出する。 |
| fixture_sha.json | （説明なし） |
| import_check_report.py | tests/import_check_report.py: 欠落モジュール一覧を受け取り、各モジュールを python3 -c 'import x' で試し、PASS/FAIL 件数を一行出力する |
| record_execution_time.py | 役割: tests/ 下の回帰テスト各メソッドの実際の実行時間を計測し、tests/execution_time_baseline.json に {test_name: seconds} で記録する。 |
| test_apply_log.py | 適用履歴の追記ログテスト |
| test_case_converter.py | case_converter.py の snake_to_camel / camel_to_snake の通常ケースを検証する単体テスト |
| test_central_logger.py | CentralLogger の動作を検証するユニットテスト |
| test_change_size.py | 役割: classify_change_size 関数のユニットテスト |
| test_data_processing.py | （説明なし） |
| test_evidence_markdown.py | （説明なし） |
| test_fix_queue.py | ai/fix_queue.py の unittest（add → next の流れを確認） |
| test_fix_size.py | 役割: classify_fix_size 関数のユニットテスト |
| test_gate_timeout.py | gate_timeout.run_with_timeout の即時完了・遅延関数・例外の3ケースを検証する単体テスト |
| test_loop_history.py | Tests for loop_history: normal, loop detection, no detection. |
| test_missing_file.py | Tests for missing file handling - verify FileNotFoundError when file does not exist |
| test_path_guard.py | 書き込み先の安全確認部品の単体テスト |
| test_proposal_fingerprint.py | 提案指紋生成関数の単体テスト。 |
| test_proposal_history.py | テスト: 提案履歴の追記と重複判定 |
| test_repetition_detector.py | repetition_detector の単体テスト（繰り返しあり True・通常 False） |
| test_validate_proposal.py | 役割: self/validate_proposal.py の 3 門（合格・行数超過・安全ファイル）を検証する unittest |
| test_verify_cmd_lint.py | 役割: self/tools/verify_cmd_lint.py の lint_commands の正常・異常ケーステスト。 |
| timeout_config.json | （説明なし） |
| timeout_runner.py | 回帰テスト実行器: tests/timeout_config.json を読み込み、個別テストを per_test_seconds で強制終了する |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| loop_sample.txt | （説明なし） |
| regression_base.py | 回帰テスト基盤用：既知の正しい入力と期待出力を固定したベースデータ（3組） |

#### tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| safety_report.py | 安全性チェックの実行結果（辞書）を表形式の HTML に変換して output/report.html に書き出すツール |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| apply_timeout.py | 自動適用プロセスが長時間停止しないためのタイムアウトラッパー |
| central_logger.py | Central logger that writes timestamped messages to a unified log file |
| change_size.py | 差分行数に基づく修正サイズ分類関数（small/medium/large） |
| lock_util.py | ロックユーティリティ：ファイルベースの排他ロック（acquire/release）で作業の同時実行を防ぐ。 |
| lock_util_selftest.lock | （説明なし） |
| lock_util_selftest.py | lock_util の簡易自己テスト：ロック取得と解放を 2 回実行し、例外が出ないことを確認する。 |
| log_analyzer.py | 役割: 障害ログ（EXCEPTION / VERIFICATION_FAILED / スタックトレース）を解析し、原因を自動特定して logs/diagnosis にデバッグレポートを生成する |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| review.md | （説明なし） |
| .gitignore | （説明なし） |
| .rollback.diff | （説明なし） |
| apply_timeout_check_blocker.md | 自動適用タイムアウトハンドラ：完了条件コマンドのブロッカー記録 |
| auto_apply_flow.md | Role: 自己コード修正の自動適用フロー（検出→安全性チェック→PR生成→自動レビュー→マージ）を定義する設計書草案 |
| case_converter.py | snake_case と camelCase の相互変換を行う公開関数（snake_to_camel / camel_to_snake） |
| check_paths.py | 検証チェックのパス引数（/com.android/... 等の絶対パス）をカレントディレクトリ基準の相対パスに正規化し、存在を確認するユーティリティ |
| data_patterns.json | （説明なし） |
| data_processing.py | （説明なし） |
| ex2.lock | （説明なし） |
| gate_log.py | 役割: ゲートテスト結果の JSONL 追記・読み込み |
| gate_timeout.py | 門番テストのタイムアウト部品: 関数を子スレッドで制限時間付き実行し (ok, elapsed, timed_out) を返す |
| git_wrapper.sh | git_wrapper.sh: git add → 固定メッセージの commit → push を行い、成功時に "git operations successful" を出力するラッパ（add/c |
| list_goal_files.py | 役割: 目標フォルダ（このスクリプトがあるディレクトリ）直下のファイル一覧を出力し、必須ファイルの不足を警告する |
| loop_predictor.py | 役割: self/loop_predictor.py をワークスペースルートから import 可能にする shim |
| midrun_check_analyzer.py | ルートからの import 用プロキシ: 実体は self/midrun_check_analyzer.py を読み込んで再エクスポート |
| pr_creator.py | Role: PR作成スクリプト。ブランチ名とPRタイトルを生成し、gh CLI で GitHub PR を作成する。 |
| reopen_fail_patterns.md | 再開失敗（自動再開の停止）パターン整理メモ |
| run_duplicate_ci.sh | ローカルでの duplicate_imports チェックスクリプト |
| task_log.json | （説明なし） |
| test_apply_timeout.py | apply_timeout のテスト: 遅延関数がタイムアウトされることと、正常完了・例外伝播を確認する |
| test_pr_creator.py | Role: pr_creator.py の単体テスト。GitHub API（gh CLI）呼び出しをモックし、期待パラメータを検証する。 |
| tmp.lock | （説明なし） |
| token_budget_estimator.py | 役割: 作業先頭から「token_budget_estimator」を読みやすくするリエクスポート用しむ（実体は self/token_budget_estimator.py）。 |
| unstable_test_schema.json | （説明なし） |
| utils_sum.py | 役割: 数値辞書の値を合計する関数を提供 |
| improve-data.md | 自己点検: DATA の作業の初回合格率 32% の原因分析 |
| improve-data.md | # 原因 |
| improve-code.md | CODE 作業の初回合格を上げるための改善メモ |
| improve-code.md | improve-code.md — CODE 作業の初回合格率（41% / 151 件）改善メモ |
| improve-git.md | # 原因 |
| improve-data.md | improve-data.md — DATA 作業の初回合格率（31% / 32 件）改善メモ |
| improve-data.md | DATA 作業 自己点検：初回合格率 20% の原因と決まり |
| improve-git.md | GIT 作業の初回合格率改善（33%） |
| improve-data.md | improve-data.md |
| improve-data.md | # 原因 |

先頭に説明の無いファイルが 33 件あります（役割が分からないもの）。
