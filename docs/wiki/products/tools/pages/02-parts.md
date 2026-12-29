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

#### .github
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| pull_request_template.md | Pull Request Template |

#### .github/workflows
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ci.yml | （説明なし） |

#### .harness-scratch
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_trigger_fire.json | （説明なし） |
| test_trigger_mem.yaml | テスト: メモリ使用率が99%超なら発火 |
| test_trigger_trigger.json | （説明なし） |

#### ai
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| RSI_architecture_design.md | 再帰的自己改善アーキテクチャ設計 |
| __init__.py | 役割: ai/ を Python パッケージとして扱うための初期化ファイル |
| action_candidates.json | （説明なし） |
| aggregation_schema.md | エラー集計 JSON スキーマメモ |
| analysis_config.json | （説明なし） |
| arg_validator.py | シェル実行引数の安全性を検証するモジュール。 |
| arith_memo.txt | （説明なし） |
| auto_recover_design.txt | （説明なし） |
| autonomous_task_gen.py | エージェント自身の不足する能力を検知し、次にやるべき学習タスクを提案する自律タスク生成プロトタイプ。 |
| backup_rotator.py | ai/backup_rotator.py - 直近N世代のバックアップだけを残して古いものを削除するローテーションモジュール |
| battery.py | 役割: システムから電池残量を読み取り、読めない場合は不明と表示する |
| battery_check.py | 役割: スマートフォンのバッテリー残量を確認する簡易スクリプト |
| battery_check.sh | 役割: バッテリー残量が閾値以下のときに終了コード 1 を返し、作業を一時停止する |
| battery_check_demo.py | 役割: Demo CLI script that prints whether a given battery percentage is safe using the wrapper. |
| battery_check_refactor.py | 役割: バッテリ残量（%）が安全閾値以上かを判定するシンプルなモジュール |
| battery_guard.py | 役割: 電池状態を確認し、充電が必要なら待機して作業の中断を防ぐ |
| battery_mock.py | バッテリー状態を模倣するためのクラス |
| battery_monitor.py | 役割: 電池残量を監視し、閾値を下回った場合に安全に停止する |
| battery_report.py | 役割: バッテリー状態ファイルを読んで現在の残量をパーセントで出力する |
| battery_report.txt | （説明なし） |
| battery_stop.py | 役割: バッテリー残量を監視し、20%以下で停止する関数を提供する |
| behavior_memo.txt | 記憶に基づく行動選択の仕組み |
| behavior_selection_memo.txt | 記憶に基づく行動選択アルゴリズムの調査メモ |
| behavior_selection_research.txt | （説明なし） |
| behavior_weight.py | role: 住人の性格パラメータに基づき行動の重みを計算する試作モジュール |
| calc_error_analyzer.py | 計算式評価時の例外を try-except で捕捉し、エラーの種類をログに記録する。 |
| calc_failures.md | 計算関数の失敗パターンメモ |
| check_completion.py | check_completion: 作業完了時の必要ファイル存在・中身を確認するスクリプト |
| check_failure_classifier.py | 確認コマンドの出力から失敗原因を分類するモジュール |
| check_report.txt | （説明なし） |
| check_safe_log_reader.py | 役割: ai/safe_log_reader.py の空行・破損行スキップ機能を検証するスクリプト |
| checkpoint_manager.py | Checkpoint manager for task state persistence |
| cleaner.py | ai/cleaner.py - 世代管理されたバックアップファイルのうち古いものを削除する掃除モジュール |
| dashboard.html | （説明なし） |
| dashboard_check.py | Role: Check if Flask dashboard /health endpoint returns OK by verifying dashboard app |
| data_format_memo.txt | （説明なし） |
| decision_summary.txt | 判断要約 |
| decision_summary_safe.txt | 判断要約（安全版） |
| diag_memos.py | 役割: ai/フォルダ内テキストファイルのメモ記述を読み込み、完了済みキーワードを含む行の件数を診断するスクリプト |
| edge_case_calculator.md | 式評価の端辺ケース6件メモ |
| error_aggregator.py | 役割: エラーログを集計し、失敗パターンを種別ごとに表示する。 |
| error_categories.json | システムが識別すべきエラーの種類を定義する設定ファイル |
| error_classifier.py | エラーメッセージや失敗ログの種別を、ai/error_categories.json のカテゴリIDに分類するモジュール。 |
| error_dashboard.py | 役割: エラー傾向ログの可視化ダッシュボードを生成する |
| error_detector.py | 役割: 自己改善コードの動作を監視するエラー検知器 |
| error_summary.txt | エラー要約 |
| error_summary_safe.txt | エラー要約（安全版） |
| error_trend_summary.py | エラー傾向ログ集計スクリプト |
| eval_practice.py | 算術式の字句解析と優先順位による簡単な評価関数の練習 |
| exception_handling_notes.txt | Python 例外ハンドリングとデバッグ手法（学習メモ） |
| exception_hierarchy_memo.txt | Python 例外の継承関係と try-except の書き方（メモ） |
| exception_logger.py | ai/exception_logger.py - シミュレーション中の例外発生時にスタックトレースと時刻をファイルへ記録するロガー |
| exceptions.py | 状態管理用例外クラス |
| expression_error_patterns.md | 役割: 式評価で発生しやすい例外パターンと対処法の整理ノート（ai/exception_handling_notes.txt を参照） |
| fail_patterns.txt | 失敗パターンのまとめ（2026-12-29 15:54 時点） |
| fail_patterns_record.json | （説明なし） |
| failure_diagnosis_extended.py | 役割: 電池不足・トークン不足・接続断の3つの新失敗パターンを自動判定する診断モジュール |
| failure_pattern_check.py | 役割: 直近の失敗記録から、同じ原因が繰り返している作業を自動で見つけ、再発防止のヒントを出力する |
| first_pass_checks_guide.md | （説明なし） |
| functional_basics.py | 関数を値として扱い、高階関数とラムダ式で処理を抽象化する学習スクリプト |
| gen_sample_log.py | ai/gen_sample_log.py |
| gen_task_list.py | 作業ディレクトリのファイルを走査し、ファイル名の一覧を出力するスクリプト |
| generate_battery_report.py | 役割: バッテリー健康レポートを生成するスクリプト |
| generate_token_summary.py | 役割: トークン使用量をチェックし、集計してサマリーファイルを作成する |
| git_pr_checklist.md | （説明なし） |
| improvement_history.json | （説明なし） |
| improvement_memo.md | 役割: 直近24時間の失敗パターン分析と、初回合格率を上げるための改善策・再発防止ルール |
| integrity_check.py | 役割: 環境整合性チェックユーティリティ。テスト実行前にディレクトリ構造、Python環境、重要ファイルのパーミッションを検証し、不足分を自動修復する |
| introspection_log.jsonl | （説明なし） |
| introspection_sim.py | role: 住人の内省プロセス・シミュレーション |
| learning_sudoku_memo.md | 数独をバックトラッキングで解く学習メモ |
| list_files.py | ファイル一覧自動生成スクリプト：指定フォルダ内のファイルリストを出力する |
| list_work_files.py | 作業場所内のPythonファイルとシェルスクリプトの一覧を出力する（重複確認用） |
| load_state.py | 指定した JSON ファイルから状態データを読み出して返すスクリプト。 |
| log_analyzer.py | 役割: 内省ログから失敗パターンを自動検出し、改善ヒントを抽出するモジュール |
| log_json_validator.py | 役割: ログ処理結果のJSONフォーマット検証器（パイプライン最終出力の構造を厳密に検証し、後続の自動診断基盤が安全に使えるか判定する） |
| log_pipeline_safe.py | 役割: ログ安全読み取りと要約抽出統合パイプラインの例外処理強化モジュール |
| log_repair_hint.py | 役割: 破損ログ行の修復候補を決定するヒント関数を提供する |
| log_safe_reader.py | 安全ログ読み取り（JSONL）：空行・コメント・破損行を正規表現 1 つで判定してスキップする |
| log_safe_reader_completion_check.md | ログ安全読み取り基盤 完了確認（中間確認用） |
| log_sanitizer.py | 役割: 生ログから機密情報と不要な制御文字を除去し、正規化された文字列を返すサニタイザー。 |
| log_summarizer.py | 役割: ログ要約抽出モジュール - ノイズ除外とキーフィルタリング |
| log_summary_extractor.py | Log summary extractor module |
| log_summary_pipeline.py | 役割: 安全読み取りと要約抽出統合パイプライン |
| midterm_safe_shutdown_checklist.md | 中期目標完了確認チェックリスト |
| mock_battery.py | 役割: テスト用の仮想バッテリー。残量と充電状態を自由に設定できる |
| modules_list.txt | （説明なし） |
| patch_checklist.md | 役割: 改善差分の説明と確認方法を記載する定型ひな形（1差分1ファイル） |
| permission_checker.py | 役割: ファイル存在チェックと実行権限チェッカー。チェック対象ファイルが存在しない場合のエラーメッセージを出力する |
| pr_draft.py | 改善案のPR本文（Markdown）を組み立てる下書き整形スクリプト。送信は行わない。 |
| precheck.py | 役割: 提出前セルフチェック道具（コマンドを試して出力と終了コードをそのまま見せる） |
| prompt_splitting_guide.txt | 軽量モデル向けプロンプト分割パターンガイド |
| re_group_practice.py | 住人の行動ログから名前と行動を正規表現のグループ化で抽出するスクリプト |
| read_reflection_logs.py | 役割: 内省ログ(introspection_log.jsonl)の読み込みと解析 |
| record_fail_patterns.py | 役割: 直近の検証失敗で多かった4つのパターンを記録し、再発を防止する。 |
| reflection_log.txt | （説明なし） |
| reflection_log_spec.txt | 役割: 住人の内省プロセス（思考→行動選択）を後から分析するためのログ出力フォーマット仕様 |
| reflection_summary.txt | 内省ログ要約 |
| rel_test.json | （説明なし） |
| report_generator.py | report_generator.py: 集計済みエラーデータから可読性の高いマークダウンレポートを生成する。 |
| restart_check.py | 役割: 安全停止後の復帰チェック統合確認スクリプト（最小確認） |
| restart_failure_memo.txt | 自動再開の失敗傾向メモ |
| restart_trigger_spec.md | restart_trigger_spec.md |
| resume_check.py | 役割: 安全停止後の復帰が可能かどうかを判定する関数 |
| resume_trigger.py | 役割: state/recovery.json を読み込み、次に実作業するタスク名を出力する |
| rsi_safety_memo.md | 再帰的自己改善（RSI）の安全な作り方メモ |
| rsi_safety_memo.md.tmp | （説明なし） |
| run_log.py | run_log.py: コマンドの実行結果（成功・失敗と出力）をファイルに追記し、記録に失敗しても例外で止まらない安全な記録機能を提供する。 |
| run_log.txt | （説明なし） |
| safe_calc.py | 安全な数式計算を行うためのホワイトリストベースのモジュール |
| safe_calc_whitelist.md | 役割: 安全式計算ホワイトリストの設計メモ |
| safe_improvement_guide.md | 安全な自己改善の手順 |
| safe_io.py | ai/safe_io.py - 一時ファイル経由でアトミックにJSON保存する安全入出力モジュール |
| safe_log_reader.py | Safe log reader module |
| safe_shutdown_integrator.py | 役割: 電池残量とトークン使用量を統合し、安全停止が必要かを判定する統合モジュール |
| safety_threshold_examples.md | 役割: 電池・トークン停止判定の境界入力例（例と挙動の意図のみ。コードは含めない） |
| sample_log_corrupted.txt | （説明なし） |
| save_format_memo.txt | （説明なし） |
| save_json_practice.py | JSONファイルに辞書データを保存する練習スクリプト |
| save_state.py | State saving script: writes a dict to ai/state/initial.json as JSON. |
| scheduler.py | 再帰的自己改善用スケジュール管理：作業リストを読み、次に選ぶ1件を決め、結果を記録する |
| self_improvement_notes.md | （説明なし） |
| shebang_checker.py | 役割: PythonファイルのShebang行と実行権限をチェックし、問題をレポートする |
| stat_log.py | Role: lightweight logger for recovery process success/failure and exceptions |
| state_recovery_guide.txt | （説明なし） |
| state_saver.py | 役割: 状態の保存と読み出しを行う（AI作業中断・再開用自動保存システム） |
| state_serializer.py | 役割: シミュレーション上の住人や環境の状態データを安全にJSON形式へシリアライズし、ディスクへ書き出す |
| state_test.json | （説明なし） |
| state_validator.py | 役割: 保存された状態データの破損チェック（必須キーの欠損・型違いを検出） |
| stop_reason.py | 停止理由コード（battery_low / token_low / manual / unknown）と日本語メッセージの対応を定義するモジュール |
| sudoku_backtrack_v2.py | 数独難易度3向けの改善バックトラッキングソルバー（MRV＋Forward Checking＋制約伝播＋ビットマスク）。 |
| sudoku_edge_case_notes.md | 数独候補抽出の境界観点メモ |
| sudoku_learning.md | （説明なし） |
| sudoku_step_measure_research.md | 数独探索ステップ計測の仕組みと改善方針 |
| sudoku_study.txt | 数独の解法メモ |
| sudoku_test_cases.txt | Sudoku solver test cases |
| summarize_errors.py | 役割: エラー傾向ログの集計スクリプト - エラー種別ごとの件数を表示する |
| summarize_reflection_log.py | 役割: 内省ログの要約抽出スクリプト - 重要エラー情報と判断の要約部分を抽出してトークン消費を抑える |
| task_runner.py | 役割: スクリプト実行時の「Permission denied」や実行権限エラーを防ぎ、コマンドを安全に実行するラッパーを提供する |
| task_size_guard.py | タスク記述の規模をチェックし、大きすぎる場合に分割を促すガードスクリプト。 |
| thought_engine.py | 役割: 住人の内省プロセスを経て行動を決定するエンジン |
| token_check.py | 役割: トークン使用量を判定し、安全停止フラグを設定する簡易モジュール |
| token_limit_guard.py | 役割: トークン使用量が制限に近づいた・超えたときに安全停止フラグを返す中断判定モジュール |
| token_log.py | 役割: 与えられたトークン数をファイルに追記し、直近の合計を表示する |
| token_summary.py | 役割: ログファイルからトークン使用量の合計を計算して出力する |
| token_summary.txt | （説明なし） |
| token_usage.log | （説明なし） |
| tokenize_expr.py | 役割: 数式文字列を数字・演算子・カッコに分解するトークナイザの最小実装 |
| trial_record.py | 作業の試行結果を記録するスクリプト |
| try_csv_export.py | 役割: エラー集計JSONをCSV（error_type,count,date）に書き出すエクスポート関数を試作する |
| try_expr_calc.py | 役割: 式文字列を安全に計算する四則演算専用関数（メモの失敗パターン対策込みの試作） |
| try_sudoku.py | 数独をバックトラッキングで解き、解けた盤面を出力する試作ファイル。 |
| validator.py | 状態データの基本検証用関数を定義するモジュール。 |
| verification_failure_analysis.txt | 検証失敗（VERIFICATION_FAILED）パターンの分類と対策 |
| verification_failure_diagnosis.md | 検証失敗連鎖の根本分析メモ（ai/safe_log_reader.py・ai/battery_check.py・dashboard/app.py） |
| verify_patch.py | 役割: 差分説明文に機械で確かめられる確認が付いているかを判定する小さな点検器 |
| verify_patterns.md | 検証コマンド書式クイックリファレンス |
| worklist_schema_check.py | Worklist schema validation script |

#### ai/ai/state
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| initial.json | （説明なし） |

#### ai/checkpoints
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test.cpkt | （説明なし） |

#### ai/csv_out
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| errors.csv | （説明なし） |

#### ai/dashboard
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| error_aggregator.py | 役割: エラー傾向データをJSONから読み込み、カテゴリ別に集計するモジュール |

#### ai/memos
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| failure_pattern_analysis.md | エラーログ自動集計の失敗パターン分析 |
| output_loop_early_signals.md | 出力ループ早期兆候チェックリスト |
| post_stall_recovery_check.md | 中断再開後の復元確認チェックリスト |
| recovery_checklist.md | 中断後の作業再開チェックリスト |
| verify_fail_taxonomy.md | 検証不合格の失敗原因分類メモ |

#### ai/rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| safety_criteria_memo.md | ハーネス自身のプログラム変更に関する安全基準調査メモ |

#### ai/safety
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| token_stop.py | 役割: トークン使用量が上限を超えたときに安全停止フラグを返す |

#### ai/state
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| demo.json | （説明なし） |
| memo.txt | （説明なし） |
| verify.json | （説明なし） |

#### ai/state_data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| verify.json | （説明なし） |

#### ai/state_save
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | （説明なし） |
| USAGE.md | 状態保存システム 運用メモ (USAGE.md) |
| load_state.py | 状態をJSONファイルから読み出す |
| test_state.json | （説明なし） |

#### ai/templates
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| data_pre_submit_check.md | データ系提出前4点チェック |

#### ai/under_introspection_decision
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| action_candidates.json | （説明なし） |
| input_spec.md | （説明なし） |
| reader.py | 役割: sample_memory.json と sample_personality.json を辞書として読み出す関数を提供する |
| selector.py | 役割: 記憶と性格から行動候補の中から1つを選ぶ |

#### ai_data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| exceptions.log | （説明なし） |

#### analysis
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| baseline_report.md | トリガー条件のベースライン調査レポート |
| data_store.py | エラーやログ情報を保存・読み出すためのデータストア基本クラス（読み書きインターフェースを定義） |
| io_helper.py | 分析データファイルへの読み書きにおいて、排他制御やエラーハンドリングを共通化するためのユーティリティ |

#### app
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: ダッシュボードアプリのパッケージ初期化 |
| logging.py | 役割: ダッシュボードアプリ用ログ設定モジュール（logging.basicConfig + 日次ローテーション） |

#### arch
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | （説明なし） |
| component_interactions.md | （説明なし） |
| evaluation_criteria.md | 改善効果の測定基準書 |
| improvement_cycle.md | （説明なし） |
| interfaces.json | （説明なし） |
| pr_workflow.sh | PR + 自動レビューのワークフロー雛形（arch/pr_workflow.sh） |

#### backup
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| error_notes_20261230_015153.txt | （説明なし） |

#### checker_report_work
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| checker_report.py | 役割: 点検結果（合格/不合格と理由のリスト）を受け取り、決まった形式の文章を作って表示する試作モジュール |

#### checkpoints
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | （説明なし） |
| config_schema.json | （説明なし） |
| signal_handler.py | 役割: SIGTERM/SIGINT を捕捉してチェックポイント保存用コールバックを呼び出すシグナルハンドラモジュール |

#### checks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | checks 提出前の固定手順 |
| cmd_safety_check.py | checks/cmd_safety_check.py — checks に書く command の事前安全チェック：5 個の既知失敗パターンを 50 行以内の関数で判定し、NG なら修正案を prin |

#### classified_errors/CRITICAL
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| CRITICAL.log | （説明なし） |

#### classified_errors/ERROR
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ERROR.log | （説明なし） |

#### classified_errors/EXCEPTION
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| EXCEPTION.log | （説明なし） |

#### classified_errors/FATAL
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| FATAL.log | （説明なし） |

#### classified_errors/OTHER
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| OTHER.log | （説明なし） |

#### classified_errors/WARNING
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| WARNING.log | （説明なし） |

#### classified_errors/connection
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| connection_errors.log | （説明なし） |

#### classified_errors/file
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| file_errors.log | （説明なし） |

#### classified_errors/other
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| other_errors.log | （説明なし） |

#### config
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| default_config.json | （説明なし） |
| exclude_files.txt | 役割: 圧縮対象外のファイルパスを列挙する除外リスト。1行1パス。先頭が#の行と空行は無視される。 |
| load_weights.py | 優先度重みの読み込み関数。JSONファイルから要素ごとの重みを読み込み、欠けているキーは既定値を返す。 |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| review.md | （説明なし） |
| .gitignore | （説明なし） |
| .pythonrc | （説明なし） |
| AI_SAFE_IMPROVEMENT.md | AI 安全な自己改善ドキュメント（初版） |
| BACKUP_USAGE.md | バックアップ道具の使い方説明書 |
| CHECKLIST.md | 役割: 作業前に必ず確認するチェックリスト原稿（作業環境・python 存在確認項目を含む）。 |
| DASHBOARD_SETUP.md | DASHBOARD_SETUP.md |
| Dockerfile | （説明なし） |
| HARNASS_COMPLETE.md | タスク完了: スケジューラ基本動作の単体テスト作成 |
| README_backup.md | このファイルの役割: バックアップシステム（backup_state / restore_state / backup_cli）の導入ガイド |
| README_improvement_template.md | README Improvement Template |
| acceptance.md | 中期目標 受け入れ条件リスト（仮想世界の時間軸と住人データ） |
| action.py | 役割: sim.action の選択関数(choose_action_by_state 等)をトップレベル import で使えるようにする薄い re-export |
| action_base.py | 抽象基底クラス: Action |
| action_log.py | 行動ログ記録の試作: 刻み数と住人の行動を辞書のリストに溜め、JSON ファイルに保存・再読み込みする最小クラス。 |
| action_log.txt | （説明なし） |
| action_stub.py | 行動選択の結合用スタブ: 時刻から仮の行動名を返す最小実装（将来の本物の行動選択システムと置き換え用） |
| actions.py | 役割: 住人が行う行動（移動・休憩・作業）を表す行動定義スケルトン（ActionType と Action クラス） |
| agent.py | Agent: 住人の基本データ(id, name, x, y)を持つ @dataclass。world.py や各モジュールから import して使う。 |
| agent_action.log | （説明なし） |
| agent_behavior_memo.md | 仮想世界エージェントの行動選択 事例メモ |
| agent_case_memo.md | 自律エージェント事例メモ（2026-12-27 調査） |
| agent_independent.py | Agent: 独立したエージェントクラス。name は "agent" で初期化。 |
| agent_loader.py | agents.json を安全に読み込み、住人データのリストを返すローダー |
| agent_log.txt | （説明なし） |
| agent_name.py | Agent: エージェントの名前を name という変数で持ち、初期値を "agent" にする独立したエージェントクラス。 |
| agent_name.txt | （説明なし） |
| agent_position.json | （説明なし） |
| agents.json | （説明なし） |
| agents_dummy.json | （説明なし） |
| agents_edge.json | （説明なし） |
| agents_format.md | agents.json 形式仕様メモ |
| agents_json_check.sh | agents.json の住人データ件数を確認する検証スクリプト（bash 組み込みのみで動作） |
| agents_test.json | （説明なし） |
| agents_v2.json | （説明なし） |
| agents_validate.py | agents.json の簡易構造検証スクリプト: "agents" キーが存在しリストなら "valid"、それ以外は "invalid" を出力する |
| analysis_config_loader.py | 分析に必要な閾値やディレクトリパスなどの設定を、外部のJSONファイルから読み込み、不正な値が含まれていないか検証するモジュール |
| analysis_logic_design.md | 役割: 過去の失敗記録（memory_record_format 準拠）と現在の状況を照合し、改善指示（アクション）を生成するプロンプト構造と論理パイプラインの設計 |
| analysis_memo.txt | analysis_memo.txt — テストimport失敗の原因解析メモ |
| analysis_report.md | （説明なし） |
| analysis_state.json | （説明なし） |
| analysis_state_tracker.py | ログ分析の進行状況（最後に処理したログのタイムスタンプ等）を保存・読み出しする状態トラッカー |
| analyze_fails.py | 役割: 検証失敗ログ(result_log.txt)を解析し、エラーの種類ごとの回数と合計を集計する。 |
| analyze_failures.py | 失敗ログ分類・集計スクリプト: 自己診断ログ(JSON / JSON Lines)を読み、原因カテゴリ別に件数を集計して上位3件を表示する。 |
| analyze_performance.py | 役割: 作業成績分析 — 初回合格率と最終成功率を比較し、弱点を特定する（入力: logs/finished.json, logs/failed.json; 出力: 標準出力 + reports/pe |
| analyze_stream_repetition.py | 失敗ログから「Stream repetition」パターンを抽出・分析し、回数をカウントする。 |
| android_python_path_research.md | Android Python パス設定調査メモ |
| api_retry.py | API呼び出しの一時的な失敗に備えた簡単なリトライラッパー。 |
| app.py | 役割: Flask による最小ダッシュボード健全性エンドポイント（/health が {"status":"ok"} を JSON で返す） |
| app_routes.py | ダッシュボードのルート定義を Flask アプリから切り出したモジュール。 |
| append_summary.sh | append_summary.sh - Append weekly summary CSV to error note with date and filename |
| approval-flow.md | 承認フロー図 |
| approve_changes.py | 命令書き換え案の承認CLI |
| assemble_regex_sheet.py | 正規表現 実習シート統合スクリプト（ビルドスクリプト）。 |
| auto_check_flow.md | 自動チェックの流れ |
| auto_push.sh | auto_push.sh - PR マージ後に現在のブランチを origin へ自動 push し、 |
| auto_push_branch.py | auto_push_branch.py - PRコメントから呼び出せるブランチ push スクリプト |
| auto_recovery_requirements_memo.txt | （説明なし） |
| autonomous_loop_cli.py | Reads and prints the content of a failure log file specified as an argument |
| backup.log | （説明なし） |
| backup_capacity_check.py | backup_capacity_check.py: バックアップディレクトリの総サイズを du -sb で測り、500MB 超過で CAPACITY EXCEEDED を出力する |
| backup_checklist.md | このファイルの役割: バックアップ作成と復元が正しく行われたかを人が手順通りに確かめるチェックリスト |
| backup_checksums.txt | （説明なし） |
| backup_cli.py | backup_cli.py: backup/restore/list サブコマンドを提供する CLI ラッパー（backup_state/restore_state/backup_lock を内部利用 |
| backup_config.json | （説明なし） |
| backup_config.py | バックアップ設定（保存先ディレクトリ名と保持世代数など）を YAML から安全に読み込むユーティリティ |
| backup_config.yaml | （説明なし） |
| backup_demo_readme.md | backup_demo_readme.md：demo_backup.sh の使い方とバックアップ・復元の一連の流れ |
| backup_error.log | （説明なし） |
| backup_error_handler.py | backup_error_handler.py: バックアップ作成・復元時のエラーを分類・記録・リトライ処理するユーティリティ |
| backup_error_handler_test.py | backup_error_handler_test.py: backup_error_handler.py のリトライロジックを検証するユニットテスト |
| backup_error_notes.sh | backup_error_notes.sh: copy current error notes to timestamped backup folder and truncate original |
| backup_hash.py | バックアップファイルの SHA256 ハッシュを .sha256 ファイルに記録・照合する |
| backup_history.py | バックアップ作成・復元の操作履歴を記録するモジュール。 |
| backup_improvement.py | 指定ファイルを .bak にコピーするバックアップ/復元モジュール。 |
| backup_improvements.py | （説明なし） |
| backup_integration_test.py | バックアップ保存と復元の統合テスト（backup_state.py / restore_state.py を組み合わせて動作確認） |
| backup_lock.py | バックアップ実行中の排他ロックをファイルの作成/削除で管理するユーティリティ |
| backup_log.jsonl | （説明なし） |
| backup_log.py | backup_log.py: action・filename を CLI で受け取り、タイムスタンプ付き JSON 行を backup_log.txt に追記する記録モジュール |
| backup_log.txt | （説明なし） |
| backup_logger.py | backup_logger.py: バックアップ実施時に backup/backup.log へ時刻付きで1行追記する |
| backup_logging.py | backup_logging.py: Python 標準 logging をラップした set_logger(name) でバックアップ系スクリプトから統一的に INFO/ERROR を logs/b |
| backup_manager.py | 状態バックアップ保存先のディレクトリ管理クラス（安全な専用ディレクトリの自動作成と古いバックアップの整理） |
| backup_meta.json | （説明なし） |
| backup_meta.py | バックアップメタ情報データベース：バックアップごとにファイル名・タイムスタンプ・チェックサムを JSON で記録する |
| backup_names.py | backup_names.py: バックアップフォルダ名と履歴番号付けの共通関数（backup_state/restore_state から呼び出す一元的な定義場所） |
| backup_naming.py | 役割: バックアップ名「backup-<YYYYMMDD>-<HHMMSS>」のパース検証ロジックと自己テスト |
| backup_readme.md | backup_readme.md：バックアップ・復元スクリプトの使い方 |
| backup_report.py | 役割: backup/ ディレクトリ内のバックアップファイル数と総サイズを JSON で出力する。 |
| backup_run.py | backup_run.py: 状態バックアップを実行し、成功時は「Backup created: <保存先>」を表示して exit 0（失敗時は exit 1） |
| backup_state.py | Create a backup snapshot of the current state into the backup directory (optional gzip compression) |
| backup_state_lock.py | Backup file lock mechanism |
| backup_summary.py | 役割: backup/ 配下を走査し、バックアップ件数・総サイズ・各バックアップの日時を backups_summary.json に出力する集計スクリプト。 |
| backup_system.py | バックアップシステムのログ出力を logging.INFO に統一し冗長出力を抑制するモジュール |
| backup_test_helper.py | （説明なし） |
| backup_todo.md | バックアップスクリプト整理メモ |
| backup_verify.py | SHA-256 checksum aggregation for backup/ files |
| backups_summary.json | （説明なし） |
| bar_chart.svg | （説明なし） |
| battery_auto_resume_spec.md | 電池低下による停止後の自動再開 仕様メモ（Android） |
| battery_check.py | Android端末のバッテリ残量を読み取り、設定した閾値を下回ったときに真偽値を返す関数を提供するモジュール |
| battery_check.sh | 役割: Android スマートフォンの電池残量パーセントを画面に表示する |
| battery_check_trial.py | 電池残量を取得してパーセント表示する試作スクリプト |
| battery_data.db | （説明なし） |
| battery_level.py | 電池残量低下の警告レベル判定関数 |
| battery_log.py | 役割: バッテリー容量を毎分取得し、timestamp とともに battery_log.txt に追記する |
| battery_log.txt | （説明なし） |
| battery_safe_stop.log | （説明なし） |
| battery_safe_stop.py | 役割: 電池残量を確認し、閾値以下ならログを出して安全停止するスクリプト |
| battery_safety.py | 役割: 電池残量を確認し、閾値以下ならログを出して安全停止する関数を提供 |
| battery_stop_check.py | 電池残量を読み取り、閾値を下回ったら停止シグナルを返す 1 ファイル用スクリプト。 |
| battery_token_sim.py | 電池・トークン停止状態のシミュレーション検証スクリプト |
| battery_token_stop.py | 役割: 電池残量とトークン使用量を統合し、不足時に安全停止を判断するモジュール |
| behavior.log | （説明なし） |
| behavior.py | 住人の行動を時刻で切り替える関数。予定表 schedule と現在刻み tick を受け取り、その時間帯の行動名を返す。 |
| behavior_log_output.json | （説明なし） |
| behavior_log_trial.py | 行動ログ出力試作スクリプト: 住人の行動ログをファイルに書き出す最小スクリプト |
| behavior_ref.md | 行動選択事例 調査メモ (behavior_ref.md) |
| benchmark_speed.py | 役割: サンプル関数を 10,000 回ループ実行し、time.perf_counter で圧縮前後の実行時間を測定・差分を表示するスクリプト |
| branch_push.sh | branch_push.sh - ブランチ作成から push までを自動化するスクリプト |
| calc_eval.py | 文字列で表された四則演算の式を安全に計算する（eval不使用）。 |
| calc_expr.py | calc_expr: 文字列の数式（例: "2+3*4"）を標準ライブラリだけで安全に計算する関数を提供する |
| calc_str.py | 足し算の式文字列（例 "1+2+3"）を分割して合計する関数 |
| calc_try.py | 簡単な数式文字列をパースして計算結果を出力する試作スクリプト |
| candidates.yaml | （説明なし） |
| categorize_failures.py | 失敗ログの自動分類スクリプト（試作・別手法） |
| check.sh | （説明なし） |
| check_aggregate_sample.py | 確認用スクリプト: 実サンプル記録を読み込み、集計スクリプトの正しさを検証する |
| check_backup_exists.py | バックアップファイルが存在し、0 バイトでないことを確認する最小スクリプト。 |
| check_backup_integrity.py | backup/ 配下のバックアップファイルと state.json の中身がバイト単位で同一かを確認し、一致すれば "OK"、不一致なら "MISMATCH" を出力する確認スクリプト |
| check_backup_order.py | backup/ のファイルを新しい順に並べて表示する確認スクリプト（読み取り専用） |
| check_battery.py | バッテリー残量確認スクリプト - Android端末のバッテリー残量を確認 |
| check_battery_warn.py | バッテリー残量が規定値以下の時に警告を出すスクリプト |
| check_cli_help.sh | CLIヘルプ表示確認スクリプト：backup_state.py と restore_state.py の --help で usage を含む出力があるか判定する |
| check_components.sh | 役割: 既存コンポーネントの状態確認スクリプト |
| check_compressed_imports.py | スクリプトの役割: 圧縮後の Python コードから import されるモジュール名を抽出し、ワークスペース内に存在するかを確認し、import 破損を検出する。 |
| check_compressed_syntax.py | スクリプトの役割: 圧縮後の Python コードが ast.parse で構文エラーなく読み込めるかを確認する |
| check_compression_behavior.py | Check that the original sample code and its compressed version produce identical stdout and exit cod |
| check_dashboard.py | ダッシュボード健全性確認スクリプト：dashboard/app.py を import して /health ルートの存在を検証する。 |
| check_dashboard.sh | 役割: ローカルでダッシュボードサーバーを起動し、/health とルートページを curl で確認して OK と 200 を出力し終了する |
| check_disk_space.py | ディスク空き容量を取得・表示するスクリプト |
| check_done.py | 作業完了確認スクリプト |
| check_env.py | Python実行環境の健全性確認（sys インポートとバージョン出力） |
| check_env_setup.py | 環境整合性チェックユーティリティ: スクリプト実行権限と python3 パスを一括確認し READY を出力する |
| check_git_workspace.py | Git送信前のワークスペース健全性チェックツール。 |
| check_health.py | Check /health endpoint in dashboard_app.py. |
| check_json_output.sh | check_json_output.sh — JSON出力ファイルの存在確認スクリプト |
| check_linter.py | check_linter.py - checks記述の失敗パターンを自動検出し、行番号と修正提案を印字する |
| check_log_integrity.py | ログファイルの整合性（空、破損、不適切な形式）をチェックするツール |
| check_paths.py | 検証チェックのパス引数（/com.android/... 等の絶対パス）をカレントディレクトリ基準の相対パスに正規化し、存在を確認するユーティリティ |
| check_permissions.py | 役割: ./agents ディレクトリ内のスクリプトの shebang と実行権限をチェックし、permissions_report.txt に出力する |
| check_pr.py | PR送信前チェックリストスクリプト |
| check_recovery.py | 役割: ログ読み取りエラー時の復旧メッセージを個別エラーケースで呼び出し、各メッセージが安定して出力されることを確認し、最後に RECOVERY_OK を出力する。 |
| check_regex.py | （説明なし） |
| check_reset.py | （説明なし） |
| check_reset.sh | （説明なし） |
| check_safety_stop_log.py | 安全停止時ログ出力形式確認スクリプト |
| check_schedule.py | スケジュール管理機能の動作確認を行う簡易スクリプト |
| check_step.py | check_step.py: world.py を import し World を初期化して刻みを 1 回進め、住人数と時刻を出力する確認スクリプト |
| check_syntax.py | Pythonソースコードの構文をpy_compileを用いてチェックするスクリプト |
| check_task_size.py | 作業の大きさを事前判定する道具 |
| check_templates.py | 役割: utterance_templates.json を読み込み、種類ごとの件数と合計を表示するチェッカー |
| check_tool_repetition.py | ツール呼び出しの反復検知スクリプト。 |
| check_workspace.py | workspace 健全性チェック（試作） |
| checker_bad_examples.py | 役割: 点検器が不合格にする差分の悪い例集（データ本体）。点検器本体とは別ファイルで管理する |
| checker_messages.py | 点検器の不合格理由を人に読める日本語文面に変換する部品（点検器本体から参照して使う） |
| checker_report.py | 役割: 点検結果（合格/不合格と理由のリスト）を受け取り、決まった形式の文章を作って表示する試作モジュール |
| checklist.md | 役割: 作業前に必ず確認する自己点検チェックリスト（初回合格率向上用）。workspace ルートで実行し、各項目がすべてクリアできてから検証を出す。 |
| checklist_draft.md | 作業前チェックリスト（30秒・1ページ） |
| checklist_tool_sig.md | ツール呼び出し署名重複の予防チェックリスト |
| checklist_usage_rule.md | チェックリスト運用ルール（checklist_usage_rule.md） |
| checklist_verification.md | チェックリスト原稿 検証 |
| checkpoint.json | （説明なし） |
| checkpoint.py | 役割: 辞書を checkpoint.json に安全に保存・読み戻すチェックポイント試作モジュール |
| checkpoint.txt | （説明なし） |
| checkpoint_checksum.py | 役割: チェックポイント破損検出用のSHA256チェックサム計算・検証ユーティリティ |
| checkpoint_lock.py | 役割: 再開の二重起動防止用の簡易ロック機構（acquire / release） |
| checkpoint_schema.py | チェックポイントデータ構造体の定義ファイル |
| checkpoint_usage.md | チェックポイント機能の使い方 |
| checks_guide.md | 確認コマンドの書き方 決まりメモ |
| ci_run_tests.sh | CI 用テストラッパー: unittest スイートを実行し、結果 JSON を生成して OK を確認する |
| ci_syntax_check.py | ci_syntax_check.py - CI syntax check for rewrite scripts. |
| classify_errors.sh | ログファイルのエラーをタイプ別にディレクトリとファイルに分類するスクリプト |
| classify_failures.py | 失敗記録からカテゴリを判定する関数を提供する |
| cleanup_backups.py | 保持数N（デフォルト5）を超える古いバックアップを削除し、削除名を "Deleted: <filename>" で出力する. |
| cleanup_logs.py | 役割: 指定日数より古い自己診断ログ（logs/ 直下の .log）を自動削除するスクリプト |
| cleanup_temp.py | 指定されたパターンにマッチする一時ファイルを削除するヘルパー |
| clear_stale.py | 停滞タスク状態の自動解消スクリプト |
| cli.py | 失敗ログのパスを受け取り、改善提案を表示するCLI |
| cli_evaluate_trigger.py | 役割: トリガー定義ファイル（YAML/JSON）を読み込み、現在のシステムメトリック（CPU・メモリ）と比較して TRIGGERED / OK を標準出力するCLI |
| clock_wrap.py | 役割: 既存の世界時計モジュール world_clock.WorldClock を読み込んで使う小さなラッパー（Clock: 現在時の取得と advance(hours)） |
| code_task_log.json | （説明なし） |
| collect_errors.py | エラーログを収集し、エラーの種類と発生回数をまとめて出力するスクリプト |
| compare_output.py | 出力比較スクリプト: 元ファイル(sample.py)と圧縮ファイル(sample_compressed.py)を実行し、実行結果を既存の記録形式(EXIT_CODE=)で results/ に書き出 |
| compare_size.py | ファイルサイズ比較スクリプト：元ファイルと圧縮ファイルのサイズと圧縮率を表示する。 |
| completion_check.py | 完了判定スクリプト。 |
| completion_checklist.md | 作業完了確認チェックリスト |
| completion_sample.txt | （説明なし） |
| component_responsibilities.md | コンポーネント責務一覧 |
| compress_context.py | 役割: 大規模コンテキストを圧縮し、トークン数を削減する関数 |
| compress_utils.py | gzipモジュールを用いたバイト列の圧縮・解凍ユーティリティ |

先頭に説明の無いファイルが 102 件あります（役割が分からないもの）。
