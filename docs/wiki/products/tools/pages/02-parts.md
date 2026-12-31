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

#### ai
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| check_test_imports.py | check_test_imports.py: tests/test_*.py を compileall し、ast で抽出した import 文を ai/stubs込みで試行して PASS/TOTAL |
| data_input_validator.py | DATAタスク入力スキーマ事前検証 |
| diff_size.py | diff_size.py: PRのunified diffから追加・削除・合計変更行数を数える計測ユーティリティ（門番のdiffサイズ上限チェック用） |
| model_fallback_order.json | （説明なし） |
| profit_schedule_ref.py | 役割: 利益最大化スケジューリング（0-1 ナップサック型 DP）の参照実装 |
| safety_engine.py | 役割: 安全ルールを読み込み diff の安全判定を行い、判定理由をログへ残す |
| scan_test_imports.py | scan_test_imports.py: tests/test_*.py の import を ast.parse で走査し、解決できないモジュールの JSON (missing_modules)  |
| token_budget_report.py | トークン消費をタスク種別(CODE/DATA/GIT/RESEARCH)別に集計し1行ずつ出力するスクリプト（集計 report と1行追記 append_1line の2関数） |
| triage_firstpass.py | 役割: selfcheck-data-20261231 JSON を読み、初回不合格の作業を「失敗種別 × 対象サイズ」の 2 軸で分類し、小さくすべき閾値を ai/triage_firstpass_ |
| triage_firstpass_report.json | （説明なし） |
| turn_budget.py | ターン内のツール呼び出し件数をカウントし、上限の70%超過をwarn_overspending()で検知する簡易トラッカー |
| utils.py | 役割: self/ai/utils.py の再エクスポート（実体は self/ai/utils.py にある） |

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

#### data_practice
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| practice1_json_path.py | 役目: 二層JSONから指定パス("outer"."inner")の値を安全に抜き出す |
| practice2_csv_sum.py | 役目: CSV3行から条件に一致する行の amount 合計を出す |
| practice3_flatten.py | 役目: null・型違い・欠損が混ざったJSON配列を安全に平らにする |
| test_practice.py | 役目: data_practice の練習3問の unittest（各2ケース、計6テスト） |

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

#### helpers
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| file_existence.py | file_existence.py: helpers パッケージのファイル存在系ユーティリティ（存在確認の実体化） |
| file_existence_helper.py | file_existence_helper.py: ファイル存在確認を安全に行うヘルパー |
| missing_file_exception.py | missing_file_exception.py: ファイル不存在を示す例外 MissingFileException の定義 |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_logger.log | （説明なし） |

#### samples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| validation_items.json | （説明なし） |

#### scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| syntax_gate.py | syntax gate: check all .py files for valid Python syntax |

#### selfcheck_data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample_week.json | （説明なし） |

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
| sample_trace.txt | （説明なし） |
| test_case_converter.py | case_converter.py の snake_to_camel / camel_to_snake の通常ケースを検証する単体テスト |
| test_gate_timeout.py | gate_timeout.run_with_timeout の即時完了・遅延関数・例外の3ケースを検証する単体テスト |
| test_gatekeeper_ci_parser.py | gatekeeper_ci_parser のテスト |
| test_gatekeeper_integration.py | 門番判定プロセス全体の流れ（設定読み込み・パッチ解析・安全要件チェック・スコアチェック・レポート生成）をシミュレーションする統合テストスクリプト |
| test_gatekeeper_reporter.py | 門番判定結果レポート生成モジュールのテスト |
| test_loop_history.py | Tests for loop_history: normal, loop detection, no detection. |
| test_output_loop_boundary.py | 役割: 出力ループ hard-cap 24000 トークンの直前・到達・超過の3境界テスト（中断メッセージとログ行を assert）。 |
| test_patch_parser.py | （説明なし） |
| test_patch_pipeline_smoke.py | 役割: 自己修正パイプライン（文脈抽出→unified diff→バグ報告検証→PR本文レンダリング）を順に実行する最小スモークテスト（題材: case_converter の連続アンダースコア bu |
| test_repetition_detector.py | repetition_detector の単体テスト（繰り返しあり True・通常 False） |
| test_security_rules.py | self/security_rules.py の単体テスト |
| test_validate_proposal.py | 役割: self/validate_proposal.py の 3 門（合格・行数超過・安全ファイル）を検証する unittest |
| test_verify_cmd_lint.py | 役割: self/tools/verify_cmd_lint.py の lint_commands の正常・異常ケーステスト。 |
| timeout_config.json | （説明なし） |
| timeout_runner.py | 回帰テスト実行器: tests/timeout_config.json を読み込み、個別テストを per_test_seconds で強制終了する |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| broken_util.py | 自己修正パイプラインのfixtureとして、既知のoff-by-oneバグ（最後の要素を足し忘れる）を含む小規模ファイル |
| loop_sample.txt | （説明なし） |
| regression_base.py | 回帰テスト基盤用：既知の正しい入力と期待出力を固定したベースデータ（3組） |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| central_logger.py | Central logger that writes timestamped messages to a unified log file |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| review.md | （説明なし） |
| .gitignore | （説明なし） |
| a.py | 役割: パッチ提案の対象ファイル（self/tools/patch_proposal.py の PR 草稿のサンプル対象） |
| apply_timeout_check_blocker.md | 自動適用タイムアウトハンドラ：完了条件コマンドのブロッカー記録 |
| case_converter.py | snake_case と camelCase の相互変換を行う公開関数（snake_to_camel / camel_to_snake） |
| check_paths.py | 検証チェックのパス引数（/com.android/... 等の絶対パス）をカレントディレクトリ基準の相対パスに正規化し、存在を確認するユーティリティ |
| data_patterns.json | （説明なし） |
| gate_log.py | 役割: ゲートテスト結果の JSONL 追記・読み込み |
| gate_timeout.py | 門番テストのタイムアウト部品: 関数を子スレッドで制限時間付き実行し (ok, elapsed, timed_out) を返す |
| gatekeeper_loader.py | ルート直下からの import 用シム: 実体は self/gatekeeper_loader.py |
| gatekeeper_reporter.py | 門番判定結果のレポート生成モジュール（ルートフォロキシ） |
| git_wrapper.sh | git_wrapper.sh: git add → 固定メッセージの commit → push を行い、成功時に "git operations successful" を出力するラッパ（add/c |
| loop_predictor.py | 役割: self/loop_predictor.py をワークスペースルートから import 可能にする shim |
| midrun_check_analyzer.py | ルートからの import 用プロキシ: 実体は self/midrun_check_analyzer.py を読み込んで再エクスポート |
| outloop_flag.py | 役割: 直近200トークンから「出力ループ高頻度パターン3種」の兆候を0/1で判定する実行中フラグ（カタログ: self/docs/autonomy/output_loop_patterns.md）。 |
| plan_conflict.py | 並行タスク間のファイル重複（衝突）を機械判定するスクリプト |
| reopen_fail_patterns.md | 再開失敗（自動再開の停止）パターン整理メモ |
| security_rules.py | パッチ内に含まれてはならない危険なシステム操作や不正な構文のパターンを検出するモジュール |
| selfcheck_report.py | 役割: 直近30件のタスク記録JSON（route/task_type/first_pass/knowledge）を読み、経路×タスク種別の初回合格件数をMarkdown表でstdoutに出す（対照群 |
| task_log.json | （説明なし） |
| token_budget_estimator.py | 役割: 作業先頭から「token_budget_estimator」を読みやすくするリエクスポート用しむ（実体は self/token_budget_estimator.py）。 |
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

先頭に説明の無いファイルが 19 件あります（役割が分からないもの）。
