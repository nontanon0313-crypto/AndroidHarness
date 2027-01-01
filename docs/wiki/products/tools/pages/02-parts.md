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
| analyze_verif_failures.py | 検証失敗(VERIFICATION_FAILED)を 実行エラー/出力不一致/不明 に分類する分析スクリプト |
| apply_diff_test.py | 差分(diff)が対象ファイルに正しく適用できるかを、実ファイルを書き換えずに仮想的に確認する試作スクリプト。 |
| ast.py | 標準astの互換シム: 標準ライブラリのastをそのまま再エクスポートする（self/内でのimport astの挙動は変えない）。 |
| ast_parser.py | AST解析用最小パーサー：Pythonソースから関数定義と行番号を抽出する |
| ast_practice.py | ast.NodeTransformer で FunctionDef の引数に型ヒントを付与して unparse する練習スクリプト |
| ast_range_study.py | 役割: Python 標準の ast モジュールで「関数名 -> 開始行/終了行」を特定する調査スクリプト |
| ast_segment_test.py | ast.get_source_segment でノードのソース範囲（行・列）を特定する練習・検証スクリプト |
| ast_transform_practice.py | ast.NodeTransformer で関数定義に単純な型ヒントを付与する最小実装の練習スクリプト |
| ast_type_check_study.py | AST を使った簡易型ヒント不一致検知: 関数定義と呼び出しの型ヒントを ast で照合する |
| ast_visualizer.py | 役割: self/ast_visualizer.py へのインポート互換 shim（ワークスペース直下からの `from ast_visualizer import dump_ast` 用） |
| baseline_impact_scan.json | （説明なし） |
| baseline_test.py | 役割: self/impact_scan.py の現在出力挙動を記録し、修正後の差分を検知する基準テスト。 |
| check_git_cmd.py | gitコマンドが利用可能かを確認するスクリプト（コマンド不足による検証失敗を防ぐ） |
| check_handbook_consistency.py | Handbook consistency checker: verifies required headings in a handbook file before merge. |
| check_syntax.py | check_syntax.py - 修正直後の Python ファイルを py_compile(doraise=True) で構文チェックし、Syntax OK / NG を判定する軽量スクリプト |
| cleanup_env.sh | cleanup_env.sh - 検証（テスト実行）失敗後に一時ファイルや中途半端な状態を片付け、環境を元に戻すスクリプト |
| collect_patch_logs.py | 役割: 自己パッチ提案の記録ログ（patch 系 json/jsonl）を走査し、件数・成功/失敗内訳・失敗理由の上位を summary_patch_logs.json に集計する。 |
| consistency_check.py | consistency_check.py - 修正後のファイル整合性を検証する簡易テスト（構文エラー・インポートエラーを確認し、結果を出力する） |
| create_file_index.sh | create_file_index.sh - 修正対象のPythonファイルを走査し、ファイルごとに定義されている関数・クラスのインデックス（file_index.json / file_index. |
| create_snapshot.sh | create_snapshot.sh - コード修正前のファイル状態を snapshots/ に保存し、失敗時に元へ戻せるようにする |
| cross_candidates.json | （説明なし） |
| diff_check.py | 役割: self/ 写しと本体（現在の作業ディレクトリ）の差分を比較し、乖離度を表示するツール |
| diff_generator.py | 役割: 修正前・修正後の文字列から標準 Unified Diff 形式の差分文字列を生成するプロトタイプ |
| diff_generator_test.py | Unified Diff 形式の出力テスト: 修正前/修正後テキストから標準 unified diff 文字列を生成し検証する |
| diff_logger.py | diff_logger.py - 差分生成結果（成功/失敗と内容）をJSONLログに記録する仕組み |
| diff_normalize.py | 差分テキストの改行と空白を正規化する（CRLF/CR→LF 統一、行末空白除去、末尾改行保証、行数不変検証）。 |
| diff_review_summary.py | 役割: 統一差分テキストを読み、changed 関数名・追加/削除行数・影響ファイル数を PR 向け箇条書きにまとめる |
| diff_simulator.py | 差分適用シミュレータ: unified diff を実ファイルに書かずにメモリ上で適用し、成否と結果を表示する |
| diff_tester.py | diff_tester.py - ast.NodeVisitor で FunctionDef ノードの開始行・終了行を特定し、get_source_segment で修正範囲を切り出す検証スクリプト |
| diff_validator.py | 後方互換用シム。実装は self/diff_validator.py にある。 |
| diff_viewer.sh | 役割: PR作成後に差分（diff）を標準出力またはファイルへ書き出し、人間がレビューしやすくするスクリプト |
| error_analyzer.py | 役割: 検証失敗メッセージのエラー種別抽出（実体は self/tools/error_analyzer.py）。 |
| error_finder.py | error_finder.py: 実行ログから 'error'/'exception' を含む行を抽出し、ファイル名と行番号を特定するスクリプト |
| example_diff.py | 役割: Python 標準ライブラリ difflib で Unified Diff を生成する最小実装例 |
| extract_funcs.py | AST で関数定義を数えて出力するスクリプト（self/ の単一ファイルを引数で受け取る）。 |
| failure_dict_api_error.json | （説明なし） |
| failure_log.txt | （説明なし） |
| failure_template.json | （説明なし） |
| file_index.json | （説明なし） |
| file_index.md | ファイルインデックス（修正対象ファイルと定義されている関数・クラス） |
| file_integrity_baseline.json | （説明なし） |
| file_scanner.py | self/ 配下を再帰走査して対象 .py ファイルのリストを返すディレクトリ走査器。 |
| file_selector.py | 差分生成エンジンの入力リスト確定用: self/ 配下から修正候補ファイルを選別するスクリプト。 |
| file_selector_base.py | file_selector_base.py — self/ 配下の Python ファイルから「パターン合致ファイル」を抽出する選定ロジックの基礎部分。 |
| func_stub_generator.py | func_stub_generator: Python ソースから関数シグネチャを抽出し中身を pass にしたスタブを生成する。 |
| generate_handbook.py | generate_handbook.py: 名前と手順の説明からハンドブックをテンプレートから生成する CLI スクリプト |
| git_error_classifier.py | 役割: git コマンドの失敗メッセージからエラー種別（リポジトリ状態/認証/ネットワーク等）を判定する小型ユーティリティ。 |
| git_safety_check.py | Git状態の安全確認ユーティリティ — リポジトリがクリーンなら0/True、変更があれば1/Falseを返す |
| git_snapshot.py | git_snapshot.py - git rev-parse HEAD と git diff --stat の結果を snapshots/ のタイムスタンプ付きファイルへ保存する（修復の参照点） |
| git_snapshot_script.py | git_snapshot_script.py - 修正開始前のファイル状態を一時ディレクトリ（既定）または git stash で退避し、退避後の変更ファイルを正確に比較できるようにする |
| golden_diff_match.py | 期待差分（ゴールデン差分）と自動生成差分を比較し、一致か違いの行列表現を返すツール。 |
| health_check_integration_test.py | 健康状態確認スクリプトの統合テスト: 「ファイル存在確認」と「Python文法バリデーション」の個別スクリプトを呼び出し、期待どおり OK / エラーを返すかを検証する |
| hint_scanner.py | hint_scanner.py: 型ヒント候補ファイルのスキャナ。存在する・中身が空でない・ヒント不足の .py のみ候補として返す |
| integrity_checker.py | ファイル整合性チェッカー: 2ファイルのサイズ・sha256ハッシュ・期待行を比較して改ざんや意図しない変更を検知する |
| line_diff.py | line_diff.py: 2つのファイルの差分を標準ライブラリだけで読み込み、差分行を行番号付きで出力する |
| log_analyzer.py | 実行ログファイルから 成功/失敗ステータスとエラー内容を読み込み、サマリーを出力するパーサー |
| log_token_usage.py | 役割: 環境変数に設定されたトークン使用量を token_usage.csv に記録する |
| loop_detector.py | self/loop_detector.py のインポート用シム(ワークスペースルートから import できるようにする)。 |
| make_fix_pr.sh | 役割: 修正作業用のブランチ作成 → 変更の add → commit → ai/ ブランチへの push を一括実行する実験用ヘルパースクリプト。 |
| make_patch_file.sh | 役割: 差分ファイルを self/patches/ 以下へ yyyymmdd_HHMMSS.diff 形式（または任意の名前）で書き出す。 |
| missing_hints.py | 役割: ast で FunctionDef を走査し、引数・戻り値に型ヒントがない関数を検出するスクリプト（試作）。 |
| patch_branch_committer.py | 差分コミット用ヘルパ: 日付から feature/self-patch-YYYYMMDD ブランチ名を作り staging/commit のコマンド列を組み立てて返す(既定では実行しない)。 |
| patch_exclude.py | patch_exclude のトップレベルエイリアス：self/patch_exclude.py を作業場所の一番上から import 可能にする。 |
| patch_retry_logic_test.py | 差分パッチ適用失敗時のリトライ判定ロジック試作（エラー種別分類と停止/再試行判断、自己テスト付き） |
| patch_simulator.py | パッチ適用シミュレータ: 実ファイルを壊さず一時ディレクトリで unified diff を適用し結果を検証する。 |
| patch_storage_manager.py | PatchStorageManager: パッチ保存用ディレクトリ（patches/）を管理し、タイムスタンプ付きの一意なファイル名で差分を保存する。 |
| patch_test.py | 差分パッチの適用シミュレーション検証：diff パッチを patch コマンドと Python スクリプトの両方で単一ファイルに適用し、結果が期待値と一致するか検証する。 |
| patch_validator.py | 差分パッチの整合性チェック器: 統一 diff を対象 Python ファイルへ適用し、py_compile で構文検証する。 |
| pr_generator.py | diff テキストからPR本文（Summary付き要約）を生成するスクリプトの雛形 |
| pr_pipeline.py | pr_pipeline.py: git add/commit/push/gh pr create を順に実行し、--dry-run なら表示のみ行う。 |
| process_logger.py | 自己修正プロセスのロガー入口（実体は self/process_logger.py。ルートからの import 用）。 |
| project_indexer.py | 役割: Pythonプロジェクトのディレクトリツリーを走査し、関数・クラス・メソッド・トップレベル定数などの定義を収集する簡易インデクサ。 |
| propose_interface.py | プロポーザル送信用 CLI 構造: ブランチ名・PR タイトル・説明を受け取る propose_self_patch の最小インターフェース |
| propose_patch_client.py | 提案処理の呼び出し口: 差分ファイルと説明から PR 番号を返す (通信なし・差し替え可能な裏側・失敗時3回まで再試行) |
| repair_attempt_logger.py | repair_attempt_logger.py: Logs code repair attempts to JSONL for pattern analysis. |
| repair_history_logger.py | repair_history_logger.py: repair_attempt_logger の拡張版。どのファイルをどの目的でいつ修正し検証に成功したかを時系列テキストログ logs/repair |
| repair_logger.py | repair_logger.py: 修正コマンドを実行し、stdout/stderr と終了コードを日次タイムスタンプ付きで logs/ に記録するラッパースクリプト |
| repair_stats_reporter.py | repair_stats_reporter.py: 修正履歴ログ (repair_attempts.jsonl) を読み込み、成功率と失敗パターンの頻度を要約表示する。 |
| repro_check.py | 差分生成の再現性確認ツール: 2つの差分ファイルを読み、一致なら「一致」、違えば相違行を短く出す。 |
| research_ast_scope.txt | （説明なし） |
| research_failure_analysis.txt | （説明なし） |
| research_patch_test.md | git diff の出力形式とパッチ適用の挙動調査 |
| research_utils.py | RESEARCH業務の検索結果から重複・類似テキストを軽量に排除するユーティリティ |
| result_logger.py | 実行結果の成否・詳細をJSON Lines形式でファイルに追記するロガー |
| run_consistency_check.sh | run_consistency_check.sh - 整合性確認テストの実行ラッパー（成功時に consistency_checked と終了コード 0 を出力） |
| run_health_check.sh | 役割: 統合ヘルスチェック（ファイル存在確認＋Python文法検証）を自動実行し、成功時に「OK」を出力するラッパースクリプト。 |
| run_isolated_test.py | 役割: 修正コードを一時ディレクトリへコピーしてテストを実行し、作業ディレクトリを汚さずに検証する。 |
| run_regression_check.sh | run_regression_check.sh: 修正前後のテスト結果記録を比べ、回帰（以前は動いていた機能が動かなくなること）を検出するスクリプト（完了時に regression_checked を |
| run_self_patch_pipeline.py | 自己パッチ一気通貫パイプラインの実行入口: 抽出→解析→差分→安全検査→妥当性確認→コミット命令列→提案呼び出しを順に呼び、合否を out/pipeline_log.txt に1行ずつ記録するCLI |
| safe_rename.py | safe_rename.py: self/ 内ファイルをテキスト置換で安全に関数名リネームする（バックアップ作成付き） |
| sample_failure_logs.jsonl | （説明なし） |
| sandbox_manager.py | 差分生成・検証用の隔離 sandbox を作成・解決・クリーンアップするユーティリティ。 |
| scan_typehint_candidates.py | scan_typehint_candidates.py: self/ 配下の .py を正規表現で走査し、型注釈の無い関数引数を数えて cross_candidates.json を作る |
| secret_scan.py | 差分の追加行から秘密情報風の内容（キー・パスワード・個人値）を検出し警告表にする道具 |
| self-diagnosis-selfdiag-01012040.md | 自己診断: selfdiag-01012040 |
| self-diagnosis-selfdiag-01020026.md | 自己診断: selfdiag-01020026 |
| self_check_logic.py | ファイルパスが self/ 内の安全なディレクトリに属するか、または許可された拡張子かを判定するモジュール。 |
| self_modify_process.md | 役割: 自己修正ハンドブックの共通テンプレート（将来の全ハンドブックの雛形） |

#### .sandbox-work/selftest/code/analysis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| classify_research_failures.py | 役割: ワークスペース内の失敗記録を読み、失敗パターン（取りこぼし/情報の不一致/中断/コードバグ/環境/外部/検証仕様）と引き出し経路（ENTITY/GOAL/KEYWORD/TEXT/PROVEN |
| failure_patterns.md | （説明なし） |
| research_failure_classification.json | （説明なし） |
| selector.py | analysis/selector.py: ASTで型ヒント欠けの関数定義を検索し、修正候補を論理的に選別する |

#### .sandbox-work/selftest/code/docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| SELF_PATCH_FAILURES.md | 自己パッチ提案手順の障害事例集 |
| error_pattern_analysis.md | エラーログの典型的パターン分類と「修正可能／致命的」判断基準 |
| loop_stop_conditions.md | 出力ループ停止条件の再検証メモ |
| self_correction_test_steps.md | 自己修正プロセスの検証用シナリオ・手順書 |
| self_parsing_patterns.md | self/ 配下の Python 構文解析（AST）パターン調査メモ |

#### .sandbox-work/selftest/code/docs/rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ast_analysis_guide.md | AST を用いた自分のコード解析ガイド |
| diff_generator_spec.md | 差分生成エンジン仕様書（R&D / 自律修正用） |

#### .sandbox-work/selftest/code/docs/self
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| REVERT_STEPS.md | 変更を取り消す手順（自分の写しの修正後） |
| SELF_PATCH_HOWTO.md | self/ 直しの提案手順（SELF_PATCH_HOWTO） |

#### .sandbox-work/selftest/code/learning
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ast_type_hint_practice.py | ast.NodeVisitor で FunctionDef の引数型ヒント有無を判定する練習スクリプト |
| log_stats_extract.py | 役割: Python標準ライブラリ(re, collections.Counter)でテキストログからパターンを抽出・集計する学習用スクリプト |
| sample_error.log | （説明なし） |

#### .sandbox-work/selftest/code/logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| analysis_fail_20270102_034054.json | （説明なし） |
| analysis_fail_20270102_034055.json | （説明なし） |
| analysis_fail_20270102_034056.json | （説明なし） |
| analysis_fail_20270102_034134.json | （説明なし） |
| analysis_fail_20270102_034136.json | （説明なし） |
| history.jsonl | （説明なし） |
| patch_guard_verification_defect.md | patch_guard 検証コマンド欠陥の記録（2027-01-01 21:00 JST） |
| propose_self_patch_dryrun.log | （説明なし） |
| repair_2026-11-01.gz | （説明なし） |
| repair_2027-01-02.log | （説明なし） |
| repair_history.log | （説明なし） |
| verification_failures.json | （説明なし） |

#### .sandbox-work/selftest/code/logs/diff_generation
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| diff_generation_connectivity_test_20270101_221143.log | （説明なし） |

#### .sandbox-work/selftest/code/mock_self
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample_typed.py | 役割: 差分生成エンジンテスト用の「型ヒント付き」サンプルモジュール（mock_self/） |
| sample_untyped.py | 役割: 差分生成エンジンテスト用の「意図的に型ヒント欠落」サンプルモジュール（mock_self/） |

#### .sandbox-work/selftest/code/result
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| failure_stage_stats_report.txt | failure_stage_stats 集計結果（停止理由の段階別件数） |
| handbook_stats_report.txt | handbook_stats 集計結果 |
| type_hint_report.txt | 型ヒント不足レポート (missing_type_hint) |

#### .sandbox-work/selftest/code/scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| abort_bad_confirm.py | Abort a self-patch failure confirmation when an invalid command name like 'propo' appears in the inp |
| build_handbook_index.py | 手順書置き場（self/docs/autonomy/）の各ファイルの役割を 1 行ずつ並べた索引 HANDBOOK_INDEX.md を自動生成するスクリプト |
| check_self_patch.py | 役割: 作業前スナップショットと現在のファイルを比べ、行数増加と危険語不増を判定して PATCH_OK/PATCH_NG を印字する検査 |
| check_selfmodify_env.py | 役割: 手順を試す環境（python3 / git / 書き込み権 / テストの置き場）の在り無を print で確認する道具 |
| count_handbook_size.py | 手順書（self/docs/autonomy 配下の .md）の行数・文字数を集計して一覧表示するスクリプト |
| create_pr.py | 自動 PR 作成スクリプト: 検証に合格した差分を ai ブランチへ送る。 |
| failure_stage_stats.py | 停止理由の記録の見本を段階（読む・直す・出す）に分けて件数を数え、表ファイルを残す集計スクリプト |
| handbook_stats.py | 手順書（Markdownファイル）の分量を集計し、行数・見出し数・節の空き状況を結果ファイルへ書き出すスクリプト |
| health_check.py | Health check CLI: prints OK when the harness environment is operational. |
| hint_scan.py | 役割: self/ 内の Python ファイルから型ヒント不足の箇所を抽出し、候補ファイル一覧を出力するスキャナ。 |
| interrupt_summary_6h_lite.py | 役割: 直近6時間のログから中断理由キーワードを文字列分割のみで抽出・集計し summary_6h.txt を生成する。 |
| log_token_usage.py | log_token_usage.py: harness run 終了時にトークン使用量を token_usage.csv に1行追記するスクリプト。 |
| render_pr_body.py | 役割: PR_BODY_TEMPLATE.md の空欄を埋めて提出文面を組み立て、必須見出しの欠けを検査する道具。 |
| run_autotest.py | 自動テスト実行スクリプト: tests/ 以下のテストファイルを探して python3 -m unittest で実行し、結果を表示する。 |
| self_copy_check.py | 役割: self/ 内の写しと本体側ファイルの古さ（食い違い）を照合し STALE / NO- 行を出す道具。 |
| self_diff_report.py | 変更前後の2テキストを比較し、増えた・減った・変わった行数を印字する小型道具。 |
| summary_last6h.py | scripts/summary_last6h.py - failure_log.txt を直近6時間に絞り込み、失敗タイプ別件数を JSON で出力する |
| syntax_profile_scan.py | 役割: self/ 内の主要な .py ファイルを ast で統計解析し syntax_profile_report.txt を生成するスクリプト |
| test_result_parser.py | unittest の実行結果（OK / FAILED / ERROR）を判定して終了コードを返すスクリプト |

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
| .harness-self.json | （説明なし） |
| RESEARCH_FAIL_PATTERNS.md | RESEARCH失敗パターンの分類記録 |
| __init__.py | self パッケージ（作業場所内の自己関連部品）。 |
| __main__.py | 役割: 「python3 self/ <ファイル>.py」で self/ 内の任意のツールを実行できるようにするエントリポイント。 |
| candidate_files_list.md | self/ 修正候補ファイルリスト（断片） |
| diff_preview.py | 役割: 差分プレビュー出力関数と差分適用プレビュー機能をまとめたモジュール（読み取り専用）。 |
| diff_previewer.py | 役割: self.diff_preview の互換エイリアス（tests/test_diff_preview.py からの import 用）。 |
| failure_patterns.json | （説明なし） |
| failure_summarizer.py | 検証失敗ログから失敗コマンドとエラー内容をまとめ、同じ失敗の重複を集計して要約を出力するスクリプト |
| flaky_check.py | 役割: 同じ確認命令を何回か繰り返し、回ごとに結果が変わる「ぶれる命令」とその項目名を検出し、記録ファイルに残す道具。 |
| git_tools.py | 役割: self/ 内の git 操作を安全に行うための wrapper（差分が空・エラー時も安定した戻り値を返す）。 |
| impact_scan.py | Python ソースを AST で読み、取り込み関係と名前の使われ方からファイル間の依存図を作り、修正したファイルの影響先と該当行を出す解析ツール。 |
| interrupt_reason_log.py | 役割: 中断された理由を自動で分類し、理由ごとの件数を self/interrupt_reasons.log に書き出す記録スクリプト。 |
| interrupt_reasons.log | （説明なし） |
| loop_detector.py | 役割: 出力/ログ内の同一内容の繰り返しを検出し、loop または no_loop を出力する。 |
| metrics_prototype.py | 自己修正の成果を測定するJSONデータ構造の設計と記録用プロトタイプ |
| modification_log_template.md | 役割: 自己修正（自動修正）の試行ごとに「何を・どう試み・結果どうだった・何を学んだか」を記録する Markdown テンプレート |
| modify_procedure.md | （説明なし） |
| patch_safety_guard.py | 差分の危険箇所を止める安全判定ツール: 変更記録を読み、危険なら理由を返し安全なら通す。 |
| regression_compare.py | regression_compare: 修正前後のテスト結果記録を比べ、坏けた項目と新しく増えた落ちた項目を分けて表示する回帰検出ツール |
| research_experiment.log | （説明なし） |
| research_fail_patterns.md | RESEARCH業務の失敗パターン分類 |
| retry_manager.py | 修正適用（patch適用やファイル書き換え）失敗時のリトライ上限管理機構：カウンタ付きラッパー |
| rollback_check.py | rollback_check: patch 適用失敗時の中途半端状態(競合マーカー・残留ファイル・Git状態・構文)を検査する |
| rules_for_self_modification.md | 役割: self/ 自己修正時に守るべき禁止規則（ガードレール）一覧 |
| sample_typed.py | 型ヒント不一致検知スキャン用のサンプルファイル（意図的な不一致を含む） |
| sandbox_run.py | sandbox_run.py: 実行前後の作業場所のスナップショットを取り、ファイル単位の変化（追加/消滅/size変更）を報告する道具。 |
| self_metrics.json | （説明なし） |
| validate_result.py | 検証結果JSON（単一実行フォーマット/run_results 複数件フォーマット）がスキーマに従っているかを確認するバリデーションスクリプト |
| エラー解析ログ出力.py | 役割: 検証失敗時に、どのコマンドでどう失敗したかを詳しく記録するエラー解析ログ出力ツール |
| 中断理由分類.py | 役割: 作業が止まった理由（中断理由）を自動で分類し、結果を self/中断理由分類結果.json に出力する試作スクリプト。 |
| 中断理由分類結果.json | （説明なし） |
| 停止条件カウンタ.py | 停止条件カウンタ: 出力ループ防止の停止条件（停止シグナル）が発生した回数を数えて記録する |
| 変更対象ファイル.md | 変更候補ファイル（self/ 写しから選出） |
| 安全な修正対象一覧.md | 安全な修正対象一覧 |

#### .sandbox-work/selftest/code/self/app/src/main/assets/probe
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| self_diff.py | 自分の直しの差分を作る（段階 2-1b-2。実行用アプリの中で動かす。ネットは使わない）。 |
| self_unpack.py | 自分のソースの zip を作業場所の self/ に展開する（段階 2-1a。ネットは使わない）。 |
| ws_tidy.py | 共有の作業場所（goal-rsi）のファイル数を確認の写しの上限（2,000）より十分下に保つ（ROADMAP E-3c・[急ぎ]）。 |

#### .sandbox-work/selftest/code/self/app/src/main/assets/product
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| stages.json | （説明なし） |

#### .sandbox-work/selftest/code/self/app/src/main/java/com/androidharness/app/automation
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| Advisor.kt | （説明なし） |
| ApprovalPolicy.kt | （説明なし） |
| AutomationActionReceiver.kt | （説明なし） |
| AutomationAiPlanner.kt | （説明なし） |
| AutomationManager.kt | （説明なし） |
| AutomationNetwork.kt | （説明なし） |
| AutomationRecovery.kt | （説明なし） |
| AutomationRepository.kt | （説明なし） |
| AutomationWorker.kt | （説明なし） |
| Bench.kt | （説明なし） |
| CalcTool.kt | 役割：フェーズ 8 子 3。作業に渡す計算の道具（calc）。十進数で計算し、丸めの桁と方法を毎回明示し、ゼロ除算・単位の不一致は誤りにする（agent/Calc.kt）。 |
| CheckFollowUp.kt | （説明なし） |
| CiUpdateWorker.kt | （説明なし） |
| CodeVolume.kt | 役割：ハーネスが 1 日に書いたコードの行数（ステップ数）を、書いた全部と、確認に合格した作業の成果物に分けて数える。 |
| DayKeys.kt | （説明なし） |
| Decisions.kt | （説明なし） |
| Discovery.kt | （説明なし） |
| EffortStats.kt | 役割：始める前に見積もった難しさが当たっているか、モデルごとにかけた時間・回数で合格がどう変わるかを数える（記録だけ・動作は変えない）。 |
| Evaluation.kt | （説明なし） |
| EvaluationCollector.kt | （説明なし） |
| FactsEffect.kt | （説明なし） |
| FeatureUsage.kt | （説明なし） |
| FxSimWatch.kt | （説明なし） |
| GoalLedger.kt | 役割：中期目標（親タスク）ごとの進み具合と、完了した中期目標の実績を、既存の作業の表から作って書き戻す（新しい表は作らない）。 |
| Housekeeping.kt | （説明なし） |
| Knowledge.kt | （説明なし） |
| KnowledgeProfile.kt | （説明なし） |
| LongGoalStages.kt | 役割：長期目標までの段階（assets/product/stages.json）を読み、作業探しに「今の段階と、終わったときの状態」を渡す。中期目標はその段階に近づけるものだけにさせる。 |
| LoopStatusTool.kt | （説明なし） |
| ModelScout.kt | （説明なし） |
| NotificationTaps.kt | （説明なし） |
| Predictor.kt | （説明なし） |
| Prioritizer.kt | （説明なし） |
| PriorityLog.kt | （説明なし） |
| ProductInventory.kt | 役割：ハーネスが自分の作業場所に作ったもの（ファイルの一覧・行数・1 行の説明・作ったタスク）を書き戻す（仕様サイトの「作ったもの」のページの元。記録だけ）。 |
| ResultsReporter.kt | （説明なし） |
| ResumptionWorker.kt | （説明なし） |
| RetrievalAudit.kt | 役割：知識の引き出し（KnowledgeBase.forTask）が、要る知識を作業の始めに渡せているかを端末の DB で確かめ、結果だけを書き戻す（6 時間に 1 回）。 |
| ReviewWatcher.kt | （説明なし） |
| SelfCheck.kt | （説明なし） |
| SelfDiagnosis.kt | （説明なし） |
| SelfModel.kt | （説明なし） |
| SelfPatchProposer.kt | 役割：段階 2-1b-2。実行用アプリが self/ で作った直し（差分と直したファイル）を、判定側が決まり（SelfPatchRules）で確かめ、今のトークンで別の枝に入れて提案（プルリクエスト） |
| SelfPatchRules.kt | 役割：段階 2-1b-1。ハーネスが自分のコードに出す直し（差分）を、AI を使わない決まりで断るか判定する。判定側（本体）にだけ置き、作業からは変えられない。 |
| SelfPatchTool.kt | 役割：段階 2-1b-3。作業から「自分の直しを出す」道具（propose_self_patch）。差分は実行用アプリで作り、判定側が中身の食い違いと決まりを確かめてから提案を出す。 |
| SelfSource.kt | 役割：段階 2-1a。ハーネス自身のソース（main の今の版）の写しを、自分の作業場所の self/ に置く。main が変わったときだけ取り直す。 |
| SilentInstaller.kt | （説明なし） |
| SlotRetryWhy.kt | （説明なし） |
| Supervision.kt | （説明なし） |
| TaskInbox.kt | （説明なし） |
| TermIndex.kt | 役割：知識を「語句（実体）」に結び付けて引く索引。作業に出てくる語句について知っている知識を、文字の似かたではなく同じ語句を持つかで探す（モデルは使わない）。 |
| TermuxWatchdog.kt | （説明なし） |
| WeaknessTrend.kt | （説明なし） |
| WorkspaceTidy.kt | 役割：ROADMAP E-3c [急ぎ]。共有の作業場所（goal-rsi）のファイル数を測り、確認の写しの上限（2,000）に近づいたら古い残り物を退避する。 |

#### .sandbox-work/selftest/code/self/app/src/main/java/com/androidharness/app/tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| AndroidSdkTools.kt | （説明なし） |
| AppPluginsTool.kt | （説明なし） |
| AppSettingsTools.kt | （説明なし） |
| ArtifactTools.kt | （説明なし） |
| AutomationTools.kt | （説明なし） |
| BgShell.kt | （説明なし） |
| BrowserOpenExternalTool.kt | （説明なし） |
| BrowserTools.kt | （説明なし） |
| ChatAgentTools.kt | （説明なし） |
| ChatImageResult.kt | （説明なし） |
| ChatImageZoomTool.kt | （説明なし） |
| ChatRecallTools.kt | （説明なし） |
| ChatTools.kt | （説明なし） |
| CiBuildResultTool.kt | （説明なし） |
| CiLogSummary.kt | （説明なし） |
| CodeGraphTools.kt | （説明なし） |
| DeviceOwnerShellTool.kt | （説明なし） |
| DoctorTool.kt | （説明なし） |
| EnvProbes.kt | （説明なし） |
| EnvStatusTool.kt | （説明なし） |
| ExecScratchRouting.kt | （説明なし） |
| FileHistoryTools.kt | （説明なし） |
| FileTools.kt | （説明なし） |
| FuzzyEdit.kt | （説明なし） |
| GitHubPullRequestTool.kt | （説明なし） |
| GitHubTools.kt | （説明なし） |
| GitHubWorkflowWaitTool.kt | （説明なし） |
| GitTools.kt | （説明なし） |
| ImageInspectionDelivery.kt | （説明なし） |
| InteractiveTools.kt | （説明なし） |
| LanguageServerTool.kt | （説明なし） |
| LogcatTool.kt | （説明なし） |
| MoreTools.kt | （説明なし） |
| NetTls.kt | （説明なし） |
| NetTools.kt | （説明なし） |
| NpmOnSharedStorage.kt | （説明なし） |
| PageImages.kt | （説明なし） |
| PatchTools.kt | （説明なし） |
| PkgTools.kt | （説明なし） |
| PluginBinPath.kt | （説明なし） |
| PublicHttpAddresses.kt | （説明なし） |
| ReadToolOutputTool.kt | （説明なし） |
| ReminderTools.kt | （説明なし） |
| ResearchHttp.kt | （説明なし） |
| ResearchTools.kt | （説明なし） |
| SearchApiBackends.kt | （説明なし） |
| SearchBackends.kt | （説明なし） |
| SearchBudget.kt | （説明なし） |
| SearchKeyCheck.kt | （説明なし） |
| SearchPassages.kt | （説明なし） |
| SearchProviders.kt | （説明なし） |
| SecretRedactor.kt | （説明なし） |
| ShellPolicy.kt | （説明なし） |
| ShellTool.kt | （説明なし） |
| SkillTools.kt | （説明なし） |
| StorageAccessTool.kt | （説明なし） |
| StructuredPageText.kt | （説明なし） |
| SubagentControlTools.kt | （説明なし） |
| SubagentTools.kt | （説明なし） |
| TavilyPageReader.kt | （説明なし） |
| TmpGuard.kt | （説明なし） |
| Tool.kt | （説明なし） |
| VisualGuideTool.kt | （説明なし） |
| WebSearchText.kt | （説明なし） |
| WorkTaskTools.kt | （説明なし） |
| WorkspaceToolRouting.kt | （説明なし） |

#### .sandbox-work/selftest/code/self/app/src/main/java/com/androidharness/app/tools/mcp
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| McpConnection.kt | （説明なし） |
| McpManager.kt | （説明なし） |
| McpModels.kt | （説明なし） |
| McpOAuth.kt | （説明なし） |
| McpReconnectPolicy.kt | （説明なし） |
| McpToolAdapter.kt | （説明なし） |
| McpTransport.kt | （説明なし） |

#### .sandbox-work/selftest/code/self/backups/before-fix-20270102-023731
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| manifest.json | （説明なし） |
| self__docs__autonomy__ROADMAP.md | （説明なし） |

#### .sandbox-work/selftest/code/self/docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| CANDIDATE_FILES.md | 役割: self/docs/CHANGE_SAFETY_CHECKLIST.md に基づき、self/ 配下で安全に修正できる候補ファイルと除外対象を一覧にした記録。 |
| CHANGE_SAFETY_CHECKLIST.md | 役割: self/ 写しの中で変更してはいけないファイル・操作のリストと安全な変更範囲をまとめた安全性チェックリスト。 |
| CODEMAP.md | （説明なし） |
| COMMAND_FAIL_RECORD.md | コマンド失敗時の標準記録形式のまとめ |
| OUTPUT_LOOP_CONDITION.md | 出力ループ検出の条件（output_loop） |
| SELF_FIRST_PATCH.md | 役割：自分直しの安全な第一歩（段階2）の提出記録：self/ 写しの小さな出力改善と、propose_self_patch での提出手順のまとめ。 |
| a.md | a.md |
| retry_strategies_analysis.md | 検証失敗パターンに基づく再試行戦略の調査 |
| safe.txt | （説明なし） |
| test_case_template.md | 役割: コード修正後にAIが単体テスト・統合テストを生成するための、入力と出力の形式を定義したテンプレート |

#### .sandbox-work/selftest/code/self/docs/autonomy
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ADVANCEMENT_AUDIT.md | 高度化計画と現行実装の照合（2026-12-23） |
| ANOMALY_DETECTION.md | 違和感の自動検知（利用者が見る前に気付く仕組み） |
| AUDIT_2026-12-13.md | AndroidHarness 自律化 監査報告（2026-12-13） |
| BRANCH_COMMIT_RULES.md | 役割: 直しを出すときの名前付け（枝名）・記録（コミットメッセージ）の書き方の共通ルール |
| CAPABILITIES.md | 新しくできるようになったこと |
| CAPABILITY_SURVEY.md | 次の能力の調べ（12/28）：成果の正しさ・目的・知識・情報収集 |
| CHANGE_CHECKLIST.md | 変更前点検表（CHANGE_CHECKLIST） |
| CODE_LAYOUT.md | コードの構成の方針（エージェントが扱いやすい形） |
| COMPARISON.md | ハーネスと Claude の性能比較 |
| DESIGN_A_LOOP.md | 設計：判定と実行の OS 分離（案A）と、自動ループ |
| DETERMINISTIC_PLAN.md | 大きな課題：確定知識・確定演算の分離と、経験的知識・関係性ネットワーク |
| EFFICIENCY_LOG.md | （説明なし） |
| ENV_SETUP.md | ENV_SETUP — 手順（自己修正・テスト）を試す環境の揃え方と確認 |
| EVALUATION_DESIGN.md | 評価基盤（最優先課題・12/22 利用者） |
| EXAMPLE_BRANCH_WALKTHROUGH.md | 役割: 枝を1本作る実例の書き起こし（小さな直し1件: 手順書の誤字修正）。読む・直す・出すの各段階のコマンドと結果を記録する |
| FAILURE_CAUSES.md | 失敗の原因の登録簿 |
| FAILURE_KIND_MAP.md | 失敗の合図と取る手順の対応表（FAILURE_KIND_MAP） |
| HANDBOOK_BOTTLENECK.md | どこで詰まるか件数で見る手順書（弱点を感覚で言わず、段階別の件数で言う） |
| HANDBOOK_CHANGELOG.md | 役割: self/docs/autonomy/ の手順書（ハンドブック）を直したときの変更履歴を時系列で残す正本ファイル |
| HANDBOOK_DRYRUN_LOG.md | 手順書ドライラン記録（HANDBOOK_DRYRUN_LOG） |
| HANDBOOK_INDEX.md | 手順書の索引（HANDBOOK_INDEX） |
| HANDOFF_NOTE_FORMAT.md | 引き継ぎメモの書式（HANDOFF NOTE FORMAT） |
| MODEL_GENERATION_SURVEY.md | モデルを「学習なし」で作る・調節する研究の調べと、ハーネスへの入れ方（12/28） |
| MODIFY_SELF_PROCEDURE.md | 自分を直す手順書 (MODIFY_SELF_PROCEDURE.md) |
| MULTITASK_DESIGN.md | 追加課題：複数モデルによるマルチタスク（12/21 20:14 受領） |
| NEXTGEN_DESIGN.md | AndroidHarness 次世代設計（高度自律・継続学習） |
| NEXT_PLAN_PREDICTION.md | 次の課題（利用者から 12/20 06:34 受領。いまの課題がすべて終わってから着手） |
| PREDICTION_DESIGN.md | 予測・先回り・自己改善（次期開発）の設計 |
| PROBLEM_SOLVING_ENGINE.md | 論理的な問題解決（12/31 利用者の参考「自律型・論理的問題解決エンジン」） |
| PROJECT_STATE.md | （説明なし） |
| PROJECT_STATE_ARCHIVE_1207-1218.md | PROJECT_STATE の詳しい経緯（12/07〜12/18） |
| PROJECT_STATE_ARCHIVE_1219-1222.md | PROJECT_STATE の 12/19〜12/22 の詳しい経緯（12/30 03:32 の定期整理で移した） |
| PROVIDER_LIMITS.md | 提供元の上限のかかり方（公式で確かめたものだけ） |
| PR_BODY_TEMPLATE.md | 役割: 直しを提出するときのリクエスト文のひな型。{{変数を埋める}}順に見出しが決まる。 |
| READ_NOTES.md | 読むメモ（READ_NOTES） |
| READ_SELF_PROCEDURE.md | 自分を読む手順書 (READ_SELF_PROCEDURE.md) |
| RETRY_POLICY.md | 再試行の打ち切り基準（RETRY_POLICY） |
| ROADMAP.md | （説明なし） |
| SAFE_EDIT_RULES.md | （説明なし） |
| SELF_MODIFY_DESIGN.md | 段階 2「自分を直せる」の設計と作業の一覧 |
| SELF_MODIFY_GLOSSARY.md | 自己修正手順書の用語集（SELF_MODIFY_GLOSSARY） |
| SELF_MODIFY_GUIDE.md | 自己修正手順書（SELF_MODIFY_GUIDE） |
| SELF_MODIFY_HANDBOOK.md | SELF_MODIFY_HANDBOOK（自己変更手順書 本体） |
| SELF_MODIFY_PR_STEPS.md | 段階2: 自分で直す → プルリクエスト提出の手順記録 |
| SUBMIT_FIX_PROCEDURE.md | 直しを出す手順 |
| TASK_LIFECYCLE.md | 作業の一生と進み具合の管理（12/28） |
| TOOLS.md | 足した道具の帳簿 |
| change_log_template.md | 役割: 手順書の変更履歴（日付・変更内容・理由・修正者）を記録するための標準テンプレート |
| fix_candidates.md | 修正候補の一覧（fix candidates） |
| fix_history.md | 役割: 修正（パッチ・改修・ hotfix）をいつ・なぜ・何を・どう検証したかを時系列で残す記録ファイル |
| fix_priority.md | 修正候補を選ぶ基準（fix_priority） |
| good_fix_examples.md | 役割: 「自分を直す」際の修正依頼（PRメッセージ・説明文）の優れたパターン調査メモ。良い例・悪い例と形式の推奨をまとめる。 |
| handbook_change_log_template.md | 役割: 手順書（ハンドブック）の変更を「いつ・誰が（どのプロセスが）・何のために」記録するための Markdown テンプレート（記入用にコピーして使う） |
| handbook_scope_and_restrictions.md | 手順書の適用範囲・制限事項（handbook_scope_and_restrictions） |
| handover_memo_template.md | 役割: 修正作業・手順更新の完了時に次の実行や利用者へ「現在の状態」「残りの課題」「次にすべきこと」を伝えるための引き継ぎメモ（Handover Memo）テンプレート。コピーして各 <…> を埋めて |
| risky_changes.md | 壊れやすい変更（高影響箇所）— 注意点記録 |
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

#### .sandbox-work/selftest/code/self/docs/autonomy/tasks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| vw-s1-loop-next-b.json | （説明なし） |
| vw-s1-loop-next.json | （説明なし） |

#### .sandbox-work/selftest/code/self/docs/wiki/pages
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| 01-overview.md | （説明なし） |
| 02-goal.md | （説明なし） |
| 03-architecture.md | （説明なし） |
| 10-tasks.md | （説明なし） |
| 11-run.md | （説明なし） |
| 13-prediction.md | （説明なし） |
| 14-improvement.md | （説明なし） |
| 20-guardrails.md | （説明なし） |
| 21-models.md | （説明なし） |
| 22-database.md | （説明なし） |
| 30-screens.md | （説明なし） |
| 31-build.md | （説明なし） |
| 40-evaluation.md | （説明なし） |
| 41-progress.md | （説明なし） |

#### .sandbox-work/selftest/code/self/metrics
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | self.metrics パッケージ（自分の成績を数える計測部品）。 |
| self_metrics.py | self_metrics.py — 自分の成績（試行の記録と件数・成功率・初回合格率の集計）を数える計測部品。 |

#### .sandbox-work/selftest/code/self/monitoring
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| loop_detector.py | 役割: 出力ループを検出し、繰り返し箇所の前後50トークンを context_buffer 付きで特定ログ出力する。 |

#### .sandbox-work/selftest/code/self/prompts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| self_repair_prompt.txt | 自己修正プロンプト：修正案の作成と同時に「通るべきテスト」を定義させる |

#### .sandbox-work/selftest/code/self/reports
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| diagnostic_report.json | （説明なし） |
| diagnostic_report.txt | （説明なし） |
| fail_kinds_count.md | 失敗の種類ごとの件数 |
| failure_patterns.json | （説明なし） |
| self_diagnosis.json | （説明なし） |
| type_hint_results.json | （説明なし） |
| verification_aggregation.json | （説明なし） |

#### .sandbox-work/selftest/code/self/research
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| failure_pattern_analysis.md | 検証コマンド失敗パターンの収集と「次に試すべき修正」の傾向分析 |

#### .sandbox-work/selftest/code/self/scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| aggregate_verification_results.py | 役割: self/verification_logs/runs/<run_id>/result.json を集約し、成功率・失敗理由分布を self/reports/verification_aggr |
| anomalies.py | （説明なし） |
| anomaly_history.json | （説明なし） |
| anomaly_rules.json | （説明なし） |
| build-debug-apk-termux.sh | AndroidHarness — Termux / arm64 標準 debug APK ビルドスクリプト |
| build_codemap.py | 12/27 利用者「人間ではなくエージェントにとって見やすい構成に」：ソースの地図（docs/CODEMAP.md）を作る。 |
| build_effort.py | 役割：予定表（docs/autonomy/ROADMAP.md）の git の履歴から、項目ごとの当初の見積もり（最初に予定表へ載ったときの見積もり開始〜完了）・ |
| build_guard.sh | Android Harness ビルドガードスクリプト |
| build_products.py | ハーネスが作ったもの（仮想世界・それ以外）の仕様サイトのページを、端末の書き戻し（results/latest.json）から作る。 |
| build_wiki.py | 仕様サイト（Wiki）を作る。GitHub Actions（.github/workflows/wiki.yml）で main の更新のたびに動く。手元でも動く。 |
| check_layout.py | 役割：進捗ページ（harness-results の index.html）で、狭い画面・大きい文字のときに右端で切れて見えない文字が無いかを確かめる。 |
| check_procedure_consistency.py | 役割: 手順書 3 種が「読む」「直す」「出す」の各要素のキーワードを含んでいるかを確認する簡易チェッカー |
| classify_failure_patterns.py | 最近の検証失敗記録を読み込み、失敗タイプごとに分類して self/reports/failure_patterns.json を出力する |
| claude_worktime.py | 役割：Claude（定期点検）の作業時間を git の記録から推定し、日ごとの分を出す（V-6。ハーネスの時間と分けて見るため）。 |
| page_check.py | 進捗ページ（harness-results の index.html）を実際に描画し、利用者に指摘された表示の約束が守られているかを確かめる画面検査。 |
| pr_draft.py | 役割: 差分の文本からプルリクエスト本文の草案（build_pr_body）を組み立てる部品。送信は行わない。 |
| pr_status_tracker.py | PR作成後のステータス管理: PRごとの「追加検証要/マージ待ち/完了」をJSONファイルで軽量に追跡する |
| query_experiment.py | 役割: RESEARCH業務の検索クエリ生成プロンプト案と検索閾値の組み合わせを、校正済みシミュレーションで比較し self/research_experiment.log に書き出す実験スクリプト |
| replan.py | 予定表の引き直し（01/01 16:17 利用者「スケジュールをもう一度引き直せって言ってるのだけど、理解できない？」）。 |
| standardize_patch_error_log.py | 役割: 差分適用(patch)失敗時のエラーを行・構造化ログとして標準形式で記録する。 |
| test_legacy_storage.sh | （説明なし） |
| test_message_truncation.py | Exercise Room's actual truncate query against SQLite: python scripts/test_message_truncation.py. |
| type_hint_report.py | 役割: self/ 内の型ヒント不一致を検知し、結果を self/reports/type_hint_results.json に書き出す。 |

#### .sandbox-work/selftest/code/self/scripts/editor-tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| build.mjs | （説明なし） |
| engine.js | This worker parses source text; it never evaluates workspace code or loads workspace plugins. |
| engine.test.mjs | （説明なし） |
| package-lock.json | （説明なし） |
| package.json | （説明なし） |

#### .sandbox-work/selftest/code/self/scripts/local-model-smoke
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| create-fixture.py | Small deterministic safetensors model for conversion/load tests; not a trained model. |

#### .sandbox-work/selftest/code/self/scripts/local-model-smoke/com/androidharness/app/local
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| LocalNative.java | （説明なし） |

#### .sandbox-work/selftest/code/self/scripts/release-smoke
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ReleaseProbe.java | （説明なし） |
| run.sh | （説明なし） |

#### .sandbox-work/selftest/code/self/test
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| runner.py | 役割: 最小の自動テストランナー（test_*.py を検出して unittest で実行し、何もなければ内蔵スモークテストを実行して OK を出す） |

#### .sandbox-work/selftest/code/self/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| debug_log.txt | （説明なし） |
| debug_logger.py | 役割: 検証失敗時に失敗コマンドの全文・エラー内容・環境変数・直前の成功ファイル状態を self/tests/debug_log.txt に詳細出力するテストユーティリティ |
| mock_dependency_a.py | 依存関係テスト用ダミー: mock_dependency_b を import する側のファイル（解析ツールの検出対象）。 |
| mock_dependency_b.py | 依存関係テスト用ダミー: mock_dependency_a を参照する B 側ファイル（解析ツールの検出対象）。 |

#### .sandbox-work/selftest/code/self/tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| backup_before_fix.py | 役割: 自己修正の直前に指定ファイルの状態を self/backups/ へ保存し、失敗時にロールバックできるようにするスクリプト。 |
| check_safety_scope.py | 変更対象ファイルが安全の仕組みや測定の記録に含まれないかをチェックするスクリプト。 |
| classify_interrupt.py | 役割: self/ 内のログから中断理由を読み取り、output_loop / トークン制限などの種類別に分類する試作関数。 |
| count_fail_kinds.py | 役割: self/ 内のログファイルを読み、失敗の種類ごとの件数を数えて markdown に書き出す |
| diagnostic_report.py | 役割: 自己診断の統計レポートを読みやすいテキストで出力するスクリプト |
| diff_preview.py | 役割: 差分プレビュー表示関数の互換エイリアス（self.diff_preview へ集約済み）。 |
| impact_analyzer.py | 修正影響範囲解析: 関数名を指定すると、その関数を参照/呼び出しているファイル名と行番号を AST と grep で一覧化する。 |
| retry_logic.py | 検証失敗時に同じ条件で自動再試行するリトライロジック（最大試行回数 max_retries 付き） |
| safe_executor.py | 役割: 検証コマンド実行前にカレントディレクトリと環境変数の状態を確認・リセットし、実行後に同じ不合格の再現を防ぐラッパー |
| self_diagnosis_report.py | 役割: 失敗ログをエラー種別ごとに集計し、回数と傾向を self/reports/self_diagnosis.json へ出力するスクリプト |
| simulation_proto.py | 役割: 仮想環境内で「行動」を選ぶ仕組みを小さく試作するスクリプト（自己改善練習の土台） |
| type_hint_missing_scan.py | 役割: self/ 内 .py の関数引数・戻り値の型ヒント不足を ast で走査し result/type_hint_report.txt に一覧出力する |
| type_hint_scan.py | 型ヒント不一致を ast で検出し self/failure_patterns.json に記録するスクリプト |
| verify_failure_logger.py | 役割: 検証失敗を JSON 形式で logs/verification_failures.json に記録・収集するツール |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| .gitignore | （説明なし） |

先頭に説明の無いファイルが 194 件あります（役割が分からないもの）。
