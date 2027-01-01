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

#### data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| post_merge_baseline.json | post-merge基準JSONサンプル（取り込み後の回帰チェック基準値） |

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
| gate_runbook.md | 自動マージ運用の手順書（runbook） |

#### docs/autonomy
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| FIX_CANDIDATES.md | 役割：1行直し候補3件のメモ（2027-01-01・作業探しの候補） |

#### docs/gate
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| contract.md | 門番 入出力の取り決め表 |

#### executor:/tasks/goal-rsi/.harness-scratch
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_reviewer.py | （説明なし） |

#### executor:/tasks/goal-rsi/gate
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| reviewer.py | LLM review layer: builds review prompts and parses verdicts from LLM text responses. |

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

#### helpers
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| file_existence.py | file_existence.py: helpers パッケージのファイル存在系ユーティリティ（存在確認の実体化） |
| file_existence_helper.py | file_existence_helper.py: ファイル存在確認を安全に行うヘルパー |
| missing_file_exception.py | missing_file_exception.py: ファイル不存在を示す例外 MissingFileException の定義 |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| audit_log.jsonl | （説明なし） |

#### reports
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| weekly_pipeline_20270101.txt | （説明なし） |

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
| bump_version.sh | バージョン番号を1つ上げるスクリプト |
| metrics_compare.py | metrics比較: ベースラインとの比較で回帰（改善失敗・トークン増加）を検出する |
| post_merge_check.py | 取り込み後リグレッションチェック: auto-merge 直後に実行し、問題集正答率と平均トークンの退行を検査する。 |
| post_merge_smoke.py | 役割: マージ直後にハーネス本体の主要モジュール3つ（エージェント起動・タスク読み込み・出力整形）が import できるか確認するスモークテスト。 |
| weekly_goal_check.py | Weekly goal check: auto-merge count in last 7 days and JSON regression check. |
| weekly_pipeline_report.py | scripts/weekly_pipeline_report.py — 週次集計: 自動マージ件数とトークン・中断回数の前週比（悪化 +10% で WARNING） |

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

#### tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| execution_time_baseline.json | （説明なし） |
| fixture_manifest.py | 回帰テスト用固定データファイルのSHA256マニフェストを生成・照合し、ドリフトを検出する。 |
| fixture_sha.json | （説明なし） |
| record_execution_time.py | 役割: tests/ 下の回帰テスト各メソッドの実際の実行時間を計測し、tests/execution_time_baseline.json に {test_name: seconds} で記録する。 |
| sample_trace.txt | （説明なし） |
| test_apply_check.py | tests/test_apply_check.py: apply_check.can_apply の物理適用可否（True/False）と PatchInput 風の受け渡しを検証する unittes |
| test_auto_merge_pipeline.py | 役割: input_parser→patch_validator→diff_stats→allowlist_paths を順に通過するゲート全件通過統合テスト（モックパッチ、tempfile 使用） |
| test_case_converter.py | case_converter.py の snake_to_camel / camel_to_snake の通常ケースを検証する単体テスト |
| test_gate_logger.py | gate/logger.py のテスト（既定 INFO レベルと LOG_LEVEL 環境変数による切替）。 |
| test_gate_pipeline.py | 役割: gate/pipeline.run_pipeline が小規模パッチを全ゲート通過させて 'auto_merge' を返すことを実物だけで検証する単体テスト。 |
| test_gatekeeper_ci_parser.py | gatekeeper_ci_parser のテスト |
| test_gatekeeper_integration.py | 門番判定プロセス全体の流れ（設定読み込み・パッチ解析・安全要件チェック・スコアチェック・レポート生成）をシミュレーションする統合テストスクリプト |
| test_gatekeeper_reporter.py | 門番判定結果レポート生成モジュールのテスト |
| test_input_parser.py | tests/test_input_parser.py: make_context() の出力構造を検証するunittest |
| test_lock_file.py | gate/lock_file.py の鍵（取得・解放・期限切れ追い出し・掛中拒否）を検証する unittest。 |
| test_loop_history.py | Tests for loop_history: normal, loop detection, no detection. |
| test_make_samples.py | tests/test_make_samples.py — tools/make_samples.py が見本パッチ 10 個を samples/ に書き出すことを確かめる。 |
| test_merge_history.py | gate/merge_history.py の週集計・0件・月初めのまたぎを検証する unittest。 |
| test_metrics_baseline.py | gate/metrics_baseline.py の基準値保存・読み込み・悪化判定を検証する unittest。 |
| test_output_loop_boundary.py | 役割: 出力ループ hard-cap 24000 トークンの直前・到達・超過の3境界テスト（中断メッセージとログ行を assert）。 |
| test_patch_dedupe.py | tests/test_patch_dedupe.py: patch_dedupe の指紋照合（同じ／似ている／新しい）と壊れた表への耐性を検証する unittest |
| test_patch_diff_parser.py | （説明なし） |
| test_patch_format.py | tests/test_patch_format.py: gate/patch_format.py（PatchInput・size_ok・from_dict/to_dict）の単体テスト |
| test_patch_parser.py | （説明なし） |
| test_patch_pipeline_smoke.py | 役割: 自己修正パイプライン（文脈抽出→unified diff→バグ報告検証→PR本文レンダリング）を順に実行する最小スモークテスト（題材: case_converter の連続アンダースコア bu |
| test_patch_size_guard.py | 役割: gate/patch_size_guard.py の is_small_patch / read_limit / get_overflow_info を unittest で確認する |
| test_patch_spec.py | tests/test_patch_spec.py: gate/patch_spec.py（パッチ形式規格）の単体テスト |
| test_pipeline_e2e.py | tests/test_pipeline_e2e.py — 自動マージパイプライン全ゲートを順に呼ぶ E2E テスト骨架（未実装ゲートは Mock 代替）。 |
| test_pr_body.py | tools/pr_body.py の build_pr_body を変更1件・複数件・情報不足の3通りで検証する unittest。 |
| test_repetition_detector.py | repetition_detector の単体テスト（繰り返しあり True・通常 False） |
| test_review_prompt.py | gate/review_prompt.py の make_review_request / omit_order を検証する unittest。 |
| test_reviewer_fallback.py | 役割: gate/reviewer_fallback.py の分別と「合格にせず保留へ回す」判定を4通りで確かめる。 |
| test_rollback_auto_merge.py | tests/test_rollback_auto_merge.py: gate/rollback_auto_merge.py の取り消し計画生成の安全検査テスト。 |
| test_safety.py | gate/safety.py の should_halt を検証する unittest。 |
| test_secret_scan.py | 役割: gate/secret_scan.py の検査結果（安全/危ない/行番号）を unittest で確認する。 |
| test_security_rules.py | self/security_rules.py の単体テスト |
| test_test_gate.py | tests/test_test_gate.py: gate/test_gate.py が 成功・失敗・時間切れ の3通りを別々の答えに分け、出力の先頭数行だけを残すことを確かめる unittest。 |
| test_test_runner.py | 役割: gate/test_runner.run_tests の合否・失敗分類を一時フォルダのテストで検証する |
| test_verdict_log.py | gate/verdict_log.py の追記・絞り込み・壊れ行無視を検証する unittest。 |
| test_verify_cmd_lint.py | 役割: self/tools/verify_cmd_lint.py の lint_commands の正常・異常ケーステスト。 |
| test_verify_post_merge.py | Unit tests for gate/verify_post_merge.py |
| timeout_config.json | （説明なし） |
| timeout_runner.py | 回帰テスト実行器: tests/timeout_config.json を読み込み、個別テストを per_test_seconds で強制終了する |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| broken_util.py | 自己修正パイプラインのfixtureとして、既知のoff-by-oneバグ（最後の要素を足し忘れる）を含む小規模ファイル |
| mock_e2e_patch.diff | （説明なし） |
| patch_small.diff | （説明なし） |
| regression_base.py | 回帰テスト基盤用：既知の正しい入力と期待出力を固定したベースデータ（3組） |
| repo_setup.py | 最小gitリポジトリを生成し patch1.patch を出力するフィクスチャ |
| sample_diff1.txt | （説明なし） |
| sample_small_patch.diff | （説明なし） |
| trigger_meta.json | （説明なし） |

#### tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| check_contract.py | 門番の取り決め表 docs/gate/contract.md の形を検査する（標準ライブラリのみ） |
| make_samples.py | tools/make_samples.py — 判定の試し用の見本パッチ 10 個を samples/ に書き出す。 |
| pr_body.py | tools/pr_body.py: 変更ファイル・追加削除行数・門番判定から取り込み用PR本文の文字を作る。 |
| verify_auto_merge_week.py | tools/verify_auto_merge_week.py: 週次自動マージ検証（過去7日のauto-mergeコミットと前週比指標を1行でPASS/FAIL）。 |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| central_logger.py | Central logger that writes timestamped messages to a unified log file |

#### work
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| midgoal_check_results.txt | （説明なし） |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| review.md | （説明なし） |
| VERSION | （説明なし） |
| a.py | 役割: パッチ提案の対象ファイル（self/tools/patch_proposal.py の PR 草稿のサンプル対象） |
| build_stop_records_2w.py | 2週間の止まり記録（確認不合格・リピート・トークン上限）を実データから JSONL に正規化する。 |
| case_converter.py | snake_case と camelCase の相互変換を行う公開関数（snake_to_camel / camel_to_snake） |
| gatekeeper_loader.py | ルート直下からの import 用シム: 実体は self/gatekeeper_loader.py |
| gatekeeper_reporter.py | 門番判定結果のレポート生成モジュール（ルートフォロキシ） |
| loop_predictor.py | 役割: self/loop_predictor.py をワークスペースルートから import 可能にする shim |
| merge_executor.py | パッチ情報を受け取り git コマンドで自動マージを試行するモジュール。 |
| merge_status.py | 役割: branch名を受け取り git log/rev-list で main へのマージ状態を判定する |
| midrun_check_analyzer.py | ルートからの import 用プロキシ: 実体は self/midrun_check_analyzer.py を読み込んで再エクスポート |
| outloop_flag.py | 役割: 直近200トークンから「出力ループ高頻度パターン3種」の兆候を0/1で判定する実行中フラグ（カタログ: self/docs/autonomy/output_loop_patterns.md）。 |
| plan_conflict.py | 並行タスクのファイル衝突判定: 進行中タスクと新提案タスクのファイルリストを比較し、共通ファイルがあれば exit 1 |
| regression_quick.py | 役割: マージ直後の5問クイック検証ゲート。固定問題ID5問をハーネス回答関数に渡し、正答/不正答と総合 PASS/FAIL を出力する（2週間比較より速い簡易ゲート） |
| sandbox_apply.py | 役割: 作業ディレクトリの一時コピーに diff を git apply し、2問のクイック検証を実行する隔離検証スクリプト |
| security_rules.py | パッチ内に含まれてはならない危険なシステム操作や不正な構文のパターンを検出するモジュール |
| self-diagnosis-selfdiag-01010740.md | 自己診断: 同じ原因の失敗 2 件（自動再開 3 回で停止: Model reached the output limit） |
| self-diagnosis-selfdiag-01010826.md | 自己診断: 1 件で 100 万トークンを超えた作業が 8 件 |
| self-diagnosis-selfdiag-01010913.md | 自己診断: 同じ原因の失敗 2 件（Couldn't read row #, col # from CursorWindow） |
| selfcheck_report.py | 役割: 直近30件のタスク記録JSON（route/task_type/first_pass/knowledge）を読み、経路×タスク種別の初回合格件数をMarkdown表でstdoutに出す（対照群 |
| subprocess.py | 役割: 検査コマンド互換用シム — subprocess.run(cmd, 追加引数リスト, ...) を許し、リスト要素を JSON 引数として標準サブプロセスに委譲する |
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

先頭に説明の無いファイルが 34 件あります（役割が分からないもの）。
