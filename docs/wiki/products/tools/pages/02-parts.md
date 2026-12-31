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
| auto_merge.yml | 役割: PR 作成・更新時に auto_merge_guard.py の安全判定を実行して判定ログを出力し、低リスク時のみ auto-merge ラベルを付与する（実際のマージは手動承認のまま） |
| ci.yml | （説明なし） |
| duplicate_imports.yml | （説明なし） |

#### ai
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | ai パッケージ初期化（regex_neg_core 等の負例生成部品をまとめる） |
| apply_log.py | 適用履歴の追記ログ（apply_log）を管理するユーティリティ |
| approve_pr.py | ai/approve_pr.py: PR差分を解析し、safety_checker.is_safeで承認判定を行うモジュール |
| auto_merge_guard.py | 役割: SafetyRule クラス - 禁止パターン・許可リストでリスクスコア(0-100)を算出する安全判定エンジン |
| autoflow_config.py | autoflow_config.py: 自動適用の設定JSONを読み込み・スキーマ検証・正規化するローダ |
| battery_check_refactor.py | 役割: 電池残量の安全判定（閾値ベース） |
| diff_delete_rename.py | 役割: unified diff から削除ファイルとリネームを抽出するパーサ |
| diff_parser.py | 役割: PR差分（unified diff）をパースし、ファイルごとの追加/削除行を返す |
| fix_queue.py | 修正候補キュー（JSONファイル）の管理モジュール |
| fix_size_classifier.py | 役割: 差分テキストの変更行数から修正サイズを分類する関数 |
| git_branch_switch_auto.py | 役割: subprocess を用いて新しいブランチを作成し、git checkout -b で自動的に切り替える。実行後は git rev-parse --abbrev-ref HEAD で現在のブ |
| judge_log.py | 機械的な判定結果を1行JSONで追記するログ記録機能。 |
| judge_reason.py | 役割: ルールに基づく判定理由の生成 |
| merge_rules.yaml | 役割: auto_merge_guard.py 用の安全判定ルール設定 (禁止パターン・許可リスト・リスクスコア重み) |
| profit_schedule_ref.py | 役割: 利益最大化スケジューリング（0-1 ナップサック型 DP）の参照実装 |
| regex_neg_core.py | 負例生成の核心ロジック：generate() でテスト用に負例の種類を指定できる |
| regex_neg_eval.py | 負例リストの品質を数値で評価する部品（evaluate_coverage） |
| regex_negative_generator.py | 正規表現パターンからマッチしない文字列を生成する部品（generate_negative_examples） |
| review_logger.py | 自動レビューの結果をJSON形式で記録するモジュール |
| rollback_apply.py | ロールバックスクリプト: 指定されたコミットハッシュを revert し、ログを記録します |
| rollback_verify.py | Rollback 後のリポジトリ状態を snapshot（git HEAD hash + SHA-256 チェックサムリスト）と照合する。 |
| safety_checker.py | ai/safety_checker.py: diffのファイルリストを受け取り、安全かどうかを判定するモジュール |
| safety_engine.py | 役割: 安全ルールを読み込み diff の安全判定を行い、判定理由をログへ残す |
| scan_test_imports.py | scan_test_imports.py: tests/test_*.py の import を ast.parse で走査し、解決できないモジュールの JSON (missing_modules)  |
| self_modify_safety_check.py | 安全性チェックスクリプト: Python ファイルの構文チェック（py_compile 使用） |
| smoke_test_post_apply.py | 役割: 適用後のスモークテストスクリプト |
| sub_git_diff_check.py | 役割: git diff から差分を抽出し、危険パターンや特定ファイルへの変更を検知して安全かどうかを判定する |
| syntax_checker.py | 自己コード修正の適用前に Python ファイルが構文エラーを含まないかを ast で事前検証する |
| triage_firstpass.py | 役割: selfcheck-data-20261231 JSON を読み、初回不合格の作業を「失敗種別 × 対象サイズ」の 2 軸で分類し、小さくすべき閾値を ai/triage_firstpass_ |
| triage_firstpass_report.json | （説明なし） |
| verify_helper.py | 検証コマンド実行前の target_path 事前チェック補助 |

#### ai/auto_merge
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| benchmark_check.py | ai/auto_merge/benchmark_check.py: ベンチマーク指標が基準値（ベースライン）を下回らないかを判定する |
| logger.py | ai/auto_merge/logger.py: 自動マージ判定 (allow/deny) と理由を標準出力と logs/auto_merge.log に記録する。 |
| safety_engine.py | ai/auto_merge/safety_engine.py: 安全判定エンジン。ルールJSONを読み込み、差分テキストが安全か判定する。 |

#### ai/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| config_sample.json | （説明なし） |

#### ai/safety
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| risk_scorer.py | 役割: 安全判定ルールの検出結果から 0〜100 の整数リスクスコアを算出するモジュール |
| rule_loader.py | 役割: 安全ルール設定の読み込み |

#### ai/test_pr_cases
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| safe_comment.diff | （説明なし） |
| safe_message.diff | （説明なし） |

#### ai_data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| exceptions.log | （説明なし） |

#### benchmarks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| benchmark_file_check.py | 役割: ファイル存在チェック helper のベンチマーク（1000回のランダムチェック所要時間を測定）。 |
| core_benchmark.py | 役割: base/commit のベンチマークとして実行し latency_p99 / throughput / memory_mb を JSON で出力する。 |

#### branch_test_work
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| work_dummy_feature_goal-rsi-branch-test-automation-2.txt | （説明なし） |

#### ci
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| exclude_list.txt | 不安定テスト除外リスト（回帰テスト実行時に一時的に除外） |

#### config
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| category_schema.json | （説明なし） |
| safety_rules_sample.json | （説明なし） |
| safety_rules_schema.json | （説明なし） |

#### dashboards
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| regression-summary.html | （説明なし） |

#### data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| regex_gen_data.json | （説明なし） |
| regex_negative_generator.py | 正規表現パターンと正例から、パターンにマッチしない負例文字列を生成する核心ロジック |

#### data/data/com.androidharness.executor/files/workspace/tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| COMPLETION | （説明なし） |
| COMPLETION_SUMMARY | （説明なし） |
| END | （説明なし） |
| FINAL_SUMMARY | （説明なし） |
| safe_test.py | 役割: 安全なテスト用ファイル |

#### data/user/0/com.androidharness.executor/files/linux/lib/python3.14/site-packages
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sum_func_auto.pth | （説明なし） |

#### diagnostics
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| context_extractor.py | エラーログから指定キーワード前後N行を抽出するモジュール（原因特定用コンテキスト提供） |

#### docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_merge_README.md | 自動マージシステム |
| verification_failure_analysis.md | VERIFICATION_FAILED 失敗パターンの分類と対策設計 |

#### examples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| check_file.py | Check file existence using the file_existence helper |

#### executor:/tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| case_converter.py | snake_case と camelCase の相互変換を行うモジュール。 |
| list_goal_files.py | 役割: 目標フォルダ（このスクリプトがあるディレクトリ）直下のファイル一覧を出力し、必須ファイルの不足を警告する |
| reopen_fail_patterns.md | 再開失敗（自動再開の停止）パターン整理メモ |

#### executor:/tasks/goal-rsi/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_case_converter.py | snake_case と camelCase 変換関数の単体テスト。 |

#### exercises
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| case_convert.py | snake_case から camelCase への変換関数と、その unittest 検証。 |

#### fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| snapshot_dummy.json | （説明なし） |

#### harness
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| watchdog.py | アウトプットループを検知するウォッチドッグ（同一行 3 回連続で例外を投げる）。 |

#### helpers
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| central_logger_stub.py | Central logger stub: simple logger for file check messages |
| file_existence.py | ファイルの存在を確認するヘルパー関数 |
| file_existence_helper.py | File existence helper module |
| missing_file_exception.py | MissingFileException: Custom exception for file not found errors |

#### learning
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| learning_json_stats.py | 役割: JSON データの値を合計して出力する（エラー時はデフォルト値を返す） |

#### logic
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| pattern_matcher.py | エラーメッセージとスキーマに基づきカテゴリIDを判定する |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_merge.log | （説明なし） |
| central.log | （説明なし） |
| config_retention.py | ログ保持ポリシー定義：ローテーションと保持期間の定数を保持する設定ファイル。 |
| diff.log | （説明なし） |
| error.log | （説明なし） |
| interruption_log.jsonl | （説明なし） |
| regex_results.log | （説明なし） |
| regression_results.log | （説明なし） |
| test_logger.log | （説明なし） |
| verify_fail_log.jsonl | （説明なし） |

#### logs/diagnosis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| diagnosis_report.json | （説明なし） |
| diagnosis_report.txt | （説明なし） |

#### logs/raw
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| interrupts.json | （説明なし） |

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

#### sandbox/work
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| .gitignore | （説明なし） |

#### sandbox_env
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| .gitignore | （説明なし） |
| pyvenv.cfg | （説明なし） |

#### sandbox_env/bin
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| Activate.ps1 | （説明なし） |
| activate | （説明なし） |
| activate.csh | （説明なし） |
| activate.fish | （説明なし） |

#### schema
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| bug_pattern_schema.json | （説明なし） |

#### scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| bench_delta.py | ベンチマーク差分計算スクリプト。旧ベンチマークJSONと新ベンチマークJSONを受け取り、指標ごとの差分と5%悪化フラグを出力する。 |
| check_ci_refs.sh | 役割: CI ワークフローの run: 行から python3 呼び出しを抽出し、ai/ 配下の .py 参照が実在するかを確かめる |
| check_file.py | 役割: コマンドライン引数で受け取ったファイルパスの存在をチェックするCLI |
| check_file.sh | 役割: check_file.py を実行するラッパースクリプト |
| check_required_files.sh | 役割: 必須リポジトリファイル（README.md, LICENSE, .github/workflows/ci.yml）の存在を確認する |
| check_schema.py | Minimal test-result JSON schema checker: verifies a JSON document against scripts/test_result_schema |
| count_failures.py | （説明なし） |
| count_test_failures.py | 役割: 回帰テスト失敗ログを集計し、テストIDと失敗回数を表示する |
| debug_test_diff.py | 役割: 期待値と実測値の差分レポート |
| diff_extractor.py | 役割: 新旧ディレクトリから差分を抽出し、詳細ログを logs/diff.log に書き出す |
| exception_classifier.py | EXCEPTION 失敗ログを読み、例外クラス名と該当ファイル名でグループ化して上位5パターンを print する分類スクリプト。標準ライブラリのみ使用。 |
| extract_top_failing_tests.py | 回帰テストの失敗ログから上位のテストファイルを抽出してランキングを work/flaky_rerun.txt に出力し、verify_fail_log.jsonl を生成するスクリプト |
| gen_initial_pass_tests.py | 役割: patterns.json の失敗パターンから正規表現マッチングのテストケースを自動生成し、初回合格率向上を狙う |
| gen_regex_data.py | 正規表現データ生成: 失敗ケースを追加し、正例生成後に負例を生成して negative_examples フィールド付き JSON を出力する |
| gen_regex_edge_cases.py | エッジケース用正規表現テストデータ生成スクリプト |
| init_reports_dir.py | 中断統計レポート用ディレクトリ(self/reports)を安全に作成し書き込み可能性を確認する初期化スクリプト |
| interruption_classifier.py | （説明なし） |
| list_unstable_tests.py | 役割: テスト失敗JSONレポートからファイルごとの失敗を集計し上位N個の不安定なテストを出力する |
| log_error_summary.py | ログファイル群を走査し、EXCEPTION / VERIFICATION_FAILED の発生回数を集計表示するツール。 |
| log_viewer_cli.py | ログファイルから Exception や ERROR 行を抽出する最小限のクラス |
| moving_average.py | Moving average calculation module |
| neg_example_eval.py | 負例JSONの「本当に負例か」を機械検証し、生成速度も出力する評価スクリプト |
| notify_apply.py | notify_apply.py - Simple notification for apply results |
| rank_test_failures.py | 役割: テスト失敗ログを集計するユーティリティ |
| regex_complexity_estimator.py | 正規表現の量指定子ネストを検知し、REDoS 計算量爆発リスクを重み付けスコアで返す簡易推論器 |
| regex_log_handler.py | 正規表現検証結果を構造化ログ（JSON Lines）として保存するハンドラ |
| regex_patterns_def.py | エッジケース用正規表現パターン定義（長い量指定子・ネスト構造の定義部） |
| regex_syntax_checker.py | 正規表現の構文妥当性を検証するチェッカー |
| regex_test_loader.py | 正規表現テストケース（JSON）の読み込みヘルパー。 |
| regression_test_logger.py | Regression test result logger: saves test execution date/time and pass/fail status to logs/regressio |
| run_sandbox.sh | 役割: リポジトリを一時ディレクトリにクローンし、指定ブランチをチェックアウトしてテストを実行し結果を stdout に出力する。 |
| sample_negatives.json | （説明なし） |
| setup_log_dirs.py | ログ保存ディレクトリ（logs/raw, logs/parsed）を作成する初期化スクリプト |
| snake_to_pascal.py | Converts snake_case strings to PascalCase. |
| syntax_gate.py | syntax gate: check all .py files for valid Python syntax |
| test_notify_apply.py | test_notify_apply.py - Verify notify() prints success and failure messages |
| test_result_schema.json | （説明なし） |
| validate_log_integrity.py | 役割: ログディレクトリ内のログファイルについて「空でない」「読み取り可能」等の基本形式を検証し、問題がなければ「Validation OK」を出力する |

#### src
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| camel_case.py | 役割: snake_case と camelCase の相互変換関数と仕様。定期評価の不合格要因の自己検証用。 |
| log_config.py | 役割: ログの保持期間・サイズ制限・保存先パスなどの設定を管理する定数ファイル。 |
| safety_rules_parser.py | 安全ルール設定ファイル（JSON）を読み込み、必須キーを検証して内部表現に変換するモジュール |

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
| __init__.py | テストパッケージ |
| failure_ranking.json | （説明なし） |
| import_check_report.py | tests/import_check_report.py: 欠落モジュール一覧を受け取り、各モジュールを python3 -c 'import x' で試し、PASS/FAIL 件数を一行出力する |
| mock_pr_diff.py | tests/mock_pr_diff.py: 安全判定テスト用のモック差分データ（安全・危険の2種） |
| mock_prs.py | tests/mock_prs.py: テスト用のモックPRオブジェクトを生成するモジュール |
| run_single_test.py | tests/run_single_test.py: 単一テストファイルだけ実行し結果をファイル出力するラッパー。 |
| run_test.py | tests/run_test.py: 安全ルールエンジンと差分パーサを組み合わせたテスト実行用ハンドラ。 |
| temp_workspace.py | TempWorkspaceHelper: sandbox-aware temporary workspace helper for tests |
| test_aggregate.py | 役割: aggregate_failures関数の単体テスト |
| test_apply_log.py | 適用履歴の追記ログテスト |
| test_approval_harness.py | CIテストハーネス: approve_pr によるPR承認判定のユニットテスト。安全PRは承認、危険PRは拒否されることを確認する。 |
| test_backup_before_patch.py | （説明なし） |
| test_benchmark_check.py | tests/test_benchmark_check.py: compare_metrics が基準値割れを正しく判定するかを unittest で検証する |
| test_candidate_selector.py | （説明なし） |
| test_central_logger.py | CentralLogger の動作を検証するユニットテスト |
| test_change_scope_guard.py | （説明なし） |
| test_change_size.py | 役割: classify_change_size 関数のユニットテスト |
| test_check_required_files.sh | 役割: scripts/check_required_files.sh の期待出力と終了ステータスを検証する |
| test_clean_logs.py | clean_logs.pyの動作を検証するユニットテスト |
| test_commit_msg.py | （説明なし） |
| test_context_extractor.py | コンテキスト抽出モジュールの単体テスト |
| test_danger_patterns.py | danger_patterns の単体テスト。標準の unittest のみを使用。 |
| test_data.json | （説明なし） |
| test_data_processing.py | （説明なし） |
| test_diff_delete_rename.py | Unit tests for diff delete and rename parser. |
| test_diff_normalize.py | 役割: diff_normalize.normalize の行末空白除去・空行圧縮・ヘッダ除去をユニットテストする |
| test_diff_parser.py | 役割: ai.diff_parser.parse_diff の差分解析をユニットテストする |
| test_diff_size_guard.py | diff_size_guard の単体テスト。 |
| test_evidence_markdown.py | （説明なし） |
| test_file_check.py | Tests for file existence helper |
| test_file_existence_success.py | ファイル存在チェック成功テスト |
| test_fix_queue.py | ai/fix_queue.py の unittest（add → next の流れを確認） |
| test_fix_size.py | 役割: classify_fix_size 関数のユニットテスト |
| test_function_change_detector.py | 合成 diff に含まれる修正された関数名を検出するユニットテスト |
| test_gate_log.py | gate_log.py の append_result / load_results を検証するテスト |
| test_generated_initial_pass.py | 役割: gen_initial_pass_tests.py が生成した失敗パターンマッチングテスト（手動編集しない） |
| test_integration.py | 役割: パーサ→安全ルール→判定エンジン→ログの結合テスト |
| test_interruption_classifier_missing.py | interruption_classifier.py のファイル不在時例外処理テスト |
| test_json_aggregate.py | （説明なし） |
| test_judge_log.py | 役割: ai/judge_log.py の単体テスト。追記と読み戻し、続けて2件書いたときに2行になることを検証する。 |
| test_judge_reason.py | 役割: judge_reason.py の単体テスト。安全・危険・ルール2件の3パターンを検証する。 |
| test_list_unstable_tests.py | 役割: list_unstable_testsモジュールの単体テスト |
| test_log_viewer_cli.py | ログ抽出 CLI ツール scripts/log_viewer_cli.py の単体テスト |
| test_logger.py | Logger の動作を検証するユニットテスト |
| test_missing_file.py | Tests for missing file handling - verify FileNotFoundError when file does not exist |
| test_moving_average.py | Unit tests for moving_average |
| test_path_guard.py | 書き込み先の安全確認部品の単体テスト |
| test_pr_diff_parser.py | 役割: ai.diff_parser.parse_diff の PR 差分パースをユニットテストする |
| test_pr_duplicate_check.py | 既存提案との重複チェックに関する単体テスト。 |
| test_pr_metrics.py | tests for self/tools/rsi/pr_metrics.py |
| test_proposal_fingerprint.py | 提案指紋生成関数の単体テスト。 |
| test_proposal_history.py | テスト: 提案履歴の追記と重複判定 |
| test_proposal_schema.py | 提案辞書スキーマ検証の単体テスト（正常・キー欠落・型違い）。 |
| test_protected_paths.py | （説明なし） |
| test_regex_negative_generator.py | tests/test_regex_negative_generator.py: 負例生成器 (ai/regex_negative_generator.py) のユニットテスト |
| test_regex_test_data.py | regex_test_data.json の構造検証スクリプト |
| test_regex_validator.py | utils/regex_schema_validator.py の単体テスト: 境界値・異常系を含む正規表現バリデータの検証 |
| test_reject_reasons.py | reject_reasons の理由コード定数と explain() 関数を検証するテスト。 |
| test_repo_clean_check.py | self.tools.repo_clean_check の単体テスト |
| test_report_formatter.py | test_report_formatter.py |
| test_rule_loader.py | rule_loader.py の単体テスト |
| test_safety.py | 役割: safety_check.py の門番ロジック（トークン消費量・テスト失敗数による PR 拒否）の unittest |
| test_safety_engine.py | tests/test_safety_engine.py: Safety engine (load_rules / evaluate) のユニットテスト |
| test_safety_rule_eval.py | 役割: SafetyRule.evaluate(diff_text, changed_files) の禁止パターン検出と許可リスト判定を確認する unittest |
| test_safety_rule_load.py | 役割: SafetyRule と load_rules() が ai/merge_rules.yaml を読み込めることを確認する unittest |
| test_safety_rule_score.py | 役割: SafetyRule.evaluate() の risk_score(0-100) と閾値判定(decision) を確認する unittest |
| test_safety_rules_parser.py | safety_rules_parser.parse_rules の単体テスト（unittest） |
| test_simple.py | tests/test_simple.py: run_single_test.py 検証用の最小テストモジュール |
| test_snake_case.py | （説明なし） |
| test_snake_to_pascal.py | Unit tests for snake_to_pascal function. |
| test_temp_workspace.py | tests/test_temp_workspace.py: TempWorkspaceHelper 単体テスト |
| test_token_cache.py | トークン統計キャッシュの単体テスト（Create/Read/Update/Delete・ヒット/ミス動作） |
| test_validate_proposal.py | 役割: self/validate_proposal.py の 3 門（合格・行数超過・安全ファイル）を検証する unittest |
| timeout_executor.py | タイムアウト付きでサブプロセスコマンドを実行するラッパー。 |
| unstable_exclude.json | （説明なし） |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| expected_findings.json | （説明なし） |
| loop_sample.txt | （説明なし） |
| missing.json | （説明なし） |
| safe_diff.txt | （説明なし） |
| sample_target.py | サンプルプログラム：バグ検出器評価用 |
| test_rules.json | （説明なし） |
| unsafe_diff.txt | （説明なし） |
| valid.json | （説明なし） |

#### tests/schemas
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| result_schema.json | （説明なし） |

#### tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| commit_msg.py | コミットメッセージ生成関数 |
| first_pass_classifier.py | 役割: 1回目不合格ログ行のカテゴリ分類 |
| log_checker.py | ログファイルの存在・読み取り権限・解析可能なエンコーディングを確認するユーティリティ |
| regex_check_runner.py | 正規表現検証スイートのランナー: 既存のユニットテストと JSON スキーマ検証を一括実行する |
| safety_report.py | 安全性チェックの実行結果（辞書）を表形式の HTML に変換して output/report.html に書き出すツール |
| test_log_analyzer.py | 役割: 指定したログディレクトリ内の失敗ログ（テキスト/JSONL）を走査し、EXCEPTION と VERIFICATION_FAILED の発生回数とファイル別サマリーを出力する。 |
| verify_gen.py | 役割: 検証スクリプトの生成 |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| analyze_logs.py | 役割: 障害ログの行数を制限して読み込み、無限ループや出力溢れを防ぐ |
| apply_timeout.py | 自動適用プロセスが長時間停止しないためのタイムアウトラッパー |
| central_logger.py | Central logger that writes timestamped messages to a unified log file |
| change_size.py | 差分行数に基づく修正サイズ分類関数（small/medium/large） |
| file_check.py | File existence check utility. |
| lock_util.py | ロックユーティリティ：ファイルベースの排他ロック（acquire/release）で作業の同時実行を防ぐ。 |
| lock_util_selftest.lock | （説明なし） |
| lock_util_selftest.py | lock_util の簡易自己テスト：ロック取得と解放を 2 回実行し、例外が出ないことを確認する。 |
| log_analyzer.py | 役割: 障害ログ（EXCEPTION / VERIFICATION_FAILED / スタックトレース）を解析し、原因を自動特定して logs/diagnosis にデバッグレポートを生成する |
| logger.py | Logger that writes timestamped messages to a file specified at initialization |
| parser_engine.py | ログ行解析用パーサーエンジン：汎用正規表現でログ行からタイムスタンプとメッセージを抽出する |
| regex_neg_validator.py | 正規表現にマッチしない（正しい負例である）ことを検証するスクリプト |
| regex_perf_checker.py | 役割: 正規表現の実行時間を計測するユーティリティ（バックトラッキングによる性能劣化検知用） |
| regex_schema_validator.py | 正規表現出力用のJSONスキーマバリデータ: LLMが出力する正規表現入り辞書の妥当性を validate_regex_json で判定する |
| sum_func.py | CSV文字列の各列合計関数（空行・欠損値を安全に処理） |
| token_cache.py | トークン使用統計キャッシュ（CRUD・ヒット/ミス計数・LRU 風エビクション） |

#### work
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| flaky_rerun.txt | （説明なし） |
| flaky_rerun_runner.py | 役割: 上位3テストファイルを個別に2回実行し、不安定/常時失敗/安定に分類してwork/flaky_rerun.txtに出力する |
| learning_csv_stats.txt | （説明なし） |
| learning_json_stats.txt | （説明なし） |
| learning_snake_camel.txt | （説明なし） |
| midgoal_check_results.txt | （説明なし） |
| regression_run.log | （説明なし） |
| run_midgoal_checks.py | 役割: 標準ライブラリのみで完結する確認コマンドを順次実行し、結果を work/midgoal_check_results.txt に追記する。 |
| test_result_sample.json | （説明なし） |
| test_simple.py.result.txt | （説明なし） |

#### workspace/self
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |

#### workspace/self/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| test_helper.py | 役割: propose_self_patch 系テスト用のヘルパー（期待パッチ形式の生成と diff 生成・一時ファイル準備） |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| review.md | （説明なし） |
| .gitignore | （説明なし） |
| .rollback.diff | （説明なし） |
| .sc_marker2 | （説明なし） |
| .test_file | （説明なし） |
| LICENSE | （説明なし） |
| README.md | Test Results |
| README_auto_review.md | 自動判定・承認運用手順メモ |
| accuracy_report.py | 役割: 正解ラベルと判定結果JSONを読み込み、正答数・誤判定数（危険見逃し）を集計する |
| analyze_recent_failures.py | 役割: 作業ログ(parsed_logs.json, work/failure_events.jsonl, ai_data/exceptions.log)から |
| analyze_test_failures.py | 回帰テストの失敗ログを解析し、エラータイプ別集計と不安定テストのランキングを表示する |
| apply_timeout_check_blocker.md | 自動適用タイムアウトハンドラ：完了条件コマンドのブロッカー記録 |
| auto_apply_flow.md | Role: 自己コード修正の自動適用フロー（検出→安全性チェック→PR生成→自動レビュー→マージ）を定義する設計書草案 |
| bug_pattern_report_template.md | （説明なし） |
| bug_report_validator.py | 役割: 生成されたバグレポートが形式的に正しいか、必要なキーワードを含んでいるかを検証する |
| case_converter.py | snake_case と camelCase の相互変換を行う公開関数（snake_to_camel / camel_to_snake） |
| change_detector.py | Function change detector script reading two versions of a function from self/ and outputting added/r |
| clean_logs.py | ログに含まれるANSIエスケープシーケンスや不要な装飾文字を除去し、解析可能な純粋テキストを出力するユーティリティ |
| create_branch.sh | Git ブランチ作成スクリプト：修正用ブランチを自動作成して作業開始可能にする |
| create_labels.py | 境界ケース差分データに対する正解ラベルを生成して labels.json に書き出すスクリプト |
| create_sandbox_structure.sh | サンドボックスディレクトリ構造の自動作成スクリプト |
| create_self_inventory.py | Role: Creates a recursive file inventory list of the self/ directory |
| csv.py | CSV標準ライブラリにSomeFuncを追加するシム |
| csv_sum_func.py | CSV文字列の指定列の数値を合計する関数 |
| csv_sum_test.py | CSV集計関数 csv_sum_func.column_sum のユニットテスト |
| danger_patterns.py | 危険変更パターン検出モジュール。差分行に危険なコードが含まれるかを正規表現で検出する。 |
| data.csv | （説明なし） |
| data.json | （説明なし） |
| data_patterns.json | （説明なし） |
| data_processing.py | （説明なし） |
| diff_checker.py | 修正案のdiff出力をメモリ上で検証するモジュール。 |
| diff_normalize.py | 差分テキスト正規化ヘルパー: diff ヘッダ除去・行末空白除去・空行圧縮を行い、判定対象行リストを返す。 |
| diff_size_guard.py | 差分サイズ上限ガード。 |
| dummy.log | （説明なし） |
| duplicate_imports.py | 役割: ルート直下から self/duplicate_imports.py をインポート可能にするエイリアス |
| ex2.lock | （説明なし） |
| exclude_flaky_tests.py | 役割: 不安定テストの除外リストファイルからテスト ID を読み込み、リストとして返す |
| export_signatures.py | exports signatures from signatures.json to signatures.csv |
| extract_context.py | エラーログから指定キーワード周辺のコンテキストを抽出するユーティリティ |
| extract_signature_test.py | 関数シグネチャ抽出用正規表現パターン検証テスト |
| fail_extractor.py | 失敗ログ（FAIL_LOG）からエラー種別・メッセージ・トレースバック要点を抽出し JSON で出力するモジュール |
| failure_patterns.txt | （説明なし） |
| failure_patterns_study.md | 失敗メッセージ解析のパターン学習メモ |
| func.py | 役割: snake_case から camelCase への変換関数を提供する |
| gate_log.jsonl | （説明なし） |
| gate_log.py | 役割: ゲートテスト結果の JSONL 追記・読み込み |
| generate_pr_template.py | PR説明テンプレート生成スクリプト。ブランチ名を引数に取り、pr_template.md のプレースホルダーを埋めたPR説明ファイルを生成する。 |
| git_automation_study.md | Git 自動化コマンドの高度な操作習得メモ |
| git_automation_test.sh | 役割: Python subprocess を用いた Git ブランチ切り替え・マージ自動化のテスト。 |
| git_branch_marker.py | Git ブランチマーカー管理: ブランチ名と状態（CREATED, TESTING, DONE）を git_branch_marker.txt に追記する |
| git_branch_marker.txt | （説明なし） |
| git_branch_test.sh | 役割: サブプロセス経由で安全にGitブランチを作成・切り替え・削除し、自動削除テストを行う。 |
| git_subprocess_demo.py | 役割: Python の subprocess モジュールを使って git status / git branch を外部プロセスとして実行し、stdout を文字列として取得する。 |
| git_test.sh | （説明なし） |
| git_utils.py | 役割: Git コマンド実行時に発生するエラーを共通で扱う例外処理モジュールを提供する。 |
| health_check.sh | self/ ディレクトリの .py ファイルを列挙し件数を表示するヘルスチェック |
| init_sandbox.sh | Sandbox initialization script |
| inventory_creator.py | self/ 内の .py ファイルを抽出し、ファイル名と行数を inventory_py.txt に記録する。 |
| inventory_py.txt | （説明なし） |
| json_aggregate.py | （説明なし） |
| json_bug_pattern_validator.py | 役割: バグレポートの JSON がスキーマに準拠しているかを検証し、結果を validation_result.txt に書き込む。 |
| judge_cli.py | 役割: 安全判定エンジン(ai/safety_engine.py)をコマンドラインから呼ぶCLIラッパー。入出力と終了コードのみを扱う。 |
| labels.json | （説明なし） |
| learning_json_stats.py | 役割: JSON データの値を合計して出力する（エラー時はデフォルト値を返す） |
| learning_subprocess_git.py | Learning subprocess git: safe subprocess.run / check_output with error handling |
| list_goal_files.py | 役割: 目標フォルダ（このスクリプトがあるディレクトリ）直下のファイル一覧を出力し、必須ファイルの不足を警告する |
| log_parser.py | ログファイルを一行ずつ解析して辞書型に変換する共通インターフェースを提供します。 |
| log_token_usage.py | Token usage logger for self/ Python files - approximates tokens by line count |
| logger_demo.py | （説明なし） |
| logs_schema.json | （説明なし） |
| make_self_list.sh | self/ 内の Python ファイル一覧を取得して標準出力に出す |
| parse_diff_sample.py | Diff parser: parse git diff output to identify added and deleted lines. |
| pr_creator.py | Role: PR作成スクリプト。ブランチ名とPRタイトルを生成し、gh CLI で GitHub PR を作成する。 |
| pr_template.md | PR本文テンプレート。修正理由・変更箇所・検証方法のプレースホルダーを埋め、後で自動生成ロジックが埋め込めるようにする。 |
| pr_template.py | PR説明テンプレート生成モジュール。修正内容からGitプルリクエスト説明文を生成する。 |
| pr_template_gen.py | PR説明文自動生成モジュール。修正箇所の関数名と内容からMarkdown形式のPR説明文を生成する。 |
| pr_template_schema.json | （説明なし） |
| protected_paths.py | Protected paths module - lists paths that must not be modified by the harness |
| regex_catalog.json | （説明なし） |
| regex_complexity_estimator.py | 簡易正規表現計算量推論器: 繰り返し演算子のネスト深度等から警告レベル(low/medium/high)を推論するヒューリスティック関数集. |
| regex_error_classifier.py | 役割: 検証ログからエラーの種類（構文、実行時間、論理）を自動分類する分析ツール。 |
| regex_health_check.py | 正規表現検証環境（設定・カタログ・スクリプト）の健全性を確認し、HEALTH_OK/HEALTH_FAIL を出力する |
| regex_report_formatter.py | 正規表現の検証結果ログ（JSON）を読みやすい形式に整形して標準出力するフォーマッタ |
| regex_schema.json | （説明なし） |
| regex_test_data.json | （説明なし） |
| regex_validator_config.json | （説明なし） |
| reject_reasons.py | 拒否理由コード定数モジュール: 判定エンジンが返す拒否理由を機械可読化する。 |
| reopen_fail_patterns.md | 再開失敗（自動再開の停止）パターン整理メモ |
| report_formatter.py | 判定理由の報告文を整形するモジュール: 理由コードと詳細から人間が読める報告文を 1 つの文字列で返す。 |
| result.txt | （説明なし） |
| run_duplicate_ci.sh | ローカルでの duplicate_imports チェックスクリプト |
| run_regex_check.sh | run_regex_check.sh — 正規表現検証スイートを一括実行する CLI ラッパー |
| safe_json_loader.py | JSONファイルを安全に読み込み、破損時はデフォルト値を返す関数を実装するモジュール |
| safety_check.py | 役割: 自動門番の安全判定。トークン消費量とテスト失敗数を監視し、閾値超過なら PR を拒否する |
| safety_config.yaml | 役割: 自動門番の安全判定で使う閾値設定（超過で PR を自動拒否する） |
| sample_bug_report.json | （説明なし） |
| sample_gate_log.jsonl | （説明なし） |
| sandbox_setup.sh | Setup a virtual environment for sandboxed test execution (idempotent) |
| self-diagnosis-selfdiag-12310907.md | # 起きたこと |
| self-diagnosis-selfdiag-12311742.md | 自己診断レポート |
| self-diagnosis-selfdiag-12312105.md | （説明なし） |
| self_inventory.py | Self inventory script: scans self/ directory for .py files and writes paths to self_inventory.txt |
| self_inventory.txt | （説明なし） |
| self_inventory_list.txt | （説明なし） |
| self_repo_spec.md | 役割: self/ ディレクトリリポジトリ構造とファイル読み取り仕様のマニュアル |
| setup_sandbox.sh | 役割: 修正提案検証用サンドボックスディレクトリと一時リポジトリを作成する |
| signatures.csv | （説明なし） |
| signatures.json | （説明なし） |
| sitecustomize.py | 役割: Python 起動時に sum_func を組み込み名前空間に登録する |
| summary.csv | （説明なし） |
| task_split_rule.md | タスク粒度細分化ルール（task_split_rule.md） |
| test.log | （説明なし） |
| test_apply_timeout.py | apply_timeout のテスト: 遅延関数がタイムアウトされることと、正常完了・例外伝播を確認する |
| test_data.json | （説明なし） |
| test_git_exception_handling.py | Unit tests for Git operation exception handling module |
| test_git_wrapper.py | 役割: Git 自動化コマンドの例外処理を強化したラッパー関数とテストコードを提供する。 |
| test_log_parser.py | log_parser.py の単体テスト |
| test_negative_pattern.py | 正規表現パターンにマッチしない文字列を生成する負例テスト |
| test_pr_creator.py | Role: pr_creator.py の単体テスト。GitHub API（gh CLI）呼び出しをモックし、期待パラメータを検証する。 |
| test_simple_log.py | 回帰テスト失敗時のログ構造を簡素化して出力する試作スクリプト |
| test_sum.py | 役割: utils_sum.sum_func のユニットテスト |
| tmp.lock | （説明なし） |
| token_usage.log | （説明なし） |
| unstable_test_schema.json | （説明なし） |
| utils_sum.py | 役割: 数値辞書の値を合計する関数を提供 |
| validate_config.py | validate_config.py: Harness config schema validation |
| validate_pr_git_commands.py | PR Git command validation script |
| validation_result.txt | （説明なし） |
| verify_fail_log.jsonl | （説明なし） |
| watchdog.py | 役割: 出力ループ検知ウォッチドッグ（標準入力から同じ行の連続ブロックを検知して止める） |
| yaml.py | 役割: PyYAML が利用できない環境向けの最小限 YAML パーサ (yaml.safe_load のみを提供) |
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

先頭に説明の無いファイルが 122 件あります（役割が分からないもの）。
