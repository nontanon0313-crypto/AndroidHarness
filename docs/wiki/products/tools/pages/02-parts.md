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

#### .fail_logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| 20270102_203555_631022_bash_-c_exit_1.log | （説明なし） |
| test.log | （説明なし） |

#### .github/workflows
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_merge.yml | 自動マージワークフロー：safety_check を通した場合のみ自動マージする |
| auto_revert.yml | 自動リバートワークフロー：マージ後の性能劣化を検出し、自動でリバートPRを作成する |
| auto_verify_pr.yml | （説明なし） |
| ci-auto-merge.yml | Auto-merge workflow: PRマージ後に hooks/post-merge を実行し、PRをクローズする |
| ci.yml | （説明なし） |
| merge-gate-draft.yml | merge-gate-draft.yml — PullRequestごとのマージ判定（check_ci_gate.py）を「判定だけ」実行し、 |
| safety_check.yml | 安全チェックワークフロー：PR の diff に対して scripts/safety_check.py を実行し、危険パターン検出時にジョブを失敗させる |
| self_improve.yml | 自己修正PR（propose_self_patch 経由）のCIゲート：テスト・劣化チェックを自動実行し、合格時のみ自動マージする |

#### analysis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| failure_classifier.py | 失敗ログやステータスコードを解析し、定型的なエラーに分類するモジュール |

#### autoheal
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 点検失敗からの復旧判断に関する既存判定モジュール群。 |
| check_mismatch.py | autoheal/check_mismatch.py - 点検の期待値と実際の出力を比べ、不一致を分類する |
| checkfail_log.py | 点検失敗ログ1行を {'ts','job','reason','detail'} 辞書にするパーサ。 |
| recovery_log.py | 復旧判断の記録（追記）と読み出しモジュール。1行1判定で追記し、絞り出し可能。 |
| recovery_policy.py | 点検失敗の理由ごとの復旧方針（再試行/報告停止）と休止秒を返す表と判定API。 |
| retry_budget.py | 自動再開の暴走を防ぐための再試行予算管理クラス |
| retry_once.py | 点検で止まった作業を1回だけ休止して再開する実行器。 |
| transient_judge.py | 失敗メッセージがその場限りの一時障害かを示す判定モジュール。 |

#### check_ci_gate/yaml
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| merge_gate_config.yaml | merge_gate_config.yaml — マージゲート（CI合并判定）用設定ファイル |

#### data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| gate_decision_histories.jsonl | （説明なし） |
| gate_history_sample.json | （説明なし） |
| pr_metrics.log | （説明なし） |
| pr_records.jsonl | （説明なし） |
| safe_fix_stats.csv | （説明なし） |

#### docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| e2e_checklist.md | （説明なし） |
| failure_classification_criteria.md | 役割: 失敗パターン分類の主要基準をリサーチ結果から整理したリファレンス文書 |
| gate_integration_notes.md | 既存CI判定モジュールとの接続点調査メモ |
| gh_cli_investigation.md | GitHub CLI (gh) を使った PR 作成フローの調査 |
| gh_command_research.md | GitHub CLI (gh) による PR 作成の調査メモ |
| gh_pr_flow.md | GitHub CLI (gh) による PR 作成フロー調査 |
| integration_design.md | Role: Integration design summary for AndroidHarness - self/ and scripts/ components and gaps |
| reject_reasons_confirm.md | 拒否理由テスト統合実行の確認メモ |
| reject_reasons_facts.md | 拒否理由コード表の前提調査メモ |
| safety_check.md | 安全チェック (safety_check) ガイド |
| safety_check_usage.md | 安全チェックの利用ドキュメント |
| safety_ci_checklist.md | GitHub Actions 安全チェックジョブ必須化チェックリスト |
| safety_edge_cases.md | 安全チェックのエッジケース調査 |
| safety_pattern_schema.md | 安全チェック用パターン定義スキーマ |
| safety_patterns.md | 危険パターンリスト（safety_check.py の仕様） |
| self_read_spec.md | self/ 読み取り仕様メモ |
| weekly_aggregate_sample.md | weekly 週次集計ドライラン結果記録（ダミーデータ） |

#### executor
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| analyze_failure.py | 役割: 失敗した自己修正PRの失敗ログから失敗原因パターンを抽出し、再試行戦略の分岐材料を提供する解析ユーティリティ。 |
| body_test.txt | （説明なし） |
| check_ci_gate.py | check_ci_gate.py（executor版）: 自己修正PRの自動マージ可否を判定する門番。 |
| pr_self_patch.py | 役割: 自己修正PR提出機能のプロトタイプテスト |

#### executor:/tasks/goal-rsi/self
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_merge_config.yaml | 役割: 自動マージの動作を制御し、マージ条件と安全チェックを設定する |

#### executor:/tasks/goal-rsi/self/harness
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| retry_manager.py | 役割: 点検失敗時に自動で再挑戦するかどうかを機械的に判断し、再開する |

#### failure_logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| stats.py | 失敗履歴の統計集計ロジック |

#### fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: fixtures パッケージ（サンプル修正案の所在） |
| bad_fix.py | 役割: 悪いサンプル修正案（意図的なエラーを持つ関数） |
| demo_patch.py | 役割: 統合ドライバ用の最小サンプル提案（構文正常・副作用なしの小さなパッチ） |
| fail_broken_proposal.json | （説明なし） |
| fail_broken_proposal.py | 役割: 検証失敗を再現する壊れたサンプル修正案（不正な修正対象パスと欠けた必須項目を含む） |
| good_fix.py | 役割: 良いサンプル修正案（構文が正しく動作する関数） |
| known_broken_cases.json | （説明なし） |
| sample_diff_danger.txt | （説明なし） |
| sample_diff_safe.txt | （説明なし） |
| sample_diff_unsafe.txt | （説明なし） |

#### fixtures/pr_samples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| gate_rules.json | （説明なし） |
| index.json | （説明なし） |
| low_score.json | （説明なし） |
| missing_info.json | （説明なし） |
| missing_info_no_title.json | （説明なし） |
| over_usage.json | （説明なし） |
| pass_basic.json | （説明なし） |
| pass_large_but_clean.json | （説明なし） |

#### gate
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ci_input.py | CI実行結果（成功・失敗・未完了の件数）をマージ可否判定に渡せる形へ正規化する取込モジュール |
| history_stats.py | 役割: 判定記録（1行1件のJSONL）を読み、見送り理由ごとの件数と割合を表で出す |

#### hooks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| post-merge | （説明なし） |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| abort_reason.json | （説明なし） |
| ci_result.json | （説明なし） |
| gate_log.jsonl | （説明なし） |
| output_loop_aborted.log | （説明なし） |
| verification.log | （説明なし） |
| weekly_log.jsonl | （説明なし） |

#### metrics
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| history.csv | （説明なし） |
| latest.csv | （説明なし） |

#### notes
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| midrun_log_sources.md | 点検失敗ログの在り処と形式の調査メモ |

#### output
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| debug_report.json | （説明なし） |
| monitor_tracker.json | （説明なし） |

#### prompts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| history_injector.py | 過去の失敗履歴をモデルのプロンプトに注入する機能 |

#### research
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| verification_fail_patterns.txt | 検証失敗パターンと記述不備の分類レポート |
| workmanager_test_log.txt | （説明なし） |

#### research/failure-classification-criteria
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sources.md | 出典（failure-classification-criteria） |

#### research/workmanager_test
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| generate_log.py | WorkManager 15分周期実行ログ生成スクリプト |
| report.md | Android WorkManager 15分周期実行検証ログ |
| run.sh | WorkManager 15分周期実行ログ生成スクリプト |
| script.kt | WorkManager 15分周期実行ログ |
| sources.md | 出典（workmanager_test） |

#### safety_check
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | safety_check パッケージ. |
| parse_diff.py | diffテキスト解析モジュール: 変更されたファイルとハンク情報を構造化して返す. |
| safety_check_cli.py | CLIツール: diffが危険パターンを含むか判定する。 |
| safety_check_config.yaml | safety_check/safety_check_config.yaml |

#### safety_check/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| test_safety_check_cli.py | safety_check_cli.py の動作を検証するテスト（subprocess でCLIを呼び出す）. |

#### safety_check/tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| dangerous_sample.diff | （説明なし） |
| safe_sample.diff | （説明なし） |

#### safety_check_test_data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample_danger.diff | （説明なし） |
| sample_safe.diff | （説明なし） |

#### sample_logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| midrun_sample.log | （説明なし） |

#### scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_approve.py | PR auto-approval script: approves PRs under a size threshold. |
| auto_generate_patterns.py | 役割: dangerous pattern CSV を読み取って safety_check が消費できる JSON (regex -> description) に変換する小ユーティリティ |
| auto_merge_small.py | 役割: GITHUB_EVENT_PATHからPR修正行数を読み、200行以下ならAUTO_MERGE: yes、超過すればAUTO_MERGE: noを出力する |
| auto_test_log.jsonl | （説明なし） |
| auto_test_proposer.py | auto_test_proposer.py |
| check_auto_gate.py | 役割: 安全チェック関連の中間成果物（schema・統合スクリプト・網羅テスト・一致確認）が揃っているか 1 コマンドで確認する自動門番 |
| check_ci_workflow_step.py | Role: CIワークフロー(.github/workflows/ci.yml)に安全チェックステップが含まれ、必須チェックとして機能する構成かを検査する検証スクリプト |
| check_paths_summary.py | check_paths summary: scans check-paths log files and counts "check_paths failed" occurrences per fil |
| config_loader.py | config.json ローダー: 必須キーと型を検証して設定辞書を返す。 |
| diff_lines.py | git diff 等の unified diff 文字列から、ファイルヘッダを除いた +/- 行数を数える。 |
| failure_pattern.py | Detect failure patterns from log messages and return classification names |
| gh_api_utils.py | GitHub API を標準ライブラリ urllib のみで呼び出し、指定ブランチから新しいプルリクエストを作成するユーティリティ。 |
| integration_driver.py | 役割: 提案パッチのパスを受け取り構文確認＋許可制限＋検証コマンドを subprocess で流して PASS/FAIL を表示し、FAIL 時は拒否理由を data/pr_metrics.log に |
| log_parser.py | 誤適用ログのデータ構造特定・解析スクリプト |
| log_reject_reason.py | 役割: 検証が拒否した提案について理由コード＋提案ID＋日時を data/reject_reasons.jsonl に1行追記するCLI。 |
| output_loop_analysis.py | 役割: output_loop_aborted 発生ログから平均トークン数と繰り返しパターン統計を抽出し loop_analysis_report.txt を生成する |
| pr_body.py | PR タイトル・本文を差分ファイル一覧と行数から生成する純粋関数ユーティリティ。 |
| pr_decision.py | 差分行数と config の閾値から PR 作成可否を判定するロジック。 |
| pr_metrics_log.py | 修正PR記録ログスクリプト: data/pr_metrics.log に1行追記する |
| pr_notify.py | PR作成後の Webhook 通知送信スクリプト |
| propose_self_patch.py | self/ 提案メインスクリプト: 差分を検出し、10行以下なら gh pr create でPRを作成しWebhook通知を送る |
| run_safety_check_demo.py | 役割: safety_check モジュールを使ってサンプル diff を読み、危険パターン検出結果を人間向けに出力するデモスクリプト |
| run_safety_check_demo.sh | 安全チェック E2E デモ: サンプルdiffを安全チェックにかけて結果を表示する |
| safety_check.py | 安全チェックスクリプト: PR diff から危険パターンを正規表現で検出する最小CLI |
| safety_check_dryrun.py | 安全チェックのドライランCLI: diff を読み、危険パターンの検出結果と件数を表示するだけ（修正・コミットはしない） |
| safety_check_pattern_schema.json | （説明なし） |
| safety_summary.py | 役割: 安全チェックの出力テキストまたは diff ファイルから危険パターンの1行JSONサマリーを出力する（標準ライブラリのみ） |
| self_patch_gate.py | 役割: 差分テキストの行数判定し、10行以下なら自動PR作成可とみなす純粋関数 decide |
| self_path_check.py | diff 内パスが self/ 以外を指していないか検証する安全チェック（純粋関数）。 |
| stats_calculator.py | analysis_data.json の生成ヘルパーおよび経路別誤適用率の集計スクリプト |
| test_pattern_coverage.py | 危険パターン網羅テスト: danger_patterns.json に定義された各危険パターンが |
| token_trend.py | 役割: トークン使用量の推移を追跡し、 cumulative_token_usage.json に記録する |
| token_usage_logger.py | This script aggregates token usage from logs and outputs a CSV summary. |
| validate_pattern_schema.py | 役割: 危険パターン定義（CSV・JSON・JSONスキーマ）の整合性を検証する。 |
| validate_safety_check_config.py | Role: safety_check_config.yaml を検証し、問題あれば行番号付きでエラーを出し、無ければ「OK」を返す。 |

#### self_review
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: self_review パッケージの公開 API（ReviewResult など）を提供する |
| consistency.py | Patch structure checker: reject broken proposals early. |
| gate.py | self_review/gate.py: 自己修正提案のゲート — パッチ構造チェックと結果記録を束ね、検閲通過時のみ True を返す。 |
| pipeline_check.py | 検閲パイプライン疎通確認スクリプト: ダミー修正提案をゲートに通し、結果を記録ファイルに出力する。 |
| recorder.py | 検閲結果の記録：検閲結果を JSONL ログに追記する。 |
| review_log.jsonl | （説明なし） |
| schema.py | 役割: 自己修正提案の検閲結果（ReviewResult）を定義し、プログラムと JSON ログの両方から読める形にする |
| test_runner.py | self_review/test_runner.py: テスト実行ラッパ — subprocess でコマンド実行し終了コード 0 を bool で返す。 |

#### self_review/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample.patch | （説明なし） |

#### src/analyzer/data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample.log | （説明なし） |

#### src/analyzer/reports
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| summary.md | （説明なし） |

#### stats
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| output_loop_count.txt | （説明なし） |

#### tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| summarize_interruptions.py | 標準ライブラリのみで中断イベントを原因別に集計しJSON出力するスクリプト |

#### test_logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| weekly_usage.log | （説明なし） |

#### tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| mock_fail_runner.py | 意図的な失敗や成功をシミュレートするテスト用ヘルパーランナー |
| mock_failure_logs.json | （説明なし） |
| mock_failure_logs_generator.py | 分類済みログの単体テスト用モックデータ生成スクリプト |
| sample.diff | （説明なし） |
| test_abort_persistence.py | 中断理由の永続化テスト |
| test_auto_approve.py | Unit tests for the PR auto-approval script. |
| test_auto_merge_env.py | 役割: 自動マージロジック検証用のテストリポジトリとダミー環境を構築するスクリプト。 |
| test_auto_merge_small.py | 役割: auto_merge_small.py のユニットテスト。 |
| test_check_mismatch.py | tests/test_check_mismatch.py - autoheal/check_mismatch.py の unittest |
| test_check_paths.py | tests/test_check_paths.py: path_resolve.py の resolve_check_path 関数の単体テスト |
| test_check_paths_summary.py | tests/test_check_paths_summary.py: check_paths_summary.py の単体テスト |
| test_checkfail_log.py | （説明なし） |
| test_ci_check.py | tests/test_ci_check.py — check_ci_gate.py のCI合格率自動判定ロジックのユニットテスト（合格・不合格のシナリオ） |
| test_ci_input.py | gate/ci_input.py（CI結果の取込と正規化）を unittest で確かめるテスト |
| test_ci_pass_score.py | ci_pass_score モジュールの unittest（合格率・閾値比較のテスト） |
| test_ci_result_loader.py | 役割: CI結果の読み込みと正規化（ci_result_loader.py）の正常系・bad入力を unittest で確かめるテスト。 |
| test_classification_accuracy.py | 失敗ログのカテゴリ分類精度向上テストコード |
| test_config_loader.py | utils/config_loader.py の load_config() を unittest で検証するテスト。 |
| test_config_reject.py | 安全チェック config の負例テスト。 |
| test_decision_schema.py | 役割: gate_decision.schema.json（新書式: decision/thresholds/input_versions/decided_at/tool 必須・warnings 任意 |
| test_diff_parser.py | scripts/safety_check.py の diff 解析ロジック（scan）を検証するユニットテスト |
| test_failure_categories.py | 失敗種別の定数モジュール（failure_categories）が主要な失敗種別を全て定義し、重複なく提供することを検証する単体テスト。 |
| test_failure_categorizer.py | キーワードベース分類関数（failure_categories.classify_failure）の単体テスト |
| test_failure_eval.py | 評価・スキーマ・正規化モジュールの単体テスト |
| test_failure_pattern.py | （説明なし） |
| test_failure_rules.py | failure_categories.json のスキーマと構造を検証するユニットテスト。 |
| test_gate_bounds.py | tests/test_gate_bounds.py — マージ可否閾値の判定関数（gate_rules / risk_gate / gate.rule_scoring）の境界値テスト |
| test_gate_history.py | gate_history.py（判定履歴の追記・読み込み・集計）の単体テスト |
| test_gate_reasons.py | 役割: gate_reasons.py の対応表の整合性（重複なし・空でない・必須理由が揃う）と未知 ID の失敗扱いを unittest で確かめる。 |
| test_gate_report.py | gate_report.py の追記・要約機能を検証する unittest |
| test_gate_rules.py | tests/test_gate_rules.py — gate_rules.evaluate_gates の境界値・異常入力テスト |
| test_guidance_provider.py | （説明なし） |
| test_merge_dryrun.py | 役割: merge_dryrun.py のドライラン計画（並び順・保留時の出力・JSON出力）を検査するunittest。 |
| test_monitor_aborted_output.py | Unit test for monitor_aborted_output script: verifies aborted events are captured. |
| test_parse.py | Unit tests for parse_verification_log |
| test_parse_diff.py | safety_check/parse_diff.py の parse_diff を検証するユニットテスト |
| test_pr_diff_stats.py | pr_diff_stats の unittest: 小さい差分・空入力・壊れた行の扱いを確かめる。 |
| test_pr_state_check.py | tests/test_pr_state_check.py: pr_state_check の状態ごとの自動マージ可否の unittest |
| test_recent_log_window.py | （説明なし） |
| test_recovery_blocklist.py | tests/test_recovery_blocklist.py - 復旧禁止理由の除外表と判定関数のユニットテスト |
| test_recovery_log.py | （説明なし） |
| test_recovery_policy.py | recovery_policy.decide の戻り値を確認する unittest。 |
| test_recovery_rules.py | 復旧判断ルールの自動テスト |
| test_recovery_switch.py | recovery_switch のスイッチ判定と既定値を確認する unittest。 |
| test_reject_reason_log.py | reject_reason_log.py が辞書1行を JSONL に追記することを確認するテスト。 |
| test_reject_reasons.py | 役割: reject_reasons.py の拒否理由コード表（CODES）がスキーマの許容値に含まれ、重複がなく、日本語説明文とコードが対応していることを検査する。 |
| test_report_dedup_key.py | report_dedup_key の決定性とまとめ判定の unittest。 |
| test_report_message.py | 止まった作業の報告文組み立て関数 build_report のユニットテスト |
| test_retry_budget.py | （説明なし） |
| test_retry_history_summary.py | retry_history_summary の単体テスト |
| test_retry_lock.py | （説明なし） |
| test_retry_once.py | retry_once の再開される場合・報告に回る場合の unittest。 |
| test_retry_utils.py | （説明なし） |
| test_safe_fix_unit.py | safe_fix_* モジュールの振る舞いを確認する単体テスト（subprocess は実際には spawn しない）。 |
| test_safety_check_basic.py | Unit test for the basic safety check: feeds a diff with a known dangerous pattern to safety_check an |
| test_safety_edge_cases.py | safety_check/parse_diff.py と scripts/safety_check.py のエッジケースを検証するユニットテスト |
| test_score_input.py | tests/test_score_input.py: score_input.py（問題集点数の読み込み）のテスト |
| test_self_patch_gate.py | 役割: scripts/self_patch_gate.py の decide 関数の単体テスト |
| test_self_repo_info.py | （説明なし） |
| test_self_review.py | 役割: self_review 中核 3 モジュール（consistency / schema / recorder）を検証する unittest |
| test_stop_recorder.py | stop_recorder.py がファイルを作成・追記できることを確認するテスト。 |
| test_stop_records.py | （説明なし） |
| test_summarize_loops.py | （説明なし） |
| test_token_trend.py | 役割: token_trend.py の record_usage が cumulative_token_usage.json に正しく反映するかを検証 |
| test_token_usage.py | 役割: token_usage.py（PRごとの実行記録からのトークン使用量抽出）のユニットテスト。 |
| test_transient_judge.py | （説明なし） |
| test_validate_auto_merge_config.py | validate_auto_merge_config.py の単体テスト。 |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| danger_diff.txt | 役割: safety_check.py の検知ロジック検証用「危険な差分」テスト用テキスト |
| gate_ci_samples.json | （説明なし） |
| safe_diff.txt | 役割: safety_check.py の検知ロジック検証用「安全な差分」テスト用テキスト |

#### tests/safety_samples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| infinite_loop_diff.diff | （説明なし） |
| privilege_escalation_diff.diff | （説明なし） |
| safe_diff.diff | （説明なし） |

#### tests/test_env
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ci_ci_failed.json | （説明なし） |
| ci_large_change.json | （説明なし） |
| ci_no_label.json | （説明なし） |
| ci_small_change.json | （説明なし） |
| event_ci_failed.json | （説明なし） |
| event_large_change.json | （説明なし） |
| event_no_label.json | （説明なし） |
| event_small_change.json | （説明なし） |

#### tests/test_env/repo
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| base.txt | （説明なし） |
| file_ci_failed.txt | （説明なし） |

#### tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| fail_stats.py | 検証失敗ログ（.fail_logs 等）を集計し、不合格理由・コマンド種類・連続回数ごとの件数を出力する。 |
| list_self.py | list_self.py - self/ 配下のファイル一覧を安全に一覧出力する |
| make_pr_samples.py | 判定動作確認用のPullRequest見本データを fixtures/pr_samples/ に生成する. |
| make_sample_logs.py | 点検失敗の見本ログ（時刻・作業名・止められた理由・補足）を決定的に生成する道具。 |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| auto_apply.py | 小規模パッチ(変更行数10行以下)を検知したら main ブランチへ git apply で自動適用するスクリプト。 |
| branch_lister.py | self/ リポジトリのブランチ一覧を標準出力するスクリプト。 |
| config_loader.py | （説明なし） |
| counter_storage.py | ファイルベースのカウンター管理クラス（セッションを跨いで再挑戦回数を保持） |
| generate_self_structure.py | self/ ディレクトリ構造を再帰探索し、テキストファイル self_structure.txt に書き出すスクリプト。 |
| list_self.py | self/ ディレクトリ内のファイル構造を確実にリストアップする検証用スクリプト。 |
| merge_logger.py | merge_logger - automatic merge failure notification & log output format |
| notifier.py | Slack/Discord 向け Webhook 通知用基盤 |
| path_resolver.py | パス解決ユーティリティ: 検証系コマンドのパスを正規化して解決する |
| safe_fix_gate.py | verify_proposal の結果を受けて承認/却下を機械的に判定する安全ゲート。 |
| safe_fix_record.py | 自動検証で判定した修正案を記録するためのスキーマと検証関数。 |
| safe_fix_run.py | 修正案を verify → gate → stats.append の順に実行する端到端スクリプト。 |
| safe_fix_stats.py | 自動承認/却下の件数ログを CSV に追記する記録スクリプト。 |
| safe_fix_verify.py | 修正案の既存テスト検証スクリプト。verify_proposal は修正案を受け取りテストコマンドを実行して合格/不合格を id とともに返す。 |
| save_verification_failure_log.py | 検証失敗時にコマンドとその出力を .fail_logs/ に保存するラッパー |

#### utils/logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| merge_failure_log.jsonl | （説明なし） |

#### weekly_report
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| report.html | （説明なし） |

#### work
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| midgoal_check_results.txt | （説明なし） |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| .done | （説明なし） |
| README.md | propose_self_patch |
| README_DEBUG_FOUNDATION.md | Debugging Foundation Setup |
| analysis_data.json | （説明なし） |
| analyze_failure.py | 役割: executor/analyze_failure.py の実体へ再エクスポートするシム（どの作業場所からでも import できるようにするため）。 |
| auto_merge_config.yaml | auto_merge_config.yaml: Configuration for auto_merge_small.py |
| auto_pr.py | 自動小規模直し提出機能のメインモジュール |
| benchmark_score.py | benchmark_score.py: 問題集点数JSONの読み込みと閾値判定ユーティリティ |
| calibrate_thresholds.py | calibrate_thresholds.py — 過去のPR判定記録を読み込み、通過/保留の閾値を変えたときの件数差を表にする較正スクリプト |
| categorize_failure.py | エラーテキストを分類カテゴリにマッチさせるキーワードベースの分類関数。 |
| categorizer.py | 抽出信号から失敗種別をキーワード判定する関数モジュール |
| check_decision_schema.py | 役割: gate_decision.schema.json を読み込み、マージ判定結果の必須項目・型・理由コードの検査行う。 |
| check_metrics_diff.py | マージ前後のメトリクス悪化検知関数 |
| check_paths_summary.json | （説明なし） |
| check_pr_size.py | PRの差分行数をカウントするユーティリティスクリプト |
| ci_pass_score.py | 直近 N 回の CI 実行記録から合格率を算出し、閾値と比較するモジュール |
| ci_pending.py | ci_pending.py: CI結果が揃うまでの保留判定モジュール（classify_statuses） |
| ci_result_loader.py | 役割: CI結果ファイル（合否・合格率・使用量）を読み込み、欠損項目や単位の違いを正規化して判定に渡せる形にする道具。 |
| ci_status_checker.py | 役割: CIステータスをチェックし、成功時 True を返す判定ロジック。 |
| classify_loop.py | 役割: 抽出された中断ログのテキストパターンに基づき、原因を自動で分類する。 |
| classify_test.py | 分類ルールに基づく失敗ログ突合の検証スクリプト。 |
| config.json | （説明なし） |
| config_validator.py | config_validator.py — マージゲート設定値の妥当性検査（validate_config: 問題あれば "キー名:理由" の一覧、正常なら ["OK"]） |
| danger_patterns.json | （説明なし） |
| debug_classification.md | （説明なし） |
| debug_cmd_output.py | 検証失敗時にコマンドの stdout/stderr を別ファイルへ保存するデバッグ補助スクリプト。 |
| debug_log_template.md | 役割: ハーネス失敗の記録テンプレート（エラー種別・タイムスタンプ・モジュール・メッセージをプレースホルダで記入する用） |
| debug_report_schema.json | （説明なし） |
| diagnostic_hints.py | 障害種別ごとに次に試すべき行動指針（ヒント）を提供するプロバイダモジュール |
| diagnostic_result.py | 診断結果を保持しJSONシリアライズをサポートするデータクラスを提供するモジュール |
| diff_detector.py | git diff を使って200行未満の変更を自動で検出し、対象ファイルのパスと変更行数を返すモジュール |
| diff_line_counter.py | 自動マージ用の安全チェック関数。git diff --stat で変更行数を集計し200行以下を判定する。 |
| diff_stats.json | （説明なし） |
| diff_summary.py | 役割: git diff の出力を解析して変更行数やファイルごとの統計を JSON 形式で出力する |
| driver_design.md | 提案検証ドライバ設計メモ |
| dryrun_plan.json | （説明なし） |
| dryrun_weekly_pipeline.py | 役割: 週次自動実行スケジューラのドライラン（模擬実行）スクリプト |
| dummy_failure.log | （説明なし） |
| e2e_trial.py | 役割: 統合E2E試作スクリプト。サンプル修正案フィクスチャを読み、提案→検証の流れを模拟し、ステージ別に PASS/FAIL を出力する（失敗してもクラッシュしない）。 |
| error_mapper.py | エラーメッセージを事前定義されたカテゴリに分類するモジュール |
| evaluate_classification.py | 分類結果の精度を評価するスクリプト |
| extract_failure_signals.py | 役割: 失敗ログ（テキスト）を読み、エラー種別・終了コード・キーメッセージ行を抽出して印字するスクリプト。 |
| extract_loop_keyword.py | 読み込んだログから output_loop_aborted に関連するエントリを安全にフィルタリングして件数を数えるモジュール |
| extract_signals.py | 役割: 失敗ログ（テキスト）からキーワード・失敗種別・終了コード・キー行を抽出して印字するスクリプト。 |
| extract_weekly_pr.py | 役割: 自動作成された自己修正PRから安全な自動ゲートを通過済みかつマージ可能なものを1件抽出してJSON形式で標準出力に表示する |
| fail_log.json | （説明なし） |
| failure_aggregator.py | 失敗ログをカテゴリ別に集計し、件数や発生頻度を管理するデータ構造と集計用関数を定義するモジュール。 |
| failure_categories.json | （説明なし） |
| failure_categories.py | 検証失敗の理由を「構文エラー」「実行時エラー」「テスト失敗」などに分類するための定数・辞書定義モジュール。 |
| failure_hint_map.py | 失敗種別に対応するプロンプト挿入用ヒントの定義 |
| failure_log_format.json | （説明なし） |
| failure_log_template.md | 役割: 失敗記録を書くための雛形ファイル（情報の抜けを防ぐための枠組み） |
| failure_loop_report.md | 自己修正失敗からの自動再挑戦閉ループ構築 完了確認レポート |
| failure_manager.py | FailureManager: manager for saving and loading failure records |
| failure_patterns.md | 役割: 失敗記録を分類するための基準メモ。種類別の見分け方と分類に使える項目をまとめ、後で自動分類に使えるようにする |
| failure_patterns_template.csv | （説明なし） |
| failure_reason_codes.py | 点検失敗理由の定義表。原因を分類し、再試行の可否を判定するために使用する。 |
| failure_record.py | 障害記録のデータモデル：障害発生時刻・種類・エラー詳細・修正案などを保持しJSONシリアライズするモジュール |
| failure_record_manager.py | 障害の発生日時・種別・内容・対応結果を保持するデータ構造および管理クラスを定義するモジュール。 |
| failure_rules.py | （説明なし） |
| failure_types.py | 障害発生時の自己診断・自動修復プロセスにおける障害種別の定義 |
| fetch_ci_status.py | fetch_ci_status.py: load_ci_status() を共通の入口としてCI結果を取得（--source file はパスのJSONを読む / --source mock は組み込 |
| file1.txt | （説明なし） |
| file2.txt | （説明なし） |
| gate_check.log | （説明なし） |
| gate_decision.schema.json | （説明なし） |
| gate_dryrun.py | 役割: 引数のJSON1件を読み、自動マージ判定（AUTO_MERGE / HOLD / BLOCK）と理由を出力するドライラン道具（書き込みなし） |
| gate_dryrun_sample.json | （説明なし） |
| gate_exit_codes.py | マージゲートの判定結果と終了コードの相互変換規約（実行スクリプト側はこの定数辞書を使う） |
| gate_history.py | gate_history.py — マージ判定結果を1行1件（JSON lines）で追記・読み込みし、直近N件の合格率と平均トークン数を数える |
| gate_input_fingerprint.py | 役割: マージ判定（gate）に使った入力テキスト/ファイルの64桁要約（SHA256）を作り、同じ入力だったかを後から比べられるようにする |
| gate_logger.py | gate_logger.py — ゲート判定結果を logs/gate_log.jsonl に JSON 行で追記するロガー |
| gate_logging.py | gate_logging.py - マージゲート共通ロガー: JSON を1行1件で追記する write_record と、壊れた行を無視して読み戻す load_records |
| gate_profiles.py | マージゲートの設定モード別プリセット: 慎重・標準・ゆるめの3段階の上限値の组を名前で取り出す |
| gate_reasons.py | 役割: 見送り理由を ID・説明・再検査までの待ち分数・深刻度の対応表として管理し、ID からの引き当てと未知 ID の扱いを提供する共通の土台。 |
| gate_replay_check.py | 判定の再現性を検証するツール |
| gate_report.py | マージ判定結果を1件1レコード(JSON Lines)で gate_reports.json に追記し、直近判定の要約を作るモジュール |
| gate_report_md.py | 役割: マージ判定の結果辞書（合否・根拠・数値）から、人が読む Markdown 要約を作る。 |
| gate_retry_schedule.py | 役割: 見送りPRの再評価スケジュール（待ち時間・再試行上限・人間への切り上げ）を決定論的に計算する。 |
| gate_rules.md | gate_rules.md — マージゲート判定ルール説明書 |
| gate_rules.py | マージ可否ゲートの閾値評価: CI合格率・問題集点数・トークン数の3条件を閾値辞書から評価する |
| gate_runbook.md | マージゲート運用手順メモ（gate_runbook） |
| gate_samples.py | マージゲート用のサンプルCI結果データ（tests/fixtures/gate_ci_samples.json）を読み込む共通入力モジュール |
| gate_test_run.txt | （説明なし） |
| generate_dummy_log.py | テスト用疑似失敗ログを生成するスクリプト |
| gh_wrapper.py | GitHub CLI (gh) command execution wrapper for PR creation |
| github_api_utils.py | GitHub API 連携ユーティリティ: トークン付きでPR作成リクエストを送信する最小限の関数群 |
| goal-rsi | （説明なし） |
| guidance_hints.json | （説明なし） |
| guidance_provider.py | 障害種別を受け取り対応するヒント文字列を返すモジュール |
| input_schema_version.py | マージゲート入力ペイロードの版番号を検証するモジュール |
| install_git_hook.py | 役割: PR作成時にauto_merge_small.pyを実行し、--merge-automaticフラグを付与するGitフックを登録する |
| integration_check.py | 役割: 失敗ログ雛形・分類関数・検証スクリプトの統合動作確認（サンプルログの分類が想定種別と一致することを確認する） |
| log_converter.py | 失敗ログを標準JSON形式に変換するスクリプト |
| logs_token_stats.py | Token usage statistics extractor from execution logs |
| loop_analysis.txt | （説明なし） |
| loop_analysis_report.txt | （説明なし） |
| map_error_category.py | parsed JSONからエラーをカテゴリに分類するモジュール |
| mapped.json | （説明なし） |
| max_retry.py | 復旧チャレンジの再試行回数上限管理 |
| merge.log | （説明なし） |
| merge_dryrun.py | 役割: 判定結果の辞書（判定・理由・PR番号）から、実行しないマージ予定コマンドのドライラン計画を組み立てて dryrun_plan.json に書き出す。 |
| merge_event_logger.py | merge event logger - records automatic merge trial results |
| merge_events.log | （説明なし） |
| merge_gate_presets.yaml | merge_gate_presets.yaml — マージゲート設定プリセット定義（緊急/開発/本番の3モード） |
| merge_logger.py | merge logger module |
| merge_reasons.py | 役割: マージ判定（止める／通す）の理由コードと一言メッセージを一箇所に定義し、検査と名前での引き当てを提供する。 |
| monitor_logs.py | Monitor logs directory and parse VERIFICATION_FAILED entries |
| normalize_failure_log.py | Normalize failure log message |
| notifier.py | Slack/Discord 向け Webhook 通知用基盤 |
| output_guard.py | 役割: output_loop_aborted を早めに止める応答出力の伸び量ガード（閾値 LIMIT 付き自己テスト付き） |
| output_loop_aborted_monitor.py | monitor_aborted_output: monitors a log file for output_loop_aborted events. |
| output_loop_detector.py | 役割: 出力ループ検知器（ワークスペース直下からのインポート用リダイレクター） |
| parse_loop_log.py | 出力ループ中断ログをパースして該当部分のリストを抽出するモジュール |
| parse_verification_log.py | Parse VERIFICATION_FAILED logs and output JSON |
| parsed.json | （説明なし） |
| parser_module.py | parser_module.py: VERIFICATION_FAILED ログやエラー出力から stderr やエラー詳細を抽出するモジュール |
| path_resolve.py | path_resolve.py: 検証コマンド内の相対パスを作業場所（cwd）基準で解決する最小関数 |
| post_resume_guard.py | 役割: 再開後に点検確認が再び失敗したときに再試行を止めて報告へ回すガード |
| pr_aging_checker.py | PR放置時間にもとづくマージ保留判定の解除可否を評価するモジュール |
| pr_diff_stats.py | PR差分テキストを解析し、変更規模の統計辞書と閾値判定結果を返すモジュール。 |
| pr_generator.py | 変更されたファイル名や差分の要約を元に、GitHubのプルリクエスト用タイトルと本文を自動生成するモジュール |
| pr_manager.py | PR管理および自動承認・作成を支援するスクリプト |
| pr_scope_guard.py | pr_scope_guard.py: 変更ファイルパス一覧を禁止ディレクトリ・秘密情報ファイル・許可リストで検査し不合格理由を返すモジュール |
| pr_selector.py | マージゲート対象PRの選定モジュール（標準ライブラリのみ・通信なし） |
| pr_size_parser.py | PRサイズ解析: パッチ形式の差分から加算・変更行数を集計し、200行以下か判定する |
| pr_staleness.py | PR放置時間にもとづく自動マージ可否の判定モジュール |
| pr_state_check.py | PRの状態（ドラフト・マージ競合・レビュー未完了）から自動マージ可否を判定するモジュール |
| preflight_check.py | preflight_check.py: マージゲート実行前の環境チェック（Pythonバージョンと必須ファイルの存在確認） |
| preset_loader.py | preset_loader.py — マージゲート設定プリセットの読込・切替モジュール（緊急/開発/本番） |
| prompt_compressor.py | prompt_compressor shim: workspace root から import できるように self/prompt_compressor.py へ転送 |
| proposal_schema.json | （説明なし） |
| proposal_schema.py | proposal_schema: validates proposed patch dictionaries with title, target_file, patch_summary, risk |
| propose-self-patch.txt | （説明なし） |
| recent_fails.log | （説明なし） |
| recent_log_window.py | 直近N時間の記録を切り出す窓関数。行頭の時刻を読み、基準時刻からN時間前の範囲の行だけを新しい順に返す。 |
| record_fail.py | 修正PRのビルドや検証に失敗した際の、失敗種別、対象ファイル、エラーハッシュ等をJSONファイルに記録・追記するスクリプト |
| recovery_audit_log.py | 復旧判断の監査記録を追記専用で保存するモジュール。重複キーによる二重追記を防ぐ。 |
| recovery_blocklist.py | recovery_blocklist.py - 自動復旧を禁止する停止理由の除外表と、理由文字列からの該当項目を返す判定関数。 |
| recovery_dryrun.py | recovery_dryrun.py - 開かないdry-run判定の試作：点検失敗1件についての判断・根拠のみを表示 |
| recovery_hook_notes_markers.md | recovery_hook_notes_markers.md — 自動承認を止める「止まり印」の出現箇所一覧（self/app/src/main/java 配下を narrow grep） |
| recovery_log.py | 復旧判断の記録（追記）と読み出しモジュール。1行1判定で追記し、絞り出し可能。 |
| recovery_preflight.py | recovery_preflight.py: 復旧再開の事前検査。作業場所の中だけを読み取り中心で確かめる。 |
| recovery_rules.py | 復旧判断の判定条件（ネットワークエラー・確認不一致・再試行回数等）を格納するルールのデータ構造。 |
| recovery_schema.py | 点検失敗の読み取り→判定→記録の受け渡し辞書の形（キー・型・許される値）を定義し、検査するだけのモジュール。 |
| recovery_state.py | Recovery state utility for reading/writing recovery_state.json |
| recovery_switch.py | 自動休止と再挑戦の全体スイッチ。環境変数 HARNESS_AUTO_RECOVER を読み、既定は無効。 |
| recovery_thresholds.py | 復旧判断の閾値設定ファイル |
| reject_reason_log.py | 役割: 検証失敗時の拒否理由コードと時刻を中間ログに1行記録する。 |
| reject_reasons.py | 役割: 検証失敗時に使う拒否理由のコード→説明の対応表。CODES 辞書と code_for(reason) 関数を定義する。 |
| remediation_actions.py | このファイルは失敗カテゴリに応じた推奨修正アクションを定義します。 |
| report_dedup_key.py | 報告の重複を防ぐための安定した重複判定キーを生成し、時間枠ごとのまとめを判定する。 |
| report_message.py | 止まった作業の報告文を組み立てる書式関数（build_report） |
| report_verify_fail.md | Python -c 検証コマンド不合格の共通原因と対策レポート |
| reproducibility_tester.py | reproducibility_tester.py — 同一PRに対するマージ判定の再現性を検証し、不安定な判定パターンを特定する検査道具 |
| research_gh_usage.md | GitHub CLI (gh) を使った PR 作成・状態確認の調査結果 |
| resume_ticket.py | resume_ticket.py - 数分後の再開予約票形式と検査・満了の弾き |
| retry_avoider.py | 検証失敗を記録し、再試行時に同じ方法を避けるためのヘルパー |
| retry_counter.py | 自己修正が連続して失敗した場合の再挑戦回数をタスクやPRブランチ単位で記録・永続化するモジュール |
| retry_decision_engine.py | 失敗記録・再挑戦カウンター・プロンプト調整を呼び出し、再挑戦可否を1つの関数で判定・指示する統合モジュール |
| retry_history_summary.py | 再試行履歴のリストから回数・最終結果・連続失敗数・平均休止時間要約する集計関数 |
| retry_lock.py | 再試行走の二重起動を防ぐ単一実行ロック（ロックファイルによる排他） |
| retry_policy.py | CI失敗時の再実行方針を決定するモジュール（失敗の種類・再実行回数・現在時刻から決定論的に判定） |
| retry_prompt_adapter.py | 失敗情報と過去の失敗アクションに基づいて自己修正指示やリフレクションプロンプトを自動生成するアダプター |
| retry_prompt_helper.py | 失敗カテゴリに応じて自己修正プロンプトに注入する修正指示テンプレートを生成するユーティリティ |
| retry_records.json | （説明なし） |
| retry_simulator.py | 再挑戦閉ループ動作のモックシミュレータ |
| retry_utils.py | 指数バックオフ付きリトライユーティリティ |
| revert_failure_note.md | 自動リバート失敗の原因調査メモ |
| run_gate_tests.sh | 役割: 判定まわりのテストまとめ実行ランナー — unittest discover を流して結果を1行表示し、ログを gate_test_run.txt に残す |
| safe_self_patch_checklist.md | 自己修正の安全境界チェックリスト |
| safety_check.py | Safety check script |
| safety_check_cli.py | 安全チェック失敗時のログ出力形式を定義・実装するCLI: 検出した危険パターンを |
| safety_check_config.yaml | safety_check/safety_check_config.yaml |
| sample.diff | （説明なし） |
| sample_failure.log | （説明なし） |
| sample_proposal.json | （説明なし） |
| score_input.py | score_input.py: 問題集（ベンチマーク）の点数ファイルを読み、点数を1つの数値として取り出す |
| self_list_investigation.md | self/ 一覧取得の失敗原因調査 |
| self_repo_info.py | self_repo_info: Output git status, git log, and open PRs as JSON |
| self_structure.txt | （説明なし） |
| stage3_observability_notes.md | Stage 3 Observability Notes |
| stats.json | （説明なし） |
| stats_output.json | （説明なし） |
| stats_test.json | （説明なし） |
| stop_log.txt | （説明なし） |
| stop_logger.py | 停止記録をstop_records.csvに追記するロガー。 |
| stop_recorder.py | 停止時の情報（時刻・理由・スタックトレース）をファイルに保存するスクリプト。 |
| stop_records.csv | （説明なし） |
| stop_records.py | Records stop events with timestamps |
| structured_failure_log.py | Structured failure log parser: converts raw validation output to JSON {"ok":bool,"reason":str} |
| summarize_loops.py | 分類された中断原因のデータを集計して割合や件数を算出する集計モジュール |
| test.log | （説明なし） |
| test_auto_pr.py | 差分検出、タイトル生成、GitHub CLI呼び出しを組み合わせてモック環境でテストする独立したテストファイル |
| test_diagnostic_flow.py | 診断・修復フロー（分類・ヒント取得・記録）の一気通貫の動作を検証する統合テストスクリプト。 |
| test_diff.txt | TODO: fix bug |
| test_extract_loop_keyword.py | （説明なし） |
| test_failure_aggregator.py | failure_aggregator.py の単体テスト。 |
| test_failure_storage.py | 障害記録マネージャの保存・読み出し機能を検証するテストスクリプト |
| test_gate_profiles.py | gate_profiles のテスト: 3モードの値が期待どおり取れること・矛盾する组を弾くことを確認する |
| test_gate_replay_check.py | gate_replay_check の動作確認テスト |
| test_history.json | （説明なし） |
| test_parse_loop_log.py | parse_loop_log.py のテスト用スクリプト |
| test_report.json | （説明なし） |
| test_retry_loop_mock.py | 閉ループ動作確認用のモックシミュレータテスト |
| test_retry_schedule.py | 役割: gate_retry_schedule の待ち時間・打ち切り条件を 1回目/3回目/上限到達 の3通りで確かめるテスト。 |
| testfile_202.txt | （説明なし） |
| threshold_calibration.py | threshold_calibration.py — 過去のCI合格率・問題集点数・トークン数データと現在閾値を比較し妥当性を判定するスクリプト |
| token_guard.py | （説明なし） |
| token_stats.py | Token usage statistics extractor with detailed analysis |
| token_tracker.py | 役割: 作業ごとのトークン使用量を記録・読み取りして合計や目安を表示するトラッカー。 |
| token_usage.py | 役割: PRごとの実行記録から1件あたりのトークン使用量を取り出す（純粋な抽出。閾値や合否の判定はしない）。 |
| validate_auto_merge_config.py | auto_merge_config.yaml を読み込み必須キーと型を検証するスクリプト。 |
| validate_failure_schema.py | 失敗ログ構造化データのスキーマ検証器 |
| verify_debug_classification.py | 役割: debug_classification.md が失敗種別の書き方（定義・キーワード・例）を記載しているか検証するスクリプト |
| watchdog.py | output_loop_aborted の発生件数を集計してカウントファイルに書き出す監視スクリプト |
| watcher.py | 作業ディレクトリ内のログ出力先を監視し、新規に VERIFICATION_FAILED が発生した際に自動でパース処理を呼び出してレポートを生成するモジュール |
| webhook_utils.py | Webhook 送信ユーティリティ（urllibのみ） |
| weekly_log.py | weekly_log.py — 週次自己修正PRマージ運用の試行・マージ成功・指標悪化有無を記録するモジュール |
| weekly_metrics_final.md | 週次 PR 通過記録 最終確認メモ |
| weekly_self_merge_log.md | 週次自己マージ運用ログ (Weekly Self-Merge Log) |
| weekly_stats.py | weekly_stats.py — 週次修正PRの通過・マージ件数を集計する骨組み。 |
| ~ | （説明なし） |
| ~session_end | （説明なし） |
| 検閲結果の記録ファイル名 | （説明なし） |
| improve-data.md | # 原因 |
| improve-code.md | CODE 作業の初回合格を上げるための改善メモ |
| improve-code.md | improve-code.md — CODE 作業の初回合格率（41% / 151 件）改善メモ |
| improve-git.md | # 原因 |
| improve-data.md | improve-data.md — DATA 作業の初回合格率（31% / 32 件）改善メモ |
| improve-git.md | GIT 作業の初回合格率改善（33%） |
| improve-data.md | improve-data.md |
| improve-research.md | RESEARCH 作業の初回合格が低い原因と次からの決まり |

先頭に説明の無いファイルが 135 件あります（役割が分からないもの）。
