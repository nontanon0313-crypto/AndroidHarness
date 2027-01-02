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

#### Tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample_log.txt.masked.txt | （説明なし） |

#### ai
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| forbidden_keywords.txt | enriched 2027-01-02T00:14:45Z |

#### ai/harness
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| risk_estimator.py | ai/harness/risk_estimator.py — パッチの差分行数と特定キーワードの有無からリスクレベル（低・中・高）を推定する tiny モジュール |

#### analysis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| monthly_trend.md | 月別 超過件数と平均使用量（monthly_trend） |
| output_loop_overlap.md | 出力ループと 100 万トークン超過の重なり調査 |
| self-patch-gate-spec.md | 安全な自分の直しの自動判定仕様（第一段階：判定仕様と記録の策定） |
| step_size_note.md | 作業を刻む目安サイズ（step_size_note） |
| token_overrun_audit.md | 100万トークン超過 5 件の特定と記録（token_overrun_audit） |

#### broken_code_samples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| 01_SyntaxError_unterminated_string.py | 役割: 失敗パターン1 — 文字列が閉じず SyntaxError になる壊しコード |
| 02_SyntaxError_missing_colon.py | 役割: 失敗パターン2 — 関数定義のコロン欠落で SyntaxError になる壊しコード |
| 03_runtime_zero_division.py | 役割: 失敗パターン3 — ゼロ除算による実行時エラー（ZeroDivisionError）の壊しコード |
| 04_runtime_name_error.py | 役割: 失敗パターン4 — 未定義変数参照による NameError の壊しコード |
| 05_import_module_not_found.py | 役割: 失敗パターン5 — 存在しないモジュールの import による ModuleNotFoundError の壊しコード |
| 06_runtime_type_error.py | 役割: 失敗パターン6 — 型違いの演算による TypeError の壊しコード |
| 07_runtime_index_error.py | 役割: 失敗パターン7 — 範囲外アクセスによる IndexError の壊しコード |
| 08_assertion_failure.py | 役割: 失敗パターン8 — 意図的に失敗する assert による AssertionError の壊しコード |
| README.md | broken_code_samples — 検証基盤の「不合格」判定テスト用サンプル |

#### checks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| env_snapshot.json | （説明なし） |
| test_inventory.json | （説明なし） |

#### data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| model_token_profile.csv | 役割: 作業種別ごとの平均トークンと失敗件数（過去の成績の記録・2027-01-02 時点） |
| retry_waste.csv | （説明なし） |
| stop_sample.jsonl | （説明なし） |
| token_overrun_summary.md | トークン超過の抜粋記録（原因・対策 1 件） |

#### docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ci_commands.md | 自動確認が動かす命令の一覧 |
| command_rewrite_notes.md | 間違えやすいコマンドの書き換え例集 |
| gate_signs.md | 門番用兆候メモ（トークン超過の前兆） |
| gate_verdict_schema.md | 門番の判定記録の形（gate verdict schema） |
| model_token_profile.md | モデル（作業種別）別 平均トークンと失敗プロファイル |
| overage_repro_protocol.md | 超過の再現実験手順 |
| overage_timeline.md | 超過作業の時系列メモ |
| overage_warning_draft.md | 大トークン作業の警告文案 |
| overflow_criteria.md | 100万トークン超過と数え方の基準（1枚） |
| overflow_labeling_rules.md | 超過原因のタグ名と付け方（overflow_labeling_rules） |
| overflow_sources.md | 超過5件の記録ファイルの目次（overflow_sources） |
| record_layout.md | 記録の置き場所と名の付け方 |
| retry_cutoff_rule.md | 再試行の打ち切りルール案（実行せず案のみ・既存の記録やスクリプトは変更していない） |
| retry_waste.md | どこで踏み直しているか（3行の結論） |
| task_split_guide.md | 大きい作業を分ける基準のシート |
| threshold_note.md | トークン閾値の選択メモ（threshold_note） |
| token_counting_scope.md | トークン計上の範囲（token_counting_scope） |
| token_measure_priority.md | 超過対策の優先度（token_measure_priority） |
| token_overage_summary.md | トークン超過対策要約（100万トークン超過の原因と対策） |
| trimmer_findings.md | 出力切り詰め器（tools/limit_lines.py）テスト結果メモ |
| verification_format.md | 検証結果ログの出力フォーマット定義 |

#### fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| patch_samples.py | 役割: 門番の練習用パッチ見本と、それぞれに期待する扱い（入れる／止める）と断り理由の合言葉の一覧 |

#### fixtures/trial_sample/patches
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| broken.diff | （説明なし） |
| good.diff | （説明なし） |

#### fixtures/trial_sample/src
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| calc.py | （説明なし） |

#### fixtures/trial_sample/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_calc.py | （説明なし） |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| overflow_sources_refresh.log | （説明なし） |
| patch_acceptance.csv | （説明なし） |
| verification_results.json | （説明なし） |

#### notes
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| overrun_cause_matrix.md | 100万トークン超過 5 件・原因カテゴリ早見表（overrun_cause_matrix） |
| overrun_prevention_checklist.md | 大トークン作業の再発防止チェックリスト |
| overrun_summary_5cases.md | 100万トークン超過 5 件・原因と対策の 1 枚要約（overrun_summary_5cases） |

#### patches
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| diff.txt | （説明なし） |

#### propose
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| proposal_sample.json | （説明なし） |

#### records
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| command_fixes.csv | （説明なし） |
| estimate_accuracy_pairs.csv | 役割: 開始前トークン概算（tools/token_estimate.py）と実績トークン値の対応表（tools/estimate_accuracy.py の入力） |
| mitigation_estimate.csv | （説明なし） |
| model_stats.csv | （説明なし） |
| overrun_cases.csv | 役割: オーバーラン事例の生データ（特定済み5件 × 段階別トークン記録、10行以上） |
| surge_steps.csv | （説明なし） |

#### research
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ast_analysis_notes.md | Python ast モジュールによる静的解析パターン調査メモ |

#### samples/gate_verdict
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| bad_consumption.json | （説明なし） |
| bad_empty_checks.json | （説明なし） |
| bad_missing_field.json | （説明なし） |
| bad_timestamp.json | （説明なし） |
| bad_unknown_reason.json | （説明なし） |
| bad_verdict.json | （説明なし） |
| good_allow.json | （説明なし） |
| good_block.json | （説明なし） |

#### schemas
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| decision_pipeline.json | （説明なし） |

#### scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: scripts パッケージの初期化（テストが scripts.check_overrun_record として読み込めるようにする）。 |
| basic_hygiene_check.py | 役割: 空白と文字コードの基本点検道具（タブと空白の混在・行末空白・UTF-8 で読めないバイト・末尾改行の不在をファイルごとに数える）。 |
| check_overrun_record.py | 役割: 記録ファイルから5件の項目名を数え、「対策」記述の有無で完成度（OK/不足）を判定する検査スクリプト。 |
| check_result_format.py | 役割: 検証結果 JSON が決められた書式（verification_format_sample.json と同じ構造）に従っているか検査する |
| check_stdlib_deps.py | 役割: Python ファイルの import 文を ast で集め、標準ライブラリ以外の依存がないか判定して状態と理由出行を表示する点検道具。 |
| check_stdlib_only.py | 役割: Pythonファイルのimport文を解析し、標準ライブラリのみを使用しているか点検するスクリプト |
| check_syntax.py | 構文チェックスクリプト: 指定したPythonファイルが構文的に正しいかを判定して標準出力に結果を出す。 |
| check_whitespace_encoding.py | 役割: 対象ファイルの末尾空白・行末文字（CRLF/LF）・文字コード（UTF-8 など）を点検し、問題があれば出力して終了コード 1 を返す道具。 |
| collect_tests.py | 役割: 作業場所内の Python ファイルを走査し、test のクラスを持つものと直接動かせるものを一覧化し、checks/test_inventory.json に種類・パス・実行コマンドを書き出 |
| compare_before_after.py | compare_before_after: 修正前と修正後のテスト結果を比較し、後退（回帰）があるかを判定する |
| crosscheck_overflow.py | 役割: 記録（self/overflow_cases.py の5件）の数値と在りか一覧（docs/overflow_sources.md）を突き合わせ、一致・不一致を1行ずつ出す照合表。 |
| enrich_keywords.py | 役割: 直近拒否されたパッチからキーワードを抽出し、ai/forbidden_keywords.txt に追記・去重するスクリプト。 |
| env_snapshot.py | 役割: 実行環境（Python のバージョン・実行場所・日付・対象ファイル数）を記録して checks/env_snapshot.json に書き出す道具。 |
| gen_dashboard.py | 週次ダッシュボード生成: CSV 入力を集計 JSON に変換し、トレンド線を計算する |
| integrated_verification.py | 役割: 各个別検証スクリプト（構文・空白/文字コード・標準ライブラリ依存）を順に呼び出し、結果を集計して JSON レポート 1 件にまとめる統合検証の枠組み。 |
| isolate_candidate.py | 役割: 検証対象ファイルを隔離フォルダへコピーし、コピー先パスを標準出力に出す道具。 |
| list_modified_files.py | scripts/list_modified_files.py: 基準内容（git の直前状態または保存したもとの内容）と比べ、内容が変わった Python ファイルだけを行い、パスを1行1個で出す道具 |
| model_token_profile.py | 役割: data/model_token_profile.csv を読み、種別ごとの平均トークンと失敗構成を集計して docs/model_token_profile.md を書き出す |
| model_token_stats.py | 役割: logs.csv を読み込み、モデルごとの平均トークン数と失敗件数を集計して records/model_stats.csv に書き出す |
| overrun_breakdown.py | 役割: records/overrun_cases.csv を読み、段階別/原因カテゴリ別のトークン内訳を集計して print する |
| patch_risk_score.py | 役割: 差分の行数を数えてパッチのリスクスコアを出力する |
| patch_size_limit.py | パッチの変更規模（変更ファイル数と行数）が安全な範囲かを判定し、大きすぎる直しを断る基準を与えるスクリプト |
| record_environment.py | 役割: 検証実行時の Python バージョンや OS などの環境情報を JSON で記録するスクリプト（再実行不能時の原因切り分け用） |
| retry_waste_scan.py | 役割: 失敗記録（MIDRUN_CHECK_FAIL・TASK_FAILED・OUTPUT_LOOP・VERIFICATION_FAILED・中断の種類）を読み、失敗種別ごとの件数・再実行回数・1回あ |
| rollback_record.py | 安全でない直し（パッチ）を入れたときに、直しの内容と元に戻す手順を自動で記録する器 |
| run_timed_check.py | 役割: subprocess でコマンドを制限秒数の内側に実行し、超過したら打ち切って経過秒数を出す道具。 |
| safety_block_matcher.py | 役割: 差分ファイルを読み、危険キーワードの出現を検出してブロック判定を出す安全ブロックマッチャー |
| select_changed_files.py | scripts/select_changed_files.py: 修正前後のファイル差分から、検査が必要なファイルだけを選び出し、パスを1行1個で出す道具。 |
| timeout_run.sh | 役割: コマンドを指定秒数のタイムアウト付きで実行し、時間超過時に終了コード 124 を返すラッパー |
| token_budget_guard.py | トークン残量ガード: 上限トークンと消費量から残り割合を計算し、3段階の判定を返す。 |
| undo_patch.py | 直しが変えたファイルと消し方を書いたCSVを読み、取り消し手順を1行ずつ印字する器。既定は dry-run で上書きしない。 |
| validate_verification_config.py | 役割: verification_config_schema.json に従って検証設定ファイル（verify_config.json 形式）の妥当性を自動検査する道具。 |
| verification_result_logger.py | 役割: 自動検証の「合格/不合格」判定とエラー内容を JSON 形式で logs/verification_results.json に追記保存する道具 |
| verify_config.py | 役割: 検証共通設定（verify_config.json）を読み込み・検証して VerifyConfig を返す道具。 |
| verify_plan.py | 役割: 実行はせず、候補ファイルと設定から「行ごとの実行計画」を組み立てて標準出力へ出す dry-run 道具。 |
| weekly_metrics.py | weekly.log から各パッチのトークン消費・問題集点数・中断・安全ブロック件数を集計し JSON を出力するスクリプト |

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
| __init__.py | 役割: tests フォルダを package として扱い、作業場所の一番上からの import を可能にする。 |
| broken_code_example.py | 検証ツールが「不合格」を正しく検出できるか確かめるための、意図的に壊したコード例。 |
| broken_import.py | 役割: 検証基盤が「失敗」を検知できるか確かめるための、意図的なインポートエラーを含むサンプル。 |
| broken_syntax.py | 役割: 検証基盤が「失敗」を検知できるか確かめるための、意図的な文法エラーを含むサンプル。 |
| sample_invalid.py | 構文チェック・テスト実行の動作確認に使う「誤った」Pythonコードのサンプル |
| sample_stats.tsv | （説明なし） |
| sample_valid.py | 構文チェック・テスト実行の動作確認に使う「正しい」Pythonコードのサンプル |
| test_basic_hygiene_check.py | 役割: scripts/basic_hygiene_check.py の単体テスト（不良の見本ファイルを自作して検出を確認する）。 |
| test_check_overrun_record.py | 役割: 記録の完成度検査スクリプト（scripts/check_overrun_record.py）の判定が切り替わることを確かめるテスト。 |
| test_check_proposal.py | 役割: tools/check_proposal.py の単体テスト（項目揃いの合格と項目抜けの不合格を確認） |
| test_check_stdlib_deps.py | 役割: scripts/check_stdlib_deps.py の単体テスト（正常見本と外部ライブラリ見本の判定切替を確かめる）。 |
| test_collect_tests.py | 役割: scripts/collect_tests.py が、作業場所内に置いた見本ファイルから正しく一覧を作れることを確かめる単体テスト。 |
| test_compact_history.py | tools/compact_history.py の unittest：短さの低下と直前の内容保持 |
| test_dup_patch_check.py | tests/test_dup_patch_check.py — 既に入った直しと同じ範囲を変える提案を重複として列挙する器のテスト |
| test_env_snapshot.py | 役割: scripts/env_snapshot.py が書いた checks/env_snapshot.json に必須の語（キーと値）が入っていることを確かめる単体テスト。 |
| test_fail_codes.py | verify/fail_codes.classify の場合分けテスト: 5 種類の代表入力で正しい code を返すか |
| test_gate_reason_codes.py | tools/gate_reason_codes.py の自動テスト: 合言葉ごとの日本語文・重要度と未登録合言葉の扱いを確かめる |
| test_impact_map.py | 役割: tools/impact_map.py が読み込み文から依存を正しく反向きにまとめることを小さな袋で確かめる unittest |
| test_isolation.py | 役割: 検証用スクリプトが作業ディレクトリを汚染しないよう、shutil で一時コピーしたファイルに対して検証する仕組みを確かめるテスト |
| test_limit_lines.py | tools/limit_lines.py の unittest：通常・超過・空入力の3通り |
| test_list_modified_files.py | tests/test_list_modified_files.py: 差分のある Python ファイル選び（scripts/list_modified_files.py）の単体テスト。 |
| test_mock_verification.py | 役割: 実際のコード修正を伴わずに、検証基盤が「文法エラー」と「テスト失敗」を検知能否をシミュレーションする単体テスト。 |
| test_output_trimmer.py | tools/limit_lines.py（出力切り詰め器）の unittest：空入力・ちょうど上限・1行超過・日本語の長い行 |
| test_overrun_breakdown.py | 役割: scripts/overrun_breakdown.py の内蔵テストデータによる出力検証（sys.path を追加して import） |
| test_patch_copy_trial.py | 役割: tools/patch_copy_trial.py の patch_plan() をunittestで検証する |
| test_patch_samples.py | 役割: fixtures/patch_samples.py の見本パッチの形と、期待する扱いの一覧の一致を確かめるテスト |
| test_patch_scope.py | tools/patch_scope.py のテスト: 規模の内外と境目（ちょうど 2 ファイル・100 行）の判定を確かめる。 |
| test_proposal_check.py | 役割: tools/proposal_field_check.py の単体テスト（正しい・不足・型違い・空値を確かめる） |
| test_protected_paths.py | 役割: tools/protected_paths.py の止め対象判定のテスト（一致・不一致・正規化・root）。 |
| test_regression_checker.py | 役割: regression_checker.py（修正前後比較による性能退行検知）の比較ロジックの単体テスト。 |
| test_run_timed_check.py | tests/test_run_timed_check.py |
| test_safety_block.py | 役割: keyword_matcher.py の安全ブロック（断りキーワード照合）テスト。 |
| test_split_hint.py | tests/test_split_hint.py — tools/split_patch_hint.py の小さい直し・大きい直し・空入力の3通りを確かめる |
| test_step_budget.py | 上限内有り続けられる / 超過で打ち切り / 上限0で即打ち切り を検証する。 |
| test_syntax_checker.py | verify/syntax_checker.py（compileベースの構文判定）の単体テスト |
| test_timeout_wrapper.py | tests/test_timeout_wrapper.py |
| test_token_budget_guard.py | トークン残量ガード（scripts/token_budget_guard.py）の判定テスト。 |
| test_token_estimate.py | 役割: tools/token_estimate.py の概算関数と警告を unittest で確認する（小さい入力・大きい入力の2ケース） |
| test_token_stats.py | 役割: モデル別平均（scripts/model_token_stats.py）と月別集計（tools/trend_by_month.py）を |
| test_trend.py | 役割: tools/trend_by_month.py の月別集計（超過件数・平均使用量・増減行・markdown 出力）を unittest で確認する。 |
| test_undo_patch.py | scripts/undo_patch.py のテスト。行数分だけ手順が並ぶこと、本実行指定でも元ファイルが残ること、空入力で0件と出ること。 |
| test_verdict_router.py | tools/verdict_router.py の自動テスト: はっきり断る・はっきり通す・判断不能の入力の結果を確かめる |
| test_verification_result_logger.py | 役割: scripts/verification_result_logger.py（検証結果 JSON 保存機能）の単体テスト |
| test_verify_config.py | tests/test_verify_config.py |
| test_verify_patch_error_handling.py | 役割: verify_patch.py のエラーハンドリング（詳細エラーメッセージ出力）を確認するテスト |
| test_verify_plan.py | 役割: scripts/verify_plan.py（dry-run の実行計画表示道具）の単体テスト。 |
| test_weekly_metrics_snapshot.py | tests/test_weekly_metrics_snapshot.py — tools/weekly_metrics_snapshot.py の動作確認テスト |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| stdlib_deps_external.py | 役割: 点検道具の異常系見本（標準ライブラリ以外の名前を含む。実行しないこと） |
| stdlib_deps_ok.py | 役割: 点検道具の正常系見本（標準ライブラリの import のみ） |
| timed_fast_fail.py | 役割: 終了コード 3 で失敗するフィクスチャ（run_timed_check の不合格判定テスト用）。 |
| timed_fast_ok.py | 役割: すぐ終る正常コマンドのフィクスチャ（run_timed_check の合格判定テスト用）。 |
| timed_slow_sleep.py | 役割: 少し眠い（長いコマンド）のフィクスチャ（run_timed_check のタイムアウト判定テスト用）。 |

#### tests/fixtures/collect_samples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| class_sample.py | 役割: collect_tests のテストクラス検出確認用見本（Test で始まるクラスを持つ） |
| test_broken.py | 役割: collect_tests の構文エラー除外確認用見本（構文エラーがあり収集されないはず） |
| test_direct_sample.py | 役割: collect_tests の直接実行検出確認用見本（test_ 始まり・構文正常） |

#### tests/samples
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| invalid_code.py | 役割: 検証基盤の「文法エラーのあるコード」サンプル（SyntaxError が発生するはず） |
| valid_code.py | 役割: 検証基盤の「正しいコード」サンプル（正常にパース・実行できる Python） |

#### tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | tools パッケージの目印（パッチ規模チェッカー tools.patch_scope を import 可能にする）。 |
| build_surge_steps.py | 役割: 超過5件の事例からトークン急増工程を判定し、時系列の records/surge_steps.csv を生成する |
| check_catalog.json | （説明なし） |
| check_env.py | 検査前に環境の前提（python3・書き込み・空き容量・git）を確かめる道具 |
| check_proposal.py | 役割: 修正提案（propose/*.json）の必須項目が揃っているかを合格・不合格にする検査道具。 |
| check_verdict_sample.py | 役割: docs/gate_verdict_schema.md の形と理由の一覧を読み、samples/gate_verdict/ の見本が期待どおり（good=合格 / bad=不合格）に判定される |
| compact_history.py | 過去の工具出力履歴を圧縮する道具（古い出力を先頭1行＋「…(N行省略)」に置き換え、直前のやり取りは必ず保持） |
| dup_patch_check.py | tools/dup_patch_check.py — 既に入った直しと同じ範囲を変える直し提案を重複として項目名つきで列挙する器 |
| estimate_accuracy.py | 役割: 開始前トークン概算器（tools/token_estimate.py）と実績トークン値の誤差率（実績÷概算）を集計し、平均・最大・2倍超の件数を出す |
| gate_reason_codes.py | 門番が断る理由の合言葉と日本語文・重要度を管理するモジュール |
| impact_map.py | 役割: 指定フォルダの Python ファイルの読み込み文だけを取り、モジュール→そのファイル群の反向き依存表を作る道具 |
| limit_lines.py | コマンド出力を先頭N行と「残りM行」注記で切り詰める道具 |
| make_pr_body.py | 役割: 門番を通った直し1件の記録ファイル（JSON）から、利用に出す依頼文（マークダウン1枚）を作る器。 |
| make_trial_fixture.py | 写し試しの見本ファイルを fixtures/trial_sample/ に生成する器. |
| normalize_check_output.py | 役割: 検査出力（終了コード・標準出力・エラー出力・かかった秒）を統一項目名へ整形して 1 件として出す道具 |
| patch_acceptance_logger.py | 自動受け入れロガー：適用された各パッチの受け入れ記録を logs/patch_acceptance.csv に追記する |
| patch_copy_trial.py | 役割: 差分を copies/ 下の写しに適用して python3 -m unittest を回し、本物の作業ファイルを壊さずに直しを試す器 |
| patch_scope.py | パッチ（unified diff）の規模を測る: changed ファイル数と追加・削除行数を数え、範囲内外を判定する。 |
| proposal_field_check.py | 役割: 直し提案（fix proposal JSON）の必須項目抜け・型違い・空値を項目名つきで列挙する検査器。 |
| protected_paths.py | 役割: 自分直しが変更してはいけない場所（安全の仕組み・測定の記録）の一覧と、パスを渡して止め対象か返す器。 |
| redact_log.py | 検査記録の秘匿化：作業場所外の絶対パスと環境変数値風の英数字かたまりを MASK に置き換える道具 |
| sample_log.txt | （説明なし） |
| sample_raw_check.json | （説明なし） |
| split_patch_hint.py | tools/split_patch_hint.py — 大きい直しを小さい直しに分ける分割案を印字する器 |
| step_budget.py | 上限を守る器: 試行回数と経過秒数の上限を超えたら打ち切り理由を返し、消費した回数を1行記録する。 |
| stop_counts.py | tools/stop_counts.py — 「途中で止まった作業」と「安全の仕組みが止めた作業」を日付・週ごとに数えて一覧で出す器 |
| timing_baseline.json | （説明なし） |
| timing_baseline.py | Measure execution time of light test commands and record a baseline. |
| token_estimate.py | 役割: 読みに行く予定のファイル一覧から行数・文字数を取り、作業開始前のトークン概算と20万超過警告を返す |
| token_threshold_scan.py | 役割: 共有済み超過5件データ（self/overflow_cases_data.json）のトークン値から件数・中央値・上位10%を出し、閾値 60万/80万/100万 の超過・見逃し件数を数える（ |
| trend_by_month.py | 役割: 共有済み超過5件データ（self/overflow_cases.py / overflow_cases_data.json）から月別の超過件数と平均使用量を集計し、analysis/month |
| verdict_router.py | 役割: 判定結果（根拠の語・点数・トークン変化）を「入れる」「断る」「人に回す」3種に振り分ける振り分け器。 |
| verify_lock.py | 検査の多重実行を防ぐ期限付きロック道具（acquire/release） |
| weekly_metrics_snapshot.py | 週次の点数・トークン消費・中断・安全ブロックの数字を1つの記録ファイルへ書き出し、前週より悪化した項目を出力する器。 |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| result_logger.py | 検証結果（成功/失敗・エラー内容）を verification_result_schema.json 準拠の JSON として保存するラッパー |
| syntax_checker.py | Pythonコードの構文チェック（ast.parseベース、True/Falseを返す） |

#### verify
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| broken_samples.json | （説明なし） |
| broken_samples.py | 検証道具用の「わざと壊した」コード例（4件）を JSON から読み込むモジュール |
| compare_runs.py | 役割: 修正前後の検査結果（passed/failed）を比べ、improved / regressed / unchanged / unknown を返す道具 |
| fail_codes.py | 検証コマンドの終了状態と出力から失敗理由を1つ選ぶ classify(exit_code, output) |
| isolate_files.py | 役割: 検査前に候補ファイルを隔離フォルダ（work/candidate など）へ写し、元のファイルを壊さないようにする道具 |
| repeat_check.py | 役割: 同じ検査コマンドを指定回数だけ繰り返し、結果のぶれ（安定合格/安定不合格/不安定）を判定する道具。 |
| summarize_records.py | 検証記録の list を集計して 合格/不合格/その他 と失敗理由ごとの内訳を返す道具 |
| syntax_checker.py | 構文チェックの心臓部: compile関数でファイルの構文が正しいかを判定する（標準ライブラリのみ使用）。 |
| verification_dummy.json | （説明なし） |
| verification_dummy_data.py | テスト用ダミーデータ: 検証結果の JSON サンプルを生成し verification_dummy.json に保存する |

#### verify/snippets
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| missing_import.py | 壊しコード例（missing_import）: 存在しないモジュールを読み込む |
| syntax_error.py | 壊しコード例（syntax_error）: 構文誤りで SyntaxError になる |
| test_failed.py | 壊しコード例（test_failed）: 失敗するテストを持つ（unittest が exit code 1 で落ちる） |
| timeout.py | 壊しコード例（timeout）: 実行が長引く（タイムアウト検証用） |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| cleanup.py | cleanup.py: 検証終了（成功・失敗を問わず）後に、隔離ディレクトリの一時ファイルと検証ログを安全に削除する道具 |
| diff_viewer.py | 役割: 検証不合格時に修正前・修正後ファイルの差分(diff)をコンソールへ colours/サマリ付きで表示するツール |
| dry_run_tool.py | dry-runモード付き計画出力ツール: 修正提案を実際に適用せず、変更計画を人間が読める形で表示する。 |
| failure_categories.py | 検証失敗の理由を「構文エラー」「実行時エラー」「テスト失敗」などに分類するための定数・辞書定義モジュール。 |
| forbidden_test.py | Forbidden pattern regex tester: scans added lines of a diff against regex patterns. |
| gate.py | 安全門番: 標準入力（または引数のファイル）で行列表としてファイル一覧を読み込み、executor/ や AndroidManifest.xml などの安全でないパスを含めば「不合格」、含めなければ「 |
| gen_heatmap.py | patch impact heatmap 用データ生成: パッチログからCSVを作る（ファイル無ければダミーデータでヘッダ保証） |
| generate_pass_patch.py | 役割: 安全門番（gate.py）を通過する「合格パッチ」を 1 つ標準出力に生成する。 |
| impact_data.csv | （説明なし） |
| import_check.py | 役割: 隔離ディレクトリにコピーされた修正コードが標準ライブラリや依存関係を正しくインポートできるかを検証する道具 |
| keyword_matcher.py | 断りキーワードマッチャー: 事前に定めた断りキーワードリストとパッチテキストを照合し、マッチしたものをリストアウトする門番用初期フィルタ |
| load_and_validate_settings.py | settings.yaml を settings_schema.yaml に従って検証し、合格で「VALID」、失敗で理由を出力する |
| logger_utils.py | 検証ステップごとのログ区切りユーティリティ |
| logs.csv | （説明なし） |
| metrics.csv | （説明なし） |
| normalize_titles.py | normalize_titles.py: パッチタイトルを 'fix: subject' 形式に正規化する。stdin から読み、正規化済みタイトルを標準出力に書き、末尾に「normalized N  |
| normalized.txt | （説明なし） |
| patches_summary.log | （説明なし） |
| patterns.txt | （説明なし） |
| recent_patches.py | 最新10パッチのタイトルとトークンデルタを summary 行として標準出力するスクリプト（git 不要の自己完結版） |
| record_failure_codes.md | 不合格理由分類マスター（record_failure_codes.md） |
| regression_checker.py | regression_checker: 修正前と修正後のテスト結果記録を比べ、合格していたテストが不合格になっていないか（回帰）を判定する |
| rules.md | rules.md — 自己修正の自動検証基盤の作業規則 |
| sample_pass.py | 検証用サンプルコード（正常系）: 構文が正しく、テストがパスする Python ファイル |
| schema.json | （説明なし） |
| settings_schema.yaml | settings.yaml のスキーマ: 必須/任意の項目と型、選択値を定義する |
| slow_script.py | slow_script.py: タイムアウト検知テスト用の検証スクリプト（意図的に sleep を含むが、制限時間内に完了する） |
| summary_reporter.py | summary_reporter.py: 検証ログ（JSON）を読み込み、合格数・不合格数・失敗理由の割合を標準出力に表示する集計スクリプト |
| syntax_checker.py | Python コードが文法的に正しいかを判定する構文チェックモジュール |
| test_patches.json | （説明なし） |
| timer_wrapper.py | 検証実行時間を計測し実行結果に含める context manager 付きユーティリティ |
| titles.txt | （説明なし） |
| token_estimator.py | パッチファイルの総トークン数（文字数//4）と行変更数（+/−行数）を出力するスクリプト |
| trend.txt | （説明なし） |
| trend_calc.py | 週次の安全メトリクス CSV を読み、安全イベント総数（中断 + 安全ブロック）のトレンド方向を U/D/S で出力する器。 |
| validate_patch_meta.py | validate_patch_meta.py — パッチファイルのメタデータ必須項目（title, risk-level, token-estimate）を検証し、pass/fail と不足項目を標準 |
| validation_config.json | （説明なし） |
| validation_config_loader.py | validation_config_loader.py — validation_config.json を読み込み、検証用の設定値（時間制限・パス・除外フォルダ・失敗コード）を返す道具。 |
| verification_config_schema.json | （説明なし） |
| verification_result_schema.json | （説明なし） |
| verification_results.json | （説明なし） |
| verification_schema.json | （説明なし） |
| verify_config.json | （説明なし） |
| verify_patch.py | 型ヒント差分適用後の構文・import検証ラッパー（実行時エラー時も詳細メッセージを出力する） |
| improve-data.md | # 原因 |
| improve-code.md | CODE 作業の初回合格を上げるための改善メモ |
| improve-code.md | improve-code.md — CODE 作業の初回合格率（41% / 151 件）改善メモ |
| improve-git.md | # 原因 |
| improve-data.md | improve-data.md — DATA 作業の初回合格率（31% / 32 件）改善メモ |
| improve-git.md | GIT 作業の初回合格率改善（33%） |
| improve-data.md | improve-data.md |
| improve-research.md | RESEARCH 作業の初回合格が低い原因と次からの決まり |

先頭に説明の無いファイルが 53 件あります（役割が分からないもの）。
