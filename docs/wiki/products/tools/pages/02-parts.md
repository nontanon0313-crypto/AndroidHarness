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

#### .sandbox-work/selftest
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| .selftest-stamp | （説明なし） |
| README.md | 自己修正テスト用サンドボックス |

#### .sandbox-work/selftest/code
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| .gitignore | （説明なし） |
| analyze_fail.py | 役割: 検証コマンドの失敗結果（stdout/stderr）を保存し、エラー原因を分類して傾向を表示する。 |
| baseline_impact_scan.json | （説明なし） |
| baseline_test.py | 役割: self/impact_scan.py の現在出力挙動を記録し、修正後の差分を検知する基準テスト。 |
| check_handbook_consistency.py | Handbook consistency checker: verifies required headings in a handbook file before merge. |
| diff_check.py | 役割: self/ 写しと本体（現在の作業ディレクトリ）の差分を比較し、乖離度を表示するツール |
| generate_handbook.py | generate_handbook.py: 名前と手順の説明からハンドブックをテンプレートから生成する CLI スクリプト |
| pr_generator.py | diff テキストからPR本文（Summary付き要約）を生成するスクリプトの雛形 |
| research_failure_analysis.txt | （説明なし） |
| self_check_logic.py | ファイルパスが self/ 内の安全なディレクトリに属するか、または許可された拡張子かを判定するモジュール。 |
| self_modify_process.md | 役割: 自己修正ハンドブックの共通テンプレート（将来の全ハンドブックの雛形） |
| self_modify_readme.md | 役割: 自己修正ハンドブック一式の入口 README（構成・命名規則・提出フロー・記入例） |
| setup_sandbox.sh | 役割: 自己修正テスト用の隔離サンドボックス（.sandbox-work/selftest/）を作成し、本番コードの作業ツリー全体をコピーする |
| test_self_check_logic.py | self_check_logic.is_safe_path の単体テスト。 |

#### .sandbox-work/selftest/code/analysis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| classify_research_failures.py | 役割: ワークスペース内の失敗記録を読み、失敗パターン（取りこぼし/情報の不一致/中断/コードバグ/環境/外部/検証仕様）と引き出し経路（ENTITY/GOAL/KEYWORD/TEXT/PROVEN |
| failure_patterns.md | （説明なし） |
| research_failure_classification.json | （説明なし） |

#### .sandbox-work/selftest/code/docs/self
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| REVERT_STEPS.md | 変更を取り消す手順（自分の写しの修正後） |
| SELF_PATCH_HOWTO.md | self/ 直しの提案手順（SELF_PATCH_HOWTO） |

#### .sandbox-work/selftest/code/logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| analysis_fail_20270102_034054.json | （説明なし） |
| analysis_fail_20270102_034055.json | （説明なし） |
| analysis_fail_20270102_034056.json | （説明なし） |
| analysis_fail_20270102_034134.json | （説明なし） |
| analysis_fail_20270102_034136.json | （説明なし） |

#### .sandbox-work/selftest/code/result
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| failure_stage_stats_report.txt | failure_stage_stats 集計結果（停止理由の段階別件数） |
| handbook_stats_report.txt | handbook_stats 集計結果 |

#### .sandbox-work/selftest/code/scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| build_handbook_index.py | 手順書置き場（self/docs/autonomy/）の各ファイルの役割を 1 行ずつ並べた索引 HANDBOOK_INDEX.md を自動生成するスクリプト |
| check_self_patch.py | 役割: 作業前スナップショットと現在のファイルを比べ、行数増加と危険語不増を判定して PATCH_OK/PATCH_NG を印字する検査 |
| check_selfmodify_env.py | 役割: 手順を試す環境（python3 / git / 書き込み権 / テストの置き場）の在り無を print で確認する道具 |
| count_handbook_size.py | 手順書（self/docs/autonomy 配下の .md）の行数・文字数を集計して一覧表示するスクリプト |
| failure_stage_stats.py | 停止理由の記録の見本を段階（読む・直す・出す）に分けて件数を数え、表ファイルを残す集計スクリプト |
| handbook_stats.py | 手順書（Markdownファイル）の分量を集計し、行数・見出し数・節の空き状況を結果ファイルへ書き出すスクリプト |
| render_pr_body.py | 役割: PR_BODY_TEMPLATE.md の空欄を埋めて提出文面を組み立て、必須見出しの欠けを検査する道具。 |
| self_copy_check.py | 役割: self/ 内の写しと本体側ファイルの古さ（食い違い）を照合し STALE / NO- 行を出す道具。 |
| self_diff_report.py | 変更前後の2テキストを比較し、増えた・減った・変わった行数を印字する小型道具。 |

#### .sandbox-work/selftest/code/self
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
|  RESEARCH失敗傾向の調査.md | RESEARCH失敗傾向の調査 |
|  エラー解析ログ出力.py | 役割: 検証失敗時に、どのコマンドでどう失敗したかを詳しく記録するエラー解析ログ出力ツール |
|  中断理由分類.py | 役割: 作業が止まった理由（中断理由）を自動で分類し、結果を self/中断理由分類結果.json に出力する試作スクリプト。 |
|  仮想世界データ構造の再確認.md | 仮想世界データ構造の再確認 |
|  停止条件カウンタ.py | 停止条件カウンタ: 出力ループ防止の停止条件（停止シグナル）が発生した回数を数えて記録する |
|  失敗記録の形式.md | 失敗記録の形式 |
|  安全な修正対象一覧.md | 安全な修正対象一覧 |
|  自分を直す作業の手順書.md | 自分を直す作業の手順書 |
| RESEARCH_FAIL_PATTERNS.md | RESEARCH失敗パターンの分類記録 |
| __init__.py | self パッケージ（作業場所内の自己関連部品）。 |
| __main__.py | 役割: 「python3 self/ <ファイル>.py」で self/ 内の任意のツールを実行できるようにするエントリポイント。 |
| candidate_files_list.md | self/ 修正候補ファイルリスト（断片） |
| interrupt_reason_log.py | 役割: 中断された理由を自動で分類し、理由ごとの件数を self/interrupt_reasons.log に書き出す記録スクリプト。 |
| interrupt_reasons.log | （説明なし） |
| metrics_prototype.py | 自己修正の成果を測定するJSONデータ構造の設計と記録用プロトタイプ |
| modification_log_template.md | 役割: 自己修正（自動修正）の試行ごとに「何を・どう試み・結果どうだった・何を学んだか」を記録する Markdown テンプレート |
| modify_procedure.md | （説明なし） |
| research_fail_patterns.md | RESEARCH業務の失敗パターン分類 |
| rules_for_self_modification.md | 役割: self/ 自己修正時に守るべき禁止規則（ガードレール）一覧 |
| self_metrics.json | （説明なし） |
| エラー解析ログ出力.py | 役割: 検証失敗時に、どのコマンドでどう失敗したかを詳しく記録するエラー解析ログ出力ツール |
| 中断理由分類.py | 役割: 作業が止まった理由（中断理由）を自動で分類し、結果を self/中断理由分類結果.json に出力する試作スクリプト。 |
| 中断理由分類結果.json | （説明なし） |
| 停止条件カウンタ.py | 停止条件カウンタ: 出力ループ防止の停止条件（停止シグナル）が発生した回数を数えて記録する |
| 変更対象ファイル.md | 変更候補ファイル（self/ 写しから選出） |
| 安全な修正対象一覧.md | 安全な修正対象一覧 |

#### .sandbox-work/selftest/code/self/docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| CANDIDATE_FILES.md | 役割: self/docs/CHANGE_SAFETY_CHECKLIST.md に基づき、self/ 配下で安全に修正できる候補ファイルと除外対象を一覧にした記録。 |
| CHANGE_SAFETY_CHECKLIST.md | 役割: self/ 写しの中で変更してはいけないファイル・操作のリストと安全な変更範囲をまとめた安全性チェックリスト。 |
| COMMAND_FAIL_RECORD.md | コマンド失敗時の標準記録形式のまとめ |
| OUTPUT_LOOP_CONDITION.md | 出力ループ検出の条件（output_loop） |
| SELF_FIRST_PATCH.md | 役割：自分直しの安全な第一歩（段階2）の提出記録：self/ 写しの小さな出力改善と、propose_self_patch での提出手順のまとめ。 |

#### .sandbox-work/selftest/code/self/docs/autonomy
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| BRANCH_COMMIT_RULES.md | 役割: 直しを出すときの名前付け（枝名）・記録（コミットメッセージ）の書き方の共通ルール |
| CHANGE_CHECKLIST.md | 変更前点検表（CHANGE_CHECKLIST） |
| ENV_SETUP.md | ENV_SETUP — 手順（自己修正・テスト）を試す環境の揃え方と確認 |
| EXAMPLE_BRANCH_WALKTHROUGH.md | 役割: 枝を1本作る実例の書き起こし（小さな直し1件: 手順書の誤字修正）。読む・直す・出すの各段階のコマンドと結果を記録する |
| FAILURE_KIND_MAP.md | 失敗の合図と取る手順の対応表（FAILURE_KIND_MAP） |
| HANDBOOK_BOTTLENECK.md | どこで詰まるか件数で見る手順書（弱点を感覚で言わず、段階別の件数で言う） |
| HANDBOOK_CHANGELOG.md | 役割: self/docs/autonomy/ の手順書（ハンドブック）を直したときの変更履歴を時系列で残す正本ファイル |
| HANDBOOK_DRYRUN_LOG.md | 手順書ドライラン記録（HANDBOOK_DRYRUN_LOG） |
| HANDBOOK_INDEX.md | 手順書の索引（HANDBOOK_INDEX） |
| HANDOFF_NOTE_FORMAT.md | 引き継ぎメモの書式（HANDOFF NOTE FORMAT） |
| MODIFY_SELF_PROCEDURE.md | 自分を直す手順書 (MODIFY_SELF_PROCEDURE.md) |
| PR_BODY_TEMPLATE.md | 役割: 直しを提出するときのリクエスト文のひな型。{{変数を埋める}}順に見出しが決まる。 |
| READ_NOTES.md | 読むメモ（READ_NOTES） |
| READ_SELF_PROCEDURE.md | 自分を読む手順書 (READ_SELF_PROCEDURE.md) |
| RETRY_POLICY.md | 再試行の打ち切り基準（RETRY_POLICY） |
| SAFE_EDIT_RULES.md | （説明なし） |
| SELF_MODIFY_GLOSSARY.md | 自己修正手順書の用語集（SELF_MODIFY_GLOSSARY） |
| SELF_MODIFY_GUIDE.md | 自己修正手順書（SELF_MODIFY_GUIDE） |
| SELF_MODIFY_HANDBOOK.md | SELF_MODIFY_HANDBOOK（自己変更手順書 本体） |
| SELF_MODIFY_PR_STEPS.md | 段階2: 自分で直す → プルリクエスト提出の手順記録 |
| SUBMIT_FIX_PROCEDURE.md | 直しを出す手順 |
| change_log_template.md | 役割: 手順書の変更履歴（日付・変更内容・理由・修正者）を記録するための標準テンプレート |
| fix_history.md | 役割: 修正（パッチ・改修・ hotfix）をいつ・なぜ・何を・どう検証したかを時系列で残す記録ファイル |
| good_fix_examples.md | 役割: 「自分を直す」際の修正依頼（PRメッセージ・説明文）の優れたパターン調査メモ。良い例・悪い例と形式の推奨をまとめる。 |
| handbook_change_log_template.md | 役割: 手順書（ハンドブック）の変更を「いつ・誰が（どのプロセスが）・何のために」記録するための Markdown テンプレート（記入用にコピーして使う） |
| handbook_scope_and_restrictions.md | 手順書の適用範囲・制限事項（handbook_scope_and_restrictions） |
| handover_memo_template.md | 役割: 修正作業・手順更新の完了時に次の実行や利用者へ「現在の状態」「残りの課題」「次にすべきこと」を伝えるための引き継ぎメモ（Handover Memo）テンプレート。コピーして各 <…> を埋めて |
| self_modify_failure_map.md | 失敗の型と手順の不足の対応表（自分の失敗を SELF_MODIFY_GUIDE のどこで止めるか） |
| self_modify_glossary.md | 手順書の用語集（自己修正の手順） |
| self_modify_log_guide.md | （説明なし） |
| self_modify_quiz.md | 用語を使った手順確認の質問集 |
| self_modify_record_sample.md | 役割: 修正記録フォーマットの記入例（直近の失敗 1 件の実例） |
| self_modify_scope.md | 触ってよい範囲の記録 |

#### .sandbox-work/selftest/code/self/docs/autonomy/notes
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| PROPOSAL_NOTES.md | 役割: コード修正の提案文のよい例の調査要点と、自己修正提案にそのまま使える書式案をまとめたメモ |

#### .sandbox-work/selftest/code/self/metrics
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | self.metrics パッケージ（自分の成績を数える計測部品）。 |
| self_metrics.py | self_metrics.py — 自分の成績（試行の記録と件数・成功率・初回合格率の集計）を数える計測部品。 |

#### .sandbox-work/selftest/code/self/reports
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| fail_kinds_count.md | 失敗の種類ごとの件数 |

#### .sandbox-work/selftest/code/self/scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| check_procedure_consistency.py | 役割: 手順書 3 種が「読む」「直す」「出す」の各要素のキーワードを含んでいるかを確認する簡易チェッカー |
| pr_draft.py | 役割: 差分の文本からプルリクエスト本文の草案（build_pr_body）を組み立てる部品。送信は行わない。 |

#### .sandbox-work/selftest/code/self/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| debug_log.txt | （説明なし） |

#### .sandbox-work/selftest/code/self/tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| classify_interrupt.py | 役割: self/ 内のログから中断理由を読み取り、output_loop / トークン制限などの種類別に分類する試作関数。 |
| count_fail_kinds.py | 役割: self/ 内のログファイルを読み、失敗の種類ごとの件数を数えて markdown に書き出す |

#### .sandbox-work/selftest/code/templates
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| handbook_template.md | Handbook: {{NAME}} |

#### .sandbox-work/selftest/code/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_check_glossary_terms.py | 役割: check_glossary_terms.py の単体テスト（定義抜けを不合格とすること・実際の用語集と手順書の合格を確認） |
| test_check_handbook_refs.py | 役割: tools/check_handbook_refs.py が無効な参照（無いファイル名・無いコマンド名）を落とすことを確かめる単体テスト |
| test_check_self_patch.py | 役割: check_self_patch.py の判定が増えた場合と増えない場合で正しく働くかを確認するテスト |
| test_example_branch_walkthrough.py | 役割: 枝を1本作る実例の書き起こし（EXAMPLE_BRANCH_WALKTHROUGH.md）に「読む・直す・出す」と git・python3 のコマンド例が含まれることを確かめる単体テスト |
| test_handbook_structure.py | 役割: ハンドブックの必須セクション見出し（目的・手順・関連ドキュメント）の存在を自動検証する単体テスト |
| test_lint_handbook_style.py | 役割: tools/lint_handbook_style.py が悪い文例を正しく指摘し、良い文例を通すことを確かめる単体テスト |
| test_pr_draft.py | 役割: pr_draft の build_pr_body を空差分・通常差分・行が1つの差分の3ケースで確かめる。 |
| test_self_copy_check.py | 役割: scripts/self_copy_check.py の照合結果（STALE / NO- / 無出力）を固定するテスト。 |
| test_self_diff_report.py | self_diff_report.py の挙動を固定する unittest。一時ファイルは作業場所内に作成し後片付けする。 |
| test_self_metrics.py | test_self_metrics.py — self/metrics/self_metrics.py の確認（空・正常・0件・不正な1件の計4場合）。 |
| test_self_output_baseline.py | 役割: self/failure_summarizer.py の render_summary の今の出力を固定する基準テスト（改善前の基準点） |

#### .sandbox-work/selftest/code/tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| handbook_bad_sample.md | 手順書の悪い文例 |
| handbook_good_sample.md | 手順書の良い文例 |

#### .sandbox-work/selftest/code/tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: tools/ を Python パッケージとして読み込めるようにする空の __init__.py |
| check_glossary_terms.py | 役割: 手順書本文（SELF_MODIFY_GUIDE.md）の専門用語が用語集（SELF_MODIFY_GLOSSARY.md）に定義付きであるか確かめる道具。 |
| check_handbook_refs.py | 役割: 手順書 Markdown に書かれたファイル名とコマンド名を抜き出し、作業場所での実在を確かめて無いものを list 表示する |
| lint_handbook_style.py | 役割: 手順書 Markdown の書き方（手順文の「こと」 endings・見出しの深さ・段落の長さ）を検査する道具 |

#### Tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample_log.txt.masked.txt | （説明なし） |

#### analysis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| classify_research_failures.py | 役割: ワークスペース内の失敗記録を読み、失敗パターン（取りこぼし/情報の不一致/中断/コードバグ/環境/外部/検証仕様）と引き出し経路（ENTITY/GOAL/KEYWORD/TEXT/PROVEN |
| failure_patterns.md | （説明なし） |
| research_failure_classification.json | （説明なし） |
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

#### docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| verification_format.md | 検証結果ログの出力フォーマット定義 |

#### docs/self
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| REVERT_STEPS.md | 変更を取り消す手順（自分の写しの修正後） |
| SELF_PATCH_HOWTO.md | self/ 直しの提案手順（SELF_PATCH_HOWTO） |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| analysis_fail_20270102_034054.json | （説明なし） |
| analysis_fail_20270102_034055.json | （説明なし） |
| analysis_fail_20270102_034056.json | （説明なし） |
| analysis_fail_20270102_034134.json | （説明なし） |
| analysis_fail_20270102_034136.json | （説明なし） |
| verification_failures.json | （説明なし） |
| verification_results.json | （説明なし） |

#### propose
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| proposal_sample.json | （説明なし） |

#### research
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ast_analysis_notes.md | Python ast モジュールによる静的解析パターン調査メモ |

#### result
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| failure_stage_stats_report.txt | failure_stage_stats 集計結果（停止理由の段階別件数） |
| handbook_stats_report.txt | handbook_stats 集計結果 |

#### scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: scripts フォルダを Python パッケージとして読めるようにする空の __init__.py。 |
| basic_hygiene_check.py | 役割: 空白と文字コードの基本点検道具（タブと空白の混在・行末空白・UTF-8 で読めないバイト・末尾改行の不在をファイルごとに数える）。 |
| build_handbook_index.py | 手順書置き場（self/docs/autonomy/）の各ファイルの役割を 1 行ずつ並べた索引 HANDBOOK_INDEX.md を自動生成するスクリプト |
| check_result_format.py | 役割: 検証結果 JSON が決められた書式（verification_format_sample.json と同じ構造）に従っているか検査する |
| check_self_patch.py | 役割: 作業前スナップショットと現在のファイルを比べ、行数増加と危険語不増を判定して PATCH_OK/PATCH_NG を印字する検査 |
| check_selfmodify_env.py | 役割: 手順を試す環境（python3 / git / 書き込み権 / テストの置き場）の在り無を print で確認する道具 |
| check_stdlib_deps.py | 役割: Python ファイルの import 文を ast で集め、標準ライブラリ以外の依存がないか判定して状態と理由出行を表示する点検道具。 |
| check_stdlib_only.py | 役割: Pythonファイルのimport文を解析し、標準ライブラリのみを使用しているか点検するスクリプト |
| check_syntax.py | 構文チェックスクリプト: 指定したPythonファイルが構文的に正しいかを判定して標準出力に結果を出す。 |
| check_whitespace_encoding.py | 役割: 対象ファイルの末尾空白・行末文字（CRLF/LF）・文字コード（UTF-8 など）を点検し、問題があれば出力して終了コード 1 を返す道具。 |
| collect_tests.py | 役割: 作業場所内の Python ファイルを走査し、test のクラスを持つものと直接動かせるものを一覧化し、checks/test_inventory.json に種類・パス・実行コマンドを書き出 |
| compare_before_after.py | compare_before_after: 修正前と修正後のテスト結果を比較し、後退（回帰）があるかを判定する |
| count_handbook_size.py | 手順書（self/docs/autonomy 配下の .md）の行数・文字数を集計して一覧表示するスクリプト |
| env_snapshot.py | 役割: 実行環境（Python のバージョン・実行場所・日付・対象ファイル数）を記録して checks/env_snapshot.json に書き出す道具。 |
| failure_stage_stats.py | 停止理由の記録の見本を段階（読む・直す・出す）に分けて件数を数え、表ファイルを残す集計スクリプト |
| handbook_stats.py | 手順書（Markdownファイル）の分量を集計し、行数・見出し数・節の空き状況を結果ファイルへ書き出すスクリプト |
| integrated_verification.py | 役割: 各个別検証スクリプト（構文・空白/文字コード・標準ライブラリ依存）を順に呼び出し、結果を集計して JSON レポート 1 件にまとめる統合検証の枠組み。 |
| isolate_candidate.py | 役割: 検証対象ファイルを隔離フォルダへコピーし、コピー先パスを標準出力に出す道具。 |
| list_modified_files.py | scripts/list_modified_files.py: 基準内容（git の直前状態または保存したもとの内容）と比べ、内容が変わった Python ファイルだけを行い、パスを1行1個で出す道具 |
| record_environment.py | 役割: 検証実行時の Python バージョンや OS などの環境情報を JSON で記録するスクリプト（再実行不能時の原因切り分け用） |
| render_pr_body.py | 役割: PR_BODY_TEMPLATE.md の空欄を埋めて提出文面を組み立て、必須見出しの欠けを検査する道具。 |
| run_timed_check.py | 役割: subprocess でコマンドを制限秒数の内側に実行し、超過したら打ち切って経過秒数を出す道具。 |
| select_changed_files.py | scripts/select_changed_files.py: 修正前後のファイル差分から、検査が必要なファイルだけを選び出し、パスを1行1個で出す道具。 |
| self_copy_check.py | 役割: self/ 内の写しと本体側ファイルの古さ（食い違い）を照合し STALE / NO- 行を出す道具。 |
| self_diff_report.py | 変更前後の2テキストを比較し、増えた・減った・変わった行数を印字する小型道具。 |
| timeout_run.sh | 役割: コマンドを指定秒数のタイムアウト付きで実行し、時間超過時に終了コード 124 を返すラッパー |
| validate_verification_config.py | 役割: verification_config_schema.json に従って検証設定ファイル（verify_config.json 形式）の妥当性を自動検査する道具。 |
| verification_result_logger.py | 役割: 自動検証の「合格/不合格」判定とエラー内容を JSON 形式で logs/verification_results.json に追記保存する道具 |
| verify_config.py | 役割: 検証共通設定（verify_config.json）を読み込み・検証して VerifyConfig を返す道具。 |
| verify_plan.py | 役割: 実行はせず、候補ファイルと設定から「行ごとの実行計画」を組み立てて標準出力へ出す dry-run 道具。 |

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
| handbook_template.md | Handbook: {{NAME}} |

#### tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| broken_code_example.py | 検証ツールが「不合格」を正しく検出できるか確かめるための、意図的に壊したコード例。 |
| broken_import.py | 役割: 検証基盤が「失敗」を検知できるか確かめるための、意図的なインポートエラーを含むサンプル。 |
| broken_syntax.py | 役割: 検証基盤が「失敗」を検知できるか確かめるための、意図的な文法エラーを含むサンプル。 |
| sample_invalid.py | 構文チェック・テスト実行の動作確認に使う「誤った」Pythonコードのサンプル |
| sample_valid.py | 構文チェック・テスト実行の動作確認に使う「正しい」Pythonコードのサンプル |
| test_basic_hygiene_check.py | 役割: scripts/basic_hygiene_check.py の単体テスト（不良の見本ファイルを自作して検出を確認する）。 |
| test_check_glossary_terms.py | 役割: check_glossary_terms.py の単体テスト（定義抜けを不合格とすること・実際の用語集と手順書の合格を確認） |
| test_check_handbook_refs.py | 役割: tools/check_handbook_refs.py が無効な参照（無いファイル名・無いコマンド名）を落とすことを確かめる単体テスト |
| test_check_proposal.py | 役割: tools/check_proposal.py の単体テスト（項目揃いの合格と項目抜けの不合格を確認） |
| test_check_self_patch.py | 役割: check_self_patch.py の判定が増えた場合と増えない場合で正しく働くかを確認するテスト |
| test_check_stdlib_deps.py | 役割: scripts/check_stdlib_deps.py の単体テスト（正常見本と外部ライブラリ見本の判定切替を確かめる）。 |
| test_collect_tests.py | 役割: scripts/collect_tests.py が、作業場所内に置いた見本ファイルから正しく一覧を作れることを確かめる単体テスト。 |
| test_env_snapshot.py | 役割: scripts/env_snapshot.py が書いた checks/env_snapshot.json に必須の語（キーと値）が入っていることを確かめる単体テスト。 |
| test_example_branch_walkthrough.py | 役割: 枝を1本作る実例の書き起こし（EXAMPLE_BRANCH_WALKTHROUGH.md）に「読む・直す・出す」と git・python3 のコマンド例が含まれることを確かめる単体テスト |
| test_fail_codes.py | verify/fail_codes.classify の場合分けテスト: 5 種類の代表入力で正しい code を返すか |
| test_handbook_structure.py | 役割: ハンドブックの必須セクション見出し（目的・手順・関連ドキュメント）の存在を自動検証する単体テスト |
| test_impact_map.py | 役割: tools/impact_map.py が読み込み文から依存を正しく反向きにまとめることを小さな袋で確かめる unittest |
| test_isolation.py | 役割: 検証用スクリプトが作業ディレクトリを汚染しないよう、shutil で一時コピーしたファイルに対して検証する仕組みを確かめるテスト |
| test_lint_handbook_style.py | 役割: tools/lint_handbook_style.py が悪い文例を正しく指摘し、良い文例を通すことを確かめる単体テスト |
| test_list_modified_files.py | tests/test_list_modified_files.py: 差分のある Python ファイル選び（scripts/list_modified_files.py）の単体テスト。 |
| test_mock_verification.py | 役割: 実際のコード修正を伴わずに、検証基盤が「文法エラー」と「テスト失敗」を検知能否をシミュレーションする単体テスト。 |
| test_pr_draft.py | 役割: pr_draft の build_pr_body を空差分・通常差分・行が1つの差分の3ケースで確かめる。 |
| test_regression_checker.py | 役割: regression_checker.py（修正前後比較による性能退行検知）の比較ロジックの単体テスト。 |
| test_run_timed_check.py | tests/test_run_timed_check.py |
| test_safe_paths.py | self/safety/safe_paths.py の allow_or_deny を確かめるテスト |
| test_self_copy_check.py | 役割: scripts/self_copy_check.py の照合結果（STALE / NO- / 無出力）を固定するテスト。 |
| test_self_diff_report.py | self_diff_report.py の挙動を固定する unittest。一時ファイルは作業場所内に作成し後片付けする。 |
| test_self_metrics.py | test_self_metrics.py — self/metrics/self_metrics.py の確認（空・正常・0件・不正な1件の計4場合）。 |
| test_self_output_baseline.py | 役割: self/failure_summarizer.py の render_summary の今の出力を固定する基準テスト（改善前の基準点） |
| test_syntax_checker.py | verify/syntax_checker.py（compileベースの構文判定）の単体テスト |
| test_timeout_wrapper.py | tests/test_timeout_wrapper.py |
| test_verification_result_logger.py | 役割: scripts/verification_result_logger.py（検証結果 JSON 保存機能）の単体テスト |
| test_verify_config.py | tests/test_verify_config.py |
| test_verify_patch_error_handling.py | 役割: verify_patch.py のエラーハンドリング（詳細エラーメッセージ出力）を確認するテスト |
| test_verify_plan.py | 役割: scripts/verify_plan.py（dry-run の実行計画表示道具）の単体テスト。 |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| handbook_bad_sample.md | 手順書の悪い文例 |
| handbook_good_sample.md | 手順書の良い文例 |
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
| __init__.py | 役割: tools/ を Python パッケージとして読み込めるようにする空の __init__.py |
| check_catalog.json | （説明なし） |
| check_env.py | 検査前に環境の前提（python3・書き込み・空き容量・git）を確かめる道具 |
| check_glossary_terms.py | 役割: 手順書本文（SELF_MODIFY_GUIDE.md）の専門用語が用語集（SELF_MODIFY_GLOSSARY.md）に定義付きであるか確かめる道具。 |
| check_handbook_refs.py | 役割: 手順書 Markdown に書かれたファイル名とコマンド名を抜き出し、作業場所での実在を確かめて無いものを list 表示する |
| check_proposal.py | 役割: 修正提案（propose/*.json）の必須項目が揃っているかを合格・不合格にする検査道具。 |
| impact_map.py | 役割: 指定フォルダの Python ファイルの読み込み文だけを取り、モジュール→そのファイル群の反向き依存表を作る道具 |
| lint_handbook_style.py | 役割: 手順書 Markdown の書き方（手順文の「こと」 endings・見出しの深さ・段落の長さ）を検査する道具 |
| normalize_check_output.py | 役割: 検査出力（終了コード・標準出力・エラー出力・かかった秒）を統一項目名へ整形して 1 件として出す道具 |
| redact_log.py | 検査記録の秘匿化：作業場所外の絶対パスと環境変数値風の英数字かたまりを MASK に置き換える道具 |
| sample_log.txt | （説明なし） |
| sample_raw_check.json | （説明なし） |
| timing_baseline.json | （説明なし） |
| timing_baseline.py | Measure execution time of light test commands and record a baseline. |
| verify_lock.py | 検査の多重実行を防ぐ期限付きロック道具（acquire/release） |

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
| .gitignore | （説明なし） |
| analyze_fail.py | 役割: 検証コマンドの失敗結果（stdout/stderr）を保存し、エラー原因を分類して傾向を表示する。 |
| baseline_impact_scan.json | （説明なし） |
| baseline_test.py | 役割: self/impact_scan.py の現在出力挙動を記録し、修正後の差分を検知する基準テスト。 |
| check_handbook_consistency.py | Handbook consistency checker: verifies required headings in a handbook file before merge. |
| cleanup.py | cleanup.py: 検証終了（成功・失敗を問わず）後に、隔離ディレクトリの一時ファイルと検証ログを安全に削除する道具 |
| diff_check.py | 役割: self/ 写しと本体（現在の作業ディレクトリ）の差分を比較し、乖離度を表示するツール |
| diff_viewer.py | 役割: 検証不合格時に修正前・修正後ファイルの差分(diff)をコンソールへ colours/サマリ付きで表示するツール |
| dry_run_tool.py | dry-runモード付き計画出力ツール: 修正提案を実際に適用せず、変更計画を人間が読める形で表示する。 |
| failure_categories.py | 検証失敗の理由を「構文エラー」「実行時エラー」「テスト失敗」などに分類するための定数・辞書定義モジュール。 |
| gate.py | 安全門番: 標準入力（または引数のファイル）で行列表としてファイル一覧を読み込み、executor/ や AndroidManifest.xml などの安全でないパスを含めば「不合格」、含めなければ「 |
| generate_handbook.py | generate_handbook.py: 名前と手順の説明からハンドブックをテンプレートから生成する CLI スクリプト |
| generate_pass_patch.py | 役割: 安全門番（gate.py）を通過する「合格パッチ」を 1 つ標準出力に生成する。 |
| import_check.py | 役割: 隔離ディレクトリにコピーされた修正コードが標準ライブラリや依存関係を正しくインポートできるかを検証する道具 |
| load_and_validate_settings.py | settings.yaml を settings_schema.yaml に従って検証し、合格で「VALID」、失敗で理由を出力する |
| logger_utils.py | 検証ステップごとのログ区切りユーティリティ |
| pr_generator.py | diff テキストからPR本文（Summary付き要約）を生成するスクリプトの雛形 |
| record_failure_codes.md | 不合格理由分類マスター（record_failure_codes.md） |
| regression_checker.py | regression_checker: 修正前と修正後のテスト結果記録を比べ、合格していたテストが不合格になっていないか（回帰）を判定する |
| research_failure_analysis.txt | （説明なし） |
| rules.md | rules.md — 自己修正の自動検証基盤の作業規則 |
| safety_gate_config.py | 役割: self/safety_gate_config.py の再エクスポート（ルートからの import 用薄いラッパー）。 |
| sample_pass.py | 検証用サンプルコード（正常系）: 構文が正しく、テストがパスする Python ファイル |
| self_check_logic.py | ファイルパスが self/ 内の安全なディレクトリに属するか、または許可された拡張子かを判定するモジュール。 |
| self_modify_process.md | 役割: 自己修正ハンドブックの共通テンプレート（将来の全ハンドブックの雛形） |
| self_modify_readme.md | 役割: 自己修正ハンドブック一式の入口 README（構成・命名規則・提出フロー・記入例） |
| settings_schema.yaml | settings.yaml のスキーマ: 必須/任意の項目と型、選択値を定義する |
| setup_sandbox.sh | 役割: 自己修正テスト用の隔離サンドボックス（.sandbox-work/selftest/）を作成し、本番コードの作業ツリー全体をコピーする |
| slow_script.py | slow_script.py: タイムアウト検知テスト用の検証スクリプト（意図的に sleep を含むが、制限時間内に完了する） |
| summary_reporter.py | summary_reporter.py: 検証ログ（JSON）を読み込み、合格数・不合格数・失敗理由の割合を標準出力に表示する集計スクリプト |
| syntax_checker.py | Python コードが文法的に正しいかを判定する構文チェックモジュール |
| test_self_check_logic.py | self_check_logic.is_safe_path の単体テスト。 |
| timer_wrapper.py | 検証実行時間を計測し実行結果に含める context manager 付きユーティリティ |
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

先頭に説明の無いファイルが 49 件あります（役割が分からないもの）。
