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

#### analysis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | Root shim re-exporting self/analysis/fail_pattern_parser.py. |
| fail_pattern_parser.py | Root shim: re-export self/analysis/fail_pattern_parser.py. |

#### autonomy
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| check_proposal.py | 役割: 直し提案 1 件を検証するチェッカー（util/proposal_checker.check を利用）。 |
| fix-20270101-unittest-discover.diff | （説明なし） |
| fix_proposals.jsonl | （説明なし） |
| fix_proposals.py | 役割: 直し提案台帳（autonomy/fix_proposals.jsonl）を読み込み、提案のリストを返す。 |

#### config
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| pr_checklist.json | （説明なし） |

#### dashboards
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| repeat_token_limit.html | （説明なし） |

#### data/data/com.androidharness.executor/files/workspace/tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| self_py_files.txt | （説明なし） |

#### data/data/com.androidharness.executor/files/workspace/tasks/goal-rsi/scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| factor_lookup_demo.py | （説明なし） |

#### data/data/com.androidharness.executor/files/workspace/tasks/goal-rsi/utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: utils パッケージの初期化ファイル |

#### docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| gate_acceptance_runbook.md | 門番受け入れ手順書 |
| gate_checker_usage.md | gate_checker 使い方（Usage） |
| gate_ci_integration.md | gate CI統合ガイド |
| gate_decision_flow.md | 門番判定フロー設計メモ（1ページ） |
| gate_exit_codes.md | 門番判定器の終了コード仕様（gate_exit_codes.md） |
| gate_review_checklist.md | マージ前レビュー用 門番チェックリスト |
| guard_stage2_plan.md | Stage 2 Gate Plan |
| interruption_summary.md | 中断・失敗理由の集計サマリー |
| pr_description.md | 役割：self/ 内の可読性改善候補行を簡潔にまとめた PR 説明ドキュメント（レビュー用資料） |
| regression_check.md | 回帰確認（gate_regression.py）の使い方 |
| self_patch_stage2_plan.md | Stage 2 Self-Patch Plan |

#### docs/fail_reasons
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| MIDRUN_CHECK_FAIL.md | MIDRUN_CHECK_FAIL 要因説明ファイルの役割: MIDRUN_CHECK_FAIL の具体的な失敗原因を整理する文書 |

#### docs/mid-ce4625fe/baseline
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| BASELINE_MEASUREMENTS.md | 門番前のベースライン測定結果 |
| PROCEDURE.md | 門番前のベースラインキャプチャ手順（ベストプラクティス） |

#### docs/mid_ce4625fe
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: 門番判定のテストデータ自動生成ユーティリティのパッケージ |
| gatekeeper_test_generator.py | 役割: PR の diff から門番テストケースを自動生成するユーティリティ |

#### failures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| factor_names.json | （説明なし） |
| manifest.json | （説明なし） |

#### failures/factors
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| midrun_check_fail.md | MIDRUN_CHECK_FAIL 要因説明ファイルの役割: MIDRUN_CHECK_FAIL の具体的な失敗原因を整理する文書 |
| output_loop.md | OUTPUT_LOOP 要因説明ファイルの役割: OUTPUT_LOOP の具体的な失敗原因を整理する文書 |
| task_failed.md | TASK_FAILED 要因説明ファイルの役割: TASK_FAILED の具体的な失敗原因を整理する文書 |

#### gate
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| gate_config.py | gate/gate_config.py — ゲート判定で使う数値閾値の集中設定 |
| revert.py | gate/revert.py — 指定コミットを git revert し、差分サイズを再検証して結果を JSON で出力するゲート |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| audit_log.jsonl | （説明なし） |
| gate_decisions.log | （説明なし） |
| pr_history.log | （説明なし） |
| pr_metrics.json | （説明なし） |

#### records
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| interrupt_trend.md | interrupt trend |

#### reports
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| failure_pattern_analysis.md | 直近失敗パターンの構造解析レポート |
| weekly_pipeline_20270101.txt | （説明なし） |
| weekly_proposal_report.md | 週次出し確認レポート（直し提案） |

#### samples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| 01_good_small.patch | （説明なし） |
| 02_line_over.patch | （説明なし） |
| 03_multi_file.patch | （説明なし） |
| 04_disallowed_path.patch | （説明なし） |
| 05_syntax_error.patch | （説明なし） |
| 06_empty.patch | （説明なし） |
| 07_no_header.patch | （説明なし） |
| 08_good_new_file.patch | （説明なし） |
| 09_delete_only.patch | （説明なし） |
| 10_secret_token.patch | （説明なし） |

#### scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| baseline_metrics.json | （説明なし） |
| baseline_validator.py | Role: 門番ベースライン検証モジュール — validate(params: dict) -> dict が唯一の契約 |
| capture_baseline.py | Baseline metrics capture: records token count, CI pass rate, and average runtime |
| check_factor_dict.py | 役割: 失敗要因辞書の完全性を検証し、OUTPUT_LOOP / TASK_FAILED / MIDRUN_CHECK_FAIL など既知の失敗種別がすべて説明を持っているかチェックする。 |
| check_text_guide.md | 確認文字列の机上チェックメモ |
| create_branch.sh | 役割: PR用の auto_fix_<YYYYMMDD> ブランチを作成し、作成後の現在のブランチ名を標準出力に表示する |
| current_metrics.json | （説明なし） |
| e2e_propose_self_patch.py | 役割: リポジトリ読み込み → 提案スキーマ検証 → ドライラン検証（+プルリクエスト伝搬確認）を連携してテスト提案を通し、全通りなら PASS を出す。 |
| factor_lookup_demo.py | （説明なし） |
| fail_cause_dictionary.py | 役割: MIDRUN_CHECK_FAIL のサブ種別を原因カテゴリ（CI 不合格、トークン上限、予期しない例外等）に写す辞書と、 |
| gate_baseline.py | 門番有効化前のベースライン測定: 既存集計データから problem_set_score とトークン・中断率を記録する |
| gate_decision_log.py | 役割: 門番の判定結果（変更内容・判定・理由）を data/gate_decision_log.json に JSON 追記する記録スクリプト。 |
| gate_regression.py | 役割: 門番有効化後の状態を測定し、ベースラインと比較して回帰（悪化）を判定し、結果を data/gate_regression_result.json に記録する。 |
| generate_safe_test_cases.py | 役割: gate_checker 検証用の安全な変更スニペット 10 件を JSON で生成するユーティリティ |
| generate_selfcheck_checks.py | 役割: task_log.json と自己点検結果ファイル（sample_week.json / self/data/check_failures.json）を読み込み、取りこぼし・誤適用を次回自己点 |
| interrupt_trend.py | 中断要因の傾向記録スクリプト。 |
| interruption_summary.py | 中断・失敗理由の集計サマリー作成スクリプト。 |
| proposal_weekly_log.py | 役割: 直し提案の出し/マージ/却下の結果を JSONL ログに記録し、週次に件数と結果を集計して表示する。 |
| regression_compare.py | （説明なし） |
| regression_summary.py | 役割: 回帰確認（点数・トークン・中断率）の比較結果を1行で要約し、悪化があれば非ゼロ終了するサマリスクリプト |
| validate_baseline.py | validate_baseline.py — ベースラインJSONの必須キーと数値有効性を検証する |
| weekly_proposal_report.py | scripts/weekly_proposal_report.py — 週次提案レポート: 今週の提案件数と要件判定（1行） |

#### self_tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | self_tools package. |
| dry_run_patch.py | 直し提案のドライラン検証スクリプト: target_text の存在と replacement の非空を確認し、WOULD_APPLY / NOT_FOUND を出力する（書き込まない）。 |
| patch_proposal.py | 役割: propose_self_patch が出す「直し提案」のデータ構造（Proposal）と、辞書から Proposal を検証する validate_proposal。 |
| propose_self_patch.py | 役割: 自分の直しの提案（fix proposal）を検証し、提案記録ファイル（.git/patches/proposals/<timestamp>.json）を生成して PROPOSED / REJ |
| repo_reader.py | self_tools/repo_reader.py - 自分のワークスペース内コードファイル（.py/.md）の一覧取得と先頭行読み取りユーティリティ。 |
| weekly_proposal_report.py | 役割: proposals/ ディレクトリから直近 7 日以内に生成された proposal JSON の件数を数え、weekly_count=N を出力する。 |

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
| gate_decision_logger.py | 門番判断ログ：JSONL 追記ロガー（門番の判断結果を1行1件で追記・全件読み戻し） |
| gate_log_rotate.py | 門番ログ記録：ローテーション |

#### tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample.py | （説明なし） |
| test_apply_patch.py | 役割: apply_patch.py のメモ解析・パッチ生成・パッチ適用結果を unittest で検証する |
| test_extract_long_lines.py | extract_long_lines.py の単体テスト。サンプルファイルを用意し長い行数を assert で確認する。 |
| test_factor_dict.py | 失敗要因辞書の整合性検証テスト（tests/test_factor_dict.py） |
| test_fail_pattern_parser.py | 役割: self/analysis/fail_pattern_parser.py の要因抽出ロジックと |
| test_failure_dict.py | 失敗要因 MD ファイルのスキーマ整合性を検証する unittest（tests/test_failure_dict.py） |
| test_feeling_classify.py | 役割: self/management/feeling_classify.py の classify() を単体テストし、過去20件のレコードが3分類（軽微・要注意・停止）のいずれかに必ず帰属すること |
| test_gate_checker_errors.py | 役割: 門番判定器（evaluate_change）の異常系テスト。不正入力でも例外を出さず安全側へ倒れることを検証する。 |
| test_gate_checker_safe.py | 役割: 門番チェッカー（gate_checker）に既知の安全な変更スニペットを与え True が返ることを確かめる単体テスト |
| test_gate_eval.py | 役割: 門番(evaluate_change / classify_change)を data/gate_scenarios.json のシナリオで検証する単体テスト |
| test_gate_integration.py | 役割: 門番判定器の結合テスト。gate_eval.evaluate_change をテストデータに通し、安全/危険の両シナリオを検証する。 |
| test_gate_regression.py | 役割: 回帰判定スクリプト gate_regression.check_regression の閾値比較・ボーダー・異常入力を検証する単体テスト |
| test_gate_unknown_change.py | 役割: 門番が「未知の変更」を安全側（利用者確認・拒否寄り）に倒すことを検証する単体テスト |
| test_gate_unsafe.py | 役割: 門番が安全を変える変更を拒否すること・安全な変更は通すことを確かめる単体テスト |
| test_interval_merge.py | interval_merge.py の端点重複・不連続入力テスト |
| test_lru.py | LRU Cache tests |
| test_patch_proposal.py | tests/test_patch_proposal.py: self_tools/patch_proposal.py（直し提案スキーマ）の単体テスト |
| test_patch_schema.py | tests/test_patch_schema.py: util/patch_schema.py（パッチペイロードの検査関数 validate）の単体テスト |
| test_repo_reader.py | tests/test_repo_reader.py - self_tools/repo_reader.py のテスト。 |
| test_safety.py | gate/safety.py の should_halt を検証する unittest。 |
| test_self_patch_ci.py | 自己修正提案の作成からCI結果の紐付けまでの流れを検証する単体テスト |
| test_self_patch_report.py | tests/test_self_patch_report.py — report_self_patch の1件集計と件数出力を検証するテスト |
| test_some_file.py | tests/test_some_file.py — self/some_file.py の回帰テスト |
| test_string_patterns.py | （説明なし） |
| test_token_watcher.py | TokenWatcher のカウンタロジックを検証する unittest（しきい値logic追加前の土台確認） |
| test_weekly_proposal_report.py | tests/test_weekly_proposal_report.py: self_tools/weekly_proposal_report.py の単体テスト |

#### tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_commit.py | 役割: 可読性改善パッチ適用後の git add・git commit を自動実行し、失敗時は標準出力にエラーを出力するスクリプト |
| branch_validator.sh | ブランチ命名規則バリデータ: ブランチ名がプロジェクト規則に合致するか検証する |
| check-fixme.py | FIXME 監視スクリプト |
| check_patch_apply.py | 役割: パッチ適用可否の事前判定（git apply --check 等で現在のソースに競合なく適用可能か判定する） |
| check_patch_apply.sh | パッチ適用可否を最小限に判定するシェルツール（bashのみ） |
| check_pr.py | Role: check_pr - Verify GitHub pull request status |
| check_syntax.py | 役割: py_compile を用いて指定ファイルの構文チェックを行い、正常なら 0、エラーなら 1 を返すツール |
| detect_spillover.py | 役割: 提案 diff を解析し、対象モジュール外への意図しない import/参照（依存スパillover）を検出する pre-commit フック用スクリプト |
| diff_simulator.py | サンドボックス用差分シミュレータ — 2つのファイル間の差分を実リポジトリに触れずにシミュレートする。 |
| diff_validator.py | 役割: Unified Diff 形式の静的検証（git apply が受け入れられるかヘッダー・行数指定を検証する） |
| env_note.md | 環境確認メモ（2027-01-01）: python3 / git の実際の結果 |
| generate_failure_manifest.py | 役割: failures/ 内のMDファイルから要件名・ファイルパス・更新日を抽出し manifest.json を生成する |
| log_pr.py | PR送信履歴を JSON 行として logs/pr_history.log に追記するツール。 |
| patch_apply_record.md.template | （説明なし） |
| patch_summary.py | Patch summary generator: reads a diff (file path or inline text) and prints a human-readable summary |
| path_guard.py | 役割: 自動マージ（段階2-3）の変更リストを安全か判定する。許可判定は is_safe（True/False）、禁止パス含有時にエラーを送出するのは assert_safe |
| pr_metadata.py | tools/pr_metadata.py: 修正内容（ファイル名・行範囲・理由）からPRタイトルと本文を生成する。 |
| pr_metric_logger.py | 変更行数、複雑度スコア、所要時間を記録するPRメトリクスロガー |
| pr_status.py | 役割: GitHub PR のステータス(open/merged/closed)とURLを取得するCLIツール |
| run_related_tests.py | 対象ファイルを import しているテストを特定して実行するスクリプト。 |
| safety_checklist.py | Self-change safety checklist: scan a proposed diff for import loops, exposed config paths, and hardc |
| sandbox.sh | 役割: Local diff sandbox のエントリポイント（python3 を探索して sandbox_runner.py を実行する） |
| sandbox_runner.py | 役割: リポジトリの隔離コピーを作り、差分を適用し、python3 の compile() で構文確認して pass/fail を出し、コピーを削除する。 |
| test_patch_generation.py | 役割: パッチ生成スクリプト（apply_patch.py 等）が標準的な .patch 形式を出力するかを、 |
| test_wrapper.py | 修正済みファイルに対応する unittest を python3 -m unittest で自動実行し、合格/不合格を表示するラッパー |
| weekly_proposal_report.py | 役割: 直近 7 日間に出された直し提案の件数と「成立（スキーマ検証済み・プルリクエスト化）」件数を数え、出力先のドキュメント（reports/weekly_proposal_report.md）へ要 |

#### util
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| fix_ledger.py | 直し提案の台帳: JSONL で 1 行 1 提案を追記し、今週の提案件数を返す。 |
| fix_proposal_schema.py | 直し提案（Proposal）JSON のスキーマ定義とバリデーション。 |
| gate_constants.py | 役割: 門番の共通定数定義（verdict 語彙とメトリクスキー名） |
| gate_eval.py | 役割: 門番の判定器。安全判定ルールファイルと classify_change を組み合わせて verdict を返す |
| gate_exception_handler.py | 役割: 門番判定器の例外・タイムアウト時にリトライし、ユーザー通知と再チェックスケジュールを行うフォールバックハンドラ。 |
| gate_reason.py | Role: generate short Japanese refusal or approval reason for gate changes |
| gate_schema.py | 役割: 門番判定器の出力 JSON が想定構造（verdict / reasons / metrics）を持つか検証する |
| interval_merge.py | 重なる区間をまとめる関数 (端点重複・不連続入力対応) |
| lru_cache.py | LRU Cache with capacity |
| midrun_trend.py | 役割: 要因集計サマリーや自己点検 CSV を読み、MIDRUN_CHECK_FAIL の件数が週次で増減しているかを print するユーティリティ |
| patch_schema.py | パッチペイロード JSON のスキーマ定義と検査（バリデーション）。 |
| patch_scope.py | 直し提案の差分テキストが self/ 以下のファイルだけを触り、変更行が 100 行以内であるかを検証するモジュール＋CLI |
| proposal_checker.py | 提案 JSON の機械的検証チェッカー（直し提案専用）。 |
| proposal_dedup.py | Proposal ID の重複検出ユーティリティ: 提案IDを既出IDリストに照合して dup/new を返す。 |
| proposal_diff.py | 提案 JSON から利用者確認用の unified diff 風テキストを生成するモジュール |
| safe_rules.py | 役割: 門番の安全判定ルールを定義する定義ファイル（gate_eval.py が読み込む） |
| safety_classify.py | 役割: 安全を変える変更かどうかを機械判定する分類器（SAFETY / ROUTINE） |
| string_patterns.py | （説明なし） |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| abort_summary.py | Abort summary generator module for token limit truncations |
| fail_dict_loader.py | 役割: 失敗要因コードから人間が理解できる説明文字列を返すローダー |
| patch_parser.py | パッチ差分のサイズ解析: 差分テキストから追加・削除行数を算出 |
| strip_comments.py | Python/Shell コード内のコメント行を除去して整形するユーティリティ。 |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| review.md | （説明なし） |
| apply_patch.py | 役割: memo_long_lines.md を読み、変更差分を `diff --git` 形式の changes.patch として生成するスクリプト |
| apply_patch.sh | 役割: .patch ファイルを対象リポジトリに適用し、適用前の git status と適用後の git diff --stat を標準出力に表示する |
| baseline_metrics.json | （説明なし） |
| branch-naming-check.py | Validate branch naming convention for PRs |
| build_stop_records_2w.py | 2週間の止まり記録（確認不合格・リピート・トークン上限）を実データから JSONL に正規化する。 |
| changes.patch | （説明なし） |
| check_gate_config.py | gate_config.example.json を読み込み、デフォルト値を検証するチェックスクリプト |
| cleanup_branch.sh | 役割: PR がマージ/クローズされた一時ブランチを確認し、git branch -D で削除してログに記録するスクリプト |
| completed.txt | （説明なし） |
| conflict-check.py | （説明なし） |
| diff-summary.md | Patch Diff Summary |
| diff-summary.py | パッチ差分ファイル (.patch) を解析し、変更ファイル名と行数の要約を diff-summary.md に出力するスクリプト。 |
| diff_review.txt | （説明なし） |
| diff_review_save.sh | 役割: コミット前の変更内容（差分）を抽出し、人間が見やすい形式でテキストファイルに保存するツール |
| extract_long_lines.py | 指定したしきい値以上の長さの行をファイルから抽出するスクリプト。 |
| extract_long_lines.txt | （説明なし） |
| gate_cases.json | （説明なし） |
| gate_checker.py | 役割: 門番チェッカー。変更内容を受け取り、安全に自動通過できる変更なら True を返す |
| gate_cli.py | 役割: 門番判定器の CLI ラッパー。変更対象ファイルのパス 1 つを受け取り、判定結果と終了コードを返す |
| gate_config.example.json | （説明なし） |
| gate_config.json | （説明なし） |
| gate_config.py | gate_config.py — 門番判定器のしきい値を gate_config.json から読み込むローダ |
| gate_demo.py | Role: 門番判定の端から端までのデモ。安全な変更は承認し、安全を変える変更は拒否する両ケースを出力する。 |
| gate_exit_codes.md | 門番判定器の終了コード仕様（gate_exit_codes.md） |
| gate_flow_doc.md | 門番の動作フロー（簡易ドキュメント） |
| gate_log_summary.py | 門番ログ集計スクリプト：JSONL の承認/拒否/エラー件数と拒否理由の分布を集計して表示する |
| gate_regression.py | 役割: 変更適用前の門番で使う回帰確認スクリプト。JSON入力のベースラインと現在値を比較し、回帰がなければPASS（終了コード0）を出力する。 |
| gate_report_formatter.py | 役割: 門番判定結果（安全/危険・理由・メトリクス差分）を利用者向け日本語サマリー（1段落プレーンテキスト）に整形する補助ユーティリティ |
| gate_schema.py | 役割: util/gate_schema.py をルートからも import できるようにする薄いシム |
| gate_schema_validator.py | 役割: gate/output_schema.py の判定結果検証器をルートから import できるようにする薄いシム |
| gate_timing.py | 役割: 門番判定器の判定処理時間を計測するスクリプト |
| generate_selfcheck_checks.py | （説明なし） |
| harness_mock.py | harness_mock: トークン監視（self.token_guard）を使って abort を数えるシミュレータ |
| ledger_test.jsonl | （説明なし） |
| lru_cache.py | LRUキャッシュ |
| memo_long_lines.md | ## tests/sample.py:10 |
| memo_long_lines.py | extract_long_lines.txt を読み込み、Markdown形式のメモファイルを生成する。 |
| merge_intervals.py | 区間をまとめる関数 |
| mock_llm.py | 役割: ダミーLLM応答を生成するモックファイル |
| notify_pr.py | PR 送信完了の通知メッセージを標準出力に残すスクリプト |
| patch.diff | （説明なし） |
| pr_body_template.md | （説明なし） |
| pr_branch_name.txt | （説明なし） |
| pr_meta.json | （説明なし） |
| readability_issue.md | 可読性問題の記録 (readability_issue.md) |
| regression_quick.py | 役割: マージ直後の5問クイック検証ゲート。固定問題ID5問をハーネス回答関数に渡し、正答/不正答と総合 PASS/FAIL を出力する（2週間比較より速い簡易ゲート） |
| regression_test_cases.json | （説明なし） |
| reject_summary.py | 拒否理由の種類ごとの件数を集計するユーティリティ |
| report_self_patch.py | report_self_patch.py — 週次レポート1件の集計と件数出力を提供するモジュール |
| run_harness_test.py | run_harness_test.py: harness_mock を使用して abort 回数を検証するスクリプト |
| run_import_test.py | （説明なし） |
| safety_gate_policy.py | Role: Safety gate policy – determines if a file change requires user approval or can be auto-approve |
| sample.patch | （説明なし） |
| sample.py | （説明なし） |
| sample_decision.json | （説明なし） |
| save_pr_meta.py | 役割: PR 番号・ブランチ名・作成日時を pr_meta.json に追記するスクリプト |
| self_file_list.txt | （説明なし） |
| self_md_files.txt | （説明なし） |
| self_py_files.txt | （説明なし） |
| selfcheck_report.py | 役割: 直近30件のタスク記録JSON（route/task_type/first_pass/knowledge）を読み、経路×タスク種別の初回合格件数をMarkdown表でstdoutに出す（対照群 |
| send_pr.py | 役割: changes.patch をステージしてコミット・プッシュし、GitHub 上に PR を作成するスクリプト |
| summary_generator.py | summary_generator.py: harness の中断時に截断出力の簡潔な要約を生成するユーティリティ |
| task_log.json | （説明なし） |
| test_import.py | （説明なし） |
| unsafe_fixtures.py | 役割: 安全を変える変更のテストフィクスチャを生成する |
| validate_sample_decision.py | 役割: gate_schema_validator.py の検証器がサンプルの正常/異常JSONを正しく判定するか確認する |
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
| improve-research.md | RESEARCH 作業の初回合格が低い原因と次からの決まり |

先頭に説明の無いファイルが 60 件あります（役割が分からないもの）。
