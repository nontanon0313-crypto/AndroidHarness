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
| ci.yml | GitHub Actions CI: Python lint and unit tests for push and pull_request. |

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

#### data/data/com.androidharness.executor/files/workspace/tasks/goal-rsi/scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| factor_lookup_demo.py | （説明なし） |

#### data/data/com.androidharness.executor/files/workspace/tasks/goal-rsi/utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: utils パッケージの初期化ファイル |

#### data_practice
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| practice1_json_path.py | 役目: 二層JSONから指定パス("outer"."inner")の値を安全に抜き出す |
| practice2_csv_sum.py | 役目: CSV3行から条件に一致する行の amount 合計を出す |
| practice3_flatten.py | 役目: null・型違い・欠損が混ざったJSON配列を安全に平らにする |
| test_practice.py | 役目: data_practice の練習3問の unittest（各2ケース、計6テスト） |

#### docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| gate_acceptance_runbook.md | 門番受け入れ手順書 |
| gate_checker_usage.md | gate_checker 使い方（Usage） |
| gate_ci_integration.md | gate CI統合ガイド |
| gate_decision_flow.md | 門番判定フロー設計メモ（1ページ） |
| gate_exit_codes.md | 門番判定器の終了コード仕様（gate_exit_codes.md） |
| gate_review_checklist.md | マージ前レビュー用 門番チェックリスト |
| gate_runbook.md | 自動マージ運用の手順書（runbook） |
| guard_stage2_plan.md | Stage 2 Gate Plan |
| interruption_summary.md | 中断・失敗理由の集計サマリー |
| pr_description.md | 役割：self/ 内の可読性改善候補行を簡潔にまとめた PR 説明ドキュメント（レビュー用資料） |
| regression_check.md | 回帰確認（gate_regression.py）の使い方 |
| self_patch_stage2_plan.md | Stage 2 Self-Patch Plan |

#### docs/autonomy
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| FIX_CANDIDATES.md | 役割：1行直し候補3件のメモ（2027-01-01・作業探しの候補） |

#### docs/fail_reasons
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| MIDRUN_CHECK_FAIL.md | MIDRUN_CHECK_FAIL 要因説明ファイルの役割: MIDRUN_CHECK_FAIL の具体的な失敗原因を整理する文書 |

#### docs/gate
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| contract.md | 門番 入出力の取り決め表 |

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

#### executor:/tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| self_md_files.txt | （説明なし） |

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
| __init__.py | ゲート関連モジュールのパッケージ。 |
| allowlist_paths.py | 自動マージの許可パス表: gate/・tests/・docs/ 配下を許可、ハーネス本体の主要ディレクトリと設定ファイルを禁止として判定する。 |
| apply_check.py | gate/apply_check.py: git apply --check でパッチを物理的に main へ載せる可否のみを True/False で返す（意味的衝突は conflict_check |
| auto_merge.py | gate/auto_merge.py — patch_dir を判定し、decide() が "auto" のときだけ git merge --no-edit を実行する自動マージ実行器 |
| auto_merge_config.py | 自動マージのガード・判定・ロールバック処理が import で参照する単一情報源 |
| auto_merge_trigger.py | gate/auto_merge_trigger.py: 全ゲート合格パッチを main に取り込む（merge + push、失敗時は巻き戻しハッシュを監査ログへ）。 |
| circuit_breaker.py | gate/circuit_breaker.py: 連続パイプライン失敗を状態ファイルに記録し、閾値連続失敗で PAUSED フラグを書く停止機構。 |
| commit_msg.py | gate/commit_msg.py: 自動マージのコミット文言（make_message）を作る道具。 |
| commit_tag_spec.py | gate/commit_tag_spec.py — 自動マージの識別 prefix と git tag 形式の単一の真の源 |
| config.json | （説明なし） |
| config.py | patchサイズ閾値の正の値（source of truth）を定義する設定ファイル。 |
| conflict_check.py | Merge-pre conflict detection: check whether a file has changes between a base commit and HEAD. |
| decision.py | gate/decision.py — 各チェックの戻り値を統合して門番の最終判定 make_decision を返し、auto/pr/reject をdecide する。 |
| diff_parse.py | unified diff 文字列を解析し、ファイル名・変更行数・合計変更行を返すパーサ |
| diff_stats.py | 役割: 差分の大小を機械判定する基礎関数（is_small / summarize） |
| eligible_paths.py | 自動マージで扱ってよいパスのホワイトリスト判定（util/・self/・tests/ など）。 |
| gate_config.py | gate/gate_config.py — ゲート判定で使う数値閾値の集中設定 |
| gate_types.py | 門番パイプラインでやり取りする共通データ構造。 |
| git_exec.py | git 実行共通ラッパー: 他の gate モジュールは git を直接 subprocess せず必ず run_git を呼ぶ。 |
| input_parser.py | gate/input_parser.py: パッチ差分・テスト結果・構文チェック結果を decision.py 用辞書に正規化する |
| lock_file.py | 自動マージの二重実行を防ぐ取扱い鍵: 取得・解放・期限切れ追い出し・掛中拒否を gate/lock_file.py が提供する。 |
| logger.py | gate処理用ロガー: 標準loggingをラップした get_logger(name) を提供し、LOG_LEVEL環境変数で出力レベルを切り替える。 |
| merge_executor.py | 全ゲート合格後のパッチを main に自動マージ&プッシュする実行モジュール。 |
| merge_guard.py | merge 直前の安全ガード: 未 commit 変更・対象ブランチの存在・直前 commit hash の保存を pre_merge_check() が行う。 |
| merge_history.py | gate/merge_history.py: コミット履歴文から自動マージの件数を数え、日別・週別集計と最終取り込み日を返す。 |
| merge_journal.py | gate/merge_journal.py: 自動マージの記録を gate/merge_journal.jsonl に1行1件で追記し、週数を指定して直近分を読む。 |
| metrics_baseline.py | 週次指標（点数・平均トークン・中断回数）の基準値を1ファイルに溜め、今週と先週を比べる worse_than() を提供する。 |
| output_schema.py | gate/output_schema.py: 門番判定結果の共通スキーマ（REQUIRED_KEYS・validate_result・sample_ok）を定義する。 |
| patch_analyzer.py | 役割: unified diff 文字列から変更量を数える純関数 analyze() |
| patch_dedupe.py | gate/patch_dedupe.py: 差分から追加行・削除行の指紋を作り、作業場所内の json 既入表と照合して「同じ／似ている／新しい」を返す |
| patch_diff_parser.py | （説明なし） |
| patch_format.py | gate/patch_format.py: ゲート入力パッチの形式定義（PatchInput データクラスと from_dict/to_dict、50行・1ファイル制約の size_ok 判定） |
| patch_input.py | 役割: unified diff ファイルの入口検証（patch_spec/サイズ規格準拠）と parse_patch(path) 提供パイプライン投入辞書生成 |
| patch_size_guard.py | 役割: diff文字列を受け取り「1ファイル・50行以内か」を判定するサイズガードと超過情報取得 |
| patch_spec.py | gate/patch_spec.py: 自動マージ対象パッチの文字列形式（ヘッダ行・対象パス・変更ブロック・末尾マーカ）を定義する共通規格。 |
| patch_validate.py | gate/patch_validate.py — unified diff の事前検証（ファイル数・行数のサイズガード）。 |
| patch_validator.py | gate/patch_validator.py — パッチ文字列の機械前チェック（構文・サイズ・許可パス。LLM 不使用の第一段）。 |
| pipeline.py | gate/pipeline.py: ゲート順序を司るパイプライン本体（input_parser→patch_validator→allowlist_paths→diff_stats→秘密情報検査→テス |
| pipeline_dry_run.py | gate/pipeline_dry_run.py: git merge を行わず size_check→apply_check→conflict_check→fingerprint の4ゲートを順に実 |
| policy.json | （説明なし） |
| revert.py | gate/revert.py — 指定コミットを git revert し、差分サイズを再検証して結果を JSON で出力するゲート |
| review_prompt.py | 役割: パッチ情報を差し込んだ自動レビュー依頼文を作り、長すぎる場合に何を先に省くかを決める。 |
| reviewer.py | LLM review layer: builds review prompts and parses verdicts from LLM text responses. |
| reviewer_fallback.py | 役割: レビュー層が返答しなかった時（空・解析失敗・時間切れ）の扱いを一律に決める。 |
| rollback.py | gate/rollback.py: 監査ログ（logs/audit_log.jsonl）の巻き戻し点から自動マージを取り消す |
| rollback_auto_merge.py | gate/rollback_auto_merge.py: 自動マージの取り込み記録から「元の内容に戻す手順のリスト」を作る（実行はしない）。 |
| run_pipeline.py | gate/run_pipeline.py: validator→diff_stats→conflict_check→allowlist→pre-test→auto_merge_trigger→post |
| runner.py | gate/runner.py: パイプライン骨組み（classify→decision→result を順に実行、dry-run 要約を返す）。 |
| safety.py | 連敗停止判断: merge_log.py が記録した直近3件の post_verify から halt 判定を行う。 |
| scheduler.py | gate/scheduler.py: スケジュール実行ループ（サーキットブレーカー確認→FIFO先頭パッチを自動マージ→結果をJSONL記録）。 |
| secret_scan.py | 役割: パッチ本文を走査し、秘密情報・危なげな書き方の行番号と理由を返すゲート検査。 |
| size_check.py | パッチのサイズ検査: 1ファイル・差分50行以内かを判定するゲート関数 |
| stop_flag.py | 合図ファイルで止める非常停止: gate/stop_flag.py が write_halt / is_halted / halt_reason を提供する。 |
| test_gate.py | gate/test_gate.py: テスト対象を一時フォルダに写して python3 -m unittest をサブプロセスで動かし、成功・失敗・時間切れの3通りに分けて返す。 |
| test_runner.py | 役割: 対象フォルダの単体テストを python3 -m unittest で実行し合否と失敗分類を返す回帰検査ランナー |
| trigger.py | gate/trigger.py: 自動マージ対象判定関数。1ファイルかつ追加+削除合計50行以内なら True、超過時は (False, 理由文字列) を返す。 |
| trigger_rules.py | Defines the route() function that decides auto vs manual merge handling. |
| verdict_log.py | 門番の合否判定を1行1記録のJSONL（logs/gate_verdict.jsonl）に追記・絞り込み読み込みするモジュール。 |
| verify_post_merge.py | Merge post-verification: py_compile + self/ unit tests for the merged file. |

#### home/user/logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| gate_decisions.log | （説明なし） |
| gate_logging.py | Role: Gate decision logger – structured JSON Lines logging with log rotation |

#### home/user/scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| baseline_validator.py | Role: Baseline validator module |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| audit_log.jsonl | （説明なし） |
| gate_decisions.log | （説明なし） |
| pr_history.log | （説明なし） |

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
| auto_review_trigger.py | 役割: trigger_review(pr_number) -> dict を定義し、REVIEW タスクをキューに投げるための JSON 構造を組み立てて返す。実際の実行はハーネス側のリスナーが読む |
| baseline_metrics.json | （説明なし） |
| baseline_validator.py | Role: 門番ベースライン検証モジュール — validate(params: dict) -> dict が唯一の契約 |
| bump_version.sh | バージョン番号を1つ上げるスクリプト |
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
| metrics_compare.py | metrics比較: ベースラインとの比較で回帰（改善失敗・トークン増加）を検出する |
| post_merge_check.py | 取り込み後リグレッションチェック: auto-merge 直後に実行し、問題集正答率と平均トークンの退行を検査する。 |
| post_merge_smoke.py | 役割: マージ直後にハーネス本体の主要モジュール3つ（エージェント起動・タスク読み込み・出力整形）が import できるか確認するスモークテスト。 |
| proposal_weekly_log.py | 役割: 直し提案の出し/マージ/却下の結果を JSONL ログに記録し、週次に件数と結果を集計して表示する。 |
| regression_compare.py | （説明なし） |
| regression_summary.py | 役割: 回帰確認（点数・トークン・中断率）の比較結果を1行で要約し、悪化があれば非ゼロ終了するサマリスクリプト |
| validate_baseline.py | validate_baseline.py — ベースラインJSONの必須キーと数値有効性を検証する |
| weekly_goal_check.py | Weekly goal check: auto-merge count in last 7 days and JSON regression check. |
| weekly_pipeline_report.py | scripts/weekly_pipeline_report.py — 週次集計: 自動マージ件数とトークン・中断回数の前週比（悪化 +10% で WARNING） |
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
| gate_decision_logger.py | 門番判断ログ：JSONL 追記ロガー（門番の判断結果を1行1件で追記・全件読み戻し） |
| gate_log_rotate.py | 門番ログ記録：ローテーション |

#### test_pr_repo
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| .gitmodules | （説明なし） |
| README.md | test_pr_repo |

#### test_repo/.github
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| pull_request_template.md | PRテンプレート：ハーネス記述項目（修正理由、影響範囲、確認方法）を明示する |

#### tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample.py | 役割: パッチ適用テスト用サンプルファイル（前バージョン） |
| sample_new.py | 役割: パッチ適用テスト用サンプルファイル（後バージョン） |
| test_apply_check.py | tests/test_apply_check.py: apply_check.can_apply の物理適用可否（True/False）と PatchInput 風の受け渡しを検証する unittes |
| test_apply_patch.py | 役割: apply_patch.py の単体テスト |
| test_auto_merge_pipeline.py | 役割: input_parser→patch_validator→diff_stats→allowlist_paths を順に通過するゲート全件通過統合テスト（モックパッチ、tempfile 使用） |
| test_extract_long_lines.py | extract_long_lines.py の単体テスト。サンプルファイルを用意し長い行数を assert で確認する。 |
| test_factor_dict.py | 失敗要因辞書の整合性検証テスト（tests/test_factor_dict.py） |
| test_fail_pattern_parser.py | 役割: self/analysis/fail_pattern_parser.py の要因抽出ロジックと |
| test_failure_dict.py | 失敗要因 MD ファイルのスキーマ整合性を検証する unittest（tests/test_failure_dict.py） |
| test_feeling_classify.py | 役割: self/management/feeling_classify.py の classify() を単体テストし、過去20件のレコードが3分類（軽微・要注意・停止）のいずれかに必ず帰属すること |
| test_gate_checker_errors.py | 役割: 門番判定器（evaluate_change）の異常系テスト。不正入力でも例外を出さず安全側へ倒れることを検証する。 |
| test_gate_checker_safe.py | 役割: 門番チェッカー（gate_checker）に既知の安全な変更スニペットを与え True が返ることを確かめる単体テスト |
| test_gate_eval.py | 役割: 門番(evaluate_change / classify_change)を data/gate_scenarios.json のシナリオで検証する単体テスト |
| test_gate_integration.py | 役割: 門番判定器の結合テスト。gate_eval.evaluate_change をテストデータに通し、安全/危険の両シナリオを検証する。 |
| test_gate_logger.py | gate/logger.py のテスト（既定 INFO レベルと LOG_LEVEL 環境変数による切替）。 |
| test_gate_pipeline.py | 役割: gate/pipeline.run_pipeline が小規模パッチを全ゲート通過させて 'auto_merge' を返すことを実物だけで検証する単体テスト。 |
| test_gate_regression.py | 役割: 回帰判定スクリプト gate_regression.check_regression の閾値比較・ボーダー・異常入力を検証する単体テスト |
| test_gate_unknown_change.py | 役割: 門番が「未知の変更」を安全側（利用者確認・拒否寄り）に倒すことを検証する単体テスト |
| test_gate_unsafe.py | 役割: 門番が安全を変える変更を拒否すること・安全な変更は通すことを確かめる単体テスト |
| test_input_parser.py | tests/test_input_parser.py: make_context() の出力構造を検証するunittest |
| test_interval_merge.py | interval_merge.py の端点重複・不連続入力テスト |
| test_lock_file.py | gate/lock_file.py の鍵（取得・解放・期限切れ追い出し・掛中拒否）を検証する unittest。 |
| test_lru.py | LRU Cache tests |
| test_make_samples.py | tests/test_make_samples.py — tools/make_samples.py が見本パッチ 10 個を samples/ に書き出すことを確かめる。 |
| test_merge_history.py | gate/merge_history.py の週集計・0件・月初めのまたぎを検証する unittest。 |
| test_metrics_baseline.py | gate/metrics_baseline.py の基準値保存・読み込み・悪化判定を検証する unittest。 |
| test_patch_dedupe.py | tests/test_patch_dedupe.py: patch_dedupe の指紋照合（同じ／似ている／新しい）と壊れた表への耐性を検証する unittest |
| test_patch_diff_parser.py | （説明なし） |
| test_patch_format.py | tests/test_patch_format.py: gate/patch_format.py（PatchInput・size_ok・from_dict/to_dict）の単体テスト |
| test_patch_proposal.py | tests/test_patch_proposal.py: self_tools/patch_proposal.py（直し提案スキーマ）の単体テスト |
| test_patch_schema.py | tests/test_patch_schema.py: util/patch_schema.py（パッチペイロードの検査関数 validate）の単体テスト |
| test_patch_size_guard.py | 役割: gate/patch_size_guard.py の is_small_patch / read_limit / get_overflow_info を unittest で確認する |
| test_patch_spec.py | tests/test_patch_spec.py: gate/patch_spec.py（パッチ形式規格）の単体テスト |
| test_pipeline_e2e.py | tests/test_pipeline_e2e.py — 自動マージパイプライン全ゲートを順に呼ぶ E2E テスト骨架（未実装ゲートは Mock 代替）。 |
| test_pr_body.py | tools/pr_body.py の build_pr_body を変更1件・複数件・情報不足の3通りで検証する unittest。 |
| test_repo_reader.py | tests/test_repo_reader.py - self_tools/repo_reader.py のテスト。 |
| test_review_prompt.py | gate/review_prompt.py の make_review_request / omit_order を検証する unittest。 |
| test_reviewer_fallback.py | 役割: gate/reviewer_fallback.py の分別と「合格にせず保留へ回す」判定を4通りで確かめる。 |
| test_rollback_auto_merge.py | tests/test_rollback_auto_merge.py: gate/rollback_auto_merge.py の取り消し計画生成の安全検査テスト。 |
| test_safety.py | gate/safety.py の should_halt を検証する unittest。 |
| test_secret_scan.py | 役割: gate/secret_scan.py の検査結果（安全/危ない/行番号）を unittest で確認する。 |
| test_self_patch_report.py | tests/test_self_patch_report.py — report_self_patch の1件集計と件数出力を検証するテスト |
| test_some_file.py | tests/test_some_file.py — self/some_file.py の回帰テスト |
| test_string_patterns.py | （説明なし） |
| test_test_gate.py | tests/test_test_gate.py: gate/test_gate.py が 成功・失敗・時間切れ の3通りを別々の答えに分け、出力の先頭数行だけを残すことを確かめる unittest。 |
| test_test_runner.py | 役割: gate/test_runner.run_tests の合否・失敗分類を一時フォルダのテストで検証する |
| test_verdict_log.py | gate/verdict_log.py の追記・絞り込み・壊れ行無視を検証する unittest。 |
| test_verify_post_merge.py | Unit tests for gate/verify_post_merge.py |
| test_weekly_proposal_report.py | tests/test_weekly_proposal_report.py: self_tools/weekly_proposal_report.py の単体テスト |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| mock_e2e_patch.diff | （説明なし） |
| patch_small.diff | （説明なし） |
| repo_setup.py | 最小gitリポジトリを生成し patch1.patch を出力するフィクスチャ |
| sample_diff1.txt | （説明なし） |
| sample_small_patch.diff | （説明なし） |
| trigger_meta.json | （説明なし） |

#### tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_commit.py | 役割: 可読性改善パッチ適用後の git add・git commit を自動実行し、失敗時は標準出力にエラーを出力するスクリプト |
| branch_validator.sh | ブランチ命名規則バリデータ: ブランチ名がプロジェクト規則に合致するか検証する |
| check-fixme.py | FIXME 監視スクリプト |
| check_contract.py | 門番の取り決め表 docs/gate/contract.md の形を検査する（標準ライブラリのみ） |
| check_patch_apply.py | 役割: パッチ適用可否の事前判定（git apply --check 等で現在のソースに競合なく適用可能か判定する） |
| check_pr.py | Role: check_pr - Verify GitHub pull request status |
| check_syntax.py | Syntax check tool using py_compile. Returns 0 on success, 1 on error. |
| detect_spillover.py | Dependency Spillover Detector: Detects unintended cross-file imports outside target module. Analyzes |
| diff-summary.py | Patch diff summary generator: reads a .patch file and outputs markdown summary with file names and l |
| diff_simulator.py | サンドボックス用差分シミュレータ — 2つのファイル間の差分を実リポジトリに触れずにシミュレートする。 |
| diff_validator.py | 役割: Unified Diff 形式の静的検証（git apply が受け入れられるかヘッダー・行数指定を検証する） |
| generate_failure_manifest.py | 役割: failures/ 内のMDファイルから要件名・ファイルパス・更新日を抽出し manifest.json を生成する |
| log_pr.py | PR送信履歴を JSON 行として logs/pr_history.log に追記するツール。 |
| make_samples.py | tools/make_samples.py — 判定の試し用の見本パッチ 10 個を samples/ に書き出す。 |
| patch_summary.py | Patch summary generator: reads a diff (file path or inline text) and prints a human-readable summary |
| path_guard.py | （説明なし） |
| pr_body.py | tools/pr_body.py: 変更ファイル・追加削除行数・門番判定から取り込み用PR本文の文字を作る。 |
| pr_metadata.py | tools/pr_metadata.py: 修正内容（ファイル名・行範囲・理由）からPRタイトルと本文を生成する。 |
| pr_status.py | 役割: GitHub PR のステータス(open/merged/closed)とURLを取得するCLIツール |
| run_related_tests.py | 対象ファイルを import しているテストを特定して実行するスクリプト。 |
| safety_checklist.py | Self-change safety checklist: scan proposed diff for import loops, exposed config paths, and hardcod |
| sandbox.sh | 役割: Local diff sandbox のエントリポイント（環境依存の git に依存せず python3 のみで完結） |
| sandbox_runner.py | 役割: リポジトリの隔離コピーを作り、差分を適用し、python3 の compile() で構文確認して pass/fail を出し、コピーを削除する。 |
| test_patch_generation.py | 役割: パッチ生成スクリプト（apply_patch.py 等）が標準的な .patch 形式を出力するかを、 |
| test_wrapper.py | 修正済みファイルに対応する unittest を python3 -m unittest で自動実行し、合格/不合格を表示するラッパー |
| verify_auto_merge_week.py | tools/verify_auto_merge_week.py: 週次自動マージ検証（過去7日のauto-mergeコミットと前週比指標を1行でPASS/FAIL）。 |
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
| fail_dict_loader.py | 役割: 失敗要因コードから人間が理解できる説明文字列を返すローダー |
| patch_parser.py | パッチ差分のサイズ解析: 差分テキストから追加・削除行数を算出 |
| strip_comments.py | Python/Shell コード内のコメント行を除去して整形するユーティリティ。 |

#### work
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| midgoal_check_results.txt | （説明なし） |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| review.md | （説明なし） |
| VERSION | （説明なし） |
| apply_patch.py | 役割: memo_long_lines.md を読み、変更差分を `diff --git` 形式の changes.patch として生成するスクリプト |
| baseline_metrics.json | （説明なし） |
| build_stop_records_2w.py | 2週間の止まり記録（確認不合格・リピート・トークン上限）を実データから JSONL に正規化する。 |
| changes.patch | （説明なし） |
| check_gate_config.py | gate_config.example.json を読み込み、デフォルト値を検証するチェックスクリプト |
| cleanup_branch.sh | 役割: PR がマージ/クローズされた一時ブランチを確認し、git branch -D で削除してログに記録するスクリプト |
| completed.txt | （説明なし） |
| conflict-check.py | （説明なし） |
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
| ledger_test.jsonl | （説明なし） |
| lru_cache.py | LRUキャッシュ |
| memo_long_lines.md | ## tests/sample.py:10 |
| memo_long_lines.py | extract_long_lines.txt を読み込み、Markdown形式のメモファイルを生成する。 |
| merge_executor.py | パッチ情報を受け取り git コマンドで自動マージを試行するモジュール。 |
| merge_intervals.py | 区間をまとめる関数 |
| merge_status.py | 役割: branch名を受け取り git log/rev-list で main へのマージ状態を判定する |
| notify_pr.py | PR 送信完了の通知メッセージを標準出力に残すスクリプト |
| outloop_flag.py | 役割: 直近200トークンから「出力ループ高頻度パターン3種」の兆候を0/1で判定する実行中フラグ（カタログ: self/docs/autonomy/output_loop_patterns.md）。 |
| patch.diff | （説明なし） |
| plan_conflict.py | 並行タスクのファイル衝突判定: 進行中タスクと新提案タスクのファイルリストを比較し、共通ファイルがあれば exit 1 |
| pr_body_template.md | （説明なし） |
| pr_branch_name.txt | （説明なし） |
| regression_quick.py | 役割: マージ直後の5問クイック検証ゲート。固定問題ID5問をハーネス回答関数に渡し、正答/不正答と総合 PASS/FAIL を出力する（2週間比較より速い簡易ゲート） |
| regression_test_cases.json | （説明なし） |
| reject_summary.py | 拒否理由の種類ごとの件数を集計するユーティリティ |
| report_self_patch.py | report_self_patch.py — 週次レポート1件の集計と件数出力を提供するモジュール |
| run_import_test.py | （説明なし） |
| safety_gate_policy.py | Role: Safety gate policy – determines if a file change requires user approval or can be auto-approve |
| sample.py | （説明なし） |
| sample_decision.json | （説明なし） |
| sandbox_apply.py | 役割: 作業ディレクトリの一時コピーに diff を git apply し、2問のクイック検証を実行する隔離検証スクリプト |
| save_pr_meta.py | 役割: PR 番号・ブランチ名・作成日時を pr_meta.json に追記するスクリプト |
| self-diagnosis-selfdiag-01010740.md | 自己診断: 同じ原因の失敗 2 件（自動再開 3 回で停止: Model reached the output limit） |
| self-diagnosis-selfdiag-01010826.md | 自己診断: 1 件で 100 万トークンを超えた作業が 8 件 |
| self-diagnosis-selfdiag-01010913.md | 自己診断: 同じ原因の失敗 2 件（Couldn't read row #, col # from CursorWindow） |
| self_file_list.txt | （説明なし） |
| self_md_files.txt | （説明なし） |
| self_py_files.txt | （説明なし） |
| selfcheck_report.py | 役割: 直近30件のタスク記録JSON（route/task_type/first_pass/knowledge）を読み、経路×タスク種別の初回合格件数をMarkdown表でstdoutに出す（対照群 |
| send_pr.py | 役割: changes.patch をステージしてコミット・プッシュし、GitHub 上に PR を作成するスクリプト |
| subprocess.py | 役割: 検査コマンド互換用シム — subprocess.run(cmd, 追加引数リスト, ...) を許し、リスト要素を JSON 引数として標準サブプロセスに委譲する |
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

先頭に説明の無いファイルが 69 件あります（役割が分からないもの）。
