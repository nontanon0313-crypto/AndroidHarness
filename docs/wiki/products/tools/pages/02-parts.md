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

#### ai
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | ai パッケージ初期化（regex_neg_core 等の負例生成部品をまとめる） |
| approve_pr.py | ai/approve_pr.py: PR差分を解析し、safety_checker.is_safeで承認判定を行うモジュール |
| auto_merge_guard.py | 役割: SafetyRule クラス - 禁止パターン・許可リストでリスクスコア(0-100)を算出する安全判定エンジン |
| battery_check_refactor.py | 役割: 電池残量の安全判定（閾値ベース） |
| diff_delete_rename.py | 役割: unified diff から削除ファイルとリネームを抽出するパーサ |
| diff_parser.py | 役割: PR差分（unified diff）をパースし、ファイルごとの追加/削除行を返す |
| git_branch_switch_auto.py | 役割: subprocess を用いて新しいブランチを作成し、git checkout -b で自動的に切り替える。実行後は git rev-parse --abbrev-ref HEAD で現在のブ |
| judge_log.py | 機械的な判定結果を1行JSONで追記するログ記録機能。 |
| judge_reason.py | 役割: ルールに基づく判定理由の生成 |
| merge_rules.yaml | 役割: auto_merge_guard.py 用の安全判定ルール設定 (禁止パターン・許可リスト・リスクスコア重み) |
| regex_neg_core.py | 負例生成の核心ロジック：generate() でテスト用に負例の種類を指定できる |
| regex_neg_eval.py | 負例リストの品質を数値で評価する部品（evaluate_coverage） |
| regex_negative_generator.py | 正規表現パターンからマッチしない文字列を生成する部品（generate_negative_examples） |
| safety_checker.py | ai/safety_checker.py: diffのファイルリストを受け取り、安全かどうかを判定するモジュール |

#### ai/auto_merge
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| benchmark_check.py | ai/auto_merge/benchmark_check.py: ベンチマーク指標が基準値（ベースライン）を下回らないかを判定する |
| logger.py | ai/auto_merge/logger.py: 自動マージ判定 (allow/deny) と理由を標準出力と logs/auto_merge.log に記録する。 |
| safety_engine.py | ai/auto_merge/safety_engine.py: 安全判定エンジン。ルールJSONを読み込み、差分テキストが安全か判定する。 |

#### ai/safety
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| risk_scorer.py | 役割: 安全判定ルールの検出結果から 0〜100 の整数リスクスコアを算出するモジュール |
| rule_loader.py | 役割: 安全ルール設定の読み込み |

#### analysis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| bench_agg.py | 集計処理時間を測る小スクリプト。 |
| check_input.py | 入力 CSV を読み、rows= / cols= / missing= を 1 行で出力する検査スクリプト。 |
| sample_input.csv | （説明なし） |
| stdlib_tools.md | 標準ライブラリ分析機能の棚卸し |
| tool_choice.md | 分析ツールの選定結論（tool_choice） |

#### bench
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| benchmark_unittest.py | 役割: 現在の unittest テスト全モジュールの実行時間を計測し、avg/min/max を benchmark_results.json へ出力する。 |

#### benchmarks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| core_benchmark.py | 役割: base/commit のベンチマークとして実行し latency_p99 / throughput / memory_mb を JSON で出力する。 |

#### branch_test_work
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| work_dummy_feature_goal-rsi-branch-test-automation-2.txt | （説明なし） |

#### checklist
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| python_compat.md | （説明なし） |

#### comparison
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| initial_matrix.md | （説明なし） |

#### config
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| category_schema.json | （説明なし） |
| safety_rules_sample.json | （説明なし） |
| safety_rules_schema.json | （説明なし） |

#### dashboards
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| error_viz.html | （説明なし） |
| regression-summary.html | （説明なし） |

#### data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| gen_regex_cases.py | 正規表現マッチング課題の頻出パターンと例外ケースを自動生成し data/regex_cases.json に保存する |
| regex_cases.json | （説明なし） |
| regex_gen_data.json | （説明なし） |
| regex_negative_generator.py | 正規表現パターンと正例から、パターンにマッチしない負例文字列を生成する核心ロジック |
| regex_test_cases.json | （説明なし） |
| sensor_data.csv | （説明なし） |

#### data/data/com.androidharness.executor/files/workspace/tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| COMPLETION | （説明なし） |
| COMPLETION_SUMMARY | （説明なし） |
| END | （説明なし） |
| FINAL_SUMMARY | （説明なし） |
| gate_log_selftest.jsonl | （説明なし） |
| safe_test.py | 役割: 安全なテスト用ファイル |

#### data/user/0/com.androidharness.app.debug/files/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_string_patterns.py | 文字列操作用正規表現スニペットのユニットテスト |

#### data/user/0/com.androidharness.app.debug/files/util
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| string_patterns.py | Regex pattern utilities for testing pattern presence without capturing groups |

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

#### eval
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| first_pass_60_check.py | 役割: 作業記録 logs/task_records.jsonl から直近3日（JST）の日次1回目合格率を集計し、60%以上が3日続いたかを1行で判定する統合チェック |

#### examples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| json_aggregate.py | 役割: サンプル JSON を読み、category 別の件数・合計・平均を CSV 風に出す最小集計スクリプト（標準ライブラリのみ）。 |
| json_aggregate_sample.json | （説明なし） |

#### executor:/tasks/goal-rsi/.harness-scratch
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| curr_gate.jsonl | （説明なし） |
| prev_gate.jsonl | （説明なし） |

#### exercises
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| case_convert.py | snake_case から camelCase への変換関数と、その unittest 検証。 |

#### gate_samples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_ng_sample.py | 役割: 門番動作確認用の必ず不合格になるサンプルunittest（AssertionErrorを起こす固定データ） |
| test_ok_sample.py | 役割: 門番動作確認用の必ず合格するサンプルunittest（OK側の固定データ） |

#### harness
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| .gitkeep | （説明なし） |
| README.md | Test Harness Framework |
| discover_tests.py | Test file discovery script - walks tests/ directory and prints relative paths of all *.py files |
| summary.py | パス/フェイル数の集計結果を人間が読める形で出力するモジュール |
| token_limiter.py | 役割: トークン消費量を計測し、上限の 90% で安全に中断・保存するラッパー。 |
| watchdog.py | アウトプットループを検知するウォッチドッグ（同一行 3 回連続で例外を投げる）。 |

#### learning
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| csv_column_sum_example.py | CSV文字列の項目ごと合計を計算するコード例 |
| learning_json_stats.py | 役割: JSON データの値を合計して出力する（エラー時はデフォルト値を返す） |
| regex_test_cases.json | （説明なし） |
| regex_test_factory.py | 正規表現難所攻略テスト生成器: 肯定先読み・非キャプチャグループ等の複雑パターン用テストデータと期待値を JSON 生成する |

#### learning_cards
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| regex_mismatch_001.json | （説明なし） |

#### logic
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| pattern_matcher.py | エラーメッセージとスキーマに基づきカテゴリIDを判定する |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_merge.log | （説明なし） |
| config_retention.py | ログ保持ポリシー定義：ローテーションと保持期間の定数を保持する設定ファイル。 |
| error.log | （説明なし） |
| interruption_log.jsonl | （説明なし） |
| regex_results.log | （説明なし） |
| regression_results.log | （説明なし） |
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

#### research/recursive-self-improvement-papers
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sources.md | 出典（recursive-self-improvement-papers） |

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
| regex_test_cases_schema.json | （説明なし） |

#### scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| bench_delta.py | ベンチマーク差分計算スクリプト。旧ベンチマークJSONと新ベンチマークJSONを受け取り、指標ごとの差分と5%悪化フラグを出力する。 |
| check_ci_refs.sh | 役割: CI ワークフローの run: 行から python3 呼び出しを抽出し、ai/ 配下の .py 参照が実在するかを確かめる |
| check_required_files.sh | 役割: 必須リポジトリファイル（README.md, LICENSE, .github/workflows/ci.yml）の存在を確認する |
| check_schema.py | Minimal test-result JSON schema checker: verifies a JSON document against scripts/test_result_schema |
| count_failures.py | （説明なし） |
| debug_test_diff.py | 役割: 期待値と実測値の差分レポート |
| exception_classifier.py | EXCEPTION 失敗ログを読み、例外クラス名と該当ファイル名でグループ化して上位5パターンを print する分類スクリプト。標準ライブラリのみ使用。 |
| extract_top_failing_tests.py | 回帰テストの失敗ログから上位のテストファイルを抽出してランキングを work/flaky_rerun.txt に出力し、verify_fail_log.jsonl を生成するスクリプト |
| gen_initial_pass_tests.py | 役割: patterns.json の失敗パターンから正規表現マッチングのテストケースを自動生成し、初回合格率向上を狙う |
| gen_regex_data.py | 正規表現データ生成: 失敗ケースを追加し、正例生成後に負例を生成して negative_examples フィールド付き JSON を出力する |
| gen_regex_edge_cases.py | エッジケース用正規表現テストデータ生成スクリプト |
| init_reports_dir.py | 中断統計レポート用ディレクトリ(self/reports)を安全に作成し書き込み可能性を確認する初期化スクリプト |
| interruption_classifier.py | 中断ログ（reason 文字列リストの JSON）を読み、 |
| list_unstable_tests.py | 役割: テスト失敗JSONレポートからファイルごとの失敗を集計し上位N個の不安定なテストを出力する |
| log_error_summary.py | ログファイル群を走査し、EXCEPTION / VERIFICATION_FAILED の発生回数を集計表示するツール。 |
| log_viewer_cli.py | ログファイルから Exception や ERROR 行を抽出する最小限のクラス |
| moving_average.py | Moving average calculation module |
| neg_example_eval.py | 負例JSONの「本当に負例か」を機械検証し、生成速度も出力する評価スクリプト |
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
| test_result_schema.json | （説明なし） |
| validate_log_integrity.py | 役割: ログディレクトリ内のログファイルについて「空でない」「読み取り可能」等の基本形式を検証し、問題がなければ「Validation OK」を出力する |

#### src
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: src パッケージの初期化ファイル。作業場所の一番上から import src.camel_case できるようにする。 |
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

#### tasks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| verify_fail_tracker.py | 役割: VERIFICATION_FAILED 連続回数カウンター - 直近の失敗から検出して可視化 |

#### tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| regex_test_cases.json | （説明なし） |

#### templates
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| eval_criteria.md | （説明なし） |

#### tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| .gitkeep | （説明なし） |
| __init__.py | テストパッケージ |
| failure_ranking.json | （説明なし） |
| gate_fail_sample.py | 役割: 門番失敗経路テスト用の小さな失敗サンプル。intentionally exits non-zero。 |
| mock_pr_diff.py | tests/mock_pr_diff.py: 安全判定テスト用のモック差分データ（安全・危険の2種） |
| mock_prs.py | tests/mock_prs.py: テスト用のモックPRオブジェクトを生成するモジュール |
| random_regex_cases.json | （説明なし） |
| run_single_test.py | tests/run_single_test.py: 単一テストファイルだけ実行し結果をファイル出力するラッパー。 |
| run_test.py | tests/run_test.py: 安全ルールエンジンと差分パーサを組み合わせたテスト実行用ハンドラ。 |
| sample_test.py | 基本的な unittest.TestCase を用いたサンプルテストモジュール |
| test_agent_loop.py | Agent loop test harness: 基本的なエージェントループを5ステップ実行し、クラッシュなし・無限ループしないことを検証する unittest。 |
| test_aggregate.py | 役割: aggregate_failures関数の単体テスト |
| test_approval_harness.py | CIテストハーネス: approve_pr によるPR承認判定のユニットテスト。安全PRは承認、危険PRは拒否されることを確認する。 |
| test_benchmark_check.py | tests/test_benchmark_check.py: compare_metrics が基準値割れを正しく判定するかを unittest で検証する |
| test_camel_case.py | 役割: src/camel_case.py の最小 unittest。作業場所の一番上で python3 -m unittest tests/test_camel_case.py で回す。 |
| test_case_conversion.py | 役割: snake_case と camelCase の相互変換関数の包括的ユニットテスト |
| test_check_required_files.sh | 役割: scripts/check_required_files.sh の期待出力と終了ステータスを検証する |
| test_ci_defaults.py | ci_defaults.apply_defaults の検証: 欠けあり・なし・必須不足の 3 例 |
| test_clean_logs.py | clean_logs.pyの動作を検証するユニットテスト |
| test_commit_msg.py | （説明なし） |
| test_context_extractor.py | コンテキスト抽出モジュールの単体テスト |
| test_daily_pass_rate.py | 役割: daily_pass_rate.py の集計関数を unittest で試す。 |
| test_danger_patterns.py | danger_patterns の単体テスト。標準の unittest のみを使用。 |
| test_data.json | （説明なし） |
| test_debug_test_diff.py | 役割: scripts/debug_test_diff.py（Expected vs Actual 差分出力）のユニットテスト |
| test_diff_delete_rename.py | Unit tests for diff delete and rename parser. |
| test_diff_normalize.py | 役割: diff_normalize.normalize の行末空白除去・空行圧縮・ヘッダ除去をユニットテストする |
| test_diff_parser.py | 役割: ai.diff_parser.parse_diff の差分解析をユニットテストする |
| test_diff_size_guard.py | diff_size_guard の単体テスト。 |
| test_fail_tags.py | fail_tags.py のタグ分類と summarize を unittest で確かめるテスト |
| test_first_pass_pattern.py | 役割: 1回目不合格の頻出タイプ（失敗タイプ→想定される確認結果）を小さな再現ケースとして単体テスト化するひな形 |
| test_function_change_detector.py | 合成 diff に含まれる修正された関数名を検出するユニットテスト |
| test_gate_battery_guard.py | gate_battery_guard.py の残量・充電状態組合せごとの判定を検証する単体テスト |
| test_gate_cache.py | 役割: gate_cache.py の省略判定（変更前は省略・変更後は実行）を確かめるテスト |
| test_gate_cleanup.py | gate_cleanup.py の単体テスト（一時ファイルのみ削除し、保護対象は残ることを確認する） |
| test_gate_codes.py | gate_codes のエラーコード列挙とメッセージ変換関数を検証するテスト |
| test_gate_config.py | gate_config.load_config / save_config の欠落・不正値・正常系を検証するテスト |
| test_gate_fail.py | 役割: ci_check/gate の失敗経路（テスト失敗・コマンド不在）を検証する単体テスト |
| test_gate_judge.py | 役割: gate_judge.judge の単体テスト。5 ケースの合否と理由を検証する。 |
| test_gate_log.py | gate_log.py の append_result / load_results を検証するテスト |
| test_gate_log_io.py | 門番ログ読み込みユーティリティのユニットテスト |
| test_gate_log_store.py | gate_log_store.py の追記・読み出し・日付絞り込みの単体テスト |
| test_gate_notifier.py | gate_notifier.py の単体テスト。 |
| test_gate_report.py | gate_report.py の単体テスト（4系統：全合格・不合格混在・件数ゼロ・項目欠け） |
| test_gate_repro_cmd.py | gate_repro_cmd.py の単体テスト（不合格レコードからの再現コマンド生成と CLI 動作） |
| test_gate_result_logger.py | gate_result_logger.py（JSONL 追記・読込）の単体テスト |
| test_gate_schema_validator.py | gate_schema_validator.py のテスト。 |
| test_gate_stats.py | 役割: gate_stats.py の単体テスト（全体・日付別合格率・分割割合・初回合格率） |
| test_gate_threshold.py | （説明なし） |
| test_gate_timeout.py | gate_timeout.run_with_timeout のタイムアウト検知・正常終了を検証する単体テスト |
| test_generated_initial_pass.py | 役割: gen_initial_pass_tests.py が生成した失敗パターンマッチングテスト（手動編集しない） |
| test_integration.py | 役割: パーサ→安全ルール→判定エンジン→ログの結合テスト |
| test_json_aggregate.py | （説明なし） |
| test_json_schema_validator.py | utils/json_schema_validator.py のユニットテスト: 正常・異常ケースを検証する |
| test_jsonl_safe.py | jsonl_safe.py の安全追追加と修復読込を検証するユニットテスト |
| test_judge_log.py | 役割: ai/judge_log.py の単体テスト。追記と読み戻し、続けて2件書いたときに2行になることを検証する。 |
| test_judge_reason.py | 役割: judge_reason.py の単体テスト。安全・危険・ルール2件の3パターンを検証する。 |
| test_life_cycle_runner.py | LifeCycleRunner（sim/life_cycle_runner.py）の単体テスト |
| test_list_unstable_tests.py | 役割: list_unstable_testsモジュールの単体テスト |
| test_log_viewer_cli.py | ログ抽出 CLI ツール scripts/log_viewer_cli.py の単体テスト |
| test_logger.py | Logger の動作を検証するユニットテスト |
| test_loop_detection.py | 役割: output_loop_check.py の出力ループ検出を 3 ケースで検証する最小 unittest。 |
| test_loop_wrapper.py | tests/test_loop_wrapper.py — wrappers/loop_wrapper.py 再帰防止ロジックのユニットテスト |
| test_match_email_edge_cases.py | メールアドレス match_email 関数の local part エッジケーステスト |
| test_moving_average.py | Unit tests for moving_average |
| test_moving_edge.py | 端の扱いと窓幅の決まりを検証するテスト |
| test_pass_rate.py | pass_rate.py の単体テスト（サンプルログによる集計計算の検証）。 |
| test_pass_rate_gate.py | 役割: tools/pass_rate_gate.py の 60% ゲート判定（境界値 59.9/60.0/60.1 と空データ）のユニットテスト |
| test_pr_diff_parser.py | 役割: ai.diff_parser.parse_diff の PR 差分パースをユニットテストする |
| test_profiler.py | 役割: utils/profiler.py の `profile` デコレータ（実行時間・トークン推定フィールド）の単体テスト |
| test_protected_paths.py | （説明なし） |
| test_regex.py | util/string_patterns.py の正規表現検証関数（email/phone/url/match_email/run_regex_test_cases）のユニットテスト |
| test_regex_drill.py | 正規表現ドリル tests/test_regex_drill.py: regex_drill.py の8問を自己採点するユニットテスト |
| test_regex_helper.py | run_regex_test_cases ヘルパー関数の単体テスト（util/string_patterns.py） |
| test_regex_negative_generator.py | tests/test_regex_negative_generator.py: 負例生成器 (ai/regex_negative_generator.py) のユニットテスト |
| test_regex_test_data.py | regex_test_data.json の構造検証スクリプト |
| test_regex_validator.py | utils/regex_schema_validator.py の単体テスト: 境界値・異常系を含む正規表現バリデータの検証 |
| test_reject_reasons.py | reject_reasons の理由コード定数と explain() 関数を検証するテスト。 |
| test_report_formatter.py | test_report_formatter.py |
| test_repro_failures.py | 役割: 不合格パターン再現テスト（VERIFICATION_FAILED 系の記録フォーマット崩れを小さく再現し、壊れたら失敗する） |
| test_rerun_failed.py | 役割: rerun_failed の不合格テスト抽出（extract_failed_names）を unittest で確かめる |
| test_review_failures.py | 役割: util/review_failures.py（パス不整合自動検出ミニフレームワーク）のユニットテスト |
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
| test_state_manager.py | 状態管理モジュールのユニットテスト |
| test_stats_edge.py | 合格率統計の境界値テスト: ci_check の集計関数（gate_stats.aggregate/format_result）を本体変更なしに import して確かめる |
| test_string_patterns.py | 文字列操作用正規表現スニペットのユニットテスト |
| test_token_cache.py | トークン統計キャッシュの単体テスト（Create/Read/Update/Delete・ヒット/ミス動作） |
| test_token_parser.py | 役割: token_parser.py の抽出・マージ・集計（合計）テスト |
| tests_no_capture_util.py | no-captureユーティリティ関数のユニットテスト |
| timeout_executor.py | タイムアウト付きでサブプロセスコマンドを実行するラッパー。 |
| unstable_exclude.json | （説明なし） |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| daily_pass_rate_sample.jsonl | （説明なし） |
| failures.jsonl | （説明なし） |
| gate_log_corrupt.jsonl | （説明なし） |
| gate_log_sample.jsonl | （説明なし） |
| loop_sample.txt | （説明なし） |
| safe_diff.txt | （説明なし） |
| test_rules.json | （説明なし） |
| unsafe_diff.txt | （説明なし） |

#### tests/schemas
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| result_schema.json | （説明なし） |

#### tests_harness
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | Test Harness Framework |
| run_tests.py | Test harness runner - discovers test files under tests/ and runs them with unittest, reporting pass/ |

#### tests_harness/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_sample.py | 基本的な unittest.TestCase を用いたサンプルテストモジュール |

#### tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| commit_msg.py | コミットメッセージ生成関数 |
| first_pass_classifier.py | 役割: 1回目不合格ログ行のカテゴリ分類 |
| log_checker.py | ログファイルの存在・読み取り権限・解析可能なエンコーディングを確認するユーティリティ |
| regex_check_runner.py | 正規表現検証スイートのランナー: 既存のユニットテストと JSON スキーマ検証を一括実行する |
| test_log_analyzer.py | 役割: 指定したログディレクトリ内の失敗ログ（テキスト/JSONL）を走査し、EXCEPTION と VERIFICATION_FAILED の発生回数とファイル別サマリーを出力する。 |
| verify_gen.py | 役割: 検証スクリプトの生成 |

#### util
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: utilパッケージの初期化ファイル |
| failure_extractor.py | Test failure reason extraction utility: parses unittest/pytest output and extracts the root failure  |
| knowledge_match_report.py | 役割: 知識の該当なし・誤適用（知識経路の不一致記録）を読み込み、「mismatch」件数と代表例を短い表で出す独立レポート |
| loop_watch.py | 役割: 同一ブロックの繰り返し（出力ループ）を簡易検出する確認スクリプト |
| review_failures.json | （説明なし） |
| review_failures.py | 役割: 実行前にPythonのパス・環境変数の不整合をJSON定義から自動検出するミニフレームワーク |
| string_patterns.py | 正規表現検証モジュール: テスト失敗時にユーザーが原因を把握しやすい、明確でわかりやすいエラーメッセージを提供する |
| test_helper.py | 役割: 正規表現単体テスト実行用ヘルパー |
| token_budget.py | 役割: 作業内容の1行から簡易なトークン概算と提出可否判定を表示するコマンド |
| verify_env_validator.py | 役割: Python実行環境のパスや環境変数の不整合をコード生成前に自動検出する |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| analyze_logs.py | 役割: 障害ログの行数を制限して読み込み、無限ループや出力溢れを防ぐ |
| exc_log_report.py | 役割: 過去7日間のタスク実行ログからEXCEPTION系エラーを抽出し、種類別件数をexception_summary.csvに出力する |
| json_schema_validator.py | JSON スキーマバリデータ: 軽量な JSON Schema (draft 風) 検証を行い validate(json_data, schema) を提供する |
| log_analyzer.py | 役割: 障害ログ（EXCEPTION / VERIFICATION_FAILED / スタックトレース）を解析し、原因を自動特定して logs/diagnosis にデバッグレポートを生成する |
| logger.py | Logger that writes timestamped messages to a file specified at initialization |
| parser_engine.py | ログ行解析用パーサーエンジン：汎用正規表現でログ行からタイムスタンプとメッセージを抽出する |
| profiler.py | 役割: 関数のトークン使用量と実行時間を計測する `profile` デコレータ |
| regex_neg_validator.py | 正規表現にマッチしない（正しい負例である）ことを検証するスクリプト |
| regex_perf_checker.py | 役割: 正規表現の実行時間を計測するユーティリティ（バックトラッキングによる性能劣化検知用） |
| regex_schema_validator.py | 正規表現出力用のJSONスキーマバリデータ: LLMが出力する正規表現入り辞書の妥当性を validate_regex_json で判定する |
| sum_func.py | CSV文字列の各列合計関数（空行・欠損値を安全に処理） |
| token_cache.py | トークン使用統計キャッシュ（CRUD・ヒット/ミス計数・LRU 風エビクション） |

#### work
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | work パッケージマーカー（unittest のファイルパス実行で _FailedTest になるのを防ぐ） |
| env_preconditions.json | （説明なし） |
| fail_tags.py | 門番の失敗記録（出力・例外の文）を4種のタグに分類する部品 |
| failure_events.jsonl | （説明なし） |
| fix-loop-counts.json | （説明なし） |
| fix_loop_counts.py | 役割: failure_event_format.md に沿った不合格イベント記録を読み、failure_type ごとに「再提出なしで直した件数」「直せなかった件数」を数えて work/fix-lo |
| flaky_rerun.txt | （説明なし） |
| flaky_rerun_runner.py | 役割: 上位3テストファイルを個別に2回実行し、不安定/常時失敗/安定に分類してwork/flaky_rerun.txtに出力する |
| learning_csv_stats.txt | （説明なし） |
| learning_json_stats.txt | （説明なし） |
| learning_snake_camel.txt | （説明なし） |
| midgoal_check_results.txt | （説明なし） |
| one_shot_checklist.md | 1回目合格の確認チェックリスト |
| regression_run.log | （説明なし） |
| rsi_research_timeline.md | 作業状態: 再帰的自己改善（RSI）文献調査 |
| run_midgoal_checks.py | 役割: 標準ライブラリのみで完結する確認コマンドを順次実行し、結果を work/midgoal_check_results.txt に追記する。 |
| string_patterns_test_status.md | 作業状態: test string_patterns モジュールの実行結果確認 |
| test_result_sample.json | （説明なし） |
| test_simple.py.result.txt | （説明なし） |

#### work/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | tests パッケージマーカー（unittest のファイルパス実行で _FailedTest になるのを防ぐ） |
| test_fail_tags.py | （説明なし） |

#### work_dir
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| env_health.py | Environment import sanity checker |

#### workspace/self
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |

#### workspace/self/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| test_helper.py | 役割: propose_self_patch 系テスト用のヘルパー（期待パッチ形式の生成と diff 生成・一時ファイル準備） |

#### wrappers
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| loop_wrapper.py | wrappers/loop_wrapper.py — 再帰防止ラッパー: MAX_RECURSION_DEPTH を超える深い呼び出しを例外で捕捉する |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| review.md | （説明なし） |
| .gitignore | （説明なし） |
| .sc_marker2 | （説明なし） |
| .test_file | （説明なし） |
| LICENSE | （説明なし） |
| README.md | Test Results |
| README_auto_review.md | 自動判定・承認運用手順メモ |
| README_gate.md | 門番（ci_check.py）の使い方説明書 |
| acceptance_gate.md | 門番最終受け入れ確認チェックリスト |
| acceptance_run.sh | 役割: サンプル作業一式の検証を連続実行（ci_check → gate_stats → gate_report） |
| accuracy_report.py | 役割: 正解ラベルと判定結果JSONを読み込み、正答数・誤判定数（危険見逃し）を集計する |
| analyze_recent_failures.py | 役割: 作業ログ(parsed_logs.json, work/failure_events.jsonl, ai_data/exceptions.log)から |
| analyze_test_failures.py | 回帰テストの失敗ログを解析し、エラータイプ別集計と不安定テストのランキングを表示する |
| auto_fix.py | テスト実行→失敗検出→修正案生成→再テストのサイクルを自動化する自己改善フレームワーク |
| baseline.json | （説明なし） |
| battery_diagnose.py | バッテリー診断スクリプトの事前点検ロジック（残量20%未満で一時停止・充電指示） |
| battery_mock.py | Battery state mock data generator - creates mock battery state records for testing. |
| benchmark_repeat.py | 出力繰り返し検知ツール(tools/repetition_check.py)のベンチマーク:100行の人工テキストで繰り返しパターンを生成し、検知率と処理時間を測定する。 |
| benchmark_results.json | （説明なし） |
| bug_pattern_report_template.md | （説明なし） |
| bug_report_validator.py | 役割: 生成されたバグレポートが形式的に正しいか、必要なキーワードを含んでいるかを検証する |
| case_convert_check.md | 役割: snake_case→camelCase 変換の自己検証まとめ（正例・誤例と検証コード） |
| categorization_log.txt | （説明なし） |
| cause_taxonomy.md | （説明なし） |
| change_detector.py | Function change detector script reading two versions of a function from self/ and outputting added/r |
| check_3days.py | 役割: 前回の合格率記録と日次タスク記録を読み、3日連続で60%以上かを判定する |
| check_diff.py | 役割: 確認コマンド不合格時に想定出力と実際の出力を小さく並べて差分を見せるツール |
| check_env.py | 実行環境の事前診断スクリプト（battery/disk/internet の軽量表示） |
| check_repo_clean.py | 作業ディレクトリのクリーン状態を確認するスクリプト。未コミット変更・未追跡ファイルがあれば終了コード1を返す。 |
| checklist_restart.md | 役割: 失敗発生時に「症状を見てから何をどの順で確認するか」の初動チェックリスト。再開手順・回復不可判定の詳細は既存メモに任せ、ここは初動の順序と作業ログへの記録だけを持つ |
| ci_check.py | 役割: 門番統合。CLIで作業名を受け取り、gate_rules.jsonから確認コマンドを取り、実行し、gate_stats.jsonに追記し、合否を1行でprintする。 |
| ci_check_sample_output.txt | （説明なし） |
| ci_defaults.py | 役割: 門番設定の既定値補完。必須項目の欠落をこのファイルで保持する既定値で埋め、埋めた項目名と未解決の必須項目名を返す。 |
| ci_final_check.py | 門番の各部品（終了コード・既定値補完・結果保存読込・整形表示）を順に点検し、土台が壊れていないか1コマンドで確認する最終点検スクリプト |
| ci_runner.sh | 役割: tests/ ディレクトリ下のテストファイルを自動検出し、unittest で実行してパス/フェイル数を報告 |
| clean_logs.py | ログに含まれるANSIエスケープシーケンスや不要な装飾文字を除去し、解析可能な純粋テキストを出力するユーティリティ |
| commit_msg_utils.py | 役割: タスクID、目的、変更概要からプロジェクト規約に沿った標準コミットメッセージを生成するユーティリティ |
| compare_moving_edge.py | 架空センサーCSVの移動平均を端ポリシー×窓幅で数値比較する検証スクリプト |
| comparison_criteria.txt | （説明なし） |
| comparison_draft.md | （説明なし） |
| config_loader.py | テストパラメータ用のJSON設定ファイルを読み込み、型付きアクセサを提供するモジュール |
| create_branch.sh | Git ブランチ作成スクリプト：修正用ブランチを自動作成して作業開始可能にする |
| create_labels.py | 境界ケース差分データに対する正解ラベルを生成して labels.json に書き出すスクリプト |
| create_sandbox_structure.sh | サンドボックスディレクトリ構造の自動作成スクリプト |
| create_self_inventory.py | Role: Creates a recursive file inventory list of the self/ directory |
| csv.py | CSV標準ライブラリにSomeFuncを追加するシム |
| csv_sum_func.py | CSV文字列の指定列の数値を合計する関数 |
| csv_sum_test.py | CSV集計関数 csv_sum_func.column_sum のユニットテスト |
| daily_first_pass.md | （説明なし） |
| daily_pass_rate.md | （説明なし） |
| daily_pass_rate.py | 役割: failure_event_format.md に沿った failures.jsonl 風記録から、日付ごとの タスク数・1回目合格数・合格率を集計して daily_pass_rate.md  |
| daily_record.json | （説明なし） |
| danger_patterns.py | 危険変更パターン検出モジュール。差分行に危険なコードが含まれるかを正規表現で検出する。 |
| data.csv | （説明なし） |
| data.json | （説明なし） |
| data_analysis_methods.md | データ分析手法のレビュー |
| data_cleaning_script.py | データ収集時に発生する不整合（欠損・重複・型不整合・空白・外れ値）を修正し、データ品質を向上させるデータ整形スクリプト |
| data_collection_pipeline.py | 役割: 生データの取得・整形・集計をまとめるデータ収集パイプラインエントリポイント |
| data_collection_plan.md | データ収集プロセスの概要（data_collection_plan.md） |
| day_definition.md | （説明なし） |
| diff_checker.py | 修正案のdiff出力をメモリ上で検証するモジュール。 |
| diff_normalize.py | 差分テキスト正規化ヘルパー: diff ヘッダ除去・行末空白除去・空行圧縮を行い、判定対象行リストを返す。 |
| diff_size_guard.py | 差分サイズ上限ガード。 |
| discover_frameworks.py | Role: search GitHub for top self-improvement and AutoML frameworks and save name/stars/language/lice |
| dummy.log | （説明なし） |
| duplicate_imports.py | 役割: ルート直下から self/duplicate_imports.py をインポート可能にするエイリアス |
| env_setup.py | env_setup.py: テスト時のインポート・パス・モック設定を一元化して再エクスポートする共通モジュール |
| error_logger.py | エラーログ整形保存モジュール：Python logging で時刻/種別/メッセージ付きログを logs/error_logs.txt に保存 |
| error_pattern_learner.py | 役割: テスト失敗出力の一覧から繰り返し現れるエラーパターンを学習し、将来参照用に patterns.txt へ書き出す |
| evaluation_criteria.md | 評価基準書（Proposal Evaluation Criteria） |
| exception_summary.csv | （説明なし） |
| exclude_flaky_tests.py | 役割: 不安定テストの除外リストファイルからテスト ID を読み込み、リストとして返す |
| export_signatures.py | exports signatures from signatures.json to signatures.csv |
| extract_context.py | エラーログから指定キーワード周辺のコンテキストを抽出するユーティリティ |
| extract_meta.py | extract_meta.py — Read a GitHub repo README (raw markdown text) and extract |
| extract_signature_test.py | 関数シグネチャ抽出用正規表現パターン検証テスト |
| fail_extractor.py | 失敗ログ（FAIL_LOG）からエラー種別・メッセージ・トレースバック要点を抽出し JSON で出力するモジュール |
| fail_tags.py | 門番の結果（辞書）や JSONL を失敗種別タグ（EXCEPTION/VERIFY/LOOP/PASS/OTHER）に自動分類する部品 |
| failed_log.csv | （説明なし） |
| failed_log.py | 定期評価の1回目不合格をCSVに記録する（難度・失敗理由付き） |
| failure_categorizer.py | 役割: unittest discovery(ファイル別実行)で失敗を取得し、import/error/assert/runtime に分類して categorization_log.txt に集計す |
| failure_event_format.md | 役割: failures.jsonl 風記録に書く項目と意味の定義（後続の分類・集計スクリプトが共通フォーマットで読めるようにする）。 |
| failure_pattern_summary.py | 役割: 失敗記録を失敗理由ごとに集計し、多い不合格を見える化する |
| failure_patterns.txt | （説明なし） |
| failure_patterns_study.md | 失敗メッセージ解析のパターン学習メモ |
| final_selection.md | Final selection |
| first_pass_baseline.md | 1回目合格率ベースライン |
| fixtures_gen.py | Self-fixture generator: auto-generates basic unittest.TestCase fixture methods from function signatu |
| framework_tags.txt | GitHub topic tag counts for self-improvement / recursive-AI / framework categorization |
| frameworks_catalog.md | Self-Improvement Framework Catalog (Python) |
| frameworks_discovery.csv | （説明なし） |
| frameworksafety.md | （説明なし） |
| func.py | 役割: snake_case から camelCase への変換関数を提供する |
| gate_acceptance.py | 門番受け入れ確認スクリプト: 中期目標の受け入れ条件を 1 コマンドで順に確認し OK/NG 一覧と最終判定を出す |
| gate_alert.py | 役割: 門番の実行結果ログから直近 N 回の連続不合格・異常エラーを検知して警告フラグを返すモジュール |
| gate_battery_guard.py | 役割: 電池残量が閾値未満のときテスト実行を止め、中断理由を返すガード |
| gate_cache.py | 役割: 前回合格したテストを、ファイルが変わっていなければ省略するためのキャッシュ部品 |
| gate_catalog.md | 門番チェックカタログ一覧 |
| gate_classify.py | 門番のテスト結果（終了コード・エラー出力・所要秒）から失敗理由を自動分類するモジュール |
| gate_cleanup.py | 門番テスト実行時に作成された一時検証ファイル・一時ログを安全に全削除して初期状態に復旧するモジュール |
| gate_codes.py | 門番（CI）判定の失敗理由をエラーコード列挙と日本語メッセージ変換関数で一元管理するモジュール |
| gate_config.py | 門番の動作設定（タイムアウト秒数・合格率目標値・ログ保存先など）を読み書きする設定モジュール |
| gate_config_default.json | （説明なし） |
| gate_config_example.json | （説明なし） |
| gate_diff.py | 記録: 門番実行結果の新旧差分比較ツール（2つのJSONLログを比較して回帰・改善を抽出） |
| gate_dummy_suite.py | 役割: 門番システム検証用のダミーテストスイート。run_dummy で成功・判定失敗・例外発生・タイムアウトを模擬する。 |
| gate_edge_cases.md | 門番の境界ケース一覧表 |
| gate_env_check.py | 役割: 門番スクリプト実行前の環境事前診断（Python・モジュール・Git等の点検と実行可否判定） |
| gate_failure_log.py | 不合格時の長いエラー出力から末尾30行を切り出し、テスト名付きで gate_failures/ に保存する部品 |
| gate_hook.py | 役割: 設定ファイルに記載された門番コマンドを先頭から順に実行し、全体の合否を1行で表示して終了コードに反映する。 |
| gate_hook.sh | 役割: パッチ提案前に門番 ci_check.py を呼び出し、合否と統計の1行を出力して終了コードを返すラッパー |
| gate_judge.py | 役割: 門番の合否判定ロジック。実行結果から合否と理由を返す。 |
| gate_log.jsonl | （説明なし） |
| gate_log.py | 門番ログ書込・読出部品 |
| gate_log_io.py | 門番ログ(JSONL)読み込みユーティリティ: 空行・壊れた行をスキップして安全に読み込み、合格/不合格検索を支援 |
| gate_log_query.py | gate_log.jsonl を読み、合格/不合格/直近N件で絞り込んで表示するツール |
| gate_log_schema.json | （説明なし） |
| gate_log_store.py | 門番ログをJSONL形式で追記・読み出し・日付絞り込みを行う保存読込モジュール |
| gate_log_writer.py | 門番の実行結果（テスト名・合否・時刻・所要秒）を JSON Lines で追記保存・読み出しする部品 |
| gate_mid_done_check.py | 役割: 中期目標の完成条件を機械的に検証し、全部そろえば COMPLETE を出す。 |
| gate_notifier.py | 門番判定結果を1行の要約メッセージに整形するモジュール。 |
| gate_pr_note.py | プルリク用の門番結果要約生成: 門番ログ(JSONL)を読み、PR本文に貼れる3行以内の定型要約（合計・合格・不合格・合格率・最後の実行日時）を出力する |
| gate_readme.md | 門番（ゲート）の使い方説明書 |
| gate_report.py | 合否レポートの整形（結果リストから人が読める固定形式テキストを返す） |
| gate_repro_cmd.py | 門番で不合格となったテスト項目を単体で手動再現する実行コマンド文字列を生成する |
| gate_resource_limiter.py | 役割: 門番テスト実行前のリソース制限判定（メモリ超過・連続高負荷の事前ブロック） |
| gate_result_logger.py | 門番結果（テスト名・合否・時刻・所要秒）を gate_results.jsonl に追記・読込する記録モジュール |
| gate_retry.py | 門番結果の JSONL を読み、前回不合格だったコマンドだけを再実行して追記する |
| gate_rules.json | （説明なし） |
| gate_sample_check.py | 役割: サンプルフォルダ内の .py を順に python3 で実行し、すべて成功したら 0、失敗があれば 1 を返す門番チェッカー。 |
| gate_schema_validator.py | 役割: 門番の設定JSONに必須キーや型が揃っているか事前チェックするモジュール |
| gate_stats.json | （説明なし） |
| gate_stats.py | 門番JSONLログから合格率統計を集計し標準出力と stats_summary.txt に書き出す。 |
| gate_summary.py | 門番直近判定結果の簡易サマリー表示ツール: 最新ログから合格数・不合格数・失敗理由の概要をまとめて表示する CLI |
| gate_threshold.py | しきい値合否判定モジュール: passed/total の合格率をしきい値と比較して PASS/FAIL を返す |
| gate_timeout.py | 門番が検証コマンドを制限時間内で安全に実行・強制終了するタイムアウトラッパーモジュール（スレッド版 run_with_timeout も提供） |
| gatekeeper_logic.py | 役割: 一括テスト実行スクリプトの出力JSONを受け取り、全必須テストの合否を判定する自動門番ロジック |
| generate_pr_template.py | PR説明テンプレート生成スクリプト。ブランチ名を引数に取り、pr_template.md のプレースホルダーを埋めたPR説明ファイルを生成する。 |
| git_automation_study.md | Git 自動化コマンドの高度な操作習得メモ |
| git_automation_test.sh | 役割: Python subprocess を用いた Git ブランチ切り替え・マージ自動化のテスト。 |
| git_branch_marker.py | Git ブランチマーカー管理: ブランチ名と状態（CREATED, TESTING, DONE）を git_branch_marker.txt に追記する |
| git_branch_marker.txt | （説明なし） |
| git_branch_test.sh | 役割: サブプロセス経由で安全にGitブランチを作成・切り替え・削除し、自動削除テストを行う。 |
| git_branch_utils.py | 役割: タスクIDと説明文からGit命名規則に沿った安全なブランチ名を生成するユーティリティ |
| git_subprocess_demo.py | 役割: Python の subprocess モジュールを使って git status / git branch を外部プロセスとして実行し、stdout を文字列として取得する。 |
| git_test.sh | （説明なし） |
| git_utils.py | 役割: Git コマンド実行時に発生するエラーを共通で扱う例外処理モジュールを提供する。 |
| health_check.py | 役割: 日次の1回目合格率を集計して daily_first_pass.md を作り、ベースライン53%・目標60%との比較と60%以上の連続日数（現在地）を HEALTH_OK 付きで出力する。 |
| health_check.sh | self/ ディレクトリの .py ファイルを列挙し件数を表示するヘルスチェック |
| hook_config.json | （説明なし） |
| init_sandbox.sh | Sandbox initialization script |
| interrupt_cases.json | （説明なし） |
| interrupt_classification.md | （説明なし） |
| interrupt_count.py | 役割: 直近の記録に出現する中断原因（トークン上限・ストリーム停滞・出力ループ・混雑）を数え、集計表を出力する（失敗分類とは別） |
| inventory_creator.py | self/ 内の .py ファイルを抽出し、ファイル名と行数を inventory_py.txt に記録する。 |
| inventory_py.txt | （説明なし） |
| json_agg_validator.py | JSON 構造解析・集計バリデータ: 深階層JSONから指定キーを再帰的に集計し、正確性を検証する |
| json_aggregate.py | （説明なし） |
| json_bug_pattern_validator.py | 役割: バグレポートの JSON がスキーマに準拠しているかを検証し、結果を validation_result.txt に書き込む。 |
| json_sum.py | 役割: JSONファイルを読み、指定キー(缺省は全数値)の値を合計して出力するスクリプト |
| jsonl_safe.py | JSONL安全書き込み・修復読込部品: 中断-safeなJSONL操作 |
| judge_cli.py | 役割: 安全判定エンジン(ai/safety_engine.py)をコマンドラインから呼ぶCLIラッパー。入出力と終了コードのみを扱う。 |
| labels.json | （説明なし） |
| learning_json_stats.py | 役割: JSON データの値を合計して出力する（エラー時はデフォルト値を返す） |
| learning_subprocess_git.py | Learning subprocess git: safe subprocess.run / check_output with error handling |
| log_parser.py | ログファイルを一行ずつ解析して辞書型に変換する共通インターフェースを提供します。 |
| log_rotate.py | Log rotation utility: rotates log files when they exceed 1MB or after 7 days, keeping up to 3 backup |
| log_token_usage.py | Token usage logger for self/ Python files - approximates tokens by line count |
| logs_schema.json | （説明なし） |
| loop_bench.md | 出力ループ検知ベンチ（追加メモ） |
| loop_bench_long.txt | （説明なし） |
| loop_bench_short.txt | （説明なし） |
| make_default_config.py | 役割: 門番デフォルト設定 gate_config_default.json を書き出す生成スクリプト（既存ファイルは上書きしない） |
| make_self_list.sh | self/ 内の Python ファイル一覧を取得して標準出力に出す |
| moving_avg_missing.py | 移動平均の欠損値対応を検証するモジュール |
| moving_edge.py | 端の扱いを明示した移動平均（検証用モジュール） |
| moving_edge_rules.md | 移動平均の端の扱いと窓幅の決まり |
| normalization.py | Improved error messages: 正規表現モジュールのエラーを、原因・位置つきの分かりやすい日本語で出力する整形モジュール |
| output_loop_check.py | 役割: 出力の繰り返し（出力ループ）を検出して無限ループの早期発見を助けるスクリプト |
| parse_diff_sample.py | Diff parser: parse git diff output to identify added and deleted lines. |
| pass_rate.py | 門番JSONLログの合格率・不合格理由別件数・日付ごと内訳を集計して標準出力に表示する。 |
| patch_validator.py | patch --dry-run を用いて差分の適用可能性を検証するモジュール。 |
| patterns.txt | patterns.txt - recurring error patterns learned from test failure outputs |
| pipeline.py | 役割: CSV 入力から前処理・検証・保存までを関数化したデータ収集パイプライン |
| pr_note_gen.py | 役割: 門番結果（合否リスト）から PR 説明に貼れる 3〜5 行の概要文を生成する |
| pr_template.md | PR本文テンプレート。修正理由・変更箇所・検証方法のプレースホルダーを埋め、後で自動生成ロジックが埋め込めるようにする。 |
| pr_template.py | PR説明テンプレート生成モジュール。修正内容からGitプルリクエスト説明文を生成する。 |
| pr_template_gen.py | PR説明文自動生成モジュール。修正箇所の関数名と内容からMarkdown形式のPR説明文を生成する。 |
| pr_template_schema.json | （説明なし） |
| pre_submit_checklist.md | （説明なし） |
| protected_paths.py | Protected paths module - lists paths that must not be modified by the harness |
| python_compat.txt | （説明なし） |
| regex_catalog.json | （説明なし） |
| regex_complexity_estimator.py | 簡易正規表現計算量推論器: 繰り返し演算子のネスト深度等から警告レベル(low/medium/high)を推論するヒューリスティック関数集. |
| regex_demo.py | 役割: サンプルログ行に複数の正規表現パターンを適用し、マッチ結果を表示するデモスクリプト |
| regex_docgen.py | Regex docstring generator: scans regex functions and outputs markdown documentation table |
| regex_drill.py | 正規表現ドリル: 貪欲/非貪欲・ドット改行・文字クラス・複数マッチの8問（問題・解答・解説付き） |
| regex_drill_answers.md | 正規表現ドリル 解答・解説 |
| regex_error_categorizer.py | regex error categorizer: re.error をキャッチして種類を特定し、カテゴライズしたラベルを出力する |
| regex_error_classifier.py | 役割: 検証ログからエラーの種類（構文、実行時間、論理）を自動分類する分析ツール。 |
| regex_error_format.py | 正規表現エラーログのフォーマット統一: ERROR: で始まる行を抽出し、共通ヘッダー付きで出力する |
| regex_generator.py | Random regex test case generator: builds random patterns + matching strings and saves tests/random_r |
| regex_health_check.py | 正規表現検証環境（設定・カタログ・スクリプト）の健全性を確認し、HEALTH_OK/HEALTH_FAIL を出力する |
| regex_learning_cards.md | 役割: 問題集で間違えた正規表現の一致ミスを、原因と正しい書き方をセットにした学習カードにまとめる（提出前点検用） |
| regex_report_formatter.py | 正規表現の検証結果ログ（JSON）を読みやすい形式に整形して標準出力するフォーマッタ |
| regex_safe_compile.py | regex_safe_compile.py: 正規表現の安全なコンパイルユーティリティ |
| regex_schema.json | （説明なし） |
| regex_test_cases.json | （説明なし） |
| regex_test_data.json | （説明なし） |
| regex_timelogger.py | Regex compile time logger: measures average compile time for patterns over 1000 iterations |
| regex_validator_config.json | （説明なし） |
| regex_version_check.py | Regex version compatibility checker: tests regex patterns against Python version markers |
| reject_reasons.py | 拒否理由コード定数モジュール: 判定エンジンが返す拒否理由を機械可読化する。 |
| remote_check_utils.py | リモートブランチの存在確認を行うユーティリティモジュールです。 |
| report_formatter.py | 判定理由の報告文を整形するモジュール: 理由コードと詳細から人間が読める報告文を 1 つの文字列で返す。 |
| repro_check.py | 役割: 門番の再現性確認。同じ設定で ci_check.py を3回連続実行し、合否が一致するかを比較表示する（不一致なら実行時間・順序依存の可能性も出力する）。 |
| rerun_failed.py | 役割: 門番結果のJSONLから不合格だったテストだけを抜き出してci_check.pyで再実行し、結果をJSONLで追記保存する道具 |
| resource_monitor.py | 役割: 門番テスト実行時のCPU/メモリ上限監視（サブプロセスとして起動し、メイン実行に干渉しない） |
| result.txt | （説明なし） |
| results.json | （説明なし） |
| review_template_interrupt.md | （説明なし） |
| run_all_gate.py | 役割: 複数対象を順に ci_check.py で実行し、集計と終了コードを返す一括ランナー（リソース監視付き） |
| run_gate.sh | 役割: 門番連続実行ランナー。サンプルフォルダを受け取り ci_check.py を python3 で実行して合否を表示し、gate_log.py で gate_log.jsonl に 1 行追記し |
| run_regex_check.sh | run_regex_check.sh — 正規表現検証スイートを一括実行する CLI ラッパー |
| run_string_tests.py | Runs string-pattern unit tests via unittest discovery over the tests directory. |
| run_tests.py | テストケースを自動実行し結果を記録するテスト実行フレームワーク |
| runner_json.py | 役割: tests/ 配下の全テストモジュールを unittest で実行し、passed/failed/errored 数の JSON サマリを出力するランナー（-o でファイル出力可） |
| safe_json_loader.py | JSONファイルを安全に読み込み、破損時はデフォルト値を返す関数を実装するモジュール |
| safety_check.py | 役割: 自動門番の安全判定。トークン消費量とテスト失敗数を監視し、閾値超過なら PR を拒否する |
| safety_config.yaml | 役割: 自動門番の安全判定で使う閾値設定（超過で PR を自動拒否する） |
| safety_mapping.md | Safety Feature Mapping Outline（フレームワーク評価でスキャンする安全性機能） |
| safety_scan.md | Safety Features Scan（フレームワーク README キーワード調査） |
| sample.json | （説明なし） |
| sample_bug_report.json | （説明なし） |
| sample_gate_log.jsonl | （説明なし） |
| sample_loop.txt | （説明なし） |
| sample_ok.txt | （説明なし） |
| sample_task.py | 役割: ci_check の動作確認用の最小サンプルタスク（Hello world を出力するだけ） |
| sandbox_setup.sh | Setup a virtual environment for sandboxed test execution (idempotent) |
| selection_justification.md | このファイルの役割: 収集した基準（Extensibility / Safety / Python Compat / License / Stars）に基づき、選定フレームワークの justifica |
| selection_requirements.md | フレームワーク選定要件（自己改善型 AI フレームワーク） |
| self-diagnosis-selfdiag-12300817.md | # 起きたこと |
| self-diagnosis-selfdiag-12301334.md | 自己診断: 同じ原因の失敗が 2 件（検証失敗: コマンド「python3 -m unittest tests/test_string_patterns.py」） |
| self-diagnosis-selfdiag-12302103.md | 自己診断：同じ原因の失敗が 2 件（再開 3 回で完了せず自動再開停止・最後の止まり方：確認に不合格） |
| self-diagnosis-selfdiag-12310907.md | # 起きたこと |
| self-diagnosis-selfdiag-12311742.md | 自己診断レポート |
| self-diagnosis-selfdiag-12312105.md | （説明なし） |
| self_check_summary.py | 役割: 自己診断のサマリ（1回目合格率・失敗要因・次の一歩）を数行のひな形として出力する軽量ツール |
| self_inventory.py | Self inventory script: scans self/ directory for .py files and writes paths to self_inventory.txt |
| self_inventory.txt | （説明なし） |
| self_inventory_list.txt | （説明なし） |
| setup_sandbox.sh | 役割: 修正提案検証用サンドボックスディレクトリと一時リポジトリを作成する |
| signatures.csv | （説明なし） |
| signatures.json | （説明なし） |
| sitecustomize.py | 役割: Python 起動時に sum_func を組み込み名前空間に登録する |
| snake_to_camel.py | Converts a snake_case string to camelCase |
| stage2_passrate_report.md | （説明なし） |
| state_manager.py | In-memory state manager module: dict-based state store with get/set methods. |
| stream_stalled_notes.md | Stream stalled 要因メモ（公開情報ベース・3点） |
| string_patterns.py | 文字列操作用正規表現スニペット |
| summaries.md | （説明なし） |
| summary.csv | （説明なし） |
| task_split_rule.md | タスク粒度細分化ルール（task_split_rule.md） |
| test.log | （説明なし） |
| test_ci_check.py | ci_check.py の単体テスト: 成功・失敗・タイムアウトの3ケース |
| test_ci_check_integration.py | 役割: 門番統合テスト。サンプルルール1件を使い、成功時にgate_stats.jsonの結果が1件増えることを検証する。 |
| test_config.json | （説明なし） |
| test_config_loader.py | テスト: config_loader が正しい値を返すことを確認 |
| test_data.json | （説明なし） |
| test_failure_tags.yaml | 役割: 門番テストスイートのFAIL理由分類テンプレート（4分類） |
| test_git_exception_handling.py | Unit tests for Git operation exception handling module |
| test_git_wrapper.py | 役割: Git 自動化コマンドの例外処理を強化したラッパー関数とテストコードを提供する。 |
| test_log.txt | （説明なし） |
| test_log_parser.py | log_parser.py の単体テスト |
| test_negative_pattern.py | 正規表現パターンにマッチしない文字列を生成する負例テスト |
| test_orig.py | （説明なし） |
| test_result_aggregator.py | TestResultAggregator: collects unittest results across multiple runs, outputs a summary table, and a |
| test_simple_log.py | 回帰テスト失敗時のログ構造を簡素化して出力する試作スクリプト |
| test_sum.py | 役割: utils_sum.sum_func のユニットテスト |
| token_parser.py | 役割: ci_check.py 出力から prompt/completion トークン数を正規表現で抽出し、stats 用辞書へ 'token_usage' としてマージする |
| token_usage.log | （説明なし） |
| triage_trial.md | （説明なし） |
| type_check_script.py | 簡易的なmypy形式チェックスクリプト |
| utils_sum.py | 役割: 数値辞書の値を合計する関数を提供 |
| validate_cases.py | regex_test_cases.json のスキーマ検証: 各エントリに pattern 系フィールド('pattern' か 'expected_pattern')と 'description'  |
| validate_config.py | validate_config.py: Harness config schema validation |
| validate_gate_config.py | 門番の動作設定辞書（タイムアウト時間・対象パス等）の型と必須キーを検証するツール |
| validate_pr_git_commands.py | PR Git command validation script |
| validation_result.txt | （説明なし） |
| verification_failure_counter.py | 役割: VERIFICATION_FAILED 連続回数カウンター - 直近の失敗から検出して可視化 |
| verify.sh | 役割: 検証スクリプト（リトライ機構と失敗原因の自動分析付き）。失敗時は原因を自動判定し、原因が変化した場合のみ再実行し、同一原因で2回連続失敗したら記録を残して停止する。bash組み込みとpytho |
| verify_fail_log.jsonl | （説明なし） |
| visualization_tools.md | 役割: 分析結果の可視化ツール調査・選定レポート（プロジェクト環境・データ特徴・制約に基づく） |
| watchdog.py | 役割: 出力ループ検知ウォッチドッグ（標準入力から同じ行の連続ブロックを検知して止める） |

先頭に説明の無いファイルが 160 件あります（役割が分からないもの）。
