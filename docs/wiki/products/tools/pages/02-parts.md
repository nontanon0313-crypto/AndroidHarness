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

#### .harness-scratch
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| gen_test.json | （説明なし） |
| labels.json | （説明なし） |
| test_auto_merge.log | （説明なし） |

#### .harness-scratch/results
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| results.json | （説明なし） |

#### ai
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_merge_guard.py | 役割: SafetyRule クラス - 禁止パターン・許可リストでリスクスコア(0-100)を算出する安全判定エンジン |
| judge_log.py | 機械的な判定結果を1行JSONで追記するログ記録機能。 |
| merge_rules.yaml | 役割: auto_merge_guard.py 用の安全判定ルール設定 (禁止パターン・許可リスト・リスクスコア重み) |
| regex_neg_eval.py | 負例リストの品質を数値で評価する部品（evaluate_coverage） |
| regex_negative_generator.py | 正規表現パターンからマッチしない文字列を生成する部品（generate_negative_examples） |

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

#### ai_data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| exceptions.log | （説明なし） |

#### analysis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| baseline_report.md | トリガー条件のベースライン調査レポート |
| bench_agg.py | 集計処理時間を測る小スクリプト。 |
| check_input.py | 入力 CSV を読み、rows= / cols= / missing= を 1 行で出力する検査スクリプト。 |
| data_store.py | エラーやログ情報を保存・読み出すためのデータストア基本クラス（読み書きインターフェースを定義） |
| io_helper.py | 分析データファイルへの読み書きにおいて、排他制御やエラーハンドリングを共通化するためのユーティリティ |
| sample_input.csv | （説明なし） |
| stdlib_tools.md | 標準ライブラリ分析機能の棚卸し |
| tool_choice.md | 分析ツールの選定結論（tool_choice） |

#### app
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: ダッシュボードアプリのパッケージ初期化 |
| logging.py | 役割: ダッシュボードアプリ用ログ設定モジュール（logging.basicConfig + 日次ローテーション） |

#### arch
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | （説明なし） |
| component_interactions.md | （説明なし） |
| evaluation_criteria.md | 改善効果の測定基準書 |
| improvement_cycle.md | （説明なし） |
| interfaces.json | （説明なし） |
| pr_workflow.sh | PR + 自動レビューのワークフロー雛形（arch/pr_workflow.sh） |

#### backup
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| error_notes_20261230_015153.txt | （説明なし） |

#### bench
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| benchmark_unittest.py | 役割: 現在の unittest テスト全モジュールの実行時間を計測し、avg/min/max を benchmark_results.json へ出力する。 |
| regex_benchmark.py | Regex benchmark script: measures execution speed of regex validation functions |
| run_regex_bench.py | Regex function benchmark script: runs each function on fixed sample strings and prints timing result |

#### benchmarks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| core_benchmark.py | 役割: base/commit のベンチマークとして実行し latency_p99 / throughput / memory_mb を JSON で出力する。 |

#### bin
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| python3 | （説明なし） |
| python3_env | （説明なし） |
| python3_env.sh | 役割: 標準化されたpython3実行環境（PATHを設定してcurrent_dirを出力） |
| python3_wrapper.sh | 役割: 標準化されたpython3ラッパー（sys.path[0]出力をcurrent_dirに変更） |

#### checker_report_work
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| checker_report.py | 役割: 点検結果（合格/不合格と理由のリスト）を受け取り、決まった形式の文章を作って表示する試作モジュール |

#### checklist
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| python_compat.md | （説明なし） |

#### checks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | checks 提出前の固定手順 |
| cmd_safety_check.py | checks/cmd_safety_check.py — checks に書く command の事前安全チェック：5 個の既知失敗パターンを 50 行以内の関数で判定し、NG なら修正案を prin |

#### classified_errors/CRITICAL
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| CRITICAL.log | （説明なし） |

#### classified_errors/ERROR
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ERROR.log | （説明なし） |

#### classified_errors/EXCEPTION
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| EXCEPTION.log | （説明なし） |

#### classified_errors/FATAL
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| FATAL.log | （説明なし） |

#### classified_errors/OTHER
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| OTHER.log | （説明なし） |

#### classified_errors/WARNING
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| WARNING.log | （説明なし） |

#### classified_errors/connection
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| connection_errors.log | （説明なし） |

#### classified_errors/file
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| file_errors.log | （説明なし） |

#### classified_errors/other
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| other_errors.log | （説明なし） |

#### comparison
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| initial_matrix.md | （説明なし） |

#### config
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| default_config.json | （説明なし） |
| exclude_files.txt | 役割: 圧縮対象外のファイルパスを列挙する除外リスト。1行1パス。先頭が#の行と空行は無視される。 |
| load_weights.py | 優先度重みの読み込み関数。JSONファイルから要素ごとの重みを読み込み、欠けているキーは既定値を返す。 |
| priority_weights.json | （説明なし） |
| recovery_config.json | （説明なし） |
| safety_rules_sample.json | （説明なし） |
| safety_rules_schema.json | （説明なし） |

#### constants
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| checkpoint_events.py | チェックポイント処理に関するイベント定数定義ファイル |

#### csv_cases
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| empty_cells.csv | （説明なし） |
| extreme_numbers.csv | （説明なし） |
| non_numeric.csv | （説明なし） |
| single_column_edge.csv | （説明なし） |
| whitespace_mixed.csv | （説明なし） |

#### dashboards
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| error_viz.html | （説明なし） |
| json_exp_dashboard.html | （説明なし） |
| observer-spec.html | （説明なし） |
| pipeline_result.html | （説明なし） |
| temp_check.html | （説明なし） |

#### data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| error_store.json | （説明なし） |
| gen_regex_cases.py | 正規表現マッチング課題の頻出パターンと例外ケースを自動生成し data/regex_cases.json に保存する |
| regex_cases.json | （説明なし） |
| regex_gen_data.json | （説明なし） |
| regex_negative_generator.py | 正規表現パターンと正例から、パターンにマッチしない負例文字列を生成する核心ロジック |
| regex_test_cases.json | （説明なし） |
| sample_errors.json | （説明なし） |
| sensor_data.csv | （説明なし） |

#### data/data/com.androidharness.executor/files/workspace/tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| COMPLETION | （説明なし） |
| COMPLETION_SUMMARY | （説明なし） |
| END | （説明なし） |
| FINAL_SUMMARY | （説明なし） |
| gate_log_selftest.jsonl | （説明なし） |
| log_parser.py | log_parser.py - Python module for parsing error logs from various system sources |
| regex_repeat_practice.py | re 繰り返し練習：re.findall で繰り返しを含む正規表現を 3 つ以上試し、一致リストを出力する |
| safe_test.py | 役割: 安全なテスト用ファイル |

#### data/user/0/com.androidharness.app.debug/files/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_string_patterns.py | 文字列操作用正規表現スニペットのユニットテスト |

#### data/user/0/com.androidharness.app.debug/files/util
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| string_patterns.py | Regex pattern utilities for testing pattern presence without capturing groups |

#### diagnostics
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| context_extractor.py | エラーログから指定キーワード前後N行を抽出するモジュール（原因特定用コンテキスト提供） |

#### docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_merge_README.md | 自動マージシステム |
| verification_failure_analysis.md | VERIFICATION_FAILED 失敗パターンの分類と対策設計 |

#### error_analysis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| .index.md | エラー分析用スクリプト一覧 |
| classify_errors.py | エラータイプ分類スクリプト：エラーログを読み取り、カテゴリ別にファイルを分ける |
| count_errors.py | エラーログから指定したエラーキーワード／エラーコードの出現回数をカウントする |
| extract_time.py | エラーログの各行から日付時刻を抽出し、リストや時系列データとして出力するユーティリティ |
| index.md | エラー分析インデックスページ：エラー分析スクリプト一覧・目的・実行方法 |

#### eval
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| first_pass_60_check.py | 役割: 作業記録 logs/task_records.jsonl から直近3日（JST）の日次1回目合格率を集計し、60%以上が3日続いたかを1行で判定する統合チェック |

#### examples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| json_aggregate.py | 役割: サンプル JSON を読み、category 別の件数・合計・平均を CSV 風に出す最小集計スクリプト（標準ライブラリのみ）。 |
| json_aggregate_sample.json | （説明なし） |
| patch_examples.txt | examples/patch_examples.txt: 点検器・手順書用のパッチ記述例（正解例と不正解例） |

#### executor
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| result.json | （説明なし） |

#### executor:/tasks/goal-rsi/.harness-scratch
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| curr_gate.jsonl | （説明なし） |
| prev_gate.jsonl | （説明なし） |

#### framework
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| json_validator.py | JSON バリデーションユーティリティ |
| main.py | framework/main.py: CLI entry point that generates a verification script from a test item JSON file. |
| test_definition_parser.py | framework/test_definition_parser.py: 検証項目定義 JSON を読み込み TestItem のリストに変換するパーサー。 |

#### framework/samples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| extended_tests.json | （説明なし） |

#### framework/templates
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| base_script.py | 検証スクリプトの共通ベーステンプレート（インポート・ログ出力・終了コード処理を定義） |

#### framework/utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | framework ユーティリティ群のパッケージ |
| syntax_checker.py | 役割: 生成された Python スクリプトが構文的に正しいかを compile() で検証するユーティリティ |

#### gate_samples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_ng_sample.py | 役割: 門番動作確認用の必ず不合格になるサンプルunittest（AssertionErrorを起こす固定データ） |
| test_ok_sample.py | 役割: 門番動作確認用の必ず合格するサンプルunittest（OK側の固定データ） |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| review.md | （説明なし） |
| .gitignore | （説明なし） |
| .pythonrc | （説明なし） |
| .test_file | （説明なし） |
| AI_SAFE_IMPROVEMENT.md | AI 安全な自己改善ドキュメント（初版） |
| BACKUP_USAGE.md | バックアップ道具の使い方説明書 |
| CHECKLIST.md | 役割: 作業前に必ず確認するチェックリスト原稿（作業環境・python 存在確認項目を含む）。 |
| DASHBOARD_SETUP.md | DASHBOARD_SETUP.md |
| Dockerfile | （説明なし） |
| HARNASS_COMPLETE.md | タスク完了: スケジューラ基本動作の単体テスト作成 |
| README.md | Test Results |
| README_auto_review.md | 自動判定・承認運用手順メモ |
| README_backup.md | このファイルの役割: バックアップシステム（backup_state / restore_state / backup_cli）の導入ガイド |
| README_gate.md | 門番（ci_check.py）の使い方説明書 |
| README_improvement_template.md | README Improvement Template |
| acceptance.md | 中期目標 受け入れ条件リスト（仮想世界の時間軸と住人データ） |
| acceptance_gate.md | 門番最終受け入れ確認チェックリスト |
| acceptance_run.sh | 役割: サンプル作業一式の検証を連続実行（ci_check → gate_stats → gate_report） |
| accuracy_report.py | 役割: 正解ラベルと判定結果JSONを読み込み、正答数・誤判定数（危険見逃し）を集計する |
| action.py | 役割: sim.action の選択関数(choose_action_by_state 等)をトップレベル import で使えるようにする薄い re-export |
| action_base.py | 抽象基底クラス: Action |
| action_log.py | 行動ログ記録の試作: 刻み数と住人の行動を辞書のリストに溜め、JSON ファイルに保存・再読み込みする最小クラス。 |
| action_log.txt | （説明なし） |
| action_stub.py | 行動選択の結合用スタブ: 時刻から仮の行動名を返す最小実装（将来の本物の行動選択システムと置き換え用） |
| actions.py | 役割: 住人が行う行動（移動・休憩・作業）を表す行動定義スケルトン（ActionType と Action クラス） |
| agent.py | Agent: 住人の基本データ(id, name, x, y)を持つ @dataclass。world.py や各モジュールから import して使う。 |
| agent_behavior_memo.md | 仮想世界エージェントの行動選択 事例メモ |
| agent_case_memo.md | 自律エージェント事例メモ（2026-12-27 調査） |
| agent_independent.py | Agent: 独立したエージェントクラス。name は "agent" で初期化。 |
| agent_loader.py | agents.json を安全に読み込み、住人データのリストを返すローダー |
| agent_log.txt | （説明なし） |
| agent_name.py | Agent: エージェントの名前を name という変数で持ち、初期値を "agent" にする独立したエージェントクラス。 |
| agent_name.txt | （説明なし） |
| agent_position.json | （説明なし） |
| agents.json | （説明なし） |
| agents_dummy.json | （説明なし） |
| agents_edge.json | （説明なし） |
| agents_format.md | agents.json 形式仕様メモ |
| agents_json_check.sh | agents.json の住人データ件数を確認する検証スクリプト（bash 組み込みのみで動作） |
| agents_test.json | （説明なし） |
| agents_v2.json | （説明なし） |
| agents_validate.py | agents.json の簡易構造検証スクリプト: "agents" キーが存在しリストなら "valid"、それ以外は "invalid" を出力する |
| analysis_config_loader.py | 分析に必要な閾値やディレクトリパスなどの設定を、外部のJSONファイルから読み込み、不正な値が含まれていないか検証するモジュール |
| analysis_logic_design.md | 役割: 過去の失敗記録（memory_record_format 準拠）と現在の状況を照合し、改善指示（アクション）を生成するプロンプト構造と論理パイプラインの設計 |
| analysis_memo.txt | analysis_memo.txt — テストimport失敗の原因解析メモ |
| analysis_report.md | （説明なし） |
| analysis_state.json | （説明なし） |
| analysis_state_tracker.py | ログ分析の進行状況（最後に処理したログのタイムスタンプ等）を保存・読み出しする状態トラッカー |
| android_python_path_research.md | Android Python パス設定調査メモ |
| api_retry.py | API呼び出しの一時的な失敗に備えた簡単なリトライラッパー。 |
| app.py | 役割: Flask による最小ダッシュボード健全性エンドポイント（/health が {"status":"ok"} を JSON で返す） |
| app_routes.py | ダッシュボードのルート定義を Flask アプリから切り出したモジュール。 |
| append_summary.sh | append_summary.sh - Append weekly summary CSV to error note with date and filename |
| approval-flow.md | 承認フロー図 |
| approve_changes.py | 命令書き換え案の承認CLI |
| assemble_regex_sheet.py | 正規表現 実習シート統合スクリプト（ビルドスクリプト）。 |
| auto_check_flow.md | 自動チェックの流れ |
| auto_fix.py | テスト実行→失敗検出→修正案生成→再テストのサイクルを自動化する自己改善フレームワーク |
| auto_push.sh | auto_push.sh - PR マージ後に現在のブランチを origin へ自動 push し、 |
| auto_push_branch.py | auto_push_branch.py - PRコメントから呼び出せるブランチ push スクリプト |
| auto_recovery_requirements_memo.txt | （説明なし） |
| autonomous_loop_cli.py | Reads and prints the content of a failure log file specified as an argument |
| baseline.json | （説明なし） |
| battery.py | 役割: バッテリーの状態が正常かどうかを判定しTrueを返す |
| battery_auto_resume_spec.md | 電池低下による停止後の自動再開 仕様メモ（Android） |
| battery_check.py | Android端末のバッテリ残量を読み取り、設定した閾値を下回ったときに真偽値を返す関数を提供するモジュール |
| battery_check.sh | 役割: Android スマートフォンの電池残量パーセントを画面に表示する |
| battery_check_trial.py | 電池残量を取得してパーセント表示する試作スクリプト |
| battery_diagnose.py | バッテリー診断スクリプトの事前点検ロジック（残量20%未満で一時停止・充電指示） |
| battery_level.py | 電池残量低下の警告レベル判定関数 |
| battery_log.py | 役割: バッテリー容量を毎分取得し、timestamp とともに battery_log.txt に追記する |
| battery_log.txt | （説明なし） |
| battery_mock.json | （説明なし） |
| battery_mock.py | Battery state mock data generator - creates mock battery state records for testing. |
| battery_safe_stop.py | 役割: 電池残量を確認し、閾値以下ならログを出して安全停止するスクリプト |
| battery_safety.py | 役割: 電池残量を確認し、閾値以下ならログを出して安全停止する関数を提供 |
| battery_status.py | 役割: Android環境でバッテリー残量と充電状態を取得し、数値と文字列で表示する関数 |
| battery_stop_check.py | 電池残量を読み取り、閾値を下回ったら停止シグナルを返す 1 ファイル用スクリプト。 |
| battery_token_sim.py | 電池・トークン停止状態のシミュレーション検証スクリプト |
| battery_token_stop.py | 役割: 電池残量とトークン使用量を統合し、不足時に安全停止を判断するモジュール |
| behavior.py | 住人の行動を時刻で切り替える関数。予定表 schedule と現在刻み tick を受け取り、その時間帯の行動名を返す。 |
| behavior_log_output.json | （説明なし） |
| behavior_log_trial.py | 行動ログ出力試作スクリプト: 住人の行動ログをファイルに書き出す最小スクリプト |
| behavior_ref.md | 行動選択事例 調査メモ (behavior_ref.md) |
| benchmark_repeat.py | 出力繰り返し検知ツール(tools/repetition_check.py)のベンチマーク:100行の人工テキストで繰り返しパターンを生成し、検知率と処理時間を測定する。 |
| benchmark_results.csv | （説明なし） |
| benchmark_results.json | （説明なし） |
| benchmark_speed.py | 役割: サンプル関数を 10,000 回ループ実行し、time.perf_counter で圧縮前後の実行時間を測定・差分を表示するスクリプト |
| benchmark_string_ops.py | （説明なし） |
| branch_push.sh | branch_push.sh - ブランチ作成から push までを自動化するスクリプト |
| calc_eval.py | 文字列で表された四則演算の式を安全に計算する（eval不使用）。 |
| calc_expr.py | calc_expr: 文字列の数式（例: "2+3*4"）を標準ライブラリだけで安全に計算する関数を提供する |
| calc_str.py | 足し算の式文字列（例 "1+2+3"）を分割して合計する関数 |
| calc_try.py | 簡単な数式文字列をパースして計算結果を出力する試作スクリプト |
| candidates.yaml | （説明なし） |
| case_convert_check.md | 役割: snake_case→camelCase 変換の自己検証まとめ（正例・誤例と検証コード） |
| categorization_log.txt | （説明なし） |
| categorize_failures.py | 失敗ログの自動分類スクリプト（試作・別手法） |
| cause_taxonomy.md | （説明なし） |
| check.sh | （説明なし） |
| check_3days.py | 役割: 前回の合格率記録と日次タスク記録を読み、3日連続で60%以上かを判定する |
| check_aggregate_sample.py | 確認用スクリプト: 実サンプル記録を読み込み、集計スクリプトの正しさを検証する |
| check_backup_exists.py | バックアップファイルが存在し、0 バイトでないことを確認する最小スクリプト。 |
| check_backup_integrity.py | backup/ 配下のバックアップファイルと state.json の中身がバイト単位で同一かを確認し、一致すれば "OK"、不一致なら "MISMATCH" を出力する確認スクリプト |
| check_backup_order.py | backup/ のファイルを新しい順に並べて表示する確認スクリプト（読み取り専用） |
| check_battery.py | バッテリー残量確認スクリプト - Android端末のバッテリー残量を確認 |
| check_battery_warn.py | バッテリー残量が規定値以下の時に警告を出すスクリプト |
| check_cli_help.sh | CLIヘルプ表示確認スクリプト：backup_state.py と restore_state.py の --help で usage を含む出力があるか判定する |
| check_components.sh | 役割: 既存コンポーネントの状態確認スクリプト |
| check_compressed_imports.py | スクリプトの役割: 圧縮後の Python コードから import されるモジュール名を抽出し、ワークスペース内に存在するかを確認し、import 破損を検出する。 |
| check_compressed_syntax.py | スクリプトの役割: 圧縮後の Python コードが ast.parse で構文エラーなく読み込めるかを確認する |
| check_compression_behavior.py | Check that the original sample code and its compressed version produce identical stdout and exit cod |
| check_condition.py | （説明なし） |
| check_csv_operations.md | （説明なし） |
| check_dashboard.py | ダッシュボード健全性確認スクリプト：dashboard/app.py を import して /health ルートの存在を検証する。 |
| check_dashboard.sh | 役割: ローカルでダッシュボードサーバーを起動し、/health とルートページを curl で確認して OK と 200 を出力し終了する |
| check_diff.py | 役割: 確認コマンド不合格時に想定出力と実際の出力を小さく並べて差分を見せるツール |
| check_disk_space.py | ディスク空き容量を取得・表示するスクリプト |
| check_done.py | 作業完了確認スクリプト |
| check_env.py | 実行環境の事前診断スクリプト（battery/disk/internet の軽量表示） |
| check_env_setup.py | 環境整合性チェックユーティリティ: スクリプト実行権限と python3 パスを一括確認し READY を出力する |
| check_git_workspace.py | Git送信前のワークスペース健全性チェックツール。 |
| check_health.py | Check /health endpoint in dashboard_app.py. |
| check_json_output.sh | check_json_output.sh — JSON出力ファイルの存在確認スクリプト |
| check_linter.py | check_linter.py - checks記述の失敗パターンを自動検出し、行番号と修正提案を印字する |
| check_log_integrity.py | ログファイルの整合性（空、破損、不適切な形式）をチェックするツール |
| check_paths.py | 検証チェックのパス引数（/com.android/... 等の絶対パス）をカレントディレクトリ基準の相対パスに正規化し、存在を確認するユーティリティ |
| check_permissions.py | 役割: ./agents ディレクトリ内のスクリプトの shebang と実行権限をチェックし、permissions_report.txt に出力する |
| check_pr.py | PR送信前チェックリストスクリプト |
| check_recovery.py | 役割: ログ読み取りエラー時の復旧メッセージを個別エラーケースで呼び出し、各メッセージが安定して出力されることを確認し、最後に RECOVERY_OK を出力する。 |
| check_regex.py | （説明なし） |
| check_repo_clean.py | 作業ディレクトリのクリーン状態を確認するスクリプト。未コミット変更・未追跡ファイルがあれば終了コード1を返す。 |
| check_reset.py | （説明なし） |
| check_reset.sh | （説明なし） |
| check_safety_stop_log.py | 安全停止時ログ出力形式確認スクリプト |
| check_schedule.py | スケジュール管理機能の動作確認を行う簡易スクリプト |
| check_step.py | check_step.py: world.py を import し World を初期化して刻みを 1 回進め、住人数と時刻を出力する確認スクリプト |
| check_syntax.py | Pythonソースコードの構文をpy_compileを用いてチェックするスクリプト |
| check_task_size.py | 作業の大きさを事前判定する道具 |
| check_templates.py | 役割: utterance_templates.json を読み込み、種類ごとの件数と合計を表示するチェッカー |
| check_tool_repetition.py | ツール呼び出しの反復検知スクリプト。 |
| check_workspace.py | workspace 健全性チェック（試作） |
| checker_bad_examples.py | 役割: 点検器が不合格にする差分の悪い例集（データ本体）。点検器本体とは別ファイルで管理する |
| checker_messages.py | 点検器の不合格理由を人に読める日本語文面に変換する部品（点検器本体から参照して使う） |
| checker_report.py | 役割: 点検結果（合格/不合格と理由のリスト）を受け取り、決まった形式の文章を作って表示する試作モジュール |
| checklist.md | 役割: 作業前に必ず確認する自己点検チェックリスト（初回合格率向上用）。workspace ルートで実行し、各項目がすべてクリアできてから検証を出す。 |
| checklist_draft.md | 作業前チェックリスト（30秒・1ページ） |
| checklist_restart.md | 役割: 失敗発生時に「症状を見てから何をどの順で確認するか」の初動チェックリスト。再開手順・回復不可判定の詳細は既存メモに任せ、ここは初動の順序と作業ログへの記録だけを持つ |
| checklist_tool_sig.md | ツール呼び出し署名重複の予防チェックリスト |
| checklist_usage_rule.md | チェックリスト運用ルール（checklist_usage_rule.md） |
| checklist_verification.md | チェックリスト原稿 検証 |
| checkpoint.json | （説明なし） |
| checkpoint.py | 役割: 辞書を checkpoint.json に安全に保存・読み戻すチェックポイント試作モジュール |
| checkpoint.txt | （説明なし） |
| checkpoint_checksum.py | 役割: チェックポイント破損検出用のSHA256チェックサム計算・検証ユーティリティ |
| checkpoint_lock.py | 役割: 再開の二重起動防止用の簡易ロック機構（acquire / release） |
| checkpoint_schema.py | チェックポイントデータ構造体の定義ファイル |
| checkpoint_usage.md | チェックポイント機能の使い方 |
| checks_guide.md | 確認コマンドの書き方 決まりメモ |
| ci_check.py | 役割: 門番統合。CLIで作業名を受け取り、gate_rules.jsonから確認コマンドを取り、実行し、gate_stats.jsonに追記し、合否を1行でprintする。 |
| ci_check_sample_output.txt | （説明なし） |
| ci_defaults.py | 役割: 門番設定の既定値補完。必須項目の欠落をこのファイルで保持する既定値で埋め、埋めた項目名と未解決の必須項目名を返す。 |
| ci_final_check.py | 門番の各部品（終了コード・既定値補完・結果保存読込・整形表示）を順に点検し、土台が壊れていないか1コマンドで確認する最終点検スクリプト |
| ci_run_tests.sh | CI 用テストラッパー: unittest スイートを実行し、結果 JSON を生成して OK を確認する |
| ci_runner.sh | 役割: tests/ ディレクトリ下のテストファイルを自動検出し、unittest で実行してパス/フェイル数を報告 |
| ci_syntax_check.py | ci_syntax_check.py - CI syntax check for rewrite scripts. |
| classify_errors.sh | ログファイルのエラーをタイプ別にディレクトリとファイルに分類するスクリプト |
| classify_failures.py | 失敗記録からカテゴリを判定する関数を提供する |
| clean_logs.py | ログに含まれるANSIエスケープシーケンスや不要な装飾文字を除去し、解析可能な純粋テキストを出力するユーティリティ |
| cleanup_backups.py | 保持数N（デフォルト5）を超える古いバックアップを削除し、削除名を "Deleted: <filename>" で出力する. |
| cleanup_logs.py | 役割: 指定日数より古い自己診断ログ（logs/ 直下の .log）を自動削除するスクリプト |
| cleanup_temp.py | 指定されたパターンにマッチする一時ファイルを削除するヘルパー |
| clear_stale.py | 停滞タスク状態の自動解消スクリプト |
| cli.py | 失敗ログのパスを受け取り、改善提案を表示するCLI |
| cli_evaluate_trigger.py | 役割: トリガー定義ファイル（YAML/JSON）を読み込み、現在のシステムメトリック（CPU・メモリ）と比較して TRIGGERED / OK を標準出力するCLI |
| clock_wrap.py | 役割: 既存の世界時計モジュール world_clock.WorldClock を読み込んで使う小さなラッパー（Clock: 現在時の取得と advance(hours)） |
| code_task_log.json | （説明なし） |
| collect_errors.py | エラーログを収集し、エラーの種類と発生回数をまとめて出力するスクリプト |
| commit_msg_utils.py | 役割: タスクID、目的、変更概要からプロジェクト規約に沿った標準コミットメッセージを生成するユーティリティ |
| compare_moving_edge.py | 架空センサーCSVの移動平均を端ポリシー×窓幅で数値比較する検証スクリプト |
| compare_output.py | 出力比較スクリプト: 元ファイル(sample.py)と圧縮ファイル(sample_compressed.py)を実行し、実行結果を既存の記録形式(EXIT_CODE=)で results/ に書き出 |
| compare_size.py | ファイルサイズ比較スクリプト：元ファイルと圧縮ファイルのサイズと圧縮率を表示する。 |
| comparison_criteria.txt | （説明なし） |
| comparison_draft.md | （説明なし） |
| completion_check.py | 完了判定スクリプト。 |
| completion_checklist.md | 作業完了確認チェックリスト |
| completion_sample.txt | （説明なし） |
| component_responsibilities.md | コンポーネント責務一覧 |
| compress_context.py | 役割: 大規模コンテキストを圧縮し、トークン数を削減する関数 |
| compress_utils.py | gzipモジュールを用いたバイト列の圧縮・解凍ユーティリティ |
| config.json | （説明なし） |
| config.py | 役割: ダッシュボード用設定モジュール - エラー集計JSONの保存先パスを1箇所で定義する。 |
| config.yaml | 役割: プロジェクトの既定設定 (パスや初期時刻をここに集約し、コード側はハードコーディングしない) |
| config_loader.py | テストパラメータ用のJSON設定ファイルを読み込み、型付きアクセサを提供するモジュール |
| conflict_detector.py | conflict_detector.py - Detect overlapping edit conflicts among pending rewrite patches. |
| context_compress.py | 役割: 文字列の圧縮・展開（zlib ベースの可逆圧縮）を行うシンプルなユーティリティ |
| conversation_log.json | （説明なし） |
| conversation_sim.py | 1往復の会話シミュレーション: 住人2人が1回ずつ発言し、会話履歴に保存してコンソールに出力する |
| conversation_stub.py | 会話の結合用スタブ: make_conversation(speaker, listener, topic) が固定の会話辞書を返す |
| conversation_trigger.py | 会話トリガー判定: 直前の発言者の次に話す住人を1名返す |
| count_error_codes.py | 失敗コードをファイル別に集計するスクリプト |
| cp_atomic.py | 役割: チェックポイントを一時ファイルへ書いてからリネームするアトミック保存関数（中断・電池切れでも壊れない） |
| cp_dummy_task.py | 役割: 指定ステップでわざと例外を起こすダミータスク（再開機能テスト用） |
| cp_policy.py | 役割: 保存タイミング判定のポリシーモジュール（ステップ数・経過時間・処理の区切りで今保存すべきかを返す） |
| cp_summary.py | チェックポイントの進捗状況を要約する関数 |
| cp_time.py | 役割: 保存・読み込み時刻をISO形式＋単調時計で記録し、経過秒を計算する小さなユーティリティ。 |
| create_data_dir.py | （説明なし） |
| create_labels.py | 境界ケース差分データに対する正解ラベルを生成して labels.json に書き出すスクリプト |
| create_log.sh | 失敗ログ用ディレクトリの作成（存在しない場合のみ） |
| created.txt | （説明なし） |
| criteria_outline.md | 評価基準書アウトライン |
| csv_analysis_memo.txt | （説明なし） |
| csv_edge_case_generator.py | CSV edge case generator for column sum validation testing (empty cells, non-numeric, extreme numbers |
| csv_fail_memo.txt | （説明なし） |
| csv_learn.py | CSVデータ型判定と数値変換の学習用コード |
| csv_numeric_convert.py | CSV 1 行の辞書から指定項目を数値に変換し、変換できない値は None にする。 |
| csv_sum.py | CSVファイルの各列を合計する関数（ファイルパスまたはファイルライクオブジェクトを受け取る） |
| csv_sum_edgecases.md | CSV項目合計のエッジケース学習メモ |
| csv_sum_func.py | csv_sum_func.py |
| csv_sum_memo.md | CSV 項目合計 復習メモ |
| csv_sum_notes.md | CSV項目合計の練習メモ |
| csv_sum_practice.py | CSV format string split by column and sum each column |
| csv_sum_util.py | CSV column sum utility. |
| csv_sum_validator.py | CSV列合計検証ユーティリティ: 指定列の合計を計算し目標値と一致するか判定 |
| csv_to_intlist.py | CSV形式の文字列を整数のリストに変換するモジュール |
| csv_utils.py | 役割: CSV の安全な読み込みと列の型変換を行う汎用ユーティリティ |
| daily_cycle.py | 住人の一日を過ごす日次サイクル。状態を見て行動を選び、結果を次の日に反映する。 |
| daily_first_pass.md | （説明なし） |
| daily_pass_rate.md | （説明なし） |
| daily_pass_rate.py | 役割: failure_event_format.md に沿った failures.jsonl 風記録から、日付ごとの タスク数・1回目合格数・合格率を集計して daily_pass_rate.md  |
| daily_record.json | （説明なし） |
| daily_token_log.py | 実行ごとのトークン使用量と日時を token_log.csv に追記する。 |
| danger_patterns.py | 危険変更パターン検出モジュール。差分行に危険なコードが含まれるかを正規表現で検出する。 |
| dash_summary.py | 役割: エラー集計JSONから総エラー数や直近の発生傾向をワンライナーで取得する集計関数 get_error_summary() を提供するモジュール |
| dashboard.py | ダッシュボードアプリ本体: /health と / が応答する最小 HTTP サーバー |
| dashboard_aggregate.py | ダッシュボード エラー集計モジュール |
| dashboard_aggregation.json | （説明なし） |
| dashboard_aggregator.py | 役割: エラーログ(JSONL)と集計JSONを読み込み、種類ごとの発生回数と傾向を集計してダッシュボード用のデータを作る |
| dashboard_app.py | 役割: ダッシュボードメインアプリ。集計モジュール(dashboard/aggregate.py)とルーティング(dashboard_routing.py)を統合し、Flaskアプリとして起動する。 |
| dashboard_error_aggregator.py | 役割: ダッシュボード用エラー集計モジュール。type/count 形式のエントリリストを集計し、エラー種別の出現頻度（件数）を算出する。 |
| dashboard_routing.py | ダッシュボード Flask アプリのルーティング設定モジュール（/health を定義） |
| data.csv | （説明なし） |
| data.json | （説明なし） |
| data_analysis_methods.md | データ分析手法のレビュー |
| data_cleaning_script.py | データ収集時に発生する不整合（欠損・重複・型不整合・空白・外れ値）を修正し、データ品質を向上させるデータ整形スクリプト |
| data_collection_pipeline.py | 役割: 生データの取得・整形・集計をまとめるデータ収集パイプラインエントリポイント |
| data_collection_plan.md | データ収集プロセスの概要（data_collection_plan.md） |
| data_io_points.md | データの入出力点 |
| data_validation_patterns.md | Python による堅牢なデータ検証パターン（DATA 作業向け） |
| date_regex_practice.py | 役割: 日付形式(YYYY-MM-DD / MM/DD / YYYYMMDD)を正規表現 3 パターンでマッチし、年月日をグループ抽出する練習スクリプト。 |
| day_definition.md | （説明なし） |
| day_log.json | （説明なし） |
| debug.sh | （説明なし） |
| decide_action.py | 住人の行動ルール表から次の行動を返す decide_action(resident, tick) を提供する |
| dedup_log_util.py | 役割: 自己診断ログから重複行を除去し、ログサイズを削減するユーティリティ（既存版を堅牢化） |
| dedupe_log.py | Utility to remove duplicate lines from logs while preserving order. |
| demo.py | demo.py: デモ起動ファイル |
| demo_backup.sh | demo_backup.sh: 保存→バックアップ→一覧→復元→一致確認の一連の流れを一時作業フォルダ内で例示する |
| demo_battery_check.py | 役割: ai.battery_check_refactor.is_battery_safe の使い方を CLI で確認するデモスクリプト |
| demo_replace.py | 正規表現置換の実践課題：日付フォーマット変換 / URLパラメータ抽出 / CSVクオート除去 |
| description_check.py | 役割: 説明文の欄抜け確認器（ひな形の必須見出しが全て含まれるかを検査し、抜けている見出しの一覧を返す） |
| design_doc_draft1.md | 再帰的自己改善（RSI）デザインドキュメント草案 #1 |
| detect_compressed.py | 圧縮済みファイル検出スクリプト：作業場所内の *_compressed.py を走査してパス一覧を出力する。 |
| detect_repeat.py | 同じ出力の繰り返しを検出するスクリプト |
| diag_log.py | 自己診断ログを stdout と diag.log に追記する最小モジュール |
| diag_report.txt | （説明なし） |
| diag_test.sh | 自己診断ログ出力プロトタイプの検証スクリプト |
| diagnose.py | 役割: 内省・失敗ログから共通パターンを自動抽出し、改善ヒントとなる行をマークアップする診断スクリプト（試作） |
| diagnosis_log.txt | （説明なし） |
| diagnosis_metrics.json | （説明なし） |
| diagnosis_report.json | （説明なし） |
| diff_normalize.py | 差分テキスト正規化ヘルパー: diff ヘッダ除去・行末空白除去・空行圧縮を行い、判定対象行リストを返す。 |
| diff_size_guard.py | 差分サイズ上限ガード。 |
| diff_utils.py | self-diagnosis ログの差分を可視化し、変更行を抽出するユーティリティ. |
| difflib_learning.md | difflib 学習メモ |
| discover_frameworks.py | Role: search GitHub for top self-improvement and AutoML frameworks and save name/stars/language/lice |
| disk_space_check.py | ディスク容量チェックモジュール：空き容量を取得し、必要容量未満なら例外を送出 |
| display_state.py | （説明なし） |
| dns_fallback.py | DNS解決のフォールバックラッパー。 |
| docs_note_01.md | 役割: AI 作業の安全な差分試行で使う使い方の覚え書き（本体コードに触れない新規文書ファイル） |
| dummy.txt | （説明なし） |
| dummy_file | （説明なし） |
| dummy_test | （説明なし） |
| dummy_test2 | （説明なし） |
| dummy_verify | （説明なし） |
| dummy_verify.sha256 | （説明なし） |
| dupes.txt | （説明なし） |
| duplicate_log.txt | （説明なし） |
| duplicate_log.txt.dedup | （説明なし） |
| edge.csv | （説明なし） |
| edge_case.csv | エッジケース用CSV: 空行・非数値・混合列を含む |
| edge_cases.txt | バッテリー状態判定関数のエッジケースリスト |
| env_check.py | Python 環境チェッカー: バージョンが 3.9 以上かを表示し、主要な依存ライブラリの有無も確認する |
| env_check.txt | （説明なし） |
| env_report.txt | （説明なし） |
| env_setup.py | env_setup.py: テスト時のインポート・パス・モック設定を一元化して再エクスポートする共通モジュール |
| env_triggers.py | 環境（時刻・天候）からきっかけを抽出するモジュール |
| error_aggregator.py | error_aggregator: errors_summary.json を読み込み、エラー種別ごとの発生回数を集計するモジュール |
| error_analysis_summary.txt | エラー分析サマリ（整理済みテキスト） |
| error_analysis_template.md | エラー分析用の空テンプレートファイル |
| error_candidates.txt | （説明なし） |
| error_category_report.txt | （説明なし） |
| error_classifier.py | エラーメッセージを受け取り、ネットワーク切断かモデル応答エラーかを判定するモジュール。 |
| error_collect.py | 作業中のエラーを自動で記録するスクリプト |
| error_detector_log_format.md | （説明なし） |
| error_list.sh | エラーログ候補ファイルを列挙する（logs フォルダの .log/.txt ファイル） |
| error_logger.py | エラーログ整形保存モジュール：Python logging で時刻/種別/メッセージ付きログを logs/error_logs.txt に保存 |
| error_notes.txt | （説明なし） |
| error_pattern_extractor.py | error_pattern_extractor.py |
| error_pattern_learner.py | 役割: テスト失敗出力の一覧から繰り返し現れるエラーパターンを学習し、将来参照用に patterns.txt へ書き出す |
| error_recovery_config.json | （説明なし） |
| error_simulation_results.json | （説明なし） |
| error_simulator.py | エラーテストシミュレータ: 故意に例外を投げて回復フローを確認し、エラーログとリトライ動作を可視化する |
| error_store.py | 解析されたエラーパターンをJSONファイルへ安全に保存・読み込みするストアモジュール |
| error_summary_template.md | エラーサマリテンプレート |
| error_trend.json | （説明なし） |
| error_type_mapping.json | （説明なし） |
| error_utils.py | エラーログからキーワードの出現回数を数えるユーティリティ（集計シートへの入力を自動化する）。 |
| error_wait_config.json | （説明なし） |
| eval_edge_cases.md | 数式評価エッジケース学習メモ |
| eval_expr.py | （説明なし） |
| eval_report.json | （説明なし） |
| evaluate_summary.py | 役割: 個別の評価結果JSONファイルを読み込み、平均スコアと採用率を標準出力へ集計表示する |
| evaluation_criteria.md | 評価基準書（Proposal Evaluation Criteria） |
| evaluation_failure_analysis.md | 評価 CLI 失敗原因整理メモ |
| evaluator.py | CODEタスクのログからstdoutを読み込み、末尾改行を1つ残してトリムしmetrics.jsonへ出力する。 |
| evaluator_skeleton.py | 役割: 提案評価ロジックのスケルトン（スコア算出関数と判定関数の2つ） |
| example_backup_flow.sh | example_backup_flow.sh: backup_state.py を使った「バックアップ作成 -> 復元 -> 復元検証」の使用例を順に実行する |
| exception_best_practices.md | 例外処理のベストプラクティスまとめ |
| exception_hierarchy.txt | Python標準例外クラスの継承関係調査メモ（構造図と説明） |
| exception_memo.md | Python 例外クラスの継承関係と捕捉推奨メモ |
| exception_summary.csv | （説明なし） |
| expected.json | （説明なし） |
| expected_edge.json | （説明なし） |
| export_improvements.py | export_improvements.py: JSON improvement records to CSV (title,start,end,result) with header |
| export_improvements_csv.py | export_improvements_csv.py: data/improvements.json を読み込み、タイトル同名の拡張子 csv ファイル（改善記録.csv）に title,start, |
| expr_notes.md | 式のトークン化と逆ポーランド記法への変換手順 |
| expr_tokenizer.py | 式をトークンに分解するモジュール |
| expression_eval.py | 役割: 数学式の文字列を安全に計算し、エッジケース（ゼロ除算・不正な式など）を ExpressionError にまとめて処理する。 |
| extract_context.py | エラーログから指定キーワード周辺のコンテキストを抽出するユーティリティ |
| extract_emails_practice.py | メールアドレス抽出の練習用モジュール: extract_emails(text) が正規表現でメールをリスト返す。 |
| extract_error_logs.py | 役割: logs/ フォルダ内の .log ファイルからエラーレベルを含むファイルを抽出し、パスとサイズを CSV に出力する |
| extract_errors.py | extract_errors: ログファイルからエラー時刻とメッセージを抽出しCSV出力する |
| extract_errors.sh | extract_errors: エラー発生時刻と内容をCSV形式で抽出するユーティリティ |
| extract_meta.py | extract_meta.py — Read a GitHub repo README (raw markdown text) and extract |
| extract_todos.py | 役割: ソースコードをスキャンし「# TODO:」を含む行を一覧表示し、抽出したTODOの数を表示する。 |
| fail_classify.py | 失敗記録をエラー種類ごとに分類し、件数を出力するスクリプト。 |
| fail_pattern_template.md | 失敗パターン記録テンプレート |
| fail_patterns.md | 失敗パターン4つ（原因と対策） |
| fail_record.json | （説明なし） |
| fail_tags.py | 門番の結果（辞書）や JSONL を失敗種別タグ（EXCEPTION/VERIFY/LOOP/PASS/OTHER）に自動分類する部品 |
| failed_log.csv | （説明なし） |
| failed_log.py | 定期評価の1回目不合格をCSVに記録する（難度・失敗理由付き） |
| failure-template.txt | （説明なし） |
| failure_analysis_report.md | 初回合格率低下因子の分析レポート |
| failure_categories.json | （説明なし） |
| failure_categorizer.py | 役割: unittest discovery(ファイル別実行)で失敗を取得し、import/error/assert/runtime に分類して categorization_log.txt に集計す |
| failure_cause_log.txt | （説明なし） |
| failure_causes_memo.md | 失敗作業の原因分析メモ |
| failure_event_format.md | 役割: failures.jsonl 風記録に書く項目と意味の定義（後続の分類・集計スクリプトが共通フォーマットで読めるようにする）。 |
| failure_format_sample.json | （説明なし） |
| failure_log.txt | （説明なし） |
| failure_log_classifier.py | 役割: 失敗ログファイルを読み込み、エラーの種類ごとに分類して集計結果を出力する |
| failure_memo.txt | （説明なし） |
| failure_pattern_summary.py | 役割: 失敗記録を失敗理由ごとに集計し、多い不合格を見える化する |
| failure_patterns.md | 失敗パターンと軽減策のメモ |
| failure_patterns_minimal.json | （説明なし） |
| failure_summary.txt | 失敗作業の自動要約（作成日: 2026-12-28 JST） |
| failure_type_table.py | 失敗記録から失敗種類ごとの件数表を Markdown で出力する |
| feedback_report.py | 役割: パターン抽出結果・傾向判定結果・提案ルール表を読み込み、頻出パターンと増加傾向・対策提案をまとめたMarkdownレポートを書き出すモジュール |
| final_attempt.txt | （説明なし） |
| final_check.md | 最終チェックリストの実再実行結果（中期目標：ログ安全読み取りと要約抽出の基盤完成） |
| final_selection.md | Final selection |
| find_unused_imports.py | find_unused_imports.py - Python ファイル内の未使用 import を ast で検出し、未使用リストを出力するスクリプト |
| first_attempt.py | 初回だけを数える道具: 記録リストから作業ごとの初回行のみを抽出する |
| first_pass_baseline.md | 1回目合格率ベースライン |
| fixtures_gen.py | Self-fixture generator: auto-generates basic unittest.TestCase fixture methods from function signatu |
| flow_manual.md | 役割: 作業の流れを定めた手順書の骨組み |
| flow_overview.md | 役割: 改善差分が出てから利用者が取り込むまでの流れ全体の概要メモ（初めて読む人向けの全体像） |
| flow_trial_01_log.md | 役割: ひな形作成から点検器の判定までを1回通した試験（flow_trial_01）の記録と課題整理 |
| flow_trial_01_result.md | 役割: 試験用差分（docs_note_01.md 新規追加）への点検器適用結果の記録 |
| framework_tags.txt | GitHub topic tag counts for self-improvement / recursive-AI / framework categorization |
| frameworks_catalog.md | Self-Improvement Framework Catalog (Python) |
| frameworks_discovery.csv | （説明なし） |
| frameworksafety.md | （説明なし） |
| free_space.py | バックアップ保存先の空き容量を shutil.disk_usage で確認する道具。 |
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
| gen_test_data.py | ランダムな関係値データを JSON 形式で生成するテスト用スクリプト |
| generate_agents.py | 役割: 3件のサンプルエージェント（id, name, x, y）を含むJSON配列を agents.json に書き出す生成スクリプト |
| generate_backup_name.py | 役割: ベースファイル名を受け取り、タイムスタンプ付きの一意なバックアップファイル名を返す |
| generate_dummy_agents.py | 3人分の簡易residentダミーデータをagents_dummy.jsonに生成するスクリプト |
| generate_git_failure_report.py | Git作業失敗レポート生成スクリプト。 |
| generate_test_agents.py | 役割: テスト用の住人データ3名分を agents_test.json に書き出す生成スクリプト |
| generate_verify.py | generate_verify.py: read a test-item JSON and write a verification script skeleton (.py). |
| generate_weekly_summary.py | 役割: カテゴリ別に分類されたログディレクトリを読み込み、各カテゴリの件数とキーワード出現回数を集計して summary_weekly.csv を生成する |

先頭に説明の無いファイルが 159 件あります（役割が分からないもの）。
