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
| auto_revert.yml | 自動リバートワークフロー：マージ後の性能劣化を検出し、自動でリバートPRを作成する |
| merge-gate-draft.yml | merge-gate-draft.yml — PullRequestごとのマージ判定（check_ci_gate.py）を「判定だけ」実行し、 |
| self_improve.yml | 自己修正PR（propose_self_patch 経由）のCIゲート：テスト・劣化チェックを自動実行し、合格時のみ自動マージする |
| tracker_ci.yml | Tracker CI: python3 -m unittest discover で全テストを実行し、失敗時は非正常終了する。 |

#### ai
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: ai パッケージの初期化（自己パッチ関連モジュールをインポート可能にする）。 |
| proposal_generator.py | 役割: 変更を検出したファイルから自己パッチ提案 JSON を生成するスクリプト。 |

#### analysis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| failure_classifier.py | 失敗ログやステータスコードを解析し、定型的なエラーに分類するモジュール |
| loop_threshold_tuning.md | 出力ループ検知の閾値調整（直近 52 回の再判定にもとづく） |
| monthly_trend.md | 月別 超過件数と平均使用量（monthly_trend） |
| research_time_trend.md | 調査タスク記録10件の傾向メモ（時間配分） |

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

#### config
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_apply_thresholds.yaml | 役割: 小さい直しの自動適用に使う閾値（self/thresholds.py で読み込む） |

#### data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| gate_decision_histories.jsonl | （説明なし） |
| gate_history_sample.json | （説明なし） |
| regex_test_cases.json | （説明なし） |

#### data/user/0/com.androidharness.app.debug/files
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| autoapply_breaker.py | （説明なし） |

#### design
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| post_merge_metrics_design.txt | PRマージ後のパフォーマンス比較設計書 |
| risk_score_design.md | 門番判定の危険度スコア計算ロジック 設計書 |

#### docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_apply_report.md | 自動適用レポート（段階2：小さい直しの自動適用） |
| estimate_accuracy.md | 開始前概算器の誤差を実績で測る（estimate_accuracy） |
| gate_integration_notes.md | 既存CI判定モジュールとの接続点調査メモ |
| gate_spec.md | 門番の判定仕様（出し入れの入口に機械の門番を置く） |
| research_split.md | 長い調査の小分割ルール（1ページ） |
| size_token_fit_table.md | 作業サイズごとの実績トークン表（size_token_fit） |
| stage2_weekly_plan.md | 自分の直しの週次投入と入り後の追跡 |
| track_compare_design.md | 比べ方の設計（入り後の追跡用・1本分） |

#### docs/self
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| change_size_stats.md | 変更規模の広がり方（1 回 = 1 コミット） |
| gate_hook_notes.md | 門番に点数（リスクスコア）を挟む場所の調査メモ |

#### executor
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| analyze_failure.py | 役割: 失敗した自己修正PRの失敗ログから失敗原因パターンを抽出し、再試行戦略の分岐材料を提供する解析ユーティリティ。 |
| body_test.txt | （説明なし） |
| check_ci_gate.py | check_ci_gate.py（executor版）: 自己修正PRの自動マージ可否を判定する門番。 |
| pr_self_patch.py | 役割: 自己修正PR提出機能のプロトタイプテスト |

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
| known_failures.json | （説明なし） |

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
| __init__.py | 役割: gate/ を Python パッケージとして認め、作業場所の一番上から gate.keep_gate を読めるようにする初期化ファイル。 |
| ci_input.py | CI実行結果（成功・失敗・未完了の件数）をマージ可否判定に渡せる形へ正規化する取込モジュール |
| feature_extract.py | 役割: 検証失敗と取り消しの記録から危ない直しの共通点（理由）を数えて gate/features.json に出力する |
| features.json | （説明なし） |
| history_stats.py | 役割: 判定記録（1行1件のJSONL）を読み、見送り理由ごとの件数と割合を表で出す |
| keep_gate.py | 役割: 門番（リスクゲート）の単一入口 — パッチ提案の要約を 1 辞書で受け取り、許可／不可／要確認の单一判定を返す。 |
| protected_paths.py | 役割: 触ってはいけない保護対象の一覧（PROTECTED_PATHS）と、変更パスから該当の有無を返す検出関数。 |
| reject_reason_report.md | 門番 断った理由の件数レポート |
| reject_reason_report.py | 役割: 門番の判定記録（1 行 1 件の JSONL）を読み、理由ごとの件数と可否の内訳を gate/reject_reason_report.md に書き出す。 |
| rule_scoring.py | 役割: 継続確認の門番点数ルール — 5 項目（確認合否・点数・トークン量・実行の止まり・安全ファイル改変）から可否と理由コードを出す。 |
| sample_records.json | （説明なし） |

#### guardian
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| risk_model.py | 役割: 門番判定の危険度スコア計算ロジック（risk_model.py） |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| abort_reason.json | （説明なし） |
| auto_apply_log.json | （説明なし） |
| ci_result.json | （説明なし） |
| dry_run_apply_record.md | dry-run 適用シミュレーション記録 |
| gate_log.jsonl | （説明なし） |
| improvement_log.json | （説明なし） |
| metadata.log | （説明なし） |
| output_loop_aborted.log | （説明なし） |
| patch_diff.json | （説明なし） |
| tracker.log | （説明なし） |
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
| after_merge_compare.md | 入り後の比べ方設計（notes/after_merge_compare.md） |
| long_output_control.md | 長い書き出しを短くする手法（notes/long_output_control.md） |
| midrun_log_sources.md | 点検失敗ログの在り処と形式の調査メモ |

#### output
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| debug_report.json | （説明なし） |
| monitor_tracker.json | （説明なし） |

#### output/mock_logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample1.json | （説明なし） |
| sample10.json | （説明なし） |
| sample2.json | （説明なし） |
| sample3.json | （説明なし） |
| sample4.json | （説明なし） |
| sample5.json | （説明なし） |
| sample6.json | （説明なし） |
| sample7.json | （説明なし） |
| sample8.json | （説明なし） |
| sample9.json | （説明なし） |

#### parser
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| proposal_parser.py | 提案記録(JSON)を読み込み、種別(通った・断られた・入った・取り消した)ごとの件数辞書を返すパーサー |

#### prompts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| history_injector.py | 過去の失敗履歴をモデルのプロンプトに注入する機能 |

#### records
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| retry_waste.csv | （説明なし） |

#### research
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| android_background_execution.md | Androidバックグラウンド実行のためのWorkManager実装調査 |
| verification_fail_patterns.txt | 検証失敗パターンと記述不備の分類レポート |
| workmanager_test_log.txt | （説明なし） |

#### research/workmanager_test
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| generate_log.py | WorkManager 15分周期実行ログ生成スクリプト |
| report.md | Android WorkManager 15分周期実行検証ログ |
| run.sh | WorkManager 15分周期実行ログ生成スクリプト |
| script.kt | WorkManager 15分周期実行ログ |
| sources.md | 出典（workmanager_test） |

#### sample_logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| midrun_sample.log | （説明なし） |

#### schemas
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_apply_log_schema.json | （説明なし） |
| config_tracker.schema.json | （説明なし） |
| gatekeeper_meta_schema.json | （説明なし） |

#### scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| create_pr.py | create_pr: ブランチを作成しコミット・プッシュして gh CLI で PR を作成し URL を返す。 |
| gen_initial_pass_tests.py | 役割: scripts/ 以下の Python スクリプトから「最初に合格するはずのテスト」を自動生成する（--dry-run で実行せず確認できる）。 |
| log_parser.py | 誤適用ログのデータ構造特定・解析スクリプト |
| risky_paths.py | 役割: 自己修正の差分に使われたパスが「触ってはいけない場所」に含まれるかと危険度（0〜1）を判定する |
| stats_calculator.py | analysis_data.json の生成ヘルパーおよび経路別誤適用率の集計スクリプト |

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
| field_sample.json | （説明なし） |
| gap_sample.json | （説明なし） |
| mock_fail_runner.py | 意図的な失敗や成功をシミュレートするテスト用ヘルパーランナー |
| mock_failure_logs.json | （説明なし） |
| mock_failure_logs_generator.py | 分類済みログの単体テスト用モックデータ生成スクリプト |
| patch_log_sample.json | （説明なし） |
| test_abort_persistence.py | 中断理由の永続化テスト |
| test_auto_apply.py | tests/test_auto_apply.py: auto_apply_patch の単体テスト（閾値内の自動マージと閾値超過の見送りを検証） |
| test_check_lint.py | check_lint.lint_confirm_commands の失敗例テスト（5件）と正常例のテスト。 |
| test_check_mismatch.py | tests/test_check_mismatch.py - autoheal/check_mismatch.py の unittest |
| test_check_paths.py | tests/test_check_paths.py: path_resolve.py の resolve_check_path 関数の単体テスト |
| test_checkfail_log.py | （説明なし） |
| test_checkpoint_note.py | self/checkpoint_note.py の追記・読み戻し・返り値を unittest で確かめる |
| test_ci_check.py | tests/test_ci_check.py — check_ci_gate.py のCI合格率自動判定ロジックのユニットテスト（合格・不合格のシナリオ） |
| test_ci_input.py | gate/ci_input.py（CI結果の取込と正規化）を unittest で確かめるテスト |
| test_ci_pass_score.py | ci_pass_score モジュールの unittest（合格率・閾値比較のテスト） |
| test_ci_result_loader.py | 役割: CI結果の読み込みと正規化（ci_result_loader.py）の正常系・bad入力を unittest で確かめるテスト。 |
| test_classification_accuracy.py | 失敗ログのカテゴリ分類精度向上テストコード |
| test_cost_est.py | 役割: 費用当ての道具（self/gate_cost_est.py）の小さい直しと大きい直しの 2 ケースの出力を確かめるテスト |
| test_create_pr.py | test_create_pr: git と gh CLI の呼び出しをモックして create_pr の挙動を検証する。 |
| test_decision_schema.py | 役割: gate_decision.schema.json（新書式: decision/thresholds/input_versions/decided_at/tool 必須・warnings 任意 |
| test_diag_schema.py | self/diag_schema.py の検証を、空欄・欄なし・正しい記録の 3 パターンで unittest する |
| test_diff_diag.py | self/diff_diag.py の差分表示を unittest する（表2枚の比較・表なし・項目不足の 3 パターン） |
| test_failure_eval.py | 評価・スキーマ・正規化モジュールの単体テスト |
| test_failure_rules.py | failure_categories.json のスキーマと構造を検証するユニットテスト。 |
| test_gate_alternative.py | 役割: tools/gate_alternative.py が、止められた理由の語ごとに小さい代替直し案を1つだけ出すことを unittest で確かめる。 |
| test_gate_bounds.py | tests/test_gate_bounds.py — マージ可否閾値の判定関数（gate_rules / risk_gate / gate.rule_scoring）の境界値テスト |
| test_gate_bypass_scan.py | 役割: gate_bypass_scan.py の unittest — 回り道の抜粋は検出、正常な抜粋は通る。 |
| test_gate_config_check.py | 役割: self/gate_config_check.py の検査道具のテスト（正しい例は OK、悪い値は項目名付きで指摘）。 |
| test_gate_decide.py | 役割: 門番の単一入口 gate/keep_gate.py の decide の可否を 3 パターンで確認するテスト。 |
| test_gate_decision.py | 役割: 門番判定 gate/keep_gate.py の decide に対し、正常系 2 件・異常系 2 件の単体テスト。 |
| test_gate_history.py | gate_history.py（判定履歴の追記・読み込み・集計）の単体テスト |
| test_gate_labels.py | tests/test_gate_labels.py: self/gate_labels.py の単体テスト（台帳への書き込み・読み込み・件数表示・不正な印の拒否を検証） |
| test_gate_post_recheck.py | 役割: tools/gate_post_recheck.py の自動テスト — 通す/止まるの 4 ケースと記録行を確かめる |
| test_gate_reasons.py | 役割: gate_reasons.py の対応表の整合性（重複なし・空でない・必須理由が揃う）と未知 ID の失敗扱いを unittest で確かめる。 |
| test_gate_replay.py | 役割: gate_replay（二度判定比較道具）のテスト — 安定入力は同じ、ぶれる入力は理由付きで上がることを確かめる。 |
| test_gate_report.py | gate_report.py の追記・要約機能を検証する unittest |
| test_gate_rules.py | tests/test_gate_rules.py — gate_rules.evaluate_gates の境界値・異常入力テスト |
| test_gate_thresholds.py | self/gate_thresholds.json の検査: 項目が揃い、値が 0 より大きく 2,000,000 未満であること |
| test_generate_report.py | tests/test_generate_report.py - generate_report.py 実行後に weekly_report/report.html が生成され "<table>" を含 |
| test_guidance_provider.py | （説明なし） |
| test_helper.py | 役割: 本体は self/tests/test_helper.py。完了条件のインポート確認（from tests import test_helper）が |
| test_loop_detector.py | loop_detector の回帰テスト: 過去 52 回の output_loop_aborted の誤検知パターンと本物のループを検証する |
| test_measure_ci_cli.py | measure_ci.py CLI（--pr / --since / --format）の統合テスト |
| test_merge_dryrun.py | 役割: merge_dryrun.py のドライラン計画（並び順・保留時の出力・JSON出力）を検査するunittest。 |
| test_output_loop_guard.py | output_loop_guard の単体テスト: ループ検知ロジックを検証する |
| test_overrun_cases.py | self/fixtures/token_overrun_cases.json の読み込みと形的检查（構造・型・一意性・分類の整合）を unittest する |
| test_parse.py | Unit tests for parse_verification_log |
| test_patch_policy.py | tests/test_patch_policy.py: should_auto_apply の小規模/大規模パッチ判定テスト |
| test_patch_precheck.py | tests/test_patch_precheck.py: patch_precheck の止めべき一覧と素通し判定テスト |
| test_pr_diff_stats.py | pr_diff_stats の unittest: 小さい差分・空入力・壊れた行の扱いを確かめる。 |
| test_pr_state_check.py | tests/test_pr_state_check.py: pr_state_check の状態ごとの自動マージ可否の unittest |
| test_pr_status_summary.py | tests/test_pr_status_summary.py: pr_status_summary の集計件数と日ごとの内訳の unittest |
| test_propose_self_patch.py | 役割: proposal_generator.py の単体テスト（変更検出時に非空 JSON を返すことを確認）。 |
| test_reason_vocab.py | tools/reason_vocab.py の自動テスト: 似た言い方が同じ固定語に寄ることと、未知の語が OTHER になることを確かめる |
| test_recent_log_window.py | （説明なし） |
| test_recovery_blocklist.py | tests/test_recovery_blocklist.py - 復旧禁止理由の除外表と判定関数のユニットテスト |
| test_recovery_log.py | （説明なし） |
| test_recovery_policy.py | recovery_policy.decide の戻り値を確認する unittest。 |
| test_recovery_rules.py | 復旧判断ルールの自動テスト |
| test_recovery_switch.py | recovery_switch のスイッチ判定と既定値を確認する unittest。 |
| test_report_dedup_key.py | report_dedup_key の決定性とまとめ判定の unittest。 |
| test_report_message.py | 止まった作業の報告文組み立て関数 build_report のユニットテスト |
| test_retry_budget.py | （説明なし） |
| test_retry_history_summary.py | retry_history_summary の単体テスト |
| test_retry_lock.py | （説明なし） |
| test_retry_once.py | retry_once の再開される場合・報告に回る場合の unittest。 |
| test_risk_cli.py | risk_cli の単体テスト: 引数の処理と終了番号（承認要=1/不要=0）の規則を確かめる。 |
| test_risk_history.py | risk_history.py（記録の追記と集計）の単体テスト |
| test_risk_report.py | risk_report.build_risk_report の単体テスト（閾値超過時に「利用者の承認が必要」が入ること固定） |
| test_risky_paths.py | 役割: scripts/risky_paths.py の危険パス判定（保護リスト包含と 0〜1 の危険度）の単体テスト |
| test_rule_scoring.py | 役割: gate/rule_scoring.py の 5 項目点数ルールのテスト（可否・理由コード・硬性ルール）。 |
| test_score_input.py | tests/test_score_input.py: score_input.py（問題集点数の読み込み）のテスト |
| test_summarize_loops.py | （説明なし） |
| test_token_counter.py | tests/test_token_counter.py: token_counter.py の単体テスト（合計計算・不正行スキップ・コマンド出力） |
| test_token_estimate.py | 役割: tools/token_estimate.py と self/token_estimate.py の概算関数・警告・段判定を unittest で確認する |
| test_token_limit.py | トークン上限エラーハンドリング（token_retry.py）のテスト: 例外捕捉・リトライ回数上限・エラーメッセージを検証 |
| test_token_usage.py | 役割: token_usage.py（PRごとの実行記録からのトークン使用量抽出）のユニットテスト。 |
| test_transient_judge.py | （説明なし） |
| test_validate_self_patch.py | validate_self_patch.py（自己パッチ検証）の単体テスト |
| test_weekly_counter.py | 役割: weekly_counter の日付境界確認（ちょうど7日前は数に入り、8日前は入らない）。 |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| gate_ci_samples.json | （説明なし） |
| token_diag_gate_pass.json | （説明なし） |
| token_diag_gate_stop.json | （説明なし） |

#### tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| change_size_stats.py | 役割: git 履歴から 1 回あたりの変更規模（ファイル数・行数）を集計し、中央値と大多数が収まる範囲を Markdown で出力する道具。 |
| estimate_accuracy.py | 役割: 開始前トークン概算器（tools/token_estimate.py）と実績トークン値の誤差率（実績÷概算）を集計し、平均・最大・2倍超の件数を出す |
| gate_alternative.py | 役割: 門番が「出さない」と決めた止められた理由から、小さい代替直し案を1つだけ選んで out/gate_alternative.txt に1行ずつ残す道具。 |
| gate_perf.py | 役割: 門番の入口（gate/keep_gate.decide）の所要時間を件数ごとに測る道具 — 1000件目標超で SLOW、内で FAST と判定する。 |
| gate_post_recheck.py | 役割: 門番が「出す」と決めた直しにだけ掛ける二段目の軽い点検と、結果の記録行の追記 |
| gate_replay_check.py | 役割: 同じ直し例を何度も判定して、答え・点数・理由の並びと 1 件ずつ/まとめ流しの一致を MATCH/DIFF で検査する道具。 |
| make_pr_samples.py | 判定動作確認用のPullRequest見本データを fixtures/pr_samples/ に生成する. |
| make_sample_logs.py | 点検失敗の見本ログ（時刻・作業名・止められた理由・補足）を決定的に生成する道具。 |
| reason_vocab.py | 役割: 断り理由の書き方を固定の短い語にそろえ、表に無い語を出し分ける変換道具 |
| size_token_fit.py | 役割: 完了した作業を実績トークンで小・中・大の3区分に分け、区分ごとの代表値・ばらつきを集計し、docs/size_token_fit_table.md を生成する。 |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| counter_storage.py | ファイルベースのカウンター管理クラス（セッションを跨いで再挑戦回数を保持） |
| log_improvement.py | 自己改善試行のメタデータ（timestamp, 変更ファイル数, ステータス）を logs/improvement_log.json に追記するロガー |

#### weekly_report
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| report.html | （説明なし） |
| weekly_summary.csv | （説明なし） |

#### work
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| midgoal_check_results.txt | （説明なし） |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | tracker README |
| analysis_data.json | （説明なし） |
| analyze_failure.py | 役割: executor/analyze_failure.py の実体へ再エクスポートするシム（どの作業場所からでも import できるようにするため）。 |
| auto_apply_patch.py | auto_apply_patch: 小規模パッチ自動適用（300 行未満かつ 10 KB 未満なら自動マージ、超えたら見送り） |
| auto_apply_post_validate.py | auto_apply_post_validate: 自動適用後の CI トレイル再実行と失敗時の revert_fix.py 呼び出し |
| auto_apply_small_fixes.py | auto_apply_small_fixes.py: 小さい直しの自動適用可否を config.json の閾値（トークン数・行数・変更箇所数）で判定する |
| autoapply_breaker.py | Breaks the autoapply loop after 3 consecutive failures. |
| autoapply_summary.md | 自動適用 週次まとめ（autoapply_summary） |
| benchmark_score.py | benchmark_score.py: 問題集点数JSONの読み込みと閾値判定ユーティリティ |
| calibrate_thresholds.py | calibrate_thresholds.py — 過去のPR判定記録を読み込み、通過/保留の閾値を変えたときの件数差を表にする較正スクリプト |
| check_ci_gate.py | check_ci_gate.py: CI結果JSONを取得して自動マージ可否を判定する門番。取得失敗・不正JSONでもクラッシュせず、利用者に伝わるエラーメッセージを出力する。 |
| check_decision_schema.py | 役割: gate_decision.schema.json を読み込み、マージ判定結果の必須項目・型・理由コードの検査行う。 |
| check_lint.py | check_lint.py - 確認コマンドの書き方崩れ（クォート・テスト実行形式・ファイル不在・数えだけ）を検出するリンタ |
| check_metrics_diff.py | マージ前後のメトリクス悪化検知関数 |
| ci_pass_score.py | 直近 N 回の CI 実行記録から合格率を算出し、閾値と比較するモジュール |
| ci_pending.py | ci_pending.py: CI結果が揃うまでの保留判定モジュール（classify_statuses） |
| ci_result_loader.py | 役割: CI結果ファイル（合否・合格率・使用量）を読み込み、欠損項目や単位の違いを正規化して判定に渡せる形にする道具。 |
| classify_loop.py | 役割: 抽出された中断ログのテキストパターンに基づき、原因を自動で分類する。 |
| classify_test.py | 分類ルールに基づく失敗ログ突合の検証スクリプト。 |
| collect_metrics.py | 役割: 成功率・トークン使用量・実行時間・失敗分類を集計し metrics/latest.csv / metrics/history.csv に記録する |
| compare_dryrun.py | compare_dryrun.py — propose_self_patch の dry-run 出力を保存し、前回実行結果と文字列比較する。 |
| compare_tool.py | compare_tool.py — dry-run 差分結果比較ツール: unified diff から added/removed 行を算出し、JSON または人間可読形式で出力する。 |
| config.json | （説明なし） |
| config_tracker.json | （説明なし） |
| config_validator.py | config_validator.py — マージゲート設定値の妥当性検査（validate_config: 問題あれば "キー名:理由" の一覧、正常なら ["OK"]） |
| debug_report_schema.json | （説明なし） |
| diagnostic_hints.py | 障害種別ごとに次に試すべき行動指針（ヒント）を提供するプロバイダモジュール |
| diagnostic_result.py | 診断結果を保持しJSONシリアライズをサポートするデータクラスを提供するモジュール |
| diff_detector.py | git diff を使って200行未満の変更を自動で検出し、対象ファイルのパスと変更行数を返すモジュール |
| diff_stats.json | （説明なし） |
| diff_summary.py | 役割: git diff の出力を解析して変更行数やファイルごとの統計を JSON 形式で出力する |
| dry_run_apply.py | dry-run 適用シミュレータ: proposal.json のパッチを self/ のコピーに適用し、テストスイートで SUCCESS/FAILURE を判定する（実リポジトリは変更しない）。 |
| dryrun_compare.txt | （説明なし） |
| dryrun_plan.json | （説明なし） |
| dryrun_weekly_pipeline.py | 役割: 週次自動実行スケジューラのドライラン（模擬実行）スクリプト |
| dummy_failure.log | （説明なし） |
| error_mapper.py | エラーメッセージを事前定義されたカテゴリに分類するモジュール |
| estimate_auto_merge.py | 役割: 過去PRデータから門番閾値での自動マージ判定をシミュレーションし、推定マージ率（estimated_merge_rate）を出力する |
| evaluate_classification.py | 分類結果の精度を評価するスクリプト |
| extract_loop_keyword.py | 読み込んだログから output_loop_aborted に関連するエントリを安全にフィルタリングして件数を数えるモジュール |
| extract_weekly_pr.py | 役割: 自動作成された自己修正PRから安全な自動ゲートを通過済みかつマージ可能なものを1件抽出してJSON形式で標準出力に表示する |
| fail_log.json | （説明なし） |
| failure_aggregator.py | 失敗ログをカテゴリ別に集計し、件数や発生頻度を管理するデータ構造と集計用関数を定義するモジュール。 |
| failure_categories.json | （説明なし） |
| failure_hint_map.py | 失敗種別に対応するプロンプト挿入用ヒントの定義 |
| failure_loop_report.md | 自己修正失敗からの自動再挑戦閉ループ構築 完了確認レポート |
| failure_manager.py | FailureManager: manager for saving and loading failure records |
| failure_reason_codes.py | 点検失敗理由の定義表。原因を分類し、再試行の可否を判定するために使用する。 |
| failure_record.py | 障害記録のデータモデル：障害発生時刻・種類・エラー詳細・修正案などを保持しJSONシリアライズするモジュール |
| failure_record_manager.py | 障害の発生日時・種別・内容・対応結果を保持するデータ構造および管理クラスを定義するモジュール。 |
| failure_rules.py | （説明なし） |
| failure_types.py | 障害発生時の自己診断・自動修復プロセスにおける障害種別の定義 |
| fetch_ci_status.py | fetch_ci_status.py: load_ci_status() を共通の入口としてCI結果を取得（--source file はパスのJSONを読む / --source mock は組み込 |
| file_hash_logger.py | 役割: self/ 内のハーネス主要ファイルの SHA256 を計算し file_hashes.hash に記録する（改ざん・意図しない変更の検知） |
| file_hashes.hash | （説明なし） |
| gate_check.log | （説明なし） |
| gate_cli.py | 役割: 門番判定関数（gate/keep_gate.py の decide）をコマンドラインから呼ぶ CLI。 |
| gate_config.yaml | gate_config.yaml — 門番（リスクゲート）設定ファイル |
| gate_decision.schema.json | （説明なし） |
| gate_dryrun.py | 役割: 引数のJSON1件を読み、自動マージ判定（AUTO_MERGE / HOLD / BLOCK）と理由を出力するドライラン道具（書き込みなし） |
| gate_dryrun_sample.json | （説明なし） |
| gate_exit_codes.py | マージゲートの判定結果と終了コードの相互変換規約（実行スクリプト側はこの定数辞書を使う） |
| gate_history.py | gate_history.py — マージ判定結果を1行1件（JSON lines）で追記・読み込みし、直近N件の合格率と平均トークン数を数える |
| gate_input_fingerprint.py | 役割: マージ判定（gate）に使った入力テキスト/ファイルの64桁要約（SHA256）を作り、同じ入力だったかを後から比べられるようにする |
| gate_logger.py | gate_logger.py — ゲート判定結果を logs/gate_log.jsonl に JSON 行で追記するロガー |
| gate_logging.py | gate_logging.py - マージゲート共通ロガー: JSON を1行1件で追記する write_record と、壊れた行を無視して読み戻す load_records |
| gate_manual.md | 門番機能簡易マニュアル |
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
| gen_regex_data.py | 役割: 正規表現テストデータを生成する（正例と、検証器が reject すべき負例）。 |
| generate_dummy_log.py | テスト用疑似失敗ログを生成するスクリプト |
| generate_mock_logs.py | テスト用の提案記録 JSON サンプルを大量生成し output/mock_logs/ に保存するスクリプト |
| generate_mock_pr.py | 役割: 門番（risk_gate.evaluate_patch）の判定テスト用モック PR を生成する（既定=安全な PR 群、--danger で危険 PR も追加）。 |
| generate_report.py | generate_report.py - weekly_report の集計 CSV を読み込み HTML テーブルの report.html を生成する |
| gh_wrapper.py | GitHub CLI (gh) command execution wrapper for PR creation |
| git_diff_prep.py | 作業場所の一番上から import できるように、本体 self/git_diff_prep.py を読み込んで再-export するラッパー。 |
| goal-rsi | （説明なし） |
| guard_settings_checker.py | guard_settings_checker.py — 門番設定 (gate_config.yaml) の妥当性・危険設定を検査し、異常時は exit 1 で終了するチェックスクリプト |
| guidance_hints.json | （説明なし） |
| guidance_provider.py | 障害種別を受け取り対応するヒント文字列を返すモジュール |
| harness_main.py | harness_main.py: ハーネスのエントリポイント。--run-tracker で scripts/weekly_metrics.py の週次 tracker を実行する。 |
| import_validator.py | 役割: self/ 直下の全モジュールをインポートして妥当性を検証するツールのエントリーポイント（本体は self/import_validator.py）。 |
| input_schema_version.py | マージゲート入力ペイロードの版番号を検証するモジュール |
| json_linter.py | 役割: 提案記録 JSON の必須フィールド（id, status, score_before, score_after, tokens_used）を検証し、欠損を標準出力に警告する CI 用 lin |
| jsonschema.py | 役割: 検証環境に本物の jsonschema が無いため、完了条件の検証コマンド用の |
| log_converter.py | 失敗ログを標準JSON形式に変換するスクリプト |
| log_example.json | （説明なし） |
| log_patch.py | log_patch.py — propose_self_patch のログを self_patch_log.json（統一 JSON 形式）に記録するロガー |
| log_tracker.py | log_tracker.py: tracker 実行時の timestamp / status / 件数を logs/tracker.log に追記するロガー |
| logs_token_stats.py | Token usage statistics extractor from execution logs |
| loop_detector.py | 役割: self/loop_detector.py の再エクスポート shim（ワークスペースルートからの import 用）。 |
| map_error_category.py | parsed JSONからエラーをカテゴリに分類するモジュール |
| mapped.json | （説明なし） |
| max_retry.py | 復旧チャレンジの再試行回数上限管理 |
| merge_dryrun.py | 役割: 判定結果の辞書（判定・理由・PR番号）から、実行しないマージ予定コマンドのドライラン計画を組み立てて dryrun_plan.json に書き出す。 |
| merge_gate_presets.yaml | merge_gate_presets.yaml — マージゲート設定プリセット定義（緊急/開発/本番の3モード） |
| merge_reasons.py | 役割: マージ判定（止める／通す）の理由コードと一言メッセージを一箇所に定義し、検査と名前での引き当てを提供する。 |
| mock_proposals.json | （説明なし） |
| monitor_logs.py | Monitor logs directory and parse VERIFICATION_FAILED entries |
| normalize_failure_log.py | Normalize failure log message |
| notify_report.py | notify_report.py: 生成済み HTML レポートをメール送信するスクリプト（--dry-run で送信を模擬） |
| output_loop_detector.py | 役割: 出力ループ検知器（ワークスペース直下からのインポート用リダイレクター） |
| parse_loop_log.py | 出力ループ中断ログをパースして該当部分のリストを抽出するモジュール |
| parse_verification_log.py | Parse VERIFICATION_FAILED logs and output JSON |
| parsed.json | （説明なし） |
| parser_module.py | parser_module.py: VERIFICATION_FAILED ログやエラー出力から stderr やエラー詳細を抽出するモジュール |
| path_resolve.py | path_resolve.py: 検証コマンド内の相対パスを作業場所（cwd）基準で解決する最小関数 |
| post_resume_guard.py | 役割: 再開後に点検確認が再び失敗したときに再試行を止めて報告へ回すガード |
| post_validate_log.txt | （説明なし） |
| pr_aging_checker.py | PR放置時間にもとづくマージ保留判定の解除可否を評価するモジュール |
| pr_diff_stats.py | PR差分テキストを解析し、変更規模の統計辞書と閾値判定結果を返すモジュール。 |
| pr_generator.py | 変更されたファイル名や差分の要約を元に、GitHubのプルリクエスト用タイトルと本文を自動生成するモジュール |
| pr_scope_guard.py | pr_scope_guard.py: 変更ファイルパス一覧を禁止ディレクトリ・秘密情報ファイル・許可リストで検査し不合格理由を返すモジュール |
| pr_selector.py | マージゲート対象PRの選定モジュール（標準ライブラリのみ・通信なし） |
| pr_staleness.py | PR放置時間にもとづく自動マージ可否の判定モジュール |
| pr_state_check.py | PRの状態（ドラフト・マージ競合・レビュー未完了）から自動マージ可否を判定するモジュール |
| pr_status_summary.py | pr_status_summary.py: PR（自己パッチ提案）の記録一覧を読んで、通った・断られた・取り消された件数と日ごとの内訳を集計する読み取り専用ツール |
| preflight_check.py | preflight_check.py: マージゲート実行前の環境チェック（Pythonバージョンと必須ファイルの存在確認） |
| preset_loader.py | preset_loader.py — マージゲート設定プリセットの読込・切替モジュール（緊急/開発/本番） |
| prompt_compressor.py | prompt_compressor shim: workspace root から import できるように self/prompt_compressor.py へ転送 |
| proposal.json | （説明なし） |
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
| remediation_actions.py | このファイルは失敗カテゴリに応じた推奨修正アクションを定義します。 |
| report_dedup_key.py | 報告の重複を防ぐための安定した重複判定キーを生成し、時間枠ごとのまとめを判定する。 |
| report_message.py | 止まった作業の報告文を組み立てる書式関数（build_report） |
| report_verify_fail.md | Python -c 検証コマンド不合格の共通原因と対策レポート |
| reproducibility_tester.py | reproducibility_tester.py — 同一PRに対するマージ判定の再現性を検証し、不安定な判定パターンを特定する検査道具 |
| resume_ticket.py | resume_ticket.py - 数分後の再開予約票形式と検査・満了の弾き |
| retry_counter.py | 自己修正が連続して失敗した場合の再挑戦回数をタスクやPRブランチ単位で記録・永続化するモジュール |
| retry_decision_engine.py | 失敗記録・再挑戦カウンター・プロンプト調整を呼び出し、再挑戦可否を1つの関数で判定・指示する統合モジュール |
| retry_history_summary.py | 再試行履歴のリストから回数・最終結果・連続失敗数・平均休止時間要約する集計関数 |
| retry_lock.py | 再試行走の二重起動を防ぐ単一実行ロック（ロックファイルによる排他） |
| retry_policy.py | CI失敗時の再実行方針を決定するモジュール（失敗の種類・再実行回数・現在時刻から決定論的に判定） |
| retry_prompt_adapter.py | 失敗情報と過去の失敗アクションに基づいて自己修正指示やリフレクションプロンプトを自動生成するアダプター |
| retry_prompt_helper.py | 失敗カテゴリに応じて自己修正プロンプトに注入する修正指示テンプレートを生成するユーティリティ |
| retry_simulator.py | 再挑戦閉ループ動作のモックシミュレータ |
| revert_failure_note.md | 自動リバート失敗の原因調査メモ |
| revert_fix.py | revert_fix: 失敗したパッチIDを受け取り git revert を実行して revert_log.txt に記録 |
| revert_log.txt | （説明なし） |
| revert_on_failure.sh | 役割: self/revert_on_failure.sh のラッパ (リポジトリルートからの実行用。本体は self/ 側) |
| review_criteria.md | 自動レビュー基準 |
| risk_cli.py | リスク門番CLI: 差分の置き場所を受け取り、外から渡された点数関数で承認要否を判定し、機械可読な結果と終了番号（承認要=1/不要=0）を出す。 |
| risk_gate.py | risk_gate.py — パッチの危険スコア判定ロジック雛形（ダミー計算式 + 拡張ポイント） |
| risk_history.py | リスク判定の記録（日時・点数・承認要否・理由）を1行1件で追記し、全件読み返して集計する道具 |
| run_gate_check.sh | 役割: CI 門番チェック — generate_mock_pr.py のモック PR を 1 件ずつ risk_gate.evaluate_patch に渡し、スコアが閾値以上なら FAIL / 未 |
| run_gate_tests.sh | 役割: 判定まわりのテストまとめ実行ランナー — unittest discover を流して結果を1行表示し、ログを gate_test_run.txt に残す |
| run_tracker.py | CLI ラッパー: config_tracker.json を読み込み、weekly_aggregate を呼び出す |
| sample.diff | （説明なし） |
| schedule_tracker.sh | 役割: 週次の手動実行ラッパ。run_tracker.py を実行し、成功したら generate_report.py を呼ぶ。 |
| score_input.py | score_input.py: 問題集（ベンチマーク）の点数ファイルを読み、点数を1つの数値として取り出す |
| self_patch_guide.md | 自己パッチ手順ガイド（self_patch_guide.md） |
| self_patch_log.json | （説明なし） |
| stats.json | （説明なし） |
| summarize_loops.py | 分類された中断原因のデータを集計して割合や件数を算出する集計モジュール |
| test.log | （説明なし） |
| test_auto_pr.py | 差分検出、タイトル生成、GitHub CLI呼び出しを組み合わせてモック環境でテストする独立したテストファイル |
| test_config_schema.py | config_tracker.json の JSON スキーマを定義し、標準ライブラリのみでキーと型を手動チェックするユニットテスト。 |
| test_diagnostic_flow.py | 診断・修復フロー（分類・ヒント取得・記録）の一気通貫の動作を検証する統合テストスクリプト。 |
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
| threshold_calibration.py | threshold_calibration.py — 過去のCI合格率・問題集点数・トークン数データと現在閾値を比較し妥当性を判定するスクリプト |
| token_counter.py | token_counter.py: self/logs/token_usage.log（行: <timestamp> <tokens>）を読み取り合計トークン数を標準出力する |
| token_guard.py | （説明なし） |
| token_monitor.py | token_monitor.py: 実行ごとのトークン使用量を token_usage.csv に追記記録するモニタ |
| token_retry.py | 役割: トークン上限到達例外（TokenLimitError）を捕捉し、リトライ上限まで再試行してからエラーメッセージを返すラッパー |
| token_usage.csv | （説明なし） |
| token_usage.py | 役割: PRごとの実行記録から1件あたりのトークン使用量を取り出す（純粋な抽出。閾値や合否の判定はしない）。 |
| tracker_flags.py | tracker 用 CLI の共通フラグ (--config, --output-dir) を処理するパーサー |
| validate_failure_schema.py | 失敗ログ構造化データのスキーマ検証器 |
| validate_self_patch.py | validate_self_patch.py — 自己パッチ（unified diff）の形式・保護パス・ハフ行 Consistency を検証し OK / エラーを出力する |
| verify_patterns.py | Role: ワークスペース直下からのインポート用ラッパー（本体は self/config/verify_patterns.py） |
| watchdog.py | output_loop_aborted の発生件数を集計してカウントファイルに書き出す監視スクリプト |
| watcher.py | 作業ディレクトリ内のログ出力先を監視し、新規に VERIFICATION_FAILED が発生した際に自動でパース処理を呼び出してレポートを生成するモジュール |
| weekly_log.py | weekly_log.py — 週次自己修正PRマージ運用の試行・マージ成功・指標悪化有無を記録するモジュール |
| weekly_self_merge_log.md | 週次自己マージ運用ログ (Weekly Self-Merge Log) |
| weekly_summary.md | Weekly Summary |
| weekly_summary.py | 過去7日間の提案記録(単一JSONファイルまたはログディレクトリ)を集計し、Markdown形式の週次サマリを出力するスクリプト |
| yaml.py | Role: このサンドボックス専用の最小PyYAML互換パーサ（ネットワーク/PyYAML不可のため同梱）。 |
| improve-data.md | # 原因 |
| improve-code.md | CODE 作業の初回合格を上げるための改善メモ |
| improve-code.md | improve-code.md — CODE 作業の初回合格率（41% / 151 件）改善メモ |
| improve-git.md | # 原因 |
| improve-data.md | improve-data.md — DATA 作業の初回合格率（31% / 32 件）改善メモ |
| improve-git.md | GIT 作業の初回合格率改善（33%） |
| improve-data.md | improve-data.md |
| improve-research.md | RESEARCH 作業の初回合格が低い原因と次からの決まり |

先頭に説明の無いファイルが 106 件あります（役割が分からないもの）。
