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
| auto_verify_pr.yml | （説明なし） |
| ci-auto-merge.yml | Auto-merge workflow: PRマージ後に hooks/post-merge を実行し、PRをクローズする |
| ci.yml | （説明なし） |
| safety_check.yml | 安全チェックワークフロー：PR の diff に対して scripts/safety_check.py を実行し、危険パターン検出時にジョブを失敗させる |

#### .tmp_check_shadow
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| log.txt | （説明なし） |

#### analysis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| first_pass_by_model.py | 役割: モデル別の初回合格率を集計し、低い順に並べた失敗内訳レポートを出力するスクリプト。 |
| task_size_threshold.py | 役割: 過去の作業規模（トークン数・所要時間・失敗規模）を抜き取り、何トークンを超えたら作業を2つに割るかの分割推奨値を算出する。 |

#### autofix
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | autofix パッケージ。 |
| confidence.py | 修正提案の信頼度スコアリング（簡易ルールベースヘルパー）。 |
| diff_generator.py | 自律修正用フィクスチャから unified diff 風の修正提案を生成する小さなツール。 |

#### autofix/output
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| fix_sample_001.diff | （説明なし） |

#### config
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| autofix_sample.json | （説明なし） |
| autofix_schema.json | （説明なし） |
| guard_config.py | 役割: ガード機能（応答長の上限 max_length）の設定値を読み込む設定ローダー |
| response_guard.json | （説明なし） |
| response_guard.py | 役割: 応答長ガードの設定値（上限 max_response_length / enabled）を読み出すローダー |

#### data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| loop_edge_cases.json | （説明なし） |
| pr_metrics.log | （説明なし） |
| pr_records.jsonl | （説明なし） |
| safe_fix_stats.csv | （説明なし） |

#### docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| autonomous-fix-flow.md | 自律修正フロー runbook（autonomous-fix-flow） |
| autonomous_fix_checklist.md | 自律修正フロー週次チェックリスト |
| command_failure_workarounds.md | コマンド失敗パターンの回避策メモ — python3 実行時の典型的な失敗と対処法 |
| e2e_checklist.md | （説明なし） |
| failure_classification_criteria.md | 役割: 失敗パターン分類の主要基準をリサーチ結果から整理したリファレンス文書 |
| fingerprint_detector_acceptance.md | 指紋検出器（出力ループ検出）受け入れ条件チェックリスト |
| fingerprint_detector_reference.md | 指紋検出器 公開APIリファレンスと使用例 |
| gh_cli_investigation.md | GitHub CLI (gh) を使った PR 作成フローの調査 |
| gh_command_research.md | GitHub CLI (gh) による PR 作成の調査メモ |
| gh_pr_flow.md | GitHub CLI (gh) による PR 作成フロー調査 |
| integration_design.md | Role: Integration design summary for AndroidHarness - self/ and scripts/ components and gaps |
| loop_detector_naming_survey.md | SURVEY: 指紋検出（loop/fingerprint）まわりの名前衝突調査 |
| loop_similarity_methods.md | 近似重複検出の其他方式の比較メモ |
| midsave_format.md | midsave_format.md — 中断から再開できる中間保存レスポンスフォーマット設計 |
| output_fingerprint_integration.md | output_gate 出力ループへの組み込み手順メモ |
| pending_prs.md | マージ待ちPR追跡ノート |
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

#### executor:/tasks/goal-rsi/self
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_merge_config.yaml | 役割: 自動マージの動作を制御し、マージ条件と安全チェックを設定する |

#### failures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| records.jsonl | （説明なし） |

#### fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: fixtures パッケージ（サンプル修正案の所在） |
| bad_fix.py | 役割: 悪いサンプル修正案（意図的なエラーを持つ関数） |
| demo_patch.py | 役割: 統合ドライバ用の最小サンプル提案（構文正常・副作用なしの小さなパッチ） |
| duplicate_output_sample.txt | （説明なし） |
| edge_unknown_commit.json | （説明なし） |
| fail_broken_proposal.json | （説明なし） |
| fail_broken_proposal.py | 役割: 検証失敗を再現する壊れたサンプル修正案（不正な修正対象パスと欠けた必須項目を含む） |
| good_fix.py | 役割: 良いサンプル修正案（構文が正しく動作する関数） |
| invalid_scope.json | （説明なし） |
| known_broken_cases.json | （説明なし） |
| sample_diff_danger.txt | （説明なし） |
| sample_diff_safe.txt | （説明なし） |
| sample_diff_unsafe.txt | （説明なし） |
| unique_output_sample.txt | （説明なし） |
| valid_pass.json | （説明なし） |

#### hooks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| post-merge | （説明なし） |

#### implementations
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| command_generator.py | 役割: 修正後ファイルに対する検証用コマンドを生成する最小構成のロジック |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| detect_offset_partial.log | （説明なし） |
| verification_failures.json | （説明なし） |
| verification_failures_test.json | （説明なし） |

#### mocks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| guard_mock.py | 役割: 統合テスト用の模擬ガード関数（例外を投げずに制御を戻す安全モック） |

#### notes
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| loop_guard_release_notes.md | 出力ループ検出（指紋）まわりの取り込みメモ |

#### prompts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| fix_suggestion.txt | 修正案生成用プロンプトテンプレート（LLM に検出エラーと対象コードを渡し、修正案を出力させる） |

#### research
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| git_diff_verification.md | git diff 差分検証の手法メモ（patch 適用後の差分確認） |

#### research/failure-classification-criteria
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sources.md | 出典（failure-classification-criteria） |

#### research/git_diff_verification
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sources.md | 出典（git_diff_verification） |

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

#### scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| analyze_failures.py | scripts/analyze_failures.py — 失敗コマンドログからパターンを抽出し失敗原因を自動分類してJSON出力する |
| auto_approve.py | PR auto-approval script: approves PRs under a size threshold. |
| auto_generate_patterns.py | 役割: dangerous pattern CSV を読み取って safety_check が消費できる JSON (regex -> description) に変換する小ユーティリティ |
| auto_merge_small.py | 役割: GITHUB_EVENT_PATHからPR修正行数を読み、200行以下ならAUTO_MERGE: yes、超過すればAUTO_MERGE: noを出力する |
| auto_test_log.jsonl | （説明なし） |
| auto_test_proposer.py | auto_test_proposer.py |
| check_auto_gate.py | 役割: 安全チェック関連の中間成果物（schema・統合スクリプト・網羅テスト・一致確認）が揃っているか 1 コマンドで確認する自動門番 |
| check_ci_workflow_step.py | Role: CIワークフロー(.github/workflows/ci.yml)に安全チェックステップが含まれ、必須チェックとして機能する構成かを検査する検証スクリプト |
| check_paths_summary.py | check_paths summary: scans check-paths log files and counts "check_paths failed" occurrences per fil |
| config_loader.py | config.json ローダー: 必須キーと型を検証して設定辞書を返す。 |
| dedupe_proposals.py | 役割: 提案済み修正案との重複を機械検出する確認スクリプト（フローには組込まない）。 |
| diff_lines.py | git diff 等の unified diff 文字列から、ファイルヘッダを除いた +/- 行数を数える。 |
| e2e_self_fix.py | E2E integration test: 自律修正フロー (scope_check → auto_verify → verify_log → PR ドラフト) をフィクスチャ 1 件で通す。 |
| env_check.py | 環境前提確認スクリプト：Python・Git・認証・作業ディレクトリなどの前提条件を独立に確認し、 |
| failure_pattern.py | Detect failure patterns from log messages and return classification names |
| gh_api_utils.py | GitHub API を標準ライブラリ urllib のみで呼び出し、指定ブランチから新しいプルリクエストを作成するユーティリティ。 |
| integration_driver.py | 役割: 提案パッチのパスを受け取り構文確認＋許可制限＋検証コマンドを subprocess で流して PASS/FAIL を表示し、FAIL 時は拒否理由を data/pr_metrics.log に |
| log_reject_reason.py | 役割: 検証が拒否した提案について理由コード＋提案ID＋日時を data/reject_reasons.jsonl に1行追記するCLI。 |
| output_loop_analysis.py | 役割: output_loop_aborted 発生ログから平均トークン数と繰り返しパターン統計を抽出し loop_analysis_report.txt を生成する |
| pr_body.py | PR タイトル・本文を差分ファイル一覧と行数から生成する純粋関数ユーティリティ。 |
| pr_decision.py | 差分行数と config の閾値から PR 作成可否を判定するロジック。 |
| pr_draft_sender.py | 役割: PR ドラフト送信ドライラン。実際には送信せず、gh pr create のコマンド行と本文を印字する。 |
| pr_metrics_log.py | 修正PR記録ログスクリプト: data/pr_metrics.log に1行追記する |
| pr_notify.py | PR作成後の Webhook 通知送信スクリプト |
| proposal_log.py | PR提案記録器: 自律修正で生成された提案 PR を JSON 行（1行1件）で記録・再読み込みする。 |
| propose_self_patch.py | self/ 提案メインスクリプト: 差分を検出し、10行以下なら gh pr create でPRを作成しWebhook通知を送る |
| run_fingerprint_tests.sh | scripts/run_fingerprint_tests.sh: 指紋検出器まわりの tests 配下のテストを python3 -m unittest でまとめて実行し、落ちたファイル名と本数を出 |
| run_safety_check_demo.py | 役割: safety_check モジュールを使ってサンプル diff を読み、危険パターン検出結果を人間向けに出力するデモスクリプト |
| run_safety_check_demo.sh | 安全チェック E2E デモ: サンプルdiffを安全チェックにかけて結果を表示する |
| safe_dry_run.py | safe_dry_run.py: 自律修正フロー（検出→修正案生成→検証→PRドラフト）を PR を作らずに一巡し、各ステップの成否を表示する安全なドライランスクリプト。 |
| safety_check.py | 安全チェックスクリプト: PR diff から危険パターンを正規表現で検出する最小CLI |
| safety_check_dryrun.py | 安全チェックのドライランCLI: diff を読み、危険パターンの検出結果と件数を表示するだけ（修正・コミットはしない） |
| safety_check_pattern_schema.json | （説明なし） |
| safety_summary.py | 役割: 安全チェックの出力テキストまたは diff ファイルから危険パターンの1行JSONサマリーを出力する（標準ライブラリのみ） |
| self_patch_gate.py | 役割: 差分テキストの行数判定し、10行以下なら自動PR作成可とみなす純粋関数 decide |
| self_path_check.py | diff 内パスが self/ 以外を指していないか検証する安全チェック（純粋関数）。 |
| step_log.py | フロー各ステップの実行ログ基盤: 検出・修正案生成・検証・ドラフト・追跡 の成否を JSON 行（1行1件）で記録・読み返しする。 |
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

#### templates
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| fix_pr_template.md | 修正提案 PR テンプレート（AI生成） |

#### test_logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| weekly_usage.log | （説明なし） |

#### tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| detect_offset_partial.py | tests/detect_offset_partial.py - ずれた繰り返し・部分的繰り返しの見本データを検出器に読み込ませ、判定結果をログ出力する |
| guard_test_cases.py | 役割: 応答長ガードの単体テスト用テストケース（入力・期待値・期待動作を定義するデータファイル） |
| response_guard_cases.json | （説明なし） |
| sample.diff | （説明なし） |
| test_auto_approve.py | Unit tests for the PR auto-approval script. |
| test_auto_merge_env.py | 役割: 自動マージロジック検証用のテストリポジトリとダミー環境を構築するスクリプト。 |
| test_auto_merge_small.py | 役割: auto_merge_small.py のユニットテスト。 |
| test_auto_verify.py | tests/test_auto_verify.py: unit tests for auto_verify.run_verify() and run_test() |
| test_check_paths.py | tests/test_check_paths.py: path_resolve.py の resolve_check_path 関数の単体テスト |
| test_check_paths_summary.py | tests/test_check_paths_summary.py: check_paths_summary.py の単体テスト |
| test_check_preflight.py | 役割: tools/check_preflight.py の単体テスト。通る確認・通らない確認の両方を固定的に検証する。 |
| test_checkpoint.py | test_checkpoint.py — tools/checkpoint.py の保存・復元・壊れた場合の扱いを確かめる unittest。 |
| test_classification_accuracy.py | 失敗ログのカテゴリ分類精度向上テストコード |
| test_collect_failures.py | Tests for tools/collect_failures.py: 3 known failure line types + unreadable lines. |
| test_config_fixture.py | 自律修正用設定スキーマ（auto_fix.config.schema.json）の fixture 検証テスト。 |
| test_config_loader.py | utils/config_loader.py の load_config() を unittest で検証するテスト。 |
| test_config_reject.py | 安全チェック config の負例テスト。 |
| test_detector_switch.py | tests/test_detector_switch.py: loop_detector_switch の単体テスト（切替・既定値・ストア非接触） |
| test_diff_generator.py | 差分生成器 (autofix/diff_generator.py) の単体テスト。 |
| test_diff_parser.py | scripts/safety_check.py の diff 解析ロジック（scan）を検証するユニットテスト |
| test_discard_explain.py | tests/test_discard_explain.py: loop_discard_explain の典型3ケース（完全反復・途中から反復・反復なし）と理由不明のテスト。 |
| test_duplicate_gate_pipeline.py | tests/test_duplicate_gate_pipeline.py: ゲート・正規化・保存ストアを通しで組み合わせ、重複ブロックの破棄と指紋の永続化を unittest で確かめる |
| test_event_log.py | event_log の単体テスト: 追記順の保証と、壊れた行の読み飛ばしを確認する。 |
| test_fail_replay.py | tests/test_fail_replay.py - 過去の失敗事例（相対パス違い・クォート切れ・期待文字列不一致・出力反復など）の回帰テスト |
| test_failure_categories.py | 失敗種別の定数モジュール（failure_categories）が主要な失敗種別を全て定義し、重複なく提供することを検証する単体テスト。 |
| test_failure_categorizer.py | キーワードベース分類関数（failure_categories.classify_failure）の単体テスト |
| test_failure_eval.py | 評価・スキーマ・正規化モジュールの単体テスト |
| test_failure_pattern.py | （説明なし） |
| test_fingerprint_change_ratio.py | tests/test_fingerprint_change_ratio.py - 行の入れ替わり度合いの境界テスト（空・全行差し替え・1行違い・同一） |
| test_fingerprint_hash_regressions.py | tests/test_fingerprint_hash_regressions.py: 指紋ハッシュの安定性・正規化境界・衝突確率の回帰テスト |
| test_fingerprint_protect_rules.py | tests/test_fingerprint_protect_rules.py - 除外規則の残すべき例・破棄してよい例・空入力を検証する unittest |
| test_fingerprint_store_migration.py | tests/test_fingerprint_store_migration.py: 指紋ストアの版付け移行（旧形式→新款）の読み戻し・空・失敗時の非破壊を確かめる unittest |
| test_log_format.py | Test that logs/verification_failures.json is valid JSON with expected schema. |
| test_ls_rules.py | tests/test_ls_rules.py - tools/ls_rules.py の単体テスト（一致・不一致の両方を検証） |
| test_monitor_aborted_output.py | Unit test for monitor_aborted_output script: verifies aborted events are captured. |
| test_negative_path.py | 負の経路テスト: scope 確認が不合格の候補に対し、パイプラインが PR を生成せず「拒否」を返すことを確認する。 |
| test_normalize_regressions.py | tests/test_normalize_regressions.py: 正規化の unicode・空白差（全角半角・絵文字・ |
| test_output_fingerprint.py | tests/test_output_fingerprint.py: FingerprintDetector の is_duplicate の重複判定を検証する unittest |
| test_output_gate.py | tests/test_output_gate.py: OutputGate.filter の重複破棄・通過・min_lines 未満の扱いを検証する unittest |
| test_output_gate_failopen.py | tests/test_output_gate_failopen.py: 壊れたストアや例外注入でも OutputGate が出力を破棄せず素通りさせることを検証する unittest |
| test_parse_diff.py | safety_check/parse_diff.py の parse_diff を検証するユニットテスト |
| test_pr_syntax.py | PR ドラフト構文チェッカー（pr_lint）のユニットテスト |
| test_pr_template_fill.py | 役割: PRテンプレートの検証結果充填（PASS/FAIL・範囲・検証日時）の単体テスト |
| test_prune_store.py | tests/test_prune_store.py — prune_store の掃除関数の単体テスト（3 ケース） |
| test_record_first_pass.py | 役割: tools/record_first_pass.py の単体テスト。合格率の計算・失敗内訳・空の記録の扱いを固定的に検証する。 |
| test_reject_reason_log.py | reject_reason_log.py が辞書1行を JSONL に追記することを確認するテスト。 |
| test_reject_reasons.py | 役割: reject_reasons.py の拒否理由コード表（CODES）がスキーマの許容値に含まれ、重複がなく、日本語説明文とコードが対応していることを検査する。 |
| test_replay_failed_check.py | 役割: tools/replay_failed_check.py の3ケース検証（成功・期待文字列なし・ファイル無し）。 |
| test_response_guard_mock.py | 役割: モック応答関数を使って応答長ガード（self/response_limit_proto.py）の処理を検証する |
| test_response_length_guard.py | 役割: 応答長測り（response_length_utils / utils.length_checker）と短くやり直す関数（response_shorten_utils / config.gua |
| test_retry_utils.py | （説明なし） |
| test_safe_fix_unit.py | safe_fix_* モジュールの振る舞いを確認する単体テスト（subprocess は実際には spawn しない）。 |
| test_safe_store_path.py | tests/test_safe_store_path.py: safe_store_path の正常系・異常系テスト |
| test_safety_check_basic.py | Unit test for the basic safety check: feeds a diff with a known dangerous pattern to safety_check an |
| test_safety_edge_cases.py | safety_check/parse_diff.py と scripts/safety_check.py のエッジケースを検証するユニットテスト |
| test_sample_settings.py | 自律修正設定スキーマ（auto_fix.config.schema.json）とサンプル設定（auto_fix.config.example.json）の整合テスト。 |
| test_scope_check.py | 修正範囲チェッカー scope_check の基本動作テスト（許可/拒否の4-6ケース）。 |
| test_scope_edge.py | 修正範囲チェッカー scope_check のエッジケース単体テスト（余白・サブディレクトリ・拒否境界）。 |
| test_self_patch_gate.py | 役割: scripts/self_patch_gate.py の decide 関数の単体テスト |
| test_self_repo_info.py | （説明なし） |
| test_self_review.py | 役割: self_review 中核 3 モジュール（consistency / schema / recorder）を検証する unittest |
| test_settings_defaults.py | loop_fingerprint_settings の既定値検査と不正値拒否の単体テスト。 |
| test_stop_recorder.py | stop_recorder.py がファイルを作成・追記できることを確認するテスト。 |
| test_stop_records.py | （説明なし） |
| test_store_corrupt_partial_recovery.py | tests/test_store_corrupt_partial_recovery.py: 壊れた行を含むストアを部分復旧し、正常エントリだけが残ることを確かめる unittest |
| test_store_guard.py | ストア書き込みガード(stub)の単体テスト: 許可パスと不許可パスで戻り値が異なることを確認する |
| test_store_lock.py | tests/test_store_lock.py: loop_store_lock の排他ロックと並行書き込みテスト |
| test_store_robustness.py | tests/test_store_robustness.py: 反復判定の保存ストア（fingerprint_store.FingerprintStore）の破損・空・超長行・増え方への頑健性を確かめ |
| test_suggest_check_text.py | 検証の期待出力候補選定ツールのテスト |
| test_token_trend.py | 役割: token_trend.py の record_usage が cumulative_token_usage.json に正しく反映するかを検証 |
| test_validate_auto_merge_config.py | validate_auto_merge_config.py の単体テスト。 |
| test_verify_log.py | verify_log unit test: verification result recorder behavior |
| test_window_change.py | tests/test_window_change.py: 比較の窓の大きさ（window_lines）を変えたとき、保存済み記録を |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| danger_diff.txt | 役割: safety_check.py の検知ロジック検証用「危険な差分」テスト用テキスト |
| offset_repeats.txt | （説明なし） |
| safe_diff.txt | 役割: safety_check.py の検知ロジック検証用「安全な差分」テスト用テキスト |

#### tests/fixtures/autofix_cases
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| failing_env_missing_module.json | （説明なし） |
| failing_syntax_error.json | （説明なし） |
| sample.json | （説明なし） |

#### tests/fixtures/bad_logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| malformed_log.json | （説明なし） |
| missing_exit_code.json | （説明なし） |
| missing_keys.json | （説明なし） |
| plain_text_failure.log | （説明なし） |
| truncated_log.json | （説明なし） |
| wrong_types.json | （説明なし） |

#### tests/mocks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| mock_response.py | テスト用モック: モデルを実際に叩かずに意図的に長い文字列を生成し、ガード機能の検証に使う |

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
| auto_pr.py | 自動検証パス後に ai ブランチへ push し PR を作成する自動PR作成スクリプト。 |
| boundary_check.py | 境界チェッカー: 修正対象ファイルが許可境界内かつ危険操作を含まないかを検証する |
| check_preflight.py | 役割: 検証の事前確認道具（dry-run）。file_exists / file_contains / command の3種類を確認し、 |
| check_text_lint.py | tools/check_text_lint.py - 確認の書き方_BAD を弾くLint: textへの説明文混入・出力を消す書き方（grep -q / > /dev/null）・数えだけ（grep |
| checkpoint.py | checkpoint.py — 作業の途中経過（実施済み手順・作成ファイル・次の一手）を checkpoints/<作業名>.json に保存し、後から読み進める道具。 |
| collect_failures.py | Collect failure records (type, command, missing_command, failure) from text logs into failures/recor |
| duplicate_check.py | 重複修正提案の抑制チェック |
| fail_stats.py | 検証失敗ログ（.fail_logs 等）を集計し、不合格理由・コマンド種類・連続回数ごとの件数を出力する。 |
| failure_summary.py | 検証失敗ログ（.fail_logs 等）を解析し、失敗パターン別集計を self/failure_summary.txt に出力する。 |
| list_self.py | list_self.py - self/ 配下のファイル一覧を安全に一覧出力する |
| ls_rules.py | tools/ls_rules.py - 一覧表示の出力に指定フォルダ名が写っているか検査し、安全な一覧コマンドを組み立てる |
| record_first_pass.py | 役割: 作業1件ごとの初回成否を reports/first_pass_log.jsonl に追記し、件数・初回合格率・失敗内訳を集計する道具。 |
| record_work_rate.py | 役割: 作業単位の初回合格率（work_id, task_title, first_attempt_rate, timestamp）を work_records/ の CSV へ記録し集計する道具。 |
| replay_failed_check.py | 役割: 落ちた検証コマンドを作業場所で再実行し、終了コード・出力行数・失敗の種類を3行で報告する道具。 |
| run_py_snippet.py | 役割: python3 -c スニペットを「作業場所の直下を import 経路にして」実行する安全ラッパ |
| suggest_check_text.py | 検証の期待出力を自動で選ぶ道具（3候補を返す） |
| trim_command_output.py | 役割: コマンド出力を --max-lines 行に圧縮するフィルタ（先頭と末尾だけ残し、1行目に元行数と斬った範囲を記録）。 |
| verify_log_checker.py | 検証失敗ログの構造化チェッカー：サンプル/ログを読み取り失敗種別を抽出・集計する。 |
| write_rate_record.py | 役割: 初回合格率を集計して rate_record.txt に書き込む記録道具。 |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| apply_fix.py | LLM が生成した修正コードを対象ファイルに安全に書き込む適用ユーティリティ。 |
| auto_apply.py | 小規模パッチ(変更行数10行以下)を検知したら main ブランチへ git apply で自動適用するスクリプト。 |
| branch_lister.py | self/ リポジトリのブランチ一覧を標準出力するスクリプト。 |
| config_loader.py | （説明なし） |
| create_pr.py | 役割: 検証通過フラグと証跡メタデータからブランチ名と PR 本文を生成して印字するスクリプト |
| extract_failed_files.py | 検証失敗ログ（VERIFICATION_FAILED 等）から失敗したファイルパスの一覧をテキストファイルに抽出する。 |
| fail_shrinker.py | fail_shrinker.py: 検証失敗のログからコマンドと出力だけを200トークン以内に要約し、手順番号＋失敗パターンを抽出するユーティリティ |
| fingerprint_change_ratio.py | utils/fingerprint_change_ratio.py - 2つの出力の行の入れ替わり度合い(0〜1)を出し、しきい値超えで通す判定をする |
| fingerprint_protect_rules.py | utils/fingerprint_protect_rules.py - 出力の1ブロックが「繰り返しに見えても破棄してよい対象か」を除外規則で判定する |
| fingerprint_store_migration.py | utils/fingerprint_store_migration.py - 指紋ストアファイルに形式の版番号を付け、旧形式を読み込み時に新款へ移行する |
| generate_self_structure.py | self/ ディレクトリ構造を再帰探索し、テキストファイル self_structure.txt に書き出すスクリプト。 |
| length_checker.py | 応答長測定ユーティリティ: トークン数ではなく文字数・バイト数を軽量に測る |
| list_self.py | self/ ディレクトリ内のファイル構造を確実にリストアップする検証用スクリプト。 |
| merge_logger.py | merge_logger - automatic merge failure notification & log output format |
| model_fallback.py | Model fallback: switch to an alternative model when the primary is overloaded or hits token limits. |
| notifier.py | Slack/Discord 向け Webhook 通知用基盤 |
| output_fingerprint.py | utils/output_fingerprint.py - 直近 N 行の出力の SHA-256 ハッシュを保存し、重複出力を検出する |
| path_resolver.py | パス解決ユーティリティ: 検証系コマンドのパスを正規化して解決する |
| response_retry.py | 応答長超過時に短くまとめ直すユーティリティ |
| retry_logic.py | 応答長超過時に「もっと短く答えてください」で再試行するループ処理の試作 |
| run_verification.py | 目的：修正後のファイルに対して検証コマンド（例: python3 -m unittest）を自動実行し、結果を返すラッパースクリプト。 |
| safe_fix_gate.py | verify_proposal の結果を受けて承認/却下を機械的に判定する安全ゲート。 |
| safe_fix_record.py | 自動検証で判定した修正案を記録するためのスキーマと検証関数。 |
| safe_fix_run.py | 修正案を verify → gate → stats.append の順に実行する端到端スクリプト。 |
| safe_fix_stats.py | 自動承認/却下の件数ログを CSV に追記する記録スクリプト。 |
| safe_fix_verify.py | 修正案の既存テスト検証スクリプト。verify_proposal は修正案を受け取りテストコマンドを実行して合格/不合格を id とともに返す。 |
| save_verification_failure_log.py | 検証失敗時にコマンドとその出力を .fail_logs/ に保存するラッパー |
| token_monitor.py | TokenTracker: トークン使用量の記録と閾値超過時の例外送出を担う最小ユーティリティ |

#### utils/logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| merge_failure_log.jsonl | （説明なし） |

#### work_records
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| .gitkeep | （説明なし） |

#### workspace/docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| self_patch_env.md | 自分の直しが入りやすい環境（自己修正→プルリクエスト提出）調査メモ |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| .done | （説明なし） |
| PR_TEMPLATE.md | 役割: AI 生成の修正内容を人間が確認しやすくするためのプルリクエストテンプレート |
| README.md | propose_self_patch |
| README_DEBUG_FOUNDATION.md | Debugging Foundation Setup |
| alternative_check.py | 不合格時の別の確認方法（command 型の代替確認）を返す関数モジュール。 |
| analyze_failed_files.py | 失敗ログ（JSON）を読み込み、失敗ファイル名を失敗原因で分類して出力するユーティリティ。 |
| apply_fix.py | 修正コード案を対象ファイルに書き込むための適用ユーティリティ。 |
| auto_fix.config.example.json | （説明なし） |
| auto_fix.config.schema.json | （説明なし） |
| auto_merge_config.yaml | auto_merge_config.yaml: Configuration for auto_merge_small.py |
| auto_pr.py | 自動小規模直し提出機能のメインモジュール |
| auto_verify.py | auto_verify.py: Run subprocess commands and return VERIFY_OK or VERIFY_FAIL based on exit code |
| boundary_check.py | boundary_check.py: 安全境界照合チェッカー（checklist/危険パターンを1件ずつ照合する） |
| boundary_check_design.md | boundary_check.py インターフェース設計メモ |
| calc_split_threshold.py | 役割: 過去の失敗作業データ(出力サイズ・実行時間)を分析し、作業分割の閾値を算出して標準出力に表示するスクリプト |
| categorize_failure.py | エラーテキストを分類カテゴリにマッチさせるキーワードベースの分類関数。 |
| categorizer.py | 抽出信号から失敗種別をキーワード判定する関数モジュール |
| check_lint.py | check_lint.py - 確認コマンドの書き方崩れ（クォート・テスト実行形式・ファイル不在・数えだけ）を検出するリンタ |
| check_paths_summary.json | （説明なし） |
| check_pr_size.py | PRの差分行数をカウントするユーティリティスクリプト |
| check_rate.py | 役割: 成功率記録から初回合格率を計算し、97% 以上なら「目標達成」と出力する確認道具。 |
| checkfail_playbook.md | （説明なし） |
| ci_status_checker.py | 役割: CIステータスをチェックし、成功時 True を返す判定ロジック。 |
| circuit_breaker.py | Circuit breaker for validation failures |
| config.json | （説明なし） |
| count_repeat_fail.py | 同じ不合格メッセージが連続で2回以上出ているかを数える関数（自動回避の切り替え判断の基礎）。 |
| danger_patterns.json | （説明なし） |
| debug_classification.md | （説明なし） |
| debug_cmd_output.py | 検証失敗時にコマンドの stdout/stderr を別ファイルへ保存するデバッグ補助スクリプト。 |
| debug_log_template.md | 役割: ハーネス失敗の記録テンプレート（エラー種別・タイムスタンプ・モジュール・メッセージをプレースホルダで記入する用） |
| diff_check.py | git diff を subprocess 経由で取得し、自動修正の意図どおりの差分かを確認する小さなツール。 |
| diff_detector.py | git diff を使って200行未満の変更を自動で検出し、対象ファイルのパスと変更行数を返すモジュール |
| diff_format_checker.py | 差分生成器の出力テキストが標準的な unified diff 形式に準拠しているかを検証するチェッカー。 |
| diff_line_counter.py | 自動マージ用の安全チェック関数。git diff --stat で変更行数を集計し200行以下を判定する。 |
| diff_stats.json | （説明なし） |
| driver_design.md | 提案検証ドライバ設計メモ |
| e2e_trial.py | 役割: 統合E2E試作スクリプト。サンプル修正案フィクスチャを読み、提案→検証の流れを模拟し、ステージ別に PASS/FAIL を出力する（失敗してもクラッシュしない）。 |
| event_log.py | 判定監査ログ: 判定のたびに 1 行 JSON（時刻・入力長・ハッシュ先頭・判定）を追記し、壊れた行を読み飛ばして読む。 |
| extract_failed_files.py | 検証失敗ログ（定義済みJSON形式）から検証エラーを含むファイル名の一覧を抽出する。 |
| extract_failure_files.py | 失敗ログ（テキスト/JSON）からファイル名を正規表現で抽出してリスト出力するユーティリティ。 |
| extract_failure_signals.py | 役割: 失敗ログ（テキスト）を読み、エラー種別・終了コード・キーメッセージ行を抽出して印字するスクリプト。 |
| extract_signals.py | 役割: 失敗ログ（テキスト）からキーワード・失敗種別・終了コード・キー行を抽出して印字するスクリプト。 |
| extract_unfixed_files.py | 役割: 定義された JSON 形式の検証失敗ログ（verification-failure-log/v1）から未修正の検証失敗ファイル名の一覧を抽出する。 |
| fail_summary.md | 過去の失敗を短くまとめる書式 (fail_summary.md) |
| failed_files.json | （説明なし） |
| failed_pattern_001.json | （説明なし） |
| failure_analysis.py | 検証失敗パターンの定量分析スクリプト（gate_log / metrics / .fail_logs から繰り返しパターンを集計してレポート化） |
| failure_analysis_report.txt | 検証失敗パターンの定量分析レポート |
| failure_categories.json | （説明なし） |
| failure_categories.py | 検証失敗の理由を「構文エラー」「実行時エラー」「テスト失敗」などに分類するための定数・辞書定義モジュール。 |
| failure_context_saver.py | 検証失敗時に変数状態・直前コマンド出力などのコンテキストを軽量にファイルへ保存し、次の試行へ引き継ぐためのスクリプト。 |
| failure_log_format.json | （説明なし） |
| failure_log_template.md | 役割: 失敗記録を書くための雛形ファイル（情報の抜けを防ぐための枠組み） |
| failure_pattern_detector.py | 役割: 作業場所の一番上から self/failure_pattern_detector.py を読み込むための shim |
| failure_patterns.md | 役割: 失敗記録を分類するための基準メモ。種類別の見分け方と分類に使える項目をまとめ、後で自動分類に使えるようにする |
| failure_patterns.py | 役割: 検証失敗（VERIFICATION_FAILED / MIDRUN_CHECK_FAIL 等）の記録・分類・繰り返し判定用データ構造 |
| failure_patterns_study.md | 役割: 直近の失敗ログ（MIDRUN_CHECK_FAIL 等）を分析し、分類基準（環境 / 構文エラー / ロジック不整合）をまとめた研究メモ |
| failure_patterns_template.csv | （説明なし） |
| failure_rules.py | （説明なし） |
| file1.txt | （説明なし） |
| file2.txt | （説明なし） |
| fingerprint_config.py | 反復検出（フィガープリント）の設定値を既定値・JSON・環境変数から組み立てるモジュール |
| fingerprint_detector.py | 出力ループ指紋検出器のエントリポイント: self/fingerprint_detector.py の再エクスポート |
| fingerprint_store.py | 反復判定用の保存ストア：ハッシュと回数を JSON ファイルに保存・読み戻す |
| gh_wrapper.py | GitHub CLI (gh) command execution wrapper for PR creation |
| git_diff_extractor.py | 役割: 修正案生成後に現在のファイルと修正案の差分（diff）を git diff で抽出する試作スクリプト |
| github_api_utils.py | GitHub API 連携ユーティリティ: トークン付きでPR作成リクエストを送信する最小限の関数群 |
| guard_spec.md | 役割: 応答長ガードの仕様（上限超過時に「どのタイミングで」「どう制御するか」のフロー） |
| guardian.py | guardian.py: 許可ディレクトリ（既定 self/）外の読み書きを検出・警告する門番（new_gatekeeper） |
| guidance_hints.json | （説明なし） |
| impact_summary.md | 影響範囲メモ（変更ファイル数: 4） |
| impact_summary.py | 役割: 修正提案の影響範囲を scope_check.py の判定結果と git diff から 1 ページにまとめる小さな生成器。 |
| install_git_hook.py | 役割: PR作成時にauto_merge_small.pyを実行し、--merge-automaticフラグを付与するGitフックを登録する |
| integration_check.py | 役割: 失敗ログ雛形・分類関数・検証スクリプトの統合動作確認（サンプルログの分類が想定種別と一致することを確認する） |
| lint_bad_notes.py | 役割: 指定フォルダ内を走査し、「_BAD」を含む行を検出・表示する Lint スクリプト |
| log_analyzer.py | 役割: 過去の実行ログ（成績データ）から失敗タイプの発生頻度をカウントする小さな解析ユーティリティ |
| log_parser_proto.py | 未構造化テキストログから「ファイル名」「エラーメッセージ」「行番号」を抽出して簡易JSONに変換するプロトタイプ |
| logs_token_stats.py | Token usage statistics extractor from execution logs |
| loop_analysis.txt | （説明なし） |
| loop_analysis_report.txt | （説明なし） |
| loop_detector_switch.py | loop_detector_switch.py: 環境変数 LOOP_DETECTOR_ENABLED で指紋検出器を有効・無効に切り替える切替モジュール |
| loop_discard_explain.py | loop_discard_explain.py: ゲートの破棄・部分破棄・保持判定の根拠を人間が読める1行のメッセージにする独立モジュール。 |
| loop_fingerprint_settings.py | 出力ループ検出器（出力フィガープリント）の設定値を一元管理する構成モジュール。 |
| loop_reduction_report.py | 出力の行列表を受け取り、ゲート通過時の通った块数・破棄块数・行数ベース削減量を1行要約で報告するスクリプト |
| loop_store_cli.py | ストアの中身を見る確認・掃除用 CLI：ストアフォルダの JSON を直接読み、指紋の数・最新の登録時刻・古い項目の件数を出し、--purge-older-than で掃除する（既定は dry-run |
| loop_store_lock.py | loop_store_lock.py: ストアへの同時書き込みを守る排他ロック（ロックファイル）＋一時ファイル差し替え |
| main.py | 役割: メイン応答ループに応答長ガード（self/response_length_guard.py）を差し込む |
| memo_verification_env.txt | （説明なし） |
| merge.log | （説明なし） |
| merge_event_logger.py | merge event logger - records automatic merge trial results |
| merge_events.log | （説明なし） |
| merge_logger.py | merge logger module |
| notifier.py | Slack/Discord 向け Webhook 通知用基盤 |
| output_budget_guide.md | output_budget |
| output_fingerprint.py | 出力窓の正規化（normalize）と直近 n 行の sha256 ハッシュ（window_hash）を提供するモジュール。 |
| output_gate.py | output_gate.py: 出力を送る直前に通すゲート。窓ハッシュが保存済みと同じなら空リスト、違えば保存して行を返す。 |
| output_guard.py | 役割: output_loop_aborted を早めに止める応答出力の伸び量ガード（閾値 LIMIT 付き自己テスト付き） |
| output_loop_aborted_monitor.py | monitor_aborted_output: monitors a log file for output_loop_aborted events. |
| output_truncate_filter.py | コマンド実行結果の長い出力を行数またはバイト数で切り詰め、切断メッセージを付けるフィルタ |
| path_gate.py | path_gate.py - 安全対象パスを判定する門番関数 (段階2-2) |
| pr_draft_sample.md | 修正提案 PR |
| pr_generator.py | 変更されたファイル名や差分の要約を元に、GitHubのプルリクエスト用タイトルと本文を自動生成するモジュール |
| pr_lint.py | PR Draft Syntax Checker |
| pr_manager.py | PR管理および自動承認・作成を支援するスクリプト |
| pr_size_parser.py | PRサイズ解析: パッチ形式の差分から加算・変更行数を集計し、200行以下か判定する |
| precheck_dryrun.py | 役割: 検証実行前に必要ファイルの存在と構文チェックだけを行うドライラン道具（os.path と compile() のみ使用、コマンドは実行しない） |
| proposal_schema.json | （説明なし） |
| proposal_schema.py | proposal_schema: validates proposed patch dictionaries with title, target_file, patch_summary, risk |
| provenance.py | provenance.py: PR 添付用証跡メタデータ（生成時刻・検証結果・コミットハッシュ・修正範囲サマリ）を JSON で生成する。 |
| prune_store.py | prune_store.py — JSON 記録ストアから件数上限と寿命を超えた記録を外す掃除関数 |
| rate_record.txt | 初回合格率 記録 |
| re_run_verifier.py | 役割: 修正後の再検証用実行コマンド生成器。失敗ログからコマンドを抽出し再実行して OK/不合格 を返す。 |
| recovery_manager.py | 回避策（別の方法への切り替え）のループ回数制限を管理するモジュール |
| recovery_templates.py | 回避策のテンプレート集: 特定の失敗が起きた際に次に取るべき行動の指示セットを格納するモジュール。 |
| reduction_report.py | 重複削減量の測定：検出前後の出力行数・重複ブロック数を比較して削減率を計算しレポートを出力する |
| reject_reason_log.py | 役割: 検証失敗時の拒否理由コードと時刻を中間ログに1行記録する。 |
| reject_reasons.py | 役割: 検証失敗時に使う拒否理由のコード→説明の対応表。CODES 辞書と code_for(reason) 関数を定義する。 |
| repeat_guard.py | repeat_guard: 短い行の連続反復（output loop の前兆）を単体で検出する試作。 |
| research_gh_usage.md | GitHub CLI (gh) を使った PR 作成・状態確認の調査結果 |
| research_main_loop.txt | （説明なし） |
| response_length_utils.py | 役割: 応答の長さ（文字数・概算トークン数）を測るユーティリティ。応答長ガードの土台。 |
| response_shorten_utils.py | 応答長を超えたときに短くまとめ直すユーティリティ（長すぎる応答を上限以内に省略整形する） |
| retry_avoider.py | 検証失敗を記録し、再試行時に同じ方法を避けるためのヘルパー |
| retry_records.json | （説明なし） |
| retry_utils.py | 指数バックオフ付きリトライユーティリティ |
| run_unit.sh | run_unit.sh: 指定 unittest ファイルをワークスペースルートから実行する |
| runbook.md | 自律修正 runbook（修正提案 → PR 作成 → 検証 → 利用者通知） |
| safe_exec_wrapper.py | python3 -c "..." 実行ラッパ: コード文字列中のクォートや改行を安全に扱って実行する。 |
| safe_path_check.py | safe_path_check.py: 自己修正の対象パスを安全かどうか判定する門番関数（self/safe_target_list.md に根拠） |
| safe_self_patch_checklist.md | 自己修正の安全境界チェックリスト |
| safe_store_path.py | safe_store_path.py: ストア書き込み先を門番で検査する包装（安全対象パスから遠い既定フォルダへ集約） |
| safety_check.py | Safety check script |
| safety_check_cli.py | 安全チェック失敗時のログ出力形式を定義・実装するCLI: 検出した危険パターンを |
| safety_check_config.yaml | safety_check/safety_check_config.yaml |
| sample.diff | （説明なし） |
| sample_failure.log | （説明なし） |
| sample_proposal.json | （説明なし） |
| save_format.md | 保存書式の例 |
| scope_check.py | 修正範囲チェッカー: git diff から変更ファイル一覧を取得し、許可された修正範囲内か判定するモジュール。 |
| self-diagnosis-selfdiag-01022107.md | 自己診断：同じ原因の失敗 2 件（使用量の上限） |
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
| storage.py | storage.py — ストア書き込みメソッド: store.write_with_guard を使う書き込み口 |
| store.py | store.py — ストア書き込みガード: 書き込み先パスの安全性を確認してから書き込む |
| store_cleanup.py | ストア掃除機能：JSON ストアから古い・不要なエントリと上限超過分を削除する |
| store_cli.py | ストア（反復判定用保存ストア）に保存されているハッシュと対応する出力内容の一覧を表示する CLI |
| store_partial_recovery.py | store_partial_recovery.py: 壊れた行を含むテキストストアを「壊れた行だけ削除・正常行はそのまま残す」非対称復旧する |
| streak_report.py | 検証失敗メッセージの連続回数（streak）を数えるレポートモジュール。 |
| structured_failure_log.py | Structured failure log parser: converts raw validation output to JSON {"ok":bool,"reason":str} |
| success_rate.py | 役割: 作業完了記録から初回合格率を集計し、97% 目標かどうかを表示する道具。 |
| summary_gen.py | 役割: verify_log.py のログ（JSONL）から成功件数をカウントする週次検証サマリー生成器 |
| suppress_flag.py | 失敗抑制フラグ生成器: verify_log の末尾が同じ検証失敗で N 連続したら修正提案を抑制するスイッチを末尾に書き込む |
| test.txt | （説明なし） |
| test_auto_pr.py | 差分検出、タイトル生成、GitHub CLI呼び出しを組み合わせてモック環境でテストする独立したテストファイル |
| test_diff.txt | TODO: fix bug |
| test_failed_files.py | failed_files.json の解析結果（件数・分類）を検証するテスト。 |
| test_log.json | （説明なし） |
| test_log_parser.py | Parses verification failure logs from .fail_logs directory and extracts file names. |
| test_new.txt | （説明なし） |
| test_store_robustness.py | test_store_robustness.py: store_cleanup ストアの破損ファイル・エントリ数上限超過への頑健性を検証する unittest |
| test_target.txt | （説明なし） |
| test_token_monitor.py | 役割: トークン監視モジュール一式（カウンタ・ロガー・チェッカ・コンテキストマネージャ）の単体テスト |
| testfile_202.txt | （説明なし） |
| token_counter.py | 役割: 1回のモデル呼び出しで消費したトークン数（入力＋出力）を概算で数える簡易カウンタ |
| token_limit.py | トークン使用量制限チェッカ: 現在の使用量と上限から上限超過かどうかを判定する |
| token_logger.py | トークン使用量を日付時刻付きで1行ずつログファイルに書き出すロガー |
| token_monitor.py | トークン監視コンテキストマネージャ: with 文でモデル呼び出しを囲みトークン使用量を数え、上限超過で例外を送出する |
| token_stats.py | Token usage statistics extractor with detailed analysis |
| token_tracker.py | 役割: 作業ごとのトークン使用量を記録・読み取りして合計や目安を表示するトラッカー。 |
| trial_route_rule.md | TRIAL（試しの枠）経路の適用条件 — 調査 |
| validate_auto_merge_config.py | auto_merge_config.yaml を読み込み必須キーと型を検証するスクリプト。 |
| validate_settings.py | 設定スキーマ検証器: auto_fix.config.example.json を auto_fix.config.schema.json に対して検証し、妥当なら SETTINGS_OK を出力する |
| verification_failure_sample.json | （説明なし） |
| verification_failure_schema.json | （説明なし） |
| verified_guide.md | 検証に合格する書き方ガイド（verified_guide.md） |
| verify_cause.py | 検証失敗ログを読み、原因を上位カテゴリに分類して件数と例をファイルに保存する |
| verify_cause_report.txt | 検証失敗原因分類レポート |
| verify_cmd_recipes.md | 通る検証コマンドの雛形集 |
| verify_config.py | verify_config.py: 自律修正フロー設定ファイルを読み込み、未知キー・型違反・範囲違反を検出する検証関数 |
| verify_debug_classification.py | 役割: debug_classification.md が失敗種別の書き方（定義・キーワード・例）を記載しているか検証するスクリプト |
| verify_hash_module.py | verify_hash_module.py - 出力ループ検出器（utils/output_fingerprint.py）と同一規約で末尾N行SHA-256を検証するスクリプト |
| verify_log | （説明なし） |
| verify_log.json | （説明なし） |
| verify_log.jsonl | （説明なし） |
| verify_log.py | 検証結果ログ記録器: 自動検証の実行ごとに verify_log.jsonl へ1行記録する |
| verify_patterns_survey.md | SURVEY: 通っている検証の書き方調査 |
| webhook_utils.py | Webhook 送信ユーティリティ（urllibのみ） |
| weekly_fail_count.py | 週単位の検証失敗件数を集計する簡易スクリプト。 |
| weekly_metrics_final.md | 週次 PR 通過記録 最終確認メモ |
| weekly_stats.py | weekly_stats.py — 週次修正PRの通過・マージ件数を集計する骨組み。 |
| weekly_verify_summary.py | 役割: verify_log.jsonl と pr_records.jsonl から週次の検証サマリー（件数・PASS/FAIL・マージ待ち）を印字する |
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

先頭に説明の無いファイルが 123 件あります（役割が分からないもの）。
