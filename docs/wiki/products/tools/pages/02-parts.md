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
| tracker_ci.yml | Tracker CI: python3 -m unittest discover で全テストを実行し、失敗時は非正常終了する。 |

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
| loop_threshold_tuning.md | 出力ループ検知の閾値調整（直近 52 回の再判定にもとづく） |
| monthly_trend.md | 月別 超過件数と平均使用量（monthly_trend） |
| output_loop_overlap.md | 出力ループと 100 万トークン超過の重なり調査 |
| research_time_trend.md | 調査タスク記録10件の傾向メモ（時間配分） |
| self-patch-gate-spec.md | 安全な自分の直しの自動判定仕様（第一段階：判定仕様と記録の策定） |
| step_size_note.md | 作業を刻む目安サイズ（step_size_note） |
| token_overrun_audit.md | 100万トークン超過 5 件の特定と記録（token_overrun_audit） |

#### checks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| env_snapshot.json | （説明なし） |

#### config
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| auto_apply_thresholds.yaml | 役割: 小さい直しの自動適用に使う閾値（self/thresholds.py で読み込む） |

#### data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| model_token_profile.csv | 役割: 作業種別ごとの平均トークンと失敗件数（過去の成績の記録・2027-01-02 時点） |
| regex_test_cases.json | （説明なし） |
| retry_waste.csv | （説明なし） |
| stop_sample.jsonl | （説明なし） |
| token_overrun_summary.md | トークン超過の抜粋記録（原因・対策 1 件） |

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
| ci_commands.md | 自動確認が動かす命令の一覧 |
| command_rewrite_notes.md | 間違えやすいコマンドの書き換え例集 |
| estimate_accuracy.md | 開始前概算器の誤差を実績で測る（estimate_accuracy） |
| gate_signs.md | 門番用兆候メモ（トークン超過の前兆） |
| gate_spec.md | 門番の判定仕様（出し入れの入口に機械の門番を置く） |
| gate_verdict_schema.md | 門番の判定記録の形（gate verdict schema） |
| model_token_profile.md | モデル（作業種別）別 平均トークンと失敗プロファイル |
| overage_repro_protocol.md | 超過の再現実験手順 |
| overage_timeline.md | 超過作業の時系列メモ |
| overage_warning_draft.md | 大トークン作業の警告文案 |
| overflow_criteria.md | 100万トークン超過と数え方の基準（1枚） |
| overflow_labeling_rules.md | 超過原因のタグ名と付け方（overflow_labeling_rules） |
| overflow_sources.md | 超過5件の記録ファイルの目次（overflow_sources） |
| record_layout.md | 記録の置き場所と名の付け方 |
| research_split.md | 長い調査の小分割ルール（1ページ） |
| retry_cutoff_rule.md | 再試行の打ち切りルール案（実行せず案のみ・既存の記録やスクリプトは変更していない） |
| retry_waste.md | どこで踏み直しているか（3行の結論） |
| size_token_fit_table.md | 作業サイズごとの実績トークン表（size_token_fit） |
| stage2_weekly_plan.md | 自分の直しの週次投入と入り後の追跡 |
| task_split_guide.md | 大きい作業を分ける基準のシート |
| threshold_note.md | トークン閾値の選択メモ（threshold_note） |
| token_counting_scope.md | トークン計上の範囲（token_counting_scope） |
| token_measure_priority.md | 超過対策の優先度（token_measure_priority） |
| token_overage_summary.md | トークン超過対策要約（100万トークン超過の原因と対策） |
| track_compare_design.md | 比べ方の設計（入り後の追跡用・1本分） |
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

#### gate
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: gate/ を Python パッケージとして認め、作業場所の一番上から gate.keep_gate を読めるようにする初期化ファイル。 |
| feature_extract.py | 役割: 検証失敗と取り消しの記録から危ない直しの共通点（理由）を数えて gate/features.json に出力する |
| features.json | （説明なし） |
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
| auto_apply_log.json | （説明なし） |
| dry_run_apply_record.md | dry-run 適用シミュレーション記録 |
| gate_log.jsonl | （説明なし） |
| improvement_log.json | （説明なし） |
| metadata.log | （説明なし） |
| overflow_sources_refresh.log | （説明なし） |
| patch_acceptance.csv | （説明なし） |
| patch_diff.json | （説明なし） |
| tracker.log | （説明なし） |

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
| overrun_cause_matrix.md | 100万トークン超過 5 件・原因カテゴリ早見表（overrun_cause_matrix） |
| overrun_prevention_checklist.md | 大トークン作業の再発防止チェックリスト |
| overrun_summary_5cases.md | 100万トークン超過 5 件・原因と対策の 1 枚要約（overrun_summary_5cases） |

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
| android_background_execution.md | Androidバックグラウンド実行のためのWorkManager実装調査 |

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
| auto_apply_log_schema.json | （説明なし） |
| config_tracker.schema.json | （説明なし） |
| decision_pipeline.json | （説明なし） |
| gatekeeper_meta_schema.json | （説明なし） |

#### scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: scripts パッケージの初期化（テストが scripts.check_overrun_record として読み込めるようにする）。 |
| check_overrun_record.py | 役割: 記録ファイルから5件の項目名を数え、「対策」記述の有無で完成度（OK/不足）を判定する検査スクリプト。 |
| create_pr.py | create_pr: ブランチを作成しコミット・プッシュして gh CLI で PR を作成し URL を返す。 |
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
| field_sample.json | （説明なし） |
| gap_sample.json | （説明なし） |
| patch_log_sample.json | （説明なし） |
| sample_stats.tsv | （説明なし） |
| test_auto_apply.py | tests/test_auto_apply.py: auto_apply_patch の単体テスト（閾値内の自動マージと閾値超過の見送りを検証） |
| test_check_lint.py | check_lint.lint_confirm_commands の失敗例テスト（5件）と正常例のテスト。 |
| test_check_overrun_record.py | 役割: 記録の完成度検査スクリプト（scripts/check_overrun_record.py）の判定が切り替わることを確かめるテスト。 |
| test_checkpoint_note.py | self/checkpoint_note.py の追記・読み戻し・返り値を unittest で確かめる |
| test_compact_history.py | tools/compact_history.py の unittest：短さの低下と直前の内容保持 |
| test_cost_est.py | 役割: 費用当ての道具（self/gate_cost_est.py）の小さい直しと大きい直しの 2 ケースの出力を確かめるテスト |
| test_create_pr.py | test_create_pr: git と gh CLI の呼び出しをモックして create_pr の挙動を検証する。 |
| test_diag_schema.py | self/diag_schema.py の検証を、空欄・欄なし・正しい記録の 3 パターンで unittest する |
| test_diff_diag.py | self/diff_diag.py の差分表示を unittest する（表2枚の比較・表なし・項目不足の 3 パターン） |
| test_dup_patch_check.py | tests/test_dup_patch_check.py — 既に入った直しと同じ範囲を変える提案を重複として列挙する器のテスト |
| test_gate_alternative.py | 役割: tools/gate_alternative.py が、止められた理由の語ごとに小さい代替直し案を1つだけ出すことを unittest で確かめる。 |
| test_gate_bypass_scan.py | 役割: gate_bypass_scan.py の unittest — 回り道の抜粋は検出、正常な抜粋は通る。 |
| test_gate_config_check.py | 役割: self/gate_config_check.py の検査道具のテスト（正しい例は OK、悪い値は項目名付きで指摘）。 |
| test_gate_decide.py | 役割: 門番の単一入口 gate/keep_gate.py の decide の可否を 3 パターンで確認するテスト。 |
| test_gate_decision.py | 役割: 門番判定 gate/keep_gate.py の decide に対し、正常系 2 件・異常系 2 件の単体テスト。 |
| test_gate_labels.py | tests/test_gate_labels.py: self/gate_labels.py の単体テスト（台帳への書き込み・読み込み・件数表示・不正な印の拒否を検証） |
| test_gate_post_recheck.py | 役割: tools/gate_post_recheck.py の自動テスト — 通す/止まるの 4 ケースと記録行を確かめる |
| test_gate_reason_codes.py | tools/gate_reason_codes.py の自動テスト: 合言葉ごとの日本語文・重要度と未登録合言葉の扱いを確かめる |
| test_gate_replay.py | 役割: gate_replay（二度判定比較道具）のテスト — 安定入力は同じ、ぶれる入力は理由付きで上がることを確かめる。 |
| test_gate_thresholds.py | self/gate_thresholds.json の検査: 項目が揃い、値が 0 より大きく 2,000,000 未満であること |
| test_generate_report.py | tests/test_generate_report.py - generate_report.py 実行後に weekly_report/report.html が生成され "<table>" を含 |
| test_helper.py | 役割: 本体は self/tests/test_helper.py。完了条件のインポート確認（from tests import test_helper）が |
| test_limit_lines.py | tools/limit_lines.py の unittest：通常・超過・空入力の3通り |
| test_loop_detector.py | loop_detector の回帰テスト: 過去 52 回の output_loop_aborted の誤検知パターンと本物のループを検証する |
| test_output_loop_guard.py | output_loop_guard の単体テスト: ループ検知ロジックを検証する |
| test_output_trimmer.py | tools/limit_lines.py（出力切り詰め器）の unittest：空入力・ちょうど上限・1行超過・日本語の長い行 |
| test_overrun_breakdown.py | 役割: scripts/overrun_breakdown.py の内蔵テストデータによる出力検証（sys.path を追加して import） |
| test_overrun_cases.py | self/fixtures/token_overrun_cases.json の読み込みと形的检查（構造・型・一意性・分類の整合）を unittest する |
| test_patch_copy_trial.py | 役割: tools/patch_copy_trial.py の patch_plan() をunittestで検証する |
| test_patch_policy.py | tests/test_patch_policy.py: should_auto_apply の小規模/大規模パッチ判定テスト |
| test_patch_precheck.py | tests/test_patch_precheck.py: patch_precheck の止めべき一覧と素通し判定テスト |
| test_patch_samples.py | 役割: fixtures/patch_samples.py の見本パッチの形と、期待する扱いの一覧の一致を確かめるテスト |
| test_patch_scope.py | tools/patch_scope.py のテスト: 規模の内外と境目（ちょうど 2 ファイル・100 行）の判定を確かめる。 |
| test_pr_status_summary.py | tests/test_pr_status_summary.py: pr_status_summary の集計件数と日ごとの内訳の unittest |
| test_proposal_check.py | 役割: tools/proposal_field_check.py の単体テスト（正しい・不足・型違い・空値を確かめる） |
| test_propose_self_patch.py | 役割: proposal_generator.py の単体テスト（変更検出時に非空 JSON を返すことを確認）。 |
| test_protected_paths.py | 役割: tools/protected_paths.py の止め対象判定のテスト（一致・不一致・正規化・root）。 |
| test_reason_vocab.py | tools/reason_vocab.py の自動テスト: 似た言い方が同じ固定語に寄ることと、未知の語が OTHER になることを確かめる |
| test_risk_cli.py | risk_cli の単体テスト: 引数の処理と終了番号（承認要=1/不要=0）の規則を確かめる。 |
| test_risk_history.py | risk_history.py（記録の追記と集計）の単体テスト |
| test_risk_report.py | risk_report.build_risk_report の単体テスト（閾値超過時に「利用者の承認が必要」が入ること固定） |
| test_risky_paths.py | 役割: scripts/risky_paths.py の危険パス判定（保護リスト包含と 0〜1 の危険度）の単体テスト |
| test_rule_scoring.py | 役割: gate/rule_scoring.py の 5 項目点数ルールのテスト（可否・理由コード・硬性ルール）。 |
| test_safety_block.py | 役割: keyword_matcher.py の安全ブロック（断りキーワード照合）テスト。 |
| test_split_hint.py | tests/test_split_hint.py — tools/split_patch_hint.py の小さい直し・大きい直し・空入力の3通りを確かめる |
| test_step_budget.py | 上限内有り続けられる / 超過で打ち切り / 上限0で即打ち切り を検証する。 |
| test_token_budget_guard.py | トークン残量ガード（scripts/token_budget_guard.py）の判定テスト。 |
| test_token_counter.py | tests/test_token_counter.py: token_counter.py の単体テスト（合計計算・不正行スキップ・コマンド出力） |
| test_token_estimate.py | 役割: tools/token_estimate.py と self/token_estimate.py の概算関数・警告・段判定を unittest で確認する |
| test_token_limit.py | トークン上限エラーハンドリング（token_retry.py）のテスト: 例外捕捉・リトライ回数上限・エラーメッセージを検証 |
| test_token_stats.py | 役割: モデル別平均（scripts/model_token_stats.py）と月別集計（tools/trend_by_month.py）を |
| test_trend.py | 役割: tools/trend_by_month.py の月別集計（超過件数・平均使用量・増減行・markdown 出力）を unittest で確認する。 |
| test_undo_patch.py | scripts/undo_patch.py のテスト。行数分だけ手順が並ぶこと、本実行指定でも元ファイルが残ること、空入力で0件と出ること。 |
| test_validate_self_patch.py | validate_self_patch.py（自己パッチ検証）の単体テスト |
| test_verdict_router.py | tools/verdict_router.py の自動テスト: はっきり断る・はっきり通す・判断不能の入力の結果を確かめる |
| test_weekly_counter.py | 役割: weekly_counter の日付境界確認（ちょうど7日前は数に入り、8日前は入らない）。 |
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
| check_verdict_sample.py | 役割: docs/gate_verdict_schema.md の形と理由の一覧を読み、samples/gate_verdict/ の見本が期待どおり（good=合格 / bad=不合格）に判定される |
| compact_history.py | 過去の工具出力履歴を圧縮する道具（古い出力を先頭1行＋「…(N行省略)」に置き換え、直前のやり取りは必ず保持） |
| dup_patch_check.py | tools/dup_patch_check.py — 既に入った直しと同じ範囲を変える直し提案を重複として項目名つきで列挙する器 |
| estimate_accuracy.py | 役割: 開始前トークン概算器（tools/token_estimate.py）と実績トークン値の誤差率（実績÷概算）を集計し、平均・最大・2倍超の件数を出す |
| gate_alternative.py | 役割: 門番が「出さない」と決めた止められた理由から、小さい代替直し案を1つだけ選んで out/gate_alternative.txt に1行ずつ残す道具。 |
| gate_perf.py | 役割: 門番の入口（gate/keep_gate.decide）の所要時間を件数ごとに測る道具 — 1000件目標超で SLOW、内で FAST と判定する。 |
| gate_post_recheck.py | 役割: 門番が「出す」と決めた直しにだけ掛ける二段目の軽い点検と、結果の記録行の追記 |
| gate_reason_codes.py | 門番が断る理由の合言葉と日本語文・重要度を管理するモジュール |
| gate_replay_check.py | 役割: 同じ直し例を何度も判定して、答え・点数・理由の並びと 1 件ずつ/まとめ流しの一致を MATCH/DIFF で検査する道具。 |
| limit_lines.py | コマンド出力を先頭N行と「残りM行」注記で切り詰める道具 |
| make_pr_body.py | 役割: 門番を通った直し1件の記録ファイル（JSON）から、利用に出す依頼文（マークダウン1枚）を作る器。 |
| make_trial_fixture.py | 写し試しの見本ファイルを fixtures/trial_sample/ に生成する器. |
| patch_acceptance_logger.py | 自動受け入れロガー：適用された各パッチの受け入れ記録を logs/patch_acceptance.csv に追記する |
| patch_copy_trial.py | 役割: 差分を copies/ 下の写しに適用して python3 -m unittest を回し、本物の作業ファイルを壊さずに直しを試す器 |
| patch_scope.py | パッチ（unified diff）の規模を測る: changed ファイル数と追加・削除行数を数え、範囲内外を判定する。 |
| proposal_field_check.py | 役割: 直し提案（fix proposal JSON）の必須項目抜け・型違い・空値を項目名つきで列挙する検査器。 |
| protected_paths.py | 役割: 自分直しが変更してはいけない場所（安全の仕組み・測定の記録）の一覧と、パスを渡して止め対象か返す器。 |
| reason_vocab.py | 役割: 断り理由の書き方を固定の短い語にそろえ、表に無い語を出し分ける変換道具 |
| size_token_fit.py | 役割: 完了した作業を実績トークンで小・中・大の3区分に分け、区分ごとの代表値・ばらつきを集計し、docs/size_token_fit_table.md を生成する。 |
| split_patch_hint.py | tools/split_patch_hint.py — 大きい直しを小さい直しに分ける分割案を印字する器 |
| step_budget.py | 上限を守る器: 試行回数と経過秒数の上限を超えたら打ち切り理由を返し、消費した回数を1行記録する。 |
| stop_counts.py | tools/stop_counts.py — 「途中で止まった作業」と「安全の仕組みが止めた作業」を日付・週ごとに数えて一覧で出す器 |
| token_estimate.py | 役割: 読みに行く予定のファイル一覧から行数・文字数を取り、作業開始前のトークン概算と20万超過警告を返す |
| token_threshold_scan.py | 役割: 共有済み超過5件データ（self/overflow_cases_data.json）のトークン値から件数・中央値・上位10%を出し、閾値 60万/80万/100万 の超過・見逃し件数を数える（ |
| trend_by_month.py | 役割: 共有済み超過5件データ（self/overflow_cases.py / overflow_cases_data.json）から月別の超過件数と平均使用量を集計し、analysis/month |
| verdict_router.py | 役割: 判定結果（根拠の語・点数・トークン変化）を「入れる」「断る」「人に回す」3種に振り分ける振り分け器。 |
| weekly_metrics_snapshot.py | 週次の点数・トークン消費・中断・安全ブロックの数字を1つの記録ファイルへ書き出し、前週より悪化した項目を出力する器。 |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| log_improvement.py | 自己改善試行のメタデータ（timestamp, 変更ファイル数, ステータス）を logs/improvement_log.json に追記するロガー |

#### weekly_report
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| report.html | （説明なし） |
| weekly_summary.csv | （説明なし） |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | tracker README |
| auto_apply_patch.py | auto_apply_patch: 小規模パッチ自動適用（300 行未満かつ 10 KB 未満なら自動マージ、超えたら見送り） |
| auto_apply_post_validate.py | auto_apply_post_validate: 自動適用後の CI トレイル再実行と失敗時の revert_fix.py 呼び出し |
| auto_apply_small_fixes.py | auto_apply_small_fixes.py: 小さい直しの自動適用可否を config.json の閾値（トークン数・行数・変更箇所数）で判定する |
| autoapply_breaker.py | Breaks the autoapply loop after 3 consecutive failures. |
| autoapply_summary.md | 自動適用 週次まとめ（autoapply_summary） |
| check_lint.py | check_lint.py - 確認コマンドの書き方崩れ（クォート・テスト実行形式・ファイル不在・数えだけ）を検出するリンタ |
| collect_metrics.py | 役割: 成功率・トークン使用量・実行時間・失敗分類を集計し metrics/latest.csv / metrics/history.csv に記録する |
| compare_dryrun.py | compare_dryrun.py — propose_self_patch の dry-run 出力を保存し、前回実行結果と文字列比較する。 |
| compare_tool.py | compare_tool.py — dry-run 差分結果比較ツール: unified diff から added/removed 行を算出し、JSON または人間可読形式で出力する。 |
| config.json | （説明なし） |
| config_tracker.json | （説明なし） |
| dry_run_apply.py | dry-run 適用シミュレータ: proposal.json のパッチを self/ のコピーに適用し、テストスイートで SUCCESS/FAILURE を判定する（実リポジトリは変更しない）。 |
| dryrun_compare.txt | （説明なし） |
| estimate_auto_merge.py | 役割: 過去PRデータから門番閾値での自動マージ判定をシミュレーションし、推定マージ率（estimated_merge_rate）を出力する |
| file_hash_logger.py | 役割: self/ 内のハーネス主要ファイルの SHA256 を計算し file_hashes.hash に記録する（改ざん・意図しない変更の検知） |
| file_hashes.hash | （説明なし） |
| forbidden_test.py | Forbidden pattern regex tester: scans added lines of a diff against regex patterns. |
| gate_cli.py | 役割: 門番判定関数（gate/keep_gate.py の decide）をコマンドラインから呼ぶ CLI。 |
| gate_config.yaml | gate_config.yaml — 門番（リスクゲート）設定ファイル |
| gate_logger.py | gate_logger.py — ゲート判定結果を logs/gate_log.jsonl に JSON 行で追記するロガー |
| gate_manual.md | 門番機能簡易マニュアル |
| gen_heatmap.py | patch impact heatmap 用データ生成: パッチログからCSVを作る（ファイル無ければダミーデータでヘッダ保証） |
| gen_regex_data.py | 役割: 正規表現テストデータを生成する（正例と、検証器が reject すべき負例）。 |
| generate_mock_logs.py | テスト用の提案記録 JSON サンプルを大量生成し output/mock_logs/ に保存するスクリプト |
| generate_mock_pr.py | 役割: 門番（risk_gate.evaluate_patch）の判定テスト用モック PR を生成する（既定=安全な PR 群、--danger で危険 PR も追加）。 |
| generate_pass_patch.py | 役割: 安全門番（gate.py）を通過する「合格パッチ」を 1 つ標準出力に生成する。 |
| generate_report.py | generate_report.py - weekly_report の集計 CSV を読み込み HTML テーブルの report.html を生成する |
| git_diff_prep.py | 作業場所の一番上から import できるように、本体 self/git_diff_prep.py を読み込んで再-export するラッパー。 |
| guard_settings_checker.py | guard_settings_checker.py — 門番設定 (gate_config.yaml) の妥当性・危険設定を検査し、異常時は exit 1 で終了するチェックスクリプト |
| harness_main.py | harness_main.py: ハーネスのエントリポイント。--run-tracker で scripts/weekly_metrics.py の週次 tracker を実行する。 |
| impact_data.csv | （説明なし） |
| import_validator.py | 役割: self/ 直下の全モジュールをインポートして妥当性を検証するツールのエントリーポイント（本体は self/import_validator.py）。 |
| json_linter.py | 役割: 提案記録 JSON の必須フィールド（id, status, score_before, score_after, tokens_used）を検証し、欠損を標準出力に警告する CI 用 lin |
| jsonschema.py | 役割: 検証環境に本物の jsonschema が無いため、完了条件の検証コマンド用の |
| keyword_matcher.py | 断りキーワードマッチャー: 事前に定めた断りキーワードリストとパッチテキストを照合し、マッチしたものをリストアウトする門番用初期フィルタ |
| log_example.json | （説明なし） |
| log_patch.py | log_patch.py — propose_self_patch のログを self_patch_log.json（統一 JSON 形式）に記録するロガー |
| log_tracker.py | log_tracker.py: tracker 実行時の timestamp / status / 件数を logs/tracker.log に追記するロガー |
| logs.csv | （説明なし） |
| loop_detector.py | 役割: self/loop_detector.py の再エクスポート shim（ワークスペースルートからの import 用）。 |
| metrics.csv | （説明なし） |
| mock_proposals.json | （説明なし） |
| normalize_titles.py | normalize_titles.py: パッチタイトルを 'fix: subject' 形式に正規化する。stdin から読み、正規化済みタイトルを標準出力に書き、末尾に「normalized N  |
| normalized.txt | （説明なし） |
| notify_report.py | notify_report.py: 生成済み HTML レポートをメール送信するスクリプト（--dry-run で送信を模擬） |
| patches_summary.log | （説明なし） |
| patterns.txt | （説明なし） |
| post_validate_log.txt | （説明なし） |
| pr_status_summary.py | pr_status_summary.py: PR（自己パッチ提案）の記録一覧を読んで、通った・断られた・取り消された件数と日ごとの内訳を集計する読み取り専用ツール |
| proposal.json | （説明なし） |
| recent_patches.py | 最新10パッチのタイトルとトークンデルタを summary 行として標準出力するスクリプト（git 不要の自己完結版） |
| revert_fix.py | revert_fix: 失敗したパッチIDを受け取り git revert を実行して revert_log.txt に記録 |
| revert_log.txt | （説明なし） |
| revert_on_failure.sh | 役割: self/revert_on_failure.sh のラッパ (リポジトリルートからの実行用。本体は self/ 側) |
| review_criteria.md | 自動レビュー基準 |
| risk_cli.py | リスク門番CLI: 差分の置き場所を受け取り、外から渡された点数関数で承認要否を判定し、機械可読な結果と終了番号（承認要=1/不要=0）を出す。 |
| risk_gate.py | risk_gate.py — パッチの危険スコア判定ロジック雛形（ダミー計算式 + 拡張ポイント） |
| risk_history.py | リスク判定の記録（日時・点数・承認要否・理由）を1行1件で追記し、全件読み返して集計する道具 |
| run_gate_check.sh | 役割: CI 門番チェック — generate_mock_pr.py のモック PR を 1 件ずつ risk_gate.evaluate_patch に渡し、スコアが閾値以上なら FAIL / 未 |
| run_tracker.py | CLI ラッパー: config_tracker.json を読み込み、weekly_aggregate を呼び出す |
| schedule_tracker.sh | 役割: 週次の手動実行ラッパ。run_tracker.py を実行し、成功したら generate_report.py を呼ぶ。 |
| schema.json | （説明なし） |
| self_patch_guide.md | 自己パッチ手順ガイド（self_patch_guide.md） |
| self_patch_log.json | （説明なし） |
| test_config_schema.py | config_tracker.json の JSON スキーマを定義し、標準ライブラリのみでキーと型を手動チェックするユニットテスト。 |
| test_patches.json | （説明なし） |
| titles.txt | （説明なし） |
| token_counter.py | token_counter.py: self/logs/token_usage.log（行: <timestamp> <tokens>）を読み取り合計トークン数を標準出力する |
| token_estimator.py | パッチファイルの総トークン数（文字数//4）と行変更数（+/−行数）を出力するスクリプト |
| token_guard.py | 役割: 作業開始前に予想トークン量を見積もり、上限に近ければ警告を出す事前ガード |
| token_monitor.py | token_monitor.py: 実行ごとのトークン使用量を token_usage.csv に追記記録するモニタ |
| token_retry.py | 役割: トークン上限到達例外（TokenLimitError）を捕捉し、リトライ上限まで再試行してからエラーメッセージを返すラッパー |
| token_usage.csv | （説明なし） |
| tracker_flags.py | tracker 用 CLI の共通フラグ (--config, --output-dir) を処理するパーサー |
| trend.txt | （説明なし） |
| trend_calc.py | 週次の安全メトリクス CSV を読み、安全イベント総数（中断 + 安全ブロック）のトレンド方向を U/D/S で出力する器。 |
| validate_patch_meta.py | validate_patch_meta.py — パッチファイルのメタデータ必須項目（title, risk-level, token-estimate）を検証し、pass/fail と不足項目を標準 |
| validate_self_patch.py | validate_self_patch.py — 自己パッチ（unified diff）の形式・保護パス・ハフ行 Consistency を検証し OK / エラーを出力する |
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

先頭に説明の無いファイルが 81 件あります（役割が分からないもの）。
