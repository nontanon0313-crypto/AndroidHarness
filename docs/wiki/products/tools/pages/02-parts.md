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
| __init__.py | 役割: ai パッケージの初期化（自己パッチ関連モジュールをインポート可能にする）。 |
| forbidden_keywords.txt | enriched 2027-01-02T00:14:45Z |
| proposal_generator.py | 役割: 変更を検出したファイルから自己パッチ提案 JSON を生成するスクリプト。 |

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

#### checks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| env_snapshot.json | （説明なし） |

#### data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| model_token_profile.csv | 役割: 作業種別ごとの平均トークンと失敗件数（過去の成績の記録・2027-01-02 時点） |
| regex_test_cases.json | （説明なし） |
| retry_waste.csv | （説明なし） |
| stop_sample.jsonl | （説明なし） |
| token_overrun_summary.md | トークン超過の抜粋記録（原因・対策 1 件） |

#### docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ci_commands.md | 自動確認が動かす命令の一覧 |
| command_rewrite_notes.md | 間違えやすいコマンドの書き換え例集 |
| estimate_accuracy.md | 開始前概算器の誤差を実績で測る（estimate_accuracy） |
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
| size_token_fit_table.md | 作業サイズごとの実績トークン表（size_token_fit） |
| task_split_guide.md | 大きい作業を分ける基準のシート |
| threshold_note.md | トークン閾値の選択メモ（threshold_note） |
| token_counting_scope.md | トークン計上の範囲（token_counting_scope） |
| token_measure_priority.md | 超過対策の優先度（token_measure_priority） |
| token_overage_summary.md | トークン超過対策要約（100万トークン超過の原因と対策） |
| trimmer_findings.md | 出力切り詰め器（tools/limit_lines.py）テスト結果メモ |

#### docs/self
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| change_size_stats.md | 変更規模の広がり方（1 回 = 1 コミット） |
| gate_hook_notes.md | 門番に点数（リスクスコア）を挟む場所の調査メモ |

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
| dry_run_apply_record.md | dry-run 適用シミュレーション記録 |
| improvement_log.json | （説明なし） |
| metadata.log | （説明なし） |
| overflow_sources_refresh.log | （説明なし） |
| patch_acceptance.csv | （説明なし） |
| patch_diff.json | （説明なし） |
| verification_results.json | （説明なし） |

#### notes
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| long_output_control.md | 長い書き出しを短くする手法（notes/long_output_control.md） |
| overrun_cause_matrix.md | 100万トークン超過 5 件・原因カテゴリ早見表（overrun_cause_matrix） |
| overrun_prevention_checklist.md | 大トークン作業の再発防止チェックリスト |
| overrun_summary_5cases.md | 100万トークン超過 5 件・原因と対策の 1 枚要約（overrun_summary_5cases） |

#### patches
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| diff.txt | （説明なし） |

#### records
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| command_fixes.csv | （説明なし） |
| estimate_accuracy_pairs.csv | 役割: 開始前トークン概算（tools/token_estimate.py）と実績トークン値の対応表（tools/estimate_accuracy.py の入力） |
| mitigation_estimate.csv | （説明なし） |
| model_stats.csv | （説明なし） |
| overrun_cases.csv | 役割: オーバーラン事例の生データ（特定済み5件 × 段階別トークン記録、10行以上） |
| retry_waste.csv | （説明なし） |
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
| check_overrun_record.py | 役割: 記録ファイルから5件の項目名を数え、「対策」記述の有無で完成度（OK/不足）を判定する検査スクリプト。 |
| crosscheck_overflow.py | 役割: 記録（self/overflow_cases.py の5件）の数値と在りか一覧（docs/overflow_sources.md）を突き合わせ、一致・不一致を1行ずつ出す照合表。 |
| enrich_keywords.py | 役割: 直近拒否されたパッチからキーワードを抽出し、ai/forbidden_keywords.txt に追記・去重するスクリプト。 |
| gen_dashboard.py | 週次ダッシュボード生成: CSV 入力を集計 JSON に変換し、トレンド線を計算する |
| gen_initial_pass_tests.py | 役割: scripts/ 以下の Python スクリプトから「最初に合格するはずのテスト」を自動生成する（--dry-run で実行せず確認できる）。 |
| model_token_profile.py | 役割: data/model_token_profile.csv を読み、種別ごとの平均トークンと失敗構成を集計して docs/model_token_profile.md を書き出す |
| model_token_stats.py | 役割: logs.csv を読み込み、モデルごとの平均トークン数と失敗件数を集計して records/model_stats.csv に書き出す |
| overrun_breakdown.py | 役割: records/overrun_cases.csv を読み、段階別/原因カテゴリ別のトークン内訳を集計して print する |
| patch_risk_score.py | 役割: 差分の行数を数えてパッチのリスクスコアを出力する |
| patch_size_limit.py | パッチの変更規模（変更ファイル数と行数）が安全な範囲かを判定し、大きすぎる直しを断る基準を与えるスクリプト |
| retry_waste_scan.py | 役割: 失敗記録（MIDRUN_CHECK_FAIL・TASK_FAILED・OUTPUT_LOOP・VERIFICATION_FAILED・中断の種類）を読み、失敗種別ごとの件数・再実行回数・1回あ |
| risky_paths.py | 役割: 自己修正の差分に使われたパスが「触ってはいけない場所」に含まれるかと危険度（0〜1）を判定する |
| rollback_record.py | 安全でない直し（パッチ）を入れたときに、直しの内容と元に戻す手順を自動で記録する器 |
| safety_block_matcher.py | 役割: 差分ファイルを読み、危険キーワードの出現を検出してブロック判定を出す安全ブロックマッチャー |
| token_budget_guard.py | トークン残量ガード: 上限トークンと消費量から残り割合を計算し、3段階の判定を返す。 |
| undo_patch.py | 直しが変えたファイルと消し方を書いたCSVを読み、取り消し手順を1行ずつ印字する器。既定は dry-run で上書きしない。 |
| verification_result_logger.py | 役割: 自動検証の「合格/不合格」判定とエラー内容を JSON 形式で logs/verification_results.json に追記保存する道具 |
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
| broken_import.py | 役割: 検証基盤が「失敗」を検知できるか確かめるための、意図的なインポートエラーを含むサンプル。 |
| broken_syntax.py | 役割: 検証基盤が「失敗」を検知できるか確かめるための、意図的な文法エラーを含むサンプル。 |
| sample_stats.tsv | （説明なし） |
| test_auto_apply.py | tests/test_auto_apply.py: auto_apply_patch の単体テスト（閾値内の自動マージと閾値超過の見送りを検証） |
| test_check_overrun_record.py | 役割: 記録の完成度検査スクリプト（scripts/check_overrun_record.py）の判定が切り替わることを確かめるテスト。 |
| test_checkpoint_note.py | self/checkpoint_note.py の追記・読み戻し・返り値を unittest で確かめる |
| test_compact_history.py | tools/compact_history.py の unittest：短さの低下と直前の内容保持 |
| test_diag_schema.py | self/diag_schema.py の検証を、空欄・欄なし・正しい記録の 3 パターンで unittest する |
| test_diff_diag.py | self/diff_diag.py の差分表示を unittest する（表2枚の比較・表なし・項目不足の 3 パターン） |
| test_dup_patch_check.py | tests/test_dup_patch_check.py — 既に入った直しと同じ範囲を変える提案を重複として列挙する器のテスト |
| test_gate_reason_codes.py | tools/gate_reason_codes.py の自動テスト: 合言葉ごとの日本語文・重要度と未登録合言葉の扱いを確かめる |
| test_gate_thresholds.py | self/gate_thresholds.json の検査: 項目が揃い、値が 0 より大きく 2,000,000 未満であること |
| test_helper.py | 役割: 本体は self/tests/test_helper.py。完了条件のインポート確認（from tests import test_helper）が |
| test_isolation.py | 役割: 検証用スクリプトが作業ディレクトリを汚染しないよう、shutil で一時コピーしたファイルに対して検証する仕組みを確かめるテスト |
| test_limit_lines.py | tools/limit_lines.py の unittest：通常・超過・空入力の3通り |
| test_mock_verification.py | 役割: 実際のコード修正を伴わずに、検証基盤が「文法エラー」と「テスト失敗」を検知能否をシミュレーションする単体テスト。 |
| test_output_trimmer.py | tools/limit_lines.py（出力切り詰め器）の unittest：空入力・ちょうど上限・1行超過・日本語の長い行 |
| test_overrun_breakdown.py | 役割: scripts/overrun_breakdown.py の内蔵テストデータによる出力検証（sys.path を追加して import） |
| test_overrun_cases.py | self/fixtures/token_overrun_cases.json の読み込みと形的检查（構造・型・一意性・分類の整合）を unittest する |
| test_patch_copy_trial.py | 役割: tools/patch_copy_trial.py の patch_plan() をunittestで検証する |
| test_patch_samples.py | 役割: fixtures/patch_samples.py の見本パッチの形と、期待する扱いの一覧の一致を確かめるテスト |
| test_patch_scope.py | tools/patch_scope.py のテスト: 規模の内外と境目（ちょうど 2 ファイル・100 行）の判定を確かめる。 |
| test_proposal_check.py | 役割: tools/proposal_field_check.py の単体テスト（正しい・不足・型違い・空値を確かめる） |
| test_propose_self_patch.py | 役割: proposal_generator.py の単体テスト（変更検出時に非空 JSON を返すことを確認）。 |
| test_protected_paths.py | 役割: tools/protected_paths.py の止め対象判定のテスト（一致・不一致・正規化・root）。 |
| test_risk_cli.py | risk_cli の単体テスト: 引数の処理と終了番号（承認要=1/不要=0）の規則を確かめる。 |
| test_risk_history.py | risk_history.py（記録の追記と集計）の単体テスト |
| test_risk_report.py | risk_report.build_risk_report の単体テスト（閾値超過時に「利用者の承認が必要」が入ること固定） |
| test_risky_paths.py | 役割: scripts/risky_paths.py の危険パス判定（保護リスト包含と 0〜1 の危険度）の単体テスト |
| test_safety_block.py | 役割: keyword_matcher.py の安全ブロック（断りキーワード照合）テスト。 |
| test_split_hint.py | tests/test_split_hint.py — tools/split_patch_hint.py の小さい直し・大きい直し・空入力の3通りを確かめる |
| test_step_budget.py | 上限内有り続けられる / 超過で打ち切り / 上限0で即打ち切り を検証する。 |
| test_syntax_checker.py | verify/syntax_checker.py（compileベースの構文判定）の単体テスト |
| test_token_budget_guard.py | トークン残量ガード（scripts/token_budget_guard.py）の判定テスト。 |
| test_token_counter.py | tests/test_token_counter.py: token_counter.py の単体テスト（合計計算・不正行スキップ・コマンド出力） |
| test_token_estimate.py | 役割: tools/token_estimate.py と self/token_estimate.py の概算関数・警告・段判定を unittest で確認する |
| test_token_stats.py | 役割: モデル別平均（scripts/model_token_stats.py）と月別集計（tools/trend_by_month.py）を |
| test_trend.py | 役割: tools/trend_by_month.py の月別集計（超過件数・平均使用量・増減行・markdown 出力）を unittest で確認する。 |
| test_undo_patch.py | scripts/undo_patch.py のテスト。行数分だけ手順が並ぶこと、本実行指定でも元ファイルが残ること、空入力で0件と出ること。 |
| test_validate_self_patch.py | validate_self_patch.py（自己パッチ検証）の単体テスト |
| test_verdict_router.py | tools/verdict_router.py の自動テスト: はっきり断る・はっきり通す・判断不能の入力の結果を確かめる |
| test_verification_result_logger.py | 役割: scripts/verification_result_logger.py（検証結果 JSON 保存機能）の単体テスト |
| test_verify_patch_error_handling.py | 役割: verify_patch.py のエラーハンドリング（詳細エラーメッセージ出力）を確認するテスト |
| test_weekly_metrics_snapshot.py | tests/test_weekly_metrics_snapshot.py — tools/weekly_metrics_snapshot.py の動作確認テスト |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| token_diag_gate_pass.json | （説明なし） |
| token_diag_gate_stop.json | （説明なし） |

#### tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | tools パッケージの目印（パッチ規模チェッカー tools.patch_scope を import 可能にする）。 |
| build_surge_steps.py | 役割: 超過5件の事例からトークン急増工程を判定し、時系列の records/surge_steps.csv を生成する |
| change_size_stats.py | 役割: git 履歴から 1 回あたりの変更規模（ファイル数・行数）を集計し、中央値と大多数が収まる範囲を Markdown で出力する道具。 |
| check_catalog.json | （説明なし） |
| check_verdict_sample.py | 役割: docs/gate_verdict_schema.md の形と理由の一覧を読み、samples/gate_verdict/ の見本が期待どおり（good=合格 / bad=不合格）に判定される |
| compact_history.py | 過去の工具出力履歴を圧縮する道具（古い出力を先頭1行＋「…(N行省略)」に置き換え、直前のやり取りは必ず保持） |
| dup_patch_check.py | tools/dup_patch_check.py — 既に入った直しと同じ範囲を変える直し提案を重複として項目名つきで列挙する器 |
| estimate_accuracy.py | 役割: 開始前トークン概算器（tools/token_estimate.py）と実績トークン値の誤差率（実績÷概算）を集計し、平均・最大・2倍超の件数を出す |
| gate_reason_codes.py | 門番が断る理由の合言葉と日本語文・重要度を管理するモジュール |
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
| size_token_fit.py | 役割: 完了した作業を実績トークンで小・中・大の3区分に分け、区分ごとの代表値・ばらつきを集計し、docs/size_token_fit_table.md を生成する。 |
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
| log_improvement.py | 自己改善試行のメタデータ（timestamp, 変更ファイル数, ステータス）を logs/improvement_log.json に追記するロガー |

#### verify
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| syntax_checker.py | 構文チェックの心臓部: compile関数でファイルの構文が正しいかを判定する（標準ライブラリのみ使用）。 |
| verification_dummy.json | （説明なし） |
| verification_dummy_data.py | テスト用ダミーデータ: 検証結果の JSON サンプルを生成し verification_dummy.json に保存する |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_apply_patch.py | auto_apply_patch: 小規模パッチ自動適用（300 行未満かつ 10 KB 未満なら自動マージ、超えたら見送り） |
| cleanup.py | cleanup.py: 検証終了（成功・失敗を問わず）後に、隔離ディレクトリの一時ファイルと検証ログを安全に削除する道具 |
| compare_dryrun.py | compare_dryrun.py — propose_self_patch の dry-run 出力を保存し、前回実行結果と文字列比較する。 |
| compare_tool.py | compare_tool.py — dry-run 差分結果比較ツール: unified diff から added/removed 行を算出し、JSON または人間可読形式で出力する。 |
| diff_viewer.py | 役割: 検証不合格時に修正前・修正後ファイルの差分(diff)をコンソールへ colours/サマリ付きで表示するツール |
| dry_run_apply.py | dry-run 適用シミュレータ: proposal.json のパッチを self/ のコピーに適用し、テストスイートで SUCCESS/FAILURE を判定する（実リポジトリは変更しない）。 |
| dry_run_tool.py | dry-runモード付き計画出力ツール: 修正提案を実際に適用せず、変更計画を人間が読める形で表示する。 |
| dryrun_compare.txt | （説明なし） |
| file_hash_logger.py | 役割: self/ 内のハーネス主要ファイルの SHA256 を計算し file_hashes.hash に記録する（改ざん・意図しない変更の検知） |
| file_hashes.hash | （説明なし） |
| forbidden_test.py | Forbidden pattern regex tester: scans added lines of a diff against regex patterns. |
| gen_heatmap.py | patch impact heatmap 用データ生成: パッチログからCSVを作る（ファイル無ければダミーデータでヘッダ保証） |
| gen_regex_data.py | 役割: 正規表現テストデータを生成する（正例と、検証器が reject すべき負例）。 |
| generate_pass_patch.py | 役割: 安全門番（gate.py）を通過する「合格パッチ」を 1 つ標準出力に生成する。 |
| git_diff_prep.py | 作業場所の一番上から import できるように、本体 self/git_diff_prep.py を読み込んで再-export するラッパー。 |
| impact_data.csv | （説明なし） |
| import_check.py | 役割: 隔離ディレクトリにコピーされた修正コードが標準ライブラリや依存関係を正しくインポートできるかを検証する道具 |
| import_validator.py | 役割: self/ 直下の全モジュールをインポートして妥当性を検証するツールのエントリーポイント（本体は self/import_validator.py）。 |
| keyword_matcher.py | 断りキーワードマッチャー: 事前に定めた断りキーワードリストとパッチテキストを照合し、マッチしたものをリストアウトする門番用初期フィルタ |
| log_example.json | （説明なし） |
| log_patch.py | log_patch.py — propose_self_patch のログを self_patch_log.json（統一 JSON 形式）に記録するロガー |
| logs.csv | （説明なし） |
| metrics.csv | （説明なし） |
| normalize_titles.py | normalize_titles.py: パッチタイトルを 'fix: subject' 形式に正規化する。stdin から読み、正規化済みタイトルを標準出力に書き、末尾に「normalized N  |
| normalized.txt | （説明なし） |
| patches_summary.log | （説明なし） |
| patterns.txt | （説明なし） |
| proposal.json | （説明なし） |
| recent_patches.py | 最新10パッチのタイトルとトークンデルタを summary 行として標準出力するスクリプト（git 不要の自己完結版） |
| revert_log.txt | （説明なし） |
| revert_on_failure.sh | 役割: self/revert_on_failure.sh のラッパ (リポジトリルートからの実行用。本体は self/ 側) |
| review_criteria.md | 自動レビュー基準 |
| risk_cli.py | リスク門番CLI: 差分の置き場所を受け取り、外から渡された点数関数で承認要否を判定し、機械可読な結果と終了番号（承認要=1/不要=0）を出す。 |
| risk_history.py | リスク判定の記録（日時・点数・承認要否・理由）を1行1件で追記し、全件読み返して集計する道具 |
| schema.json | （説明なし） |
| self_patch_guide.md | 自己パッチ手順ガイド（self_patch_guide.md） |
| self_patch_log.json | （説明なし） |
| slow_script.py | slow_script.py: タイムアウト検知テスト用の検証スクリプト（意図的に sleep を含むが、制限時間内に完了する） |
| test_patches.json | （説明なし） |
| timer_wrapper.py | 検証実行時間を計測し実行結果に含める context manager 付きユーティリティ |
| titles.txt | （説明なし） |
| token_counter.py | token_counter.py: self/logs/token_usage.log（行: <timestamp> <tokens>）を読み取り合計トークン数を標準出力する |
| token_estimator.py | パッチファイルの総トークン数（文字数//4）と行変更数（+/−行数）を出力するスクリプト |
| token_guard.py | 役割: 作業開始前に予想トークン量を見積もり、上限に近ければ警告を出す事前ガード |
| token_monitor.py | token_monitor.py: 実行ごとのトークン使用量を token_usage.csv に追記記録するモニタ |
| token_usage.csv | （説明なし） |
| trend.txt | （説明なし） |
| trend_calc.py | 週次の安全メトリクス CSV を読み、安全イベント総数（中断 + 安全ブロック）のトレンド方向を U/D/S で出力する器。 |
| validate_patch_meta.py | validate_patch_meta.py — パッチファイルのメタデータ必須項目（title, risk-level, token-estimate）を検証し、pass/fail と不足項目を標準 |
| validate_self_patch.py | validate_self_patch.py — 自己パッチ（unified diff）の形式・保護パス・ハフ行 Consistency を検証し OK / エラーを出力する |
| validation_config.json | （説明なし） |
| validation_config_loader.py | validation_config_loader.py — validation_config.json を読み込み、検証用の設定値（時間制限・パス・除外フォルダ・失敗コード）を返す道具。 |
| verify_patch.py | 型ヒント差分適用後の構文・import検証ラッパー（実行時エラー時も詳細メッセージを出力する） |
| improve-data.md | # 原因 |
| improve-code.md | CODE 作業の初回合格を上げるための改善メモ |
| improve-code.md | improve-code.md — CODE 作業の初回合格率（41% / 151 件）改善メモ |
| improve-git.md | # 原因 |
| improve-data.md | improve-data.md — DATA 作業の初回合格率（31% / 32 件）改善メモ |
| improve-git.md | GIT 作業の初回合格率改善（33%） |
| improve-data.md | improve-data.md |
| improve-research.md | RESEARCH 作業の初回合格が低い原因と次からの決まり |

先頭に説明の無いファイルが 59 件あります（役割が分からないもの）。
