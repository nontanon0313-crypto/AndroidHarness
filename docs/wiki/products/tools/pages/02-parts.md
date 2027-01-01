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
| selector.py | analysis/selector.py: ASTで型ヒント欠けの関数定義を検索し、修正候補を論理的に選別する |

#### docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| SELF_PATCH_FAILURES.md | 自己パッチ提案手順の障害事例集 |
| error_pattern_analysis.md | エラーログの典型的パターン分類と「修正可能／致命的」判断基準 |
| loop_stop_conditions.md | 出力ループ停止条件の再検証メモ |
| self_correction_test_steps.md | 自己修正プロセスの検証用シナリオ・手順書 |
| self_parsing_patterns.md | self/ 配下の Python 構文解析（AST）パターン調査メモ |

#### docs/rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ast_analysis_guide.md | AST を用いた自分のコード解析ガイド |
| diff_generator_spec.md | 差分生成エンジン仕様書（R&D / 自律修正用） |

#### learning
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ast_type_hint_practice.py | ast.NodeVisitor で FunctionDef の引数型ヒント有無を判定する練習スクリプト |
| log_stats_extract.py | 役割: Python標準ライブラリ(re, collections.Counter)でテキストログからパターンを抽出・集計する学習用スクリプト |
| sample_error.log | （説明なし） |

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| history.jsonl | （説明なし） |
| patch_guard_verification_defect.md | patch_guard 検証コマンド欠陥の記録（2027-01-01 21:00 JST） |
| propose_self_patch_dryrun.log | （説明なし） |
| repair_2026-11-01.gz | （説明なし） |
| repair_2027-01-02.log | （説明なし） |
| repair_history.log | （説明なし） |
| verification_failures.json | （説明なし） |

#### logs/diff_generation
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| diff_generation_connectivity_test_20270101_221143.log | （説明なし） |

#### mock_self
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample_typed.py | 役割: 差分生成エンジンテスト用の「型ヒント付き」サンプルモジュール（mock_self/） |
| sample_untyped.py | 役割: 差分生成エンジンテスト用の「意図的に型ヒント欠落」サンプルモジュール（mock_self/） |

#### result
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| type_hint_report.txt | 型ヒント不足レポート (missing_type_hint) |

#### sandbox_repo
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | sandbox_repo |
| sample.py | 差分提出練習用の最小見本ファイル。自由に修正して diff を取って練習する。 |

#### scripts
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| abort_bad_confirm.py | Abort a self-patch failure confirmation when an invalid command name like 'propo' appears in the inp |
| create_pr.py | 自動 PR 作成スクリプト: 検証に合格した差分を ai ブランチへ送る。 |
| health_check.py | Health check CLI: prints OK when the harness environment is operational. |
| hint_scan.py | 役割: self/ 内の Python ファイルから型ヒント不足の箇所を抽出し、候補ファイル一覧を出力するスキャナ。 |
| interrupt_summary_6h_lite.py | 役割: 直近6時間のログから中断理由キーワードを文字列分割のみで抽出・集計し summary_6h.txt を生成する。 |
| log_token_usage.py | log_token_usage.py: harness run 終了時にトークン使用量を token_usage.csv に1行追記するスクリプト。 |
| run_autotest.py | 自動テスト実行スクリプト: tests/ 以下のテストファイルを探して python3 -m unittest で実行し、結果を表示する。 |
| summary_last6h.py | scripts/summary_last6h.py - failure_log.txt を直近6時間に絞り込み、失敗タイプ別件数を JSON で出力する |
| syntax_profile_scan.py | 役割: self/ 内の主要な .py ファイルを ast で統計解析し syntax_profile_report.txt を生成するスクリプト |
| test_result_parser.py | unittest の実行結果（OK / FAILED / ERROR）を判定して終了コードを返すスクリプト |

#### self_tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| propose_self_patch.py | 役割: 自己リポジトリへの微小修正を提案する。--dry-run 時は PR 番号を標準出力へ出す。 |
| record_self_patch_calls.py | 役割: propose_self_patch を呼び出し、その結果（PR 番号の有無を含む）を self/logs/self_patch_calls.json に JSON 配列として追記記録する。 |

#### snapshots
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| index.log | （説明なし） |
| snapshot_20270102-015022.txt | git snapshot |
| snapshot_20270102_015739.tar | （説明なし） |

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
| pr_template.md | （説明なし） |

#### test
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| runner.py | 役割: 最小の自動テストランナー（test_*.py を検出して unittest で実行し、何もなければ内蔵スモークテストを実行して OK を出す） |

#### tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | tests パッケージ化マーカー: 作業場所の一番上から tests.xxx として読み込めるようにする。 |
| sample.patch | （説明なし） |
| self_fix_test_cases.py | 役割: 自己修正検証用テストケース群（型ヒントを意図的に誤った/欠落させた状態。修正前は FAIL するのが正常）。 |
| test_diff_context_check.py | 役割: diff_context_check.py の単体テスト（正しい差分・行ずれ差分・別ファイル差分と CLI 出力を検証） |
| test_diff_normalize.py | 役割: diff_normalize.py の単体テスト（CRLF・行末空白・末尾改行の正規化と行数不変を検証） |
| test_diff_preview.py | 役割: 差分適用プレビュー機能（self/diff_previewer.py と self/tools/diff_preview.py）の単体テスト。 |
| test_diff_report.py | self/tools/diff_report.py の単体テスト（サンプル自己リポジトリで行数・compile 判定・壊れた差分の error 判定を検証） |
| test_diff_review_summary.py | 役割: diff_review_summary.py の単体テスト（tests/ の差分サンプルの既知の行が要約に出ることを検証） |
| test_diff_simulator.py | 差分パッチを一時ディレクトリにコピーして適用し、構文エラーが無いかを確認するシミュレーターテスト |
| test_failure_classification.py | 集計（count_failures/summarize）のユニットテスト: 4 種の失敗パターン件数が正しく数えられるか確認 |
| test_failure_stats_api.py | 役割: self/failure_stats.py の FAILURE_DICT（API_ERROR 含む）と API エラー集計関数のテスト |
| test_golden_diff_match.py | golden_diff_match のテスト: 小さな関数の型注釈1箇所の期待差分で一致と相違を確かめる。 |
| test_health_check.py | 役割: self/health_check.py が「失敗」を正しく検知できるかをわざと壊したファイルで検証する単体テスト。 |
| test_hint_filter.py | hint_filter の unittest：安全でない候補が False になることと、安全な候補が通ることを検証する。 |
| test_impact_scope.py | 役割: impact_scope の絞り込みを「一致0件・1件・複数件」の3パターンで確かめる unittest |
| test_infer_type_hints_full.py | suggest() 既定値・引数名・代入値の 3 手掛かりから型候補を返すテスト（関数・クラス・メソッドの計5ケース）。 |
| test_infer_type_hints_min.py | suggest() 既定値から型候補を返す最小版のユニットテスト（関数・クラス・メソッド）。 |
| test_log_token_usage.py | 役割: log_token_usage.py がモックされたトークン環境で token_usage.csv を正しく作成することを検証する |
| test_patch_audit_log.py | self/tools/patch_audit_log.py の単体テスト（3件追記と読戻し・壊れた行の読み飛ばし・対象ファイルキーの必須性を検証） |
| test_patch_branch_committer.py | patch_branch_committer のテスト: ブランチ名生成と既存ブランチ扱い、既定非実行を確認する。 |
| test_patch_config.py | test_patch_config.py - unit tests for self/tools/patch_config.py |
| test_patch_planner.py | 役割: self/autofix/patch_planner.py の入金（入力検証）と出力形式（差分列表）を確認する unittest。 |
| test_patch_workspace.py | self/tools/patch_workspace.py の unittest: 隔離コピーが元ファイルを読んだまま成り立つか検証 |
| test_pr_selfcheck.py | 役割: pr_selfcheck の合格・行数超過・無関係ファイル混在の3ケースを unittest で確かめる。 |
| test_propose_patch_client.py | 提案呼び出しクライアントのテスト: 成功・失敗・再試行の計4ケース |
| test_propose_self_patch.py | 役割: propose_self_patch.py の単体テスト（PR 番号生成と CLI 出力を検証） |
| test_repro_check.py | repro_check のテスト: 同じ入力2回の一致例と、1行が違う例の2通り。 |
| test_resolve_path.py | tests for self/tools/resolve_path.py (resolve_path helper) |
| test_retry.py | utils/retry.py の @retry デコレーターの単体テスト（再試行回数とバックオフ待機時間を検証） |
| test_sample_self_repo.py | tests/fixtures/sample_self_repo.py の書き出し検証テスト。 |
| test_scanner.py | tests/test_scanner.py: hint_scanner の候補選定ロジック（存在・空・ヒント不足）を検証する |
| test_secret_scan.py | secret_scan.py の単体テスト: キー風の高値は検出、正常な差分は 0 件。 |
| test_self_patch_candidates.py | 役割: self_patch_candidates.py の単体テスト（ast 解析と CLI・JSON 出力を検証） |
| test_self_patch_safety_rules.py | 役割: self_patch_safety_rules.check_diff の単体テスト（良い差分3件・悪い差分3件） |
| test_self_scan_coverage.py | 役割: self_scan_coverage.py の単体テスト（走査・失敗の継続・集計・JSON書き出しを検証） |
| test_shortest_path.py | 役割: shortest_path_typed.py の型ヒント付き最短経路関数の境界条件を unittest で検証する |
| test_summary.py | 役割: summary_last6h.py の単体テスト（一時 failure_log.txt を作り直近6時間の失敗件数 JSON を検証） |

#### tests/diff_samples/case_01_line_change
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| after.txt | （説明なし） |
| before.txt | （説明なし） |

#### tests/diff_samples/case_02_append
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| after.txt | （説明なし） |
| before.txt | （説明なし） |

#### tests/diff_samples/case_03_delete
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| after.txt | （説明なし） |
| before.txt | （説明なし） |

#### tests/diff_samples/case_04_new_file
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| after.txt | （説明なし） |
| before.txt | （説明なし） |

#### tests/dummy_refactor
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| finance.py | 型ヒント挿入演習用: 簡単な金融計算。 |
| models.py | 型ヒント挿入演習用: データモデルの定義。 |
| shapes.py | 型ヒント挿入演習用: 図形の面積計算。 |
| stack.py | 型ヒント挿入演習用: スタックとキューのデータ構造。 |
| utils.py | 型ヒント挿入演習用: 汎用ユーティリティ関数。 |

#### tests/fixtures
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | tests.fixtures パッケージ化マーカー: from tests.fixtures.sample_self_repo import … で読めるようにする。 |
| sample_self_repo.py | サンプル自己リポジトリの生成: 型ヒントなし関数入り .py を2ファイル書き出し、差分生成の試作対象を作る。 |

#### tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| diff_gen_log_connectivity.py | 役割: 差分生成ログの出力先 logs/diff_generation/ を作成し、Python からタイムスタンプ付きログファイルを |
| gen_interrupt_summary_6h.py | 役割: 直近6時間の中断理由をログから集計し summary_6h_20270117.txt（中断 6h サマリー）へ書き出す。 |
| patcher.py | Diff適用用パッチ実行ラッパー |
| rollback_check.py | rollback_check: 修正案適用前のバックアップと、適用失敗時の元への復元(ロールバック)を自分で作成して検証する安全ネット |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | utils パッケージの初期化ファイル |
| backup.py | 安全なファイルバックアップと復元ユーティリティ（.bak コピーとリストア） |
| git_ops.py | Feature ブランチ管理用 Git 操作ユーティリティ（feature/self-patch-<date> の作成・切り替え・確認） |
| pr_gen.py | 自動生成 PR 用 Markdown 本文ジェネレーター（差分情報と修正理由から定型文の PR 本文を作る）。 |
| retry.py | API 呼び出し向け @retry デコレーター（指定例外を最大 N 回・指数バックオフで再試行） |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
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
| check_git_cmd.py | gitコマンドが利用可能かを確認するスクリプト（コマンド不足による検証失敗を防ぐ） |
| check_syntax.py | check_syntax.py - 修正直後の Python ファイルを py_compile(doraise=True) で構文チェックし、Syntax OK / NG を判定する軽量スクリプト |
| cleanup_env.sh | cleanup_env.sh - 検証（テスト実行）失敗後に一時ファイルや中途半端な状態を片付け、環境を元に戻すスクリプト |
| collect_patch_logs.py | 役割: 自己パッチ提案の記録ログ（patch 系 json/jsonl）を走査し、件数・成功/失敗内訳・失敗理由の上位を summary_patch_logs.json に集計する。 |
| consistency_check.py | consistency_check.py - 修正後のファイル整合性を検証する簡易テスト（構文エラー・インポートエラーを確認し、結果を出力する） |
| create_file_index.sh | create_file_index.sh - 修正対象のPythonファイルを走査し、ファイルごとに定義されている関数・クラスのインデックス（file_index.json / file_index. |
| create_snapshot.sh | create_snapshot.sh - コード修正前のファイル状態を snapshots/ に保存し、失敗時に元へ戻せるようにする |
| cross_candidates.json | （説明なし） |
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
| git | （説明なし） |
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
| self_patch_candidates.py | 役割: self/ 配下の Python を ast で走査し、型注釈欠落の関数行を out/candidates.json に書き出すCLI |
| self_patch_safety_rules.py | 役割: 自己リポジトリへのパッチが安全条件（許可パス・行数上限・削除ゼロ）を満たすかを検査する。 |
| self_scan_coverage.py | 役割: self/ 配下の .py を1つずつ ast.parse で読み、解析可否と行数を集計して out/coverage.json に書き出す道具 |
| shortest_path.py | 役割: 作業場所の一番上から self/shortest_path.py を読み込むための互換ラッパー |
| shortest_path_learning.py | 最短経路を求めるグラフ探索アルゴリズム（BFS/Dijkstra）の学習用スクリプト |
| shortest_path_typed.py | 役割: 型ヒント付きの最短経路関数（BFS と Dijkstra）と境界条件の処理を提供する |
| stub_generator.py | stub_generator.py: ASTで対象ファイルのトップレベル関数名を抽出し、tests/ 配下にunittest形式の最小スケルトンを生成する |
| success_log_aggregator.py | 役割: 自動テストに合格した修正の成功ログ（JSONL/JSON）を集計し、ファイル別・難易度（トークン量）別の統計を出力する。 |
| summary_6h.txt | 中断理由サマリー（直近6時間 / 中断 6h） |
| summary_6h_20270117.txt | 中断理由サマリー（直近 6 時間 / 中断 6h） |
| summary_last6h.py | 役割: failure_log.txt の直近6時間の失敗件数を集計し JSON で標準出力するスクリプト。 |
| summary_patch_logs.json | （説明なし） |
| syntax_checker.py | 構文エラー自動検知器: 修正適用後の .py がインポート可能か（ast.parse / compileall）を確認する第一段階ガード |
| syntax_profile_report.txt | （説明なし） |
| temp_file_manager.py | 差分適用前に元ファイルを保護するための一時ファイル作成・削除ヘルパー |
| test.patch | （説明なし） |
| test_diff_generator.py | 役割: diff_generator.generate_unified_diff の出力形式を検証する unittest |
| test_env_setup.sh | 役割: 自己修正プロセス用の隔離検証環境を作成し、修正候補ファイルとテストコードをコピーして実行するシェルスクリプト（試作） |
| test_file.py | 構文チェック器の検証用サンプル: 正常な Python コード（check_syntax は True を返すべき） |
| test_file_selector.py | test_file_selector.py — 修正候補ファイル選定ロジック(file_selector_base.select_files)のユニットテスト。 |
| test_health_check_auto.py | 役割: self/health_check.py が「OK」を出力するかを別スクリプトから自動判定するテスト（PASS/FAIL を出力し、検証失敗を防ぐ基盤）。 |
| test_result_schema.json | （説明なし） |
| test_runner_stub.py | 役割: 指定したテストファイル(unittest 形式)を実行し、結果を文字列で返す最小テストランナー |
| test_stub_vs_real.py | 役割: スタブ(mock)応答と本物(propose_self_patch --dry-run)応答の形式突き合わせテスト（PR番号キーの有無を検証） |
| test_target.py | （説明なし） |
| token_usage.csv | （説明なし） |
| try_git_pr.sh | 役割: 自動PR作成用のGit操作手順（ブランチ作成→ダミー変更→コミット→push）を試作するスクリプト |
| type_hint_validator.py | 型ヒント文字列の文法妥当性を検証するユーティリティ |
| unified_diff_practice.py | difflib.unified_diff の練習スクリプト（固定スニペット + 実ファイル検証） |
| unparse_study.py | 役割: ast.unparse で AST ノードをソース文字列へ戻す手順（ノード単位・モジュール単位・変更後ノードの再生成）を習得・検証するスクリプト。 |
| validate_diff.py | 差分ファイルの構文妥当性検証スクリプト: self/docs/self_patch_20270117.diff を読み、パッチ後のコードが ast で構文正しいか検証する |
| verification_fix.py | 役割: propose_self_patch 系 CLI の JSON 出力形式と引数渡しが検証スクリプトの期待と一致するかを単一スクリプトでシミュレーション検証する |
| verification_format_sample.json | （説明なし） |
| verify_file_integrity.py | ファイル整合性確認ツール: ファイルリスト(パス+サイズ+sha256)をベースラインと差分比較し、必須ファイル削除・重要設定ファイルの意図しない上書きを検出する |
| verify_patch.py | 型ヒント差分適用後の構文・import検証ラッパー |
| workspace_manager.py | workspace_manager.py: 差分パッチ適用時の安全な一時ディレクトリ管理（生成・クリーンアップ・保存） |
| improve-data.md | # 原因 |
| improve-code.md | CODE 作業の初回合格を上げるための改善メモ |
| improve-code.md | improve-code.md — CODE 作業の初回合格率（41% / 151 件）改善メモ |
| improve-git.md | # 原因 |
| improve-data.md | improve-data.md — DATA 作業の初回合格率（31% / 32 件）改善メモ |
| improve-git.md | GIT 作業の初回合格率改善（33%） |
| improve-data.md | improve-data.md |
| improve-research.md | RESEARCH 作業の初回合格が低い原因と次からの決まり |

先頭に説明の無いファイルが 38 件あります（役割が分からないもの）。
