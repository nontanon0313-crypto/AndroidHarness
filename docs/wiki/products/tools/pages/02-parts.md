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
| bad1.json | （説明なし） |
| bad2.json | （説明なし） |
| gen_task_list_out.txt | work files in /data/data/com.androidharness.executor/files/workspace/tasks/goal-rsi (1652) |
| mini.md | ## 作業名: 1件目 |
| out.log | （説明なし） |
| out.txt | gen_task_list.py: work file list |
| pipeline_normalized.jsonl | （説明なし） |
| sample_tasks.txt | （説明なし） |
| sample_worklist.md | 作業リスト（テスト用） |
| test_curl.log | （説明なし） |
| test_state.json | （説明なし） |

#### .harness-scratch/scheduler-selftest
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| selftest.txt | （説明なし） |

#### .harness-scratch/scheduler-test
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| 進行中の作業.txt | （説明なし） |

#### ai
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: ai/ を Python パッケージとして扱うための初期化ファイル |
| action_candidates.json | （説明なし） |
| aggregation_schema.md | エラー集計 JSON スキーマメモ |
| arith_memo.txt | （説明なし） |
| auto_recover_design.txt | （説明なし） |
| backup_rotator.py | ai/backup_rotator.py - 直近N世代のバックアップだけを残して古いものを削除するローテーションモジュール |
| battery_check.py | 役割: スマートフォンのバッテリー残量を確認する簡易スクリプト |
| behavior_memo.txt | 記憶に基づく行動選択の仕組み |
| behavior_selection_memo.txt | 記憶に基づく行動選択アルゴリズムの調査メモ |
| behavior_selection_research.txt | （説明なし） |
| behavior_weight.py | role: 住人の性格パラメータに基づき行動の重みを計算する試作モジュール |
| check_completion.py | check_completion: 作業完了時の必要ファイル存在・中身を確認するスクリプト |
| check_failure_classifier.py | 確認コマンドの出力から失敗原因を分類するモジュール |
| check_safe_log_reader.py | 役割: ai/safe_log_reader.py の空行・破損行スキップ機能を検証するスクリプト |
| cleaner.py | ai/cleaner.py - 世代管理されたバックアップファイルのうち古いものを削除する掃除モジュール |
| dashboard_check.py | Role: Check if Flask dashboard /health endpoint returns OK by verifying dashboard app |
| data_format_memo.txt | （説明なし） |
| decision_summary.txt | 判断要約 |
| decision_summary_safe.txt | 判断要約（安全版） |
| diag_memos.py | 役割: ai/フォルダ内テキストファイルのメモ記述を読み込み、完了済みキーワードを含む行の件数を診断するスクリプト |
| error_detector.py | 役割: 自己改善コードの動作を監視するエラー検知器 |
| error_summary.txt | エラー要約 |
| error_summary_safe.txt | エラー要約（安全版） |
| exception_hierarchy_memo.txt | Python 例外の継承関係と try-except の書き方（メモ） |
| exception_logger.py | ai/exception_logger.py - シミュレーション中の例外発生時にスタックトレースと時刻をファイルへ記録するロガー |
| exceptions.py | 状態管理用例外クラス |
| fail_patterns_record.json | （説明なし） |
| failure_diagnosis_extended.py | 役割: 電池不足・トークン不足・接続断の3つの新失敗パターンを自動判定する診断モジュール |
| failure_pattern_check.py | 役割: 直近の失敗記録から、同じ原因が繰り返している作業を自動で見つけ、再発防止のヒントを出力する |
| first_pass_checks_guide.md | （説明なし） |
| functional_basics.py | 関数を値として扱い、高階関数とラムダ式で処理を抽象化する学習スクリプト |
| gen_sample_log.py | ai/gen_sample_log.py |
| gen_task_list.py | 作業ディレクトリのファイルを走査し、ファイル名の一覧を出力するスクリプト |
| improvement_history.json | （説明なし） |
| improvement_memo.md | 役割: 直近24時間の失敗パターン分析と、初回合格率を上げるための改善策・再発防止ルール |
| introspection_log.jsonl | （説明なし） |
| introspection_sim.py | role: 住人の内省プロセス・シミュレーション |
| learning_sudoku_memo.md | 数独をバックトラッキングで解く学習メモ |
| list_work_files.py | 作業場所内のPythonファイルとシェルスクリプトの一覧を出力する（重複確認用） |
| load_state.py | 指定した JSON ファイルから状態データを読み出して返すスクリプト。 |
| log_analyzer.py | 役割: 内省ログから失敗パターンを自動検出し、改善ヒントを抽出するモジュール |
| log_json_validator.py | 役割: ログ処理結果のJSONフォーマット検証器（パイプライン最終出力の構造を厳密に検証し、後続の自動診断基盤が安全に使えるか判定する） |
| log_pipeline_safe.py | 役割: ログ安全読み取りと要約抽出統合パイプラインの例外処理強化モジュール |
| log_repair_hint.py | 役割: 破損ログ行の修復候補を決定するヒント関数を提供する |
| log_safe_reader.py | 安全ログ読み取り（JSONL）：空行・コメント・破損行を正規表現 1 つで判定してスキップする |
| log_safe_reader_completion_check.md | ログ安全読み取り基盤 完了確認（中間確認用） |
| log_summarizer.py | 役割: ログ要約抽出モジュール - ノイズ除外とキーフィルタリング |
| log_summary_extractor.py | Log summary extractor module |
| log_summary_pipeline.py | 役割: 安全読み取りと要約抽出統合パイプライン |
| midterm_safe_shutdown_checklist.md | 中期目標完了確認チェックリスト |
| modules_list.txt | （説明なし） |
| pr_draft.py | 改善案のPR本文（Markdown）を組み立てる下書き整形スクリプト。送信は行わない。 |
| prompt_splitting_guide.txt | 軽量モデル向けプロンプト分割パターンガイド |
| re_group_practice.py | 住人の行動ログから名前と行動を正規表現のグループ化で抽出するスクリプト |
| read_reflection_logs.py | 役割: 内省ログ(introspection_log.jsonl)の読み込みと解析 |
| record_fail_patterns.py | 役割: 直近の検証失敗で多かった4つのパターンを記録し、再発を防止する。 |
| reflection_log.txt | （説明なし） |
| reflection_log_spec.txt | 役割: 住人の内省プロセス（思考→行動選択）を後から分析するためのログ出力フォーマット仕様 |
| reflection_summary.txt | 内省ログ要約 |
| rel_test.json | （説明なし） |
| restart_check.py | 役割: 安全停止後の復帰チェック統合確認スクリプト（最小確認） |
| restart_failure_memo.txt | 自動再開の失敗傾向メモ |
| restart_trigger_spec.md | restart_trigger_spec.md |
| resume_check.py | 役割: 安全停止後の復帰が可能かどうかを判定する関数 |
| resume_trigger.py | 役割: state/recovery.json を読み込み、次に実作業するタスク名を出力する |
| run_log.py | run_log.py: コマンドの実行結果（成功・失敗と出力）をファイルに追記し、記録に失敗しても例外で止まらない安全な記録機能を提供する。 |
| run_log.txt | （説明なし） |
| safe_io.py | ai/safe_io.py - 一時ファイル経由でアトミックにJSON保存する安全入出力モジュール |
| safe_log_reader.py | Safe log reader module |
| safe_shutdown_integrator.py | 役割: 電池残量とトークン使用量を統合し、安全停止が必要かを判定する統合モジュール |
| safety_threshold_examples.md | 役割: 電池・トークン停止判定の境界入力例（例と挙動の意図のみ。コードは含めない） |
| sample_log_corrupted.txt | （説明なし） |
| save_format_memo.txt | （説明なし） |
| save_json_practice.py | JSONファイルに辞書データを保存する練習スクリプト |
| save_state.py | State saving script: writes a dict to ai/state/initial.json as JSON. |
| scheduler.py | 再帰的自己改善用スケジュール管理：作業リストを読み、次に選ぶ1件を決め、結果を記録する |
| stat_log.py | Role: lightweight logger for recovery process success/failure and exceptions |
| state.py | 役割: 状態の保存と読み出しを行う |
| state_recovery_guide.txt | （説明なし） |
| state_saver.py | 役割: 状態の保存と読み出しを行う（AI作業中断・再開用自動保存システム） |
| state_serializer.py | 役割: シミュレーション上の住人や環境の状態データを安全にJSON形式へシリアライズし、ディスクへ書き出す |
| state_validator.py | 役割: 保存された状態データの破損チェック（必須キーの欠損・型違いを検出） |
| stop_reason.py | 停止理由コード（battery_low / token_low / manual / unknown）と日本語メッセージの対応を定義するモジュール |
| sudoku_backtrack_v2.py | 数独難易度3向けの改善バックトラッキングソルバー（MRV＋Forward Checking＋制約伝播＋ビットマスク）。 |
| sudoku_edge_case_notes.md | 数独候補抽出の境界観点メモ |
| sudoku_step_measure_research.md | 数独探索ステップ計測の仕組みと改善方針 |
| sudoku_study.txt | 数独の解法メモ |
| summarize_reflection_log.py | 役割: 内省ログの要約抽出スクリプト - 重要エラー情報と判断の要約部分を抽出してトークン消費を抑える |
| test_battery_low.py | 役割: ai/battery_check.py の check_battery 関数（バッテリ低下・安全停止判定）の単体テスト |
| test_exception_handling.py | 例外処理の回帰テスト |
| test_introspection_context.py | Role: 住人の内省コンテキスト構築関数の入力検証と単体テスト |
| test_skip_lines.py | 役割: 内省ログの空行・破損行が最大15行連続しても正しく読み取れることを検証する |
| thought_engine.py | 役割: 住人の内省プロセスを経て行動を決定するエンジン |
| token_check.py | 役割: トークン使用量を判定し、安全停止フラグを設定する簡易モジュール |
| token_limit_guard.py | 役割: トークン使用量が制限に近づいた・超えたときに安全停止フラグを返す中断判定モジュール |
| token_log.py | 役割: 与えられたトークン数をファイルに追記し、直近の合計を表示する |
| token_usage.log | （説明なし） |
| trial_record.py | 作業の試行結果を記録するスクリプト |
| try_csv_export.py | 役割: エラー集計JSONをCSV（error_type,count,date）に書き出すエクスポート関数を試作する |
| try_expr_calc.py | 役割: 式文字列を安全に計算する四則演算専用関数（メモの失敗パターン対策込みの試作） |
| try_sudoku.py | 数独をバックトラッキングで解き、解けた盤面を出力する試作ファイル。 |
| validator.py | 状態データの基本検証用関数を定義するモジュール。 |
| verification_failure_analysis.txt | 検証失敗（VERIFICATION_FAILED）パターンの分類と対策 |
| verification_failure_diagnosis.md | 検証失敗連鎖の根本分析メモ（ai/safe_log_reader.py・ai/battery_check.py・dashboard/app.py） |
| worklist_schema_check.py | Worklist schema validation script |

#### ai/ai/state
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| initial.json | （説明なし） |

#### ai/csv_out
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| errors.csv | （説明なし） |

#### ai/dashboard
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| error_aggregator.py | 役割: エラー傾向データをJSONから読み込み、カテゴリ別に集計するモジュール |
| test_error_aggregator.py | 役割: error_aggregator.pyの単体テスト（正常系・異常系をまとめて作成） |

#### ai/log_summary
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_safe_read_boundary.py | ログ安全読み取りの境界値テスト（空行・破損行のスキップと正常読み取り件数の確認） |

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
| memo.txt | （説明なし） |

#### ai/state_save
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | （説明なし） |
| USAGE.md | 状態保存システム 運用メモ (USAGE.md) |
| load_state.py | 状態をJSONファイルから読み出す |
| test_integration.py | 役割: 保存・読み出しの統合テスト（保存→書き出し→読み出しの一連の流れを確認） |
| test_state.json | （説明なし） |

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

#### app
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | 役割: ダッシュボードアプリのパッケージ初期化 |
| logging.py | 役割: ダッシュボードアプリ用ログ設定モジュール（logging.basicConfig + 日次ローテーション） |

#### checks
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | checks 提出前の固定手順 |
| cmd_safety_check.py | checks/cmd_safety_check.py — checks に書く command の事前安全チェック：5 個の既知失敗パターンを 50 行以内の関数で判定し、NG なら修正案を prin |

#### config
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| default_config.json | （説明なし） |
| exclude_files.txt | 役割: 圧縮対象外のファイルパスを列挙する除外リスト。1行1パス。先頭が#の行と空行は無視される。 |
| load_weights.py | 優先度重みの読み込み関数。JSONファイルから要素ごとの重みを読み込み、欠けているキーは既定値を返す。 |
| priority_weights.json | （説明なし） |
| recovery_config.json | （説明なし） |

#### dashboard
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| README.md | ダッシュボード起動手順（README） |
| __init__.py | Dashboard package for error trend visualization. |
| aggregate.py | 役割: ダッシュボードの公式集計モジュール。エラー記録を error_type 別の頻度辞書に集計する。 |
| app.py | 簡易ダッシュボードアプリ（標準ライブラリ版）。 |
| config.json | （説明なし） |
| csv_export.py | csv_export: エラー集計JSONをCSVエクスポート |
| error_aggregator.py | 役割: 互換用ラッパー。集計関数は公式モジュール dashboard/aggregate.py に一本化。 |
| error_handler.py | 役割: ダッシュボードのエラー集計データ例外処理を補強し、不正なデータでもアプリが停止しないよう安全な既定値を返す独立モジュール。 |
| error_loader.py | エラー傾向データのJSON読み込みモジュール |
| make_sample_errors.py | 役割: ダッシュボード用サンプル集計JSON（エラー種別・件数）を生成し dashboard/sample_errors.json に保存する |
| path_config.py | 役割: ダッシュボード関連モジュールのパス名を一元管理する単一設定ファイル。 |
| path_spec.md | 仕様メモ: ダッシュボード用 集計モジュールのパス名決定 |
| preflight.py | 役割: ダッシュボード app.py 起動前にサンプル集計JSON・必要モジュール・設定ファイルの有無を順に確認する |
| routes.py | 役割: ダッシュボード用ルーティング定義モジュール（Flask ブループリントまたは基本ルート関数）。 |
| sample_errors.json | （説明なし） |
| summarizer.py | dashboard/summarizer.py - ダッシュボード用グラフ描画データを日付別・エラー種別別に集計するモジュール。 |
| test_config.py | 役割: dashboard/config.json の設定キーと値が想定通り取得できるか確認する単体テスト。 |
| test_integration.py | 役割: ダッシュボード統合動作確認用結合テスト。Flask風のアプリ(dashboard/app.py)・集計モジュール・HTMLテンプレートを組み合わせて起動し、主要URLがエラーなく200番台で応 |
| test_layout.py | ダッシュボードの表示レイアウト確認用テストスクリプト。urllibでHTMLを取得し、主要タグとエラー集計項目の描画を確認する。 |
| validate_schema.py | 役割: エラー集計JSON（種別・件数・時刻の必須キーと型）を検証し OK/NG を出力して終了コードを返す |

#### dashboard/csv_out
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| errors.csv | （説明なし） |

#### dashboards
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| json_exp_dashboard.html | （説明なし） |
| observer-spec.html | （説明なし） |
| pipeline_result.html | （説明なし） |
| temp_check.html | （説明なし） |

#### data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample_errors.json | （説明なし） |

#### data/data/com.androidharness.executor/files/workspace/tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| regex_repeat_practice.py | re 繰り返し練習：re.findall で繰り返しを含む正規表現を 3 つ以上試し、一致リストを出力する |

#### data/user/0/com.androidharness.app.debug/files/executor:/tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_dataclass.py | dataclass JSON serialization test |

#### docs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| battery_token_safety.md | 電池・トークン安全停止基盤 利用手順書 |
| check_command_guide.md | 実行確認用コマンド形式の統一メモ |
| code_improvement_checklist.md | （説明なし） |
| dashboard_runbook.md | ダッシュボード起動手順メモ |
| improve_first_pass.md | （説明なし） |
| learn_re.md | re 標準ライブラリ学習メモ |
| mid_goal_checklist.txt | 中期目標「ログ安全読み取りと要約抽出の基盤完成」最終チェックリスト |
| restart_trigger.md | 役割: 再開トリガーが使用するファイルと、次の作業をどう決めるかを説明する読み物 |
| resume_trigger_memo.md | Android電池低下自動再開トリガー仕様調査メモ |
| safe-stop.md | 安全停止フロー状態遷移メモ |
| safe_log_verification.md | ログ安全読み取り 完了確認ドキュメント |
| self_improvement_research.md | 自己改善アルゴリズムの基礎研究（再帰的自己改善: RSI） |
| sudoku_learning.md | 数独解法の学習と改善メモ |
| sudoku_patterns.md | 数独の解法パターン学習メモ |

#### executor:/tasks/goal-rsi
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| safety_watcher.py | safety_watcher.py - 自己改善コードの動作を監視するエラー検知器。 |
| sudoku_solver.py | 数独解法バックトラック処理モジュール |
| verification_helper.py | verification_helper.py: コマンド出力と判定基準の安全なテキスト照合ユーティリティ |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| review.md | （説明なし） |
| .gitignore | （説明なし） |
| .pythonrc | （説明なし） |
| BACKUP_USAGE.md | バックアップ道具の使い方説明書 |
| CHECKLIST.md | 役割: 作業前に必ず確認するチェックリスト原稿（作業環境・python 存在確認項目を含む）。 |
| DASHBOARD_SETUP.md | DASHBOARD_SETUP.md |
| Dockerfile | （説明なし） |
| HARNASS_COMPLETE.md | タスク完了: スケジューラ基本動作の単体テスト作成 |
| README.md | バックアップ・リストアスクリプトの使い方 |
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
| analysis_logic_design.md | 役割: 過去の失敗記録（memory_record_format 準拠）と現在の状況を照合し、改善指示（アクション）を生成するプロンプト構造と論理パイプラインの設計 |
| analysis_memo.txt | analysis_memo.txt — テストimport失敗の原因解析メモ |
| analysis_report.md | 分析結果レポート |
| analyze_fails.py | 役割: 検証失敗ログ(result_log.txt)を解析し、エラーの種類ごとの回数と合計を集計する。 |
| analyze_failures.py | 失敗ログ分類・集計スクリプト: 自己診断ログ(JSON / JSON Lines)を読み、原因カテゴリ別に件数を集計して上位3件を表示する。 |
| analyze_performance.py | 役割: 作業成績分析 — 初回合格率と最終成功率を比較し、弱点を特定する（入力: logs/finished.json, logs/failed.json; 出力: 標準出力 + reports/pe |
| analyze_stream_repetition.py | 失敗ログから「Stream repetition」パターンを抽出・分析し、回数をカウントする。 |
| android_python_path_research.md | Android Python パス設定調査メモ |
| api_retry.py | API呼び出しの一時的な失敗に備えた簡単なリトライラッパー。 |
| app.py | 役割: Flask による最小ダッシュボード健全性エンドポイント（/health が {"status":"ok"} を JSON で返す） |
| app_routes.py | ダッシュボードのルート定義を Flask アプリから切り出したモジュール。 |
| approval-flow.md | 承認フロー図 |
| approve_changes.py | 命令書き換え案の承認CLI |
| assemble_regex_sheet.py | 正規表現 実習シート統合スクリプト（ビルドスクリプト）。 |
| auto_push.sh | auto_push.sh - PR マージ後に現在のブランチを origin へ自動 push し、 |
| auto_push_branch.py | auto_push_branch.py - PRコメントから呼び出せるブランチ push スクリプト |
| auto_recovery_requirements_memo.txt | （説明なし） |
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
| backup_hash.py | バックアップファイルの SHA256 ハッシュを .sha256 ファイルに記録・照合する |
| backup_history.py | バックアップ作成・復元の操作履歴を記録するモジュール。 |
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
| battery_auto_resume_spec.md | 電池低下による停止後の自動再開 仕様メモ（Android） |
| battery_check.py | Android端末のバッテリ残量を読み取り、設定した閾値を下回ったときに真偽値を返す関数を提供するモジュール |
| battery_check.sh | 役割: Android スマートフォンの電池残量パーセントを画面に表示する |
| battery_check_trial.py | 電池残量を取得してパーセント表示する試作スクリプト |
| battery_data.db | （説明なし） |
| battery_level.py | 電池残量低下の警告レベル判定関数 |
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
| categorize_failures.py | 失敗ログの自動分類スクリプト（試作・別手法） |
| check.sh | （説明なし） |
| check_aggregate_sample.py | 確認用スクリプト: 実サンプル記録を読み込み、集計スクリプトの正しさを検証する |
| check_backup_exists.py | バックアップファイルが存在し、0 バイトでないことを確認する最小スクリプト。 |
| check_backup_integrity.py | backup/ 配下のバックアップファイルと state.json の中身がバイト単位で同一かを確認し、一致すれば "OK"、不一致なら "MISMATCH" を出力する確認スクリプト |
| check_backup_order.py | backup/ のファイルを新しい順に並べて表示する確認スクリプト（読み取り専用） |
| check_battery.py | バッテリー残量確認スクリプト - Android端末のバッテリー残量を確認 |
| check_battery_warn.py | バッテリー残量が規定値以下の時に警告を出すスクリプト |
| check_cli_help.sh | CLIヘルプ表示確認スクリプト：backup_state.py と restore_state.py の --help で usage を含む出力があるか判定する |
| check_compressed_imports.py | スクリプトの役割: 圧縮後の Python コードから import されるモジュール名を抽出し、ワークスペース内に存在するかを確認し、import 破損を検出する。 |
| check_compressed_syntax.py | スクリプトの役割: 圧縮後の Python コードが ast.parse で構文エラーなく読み込めるかを確認する |
| check_compression_behavior.py | Check that the original sample code and its compressed version produce identical stdout and exit cod |
| check_dashboard.py | ダッシュボード健全性確認スクリプト：dashboard/app.py を import して /health ルートの存在を検証する。 |
| check_dashboard.sh | 役割: ローカルでダッシュボードサーバーを起動し、/health とルートページを curl で確認して OK と 200 を出力し終了する |
| check_disk_space.py | ディスク空き容量を取得・表示するスクリプト |
| check_done.py | 作業完了確認スクリプト |
| check_env.py | Python実行環境の健全性確認（sys インポートとバージョン出力） |
| check_git_workspace.py | Git送信前のワークスペース健全性チェックツール。 |
| check_health.py | Check /health endpoint in dashboard_app.py. |
| check_json_output.sh | check_json_output.sh — JSON出力ファイルの存在確認スクリプト |
| check_linter.py | check_linter.py - checks記述の失敗パターンを自動検出し、行番号と修正提案を印字する |
| check_log_integrity.py | ログファイルの整合性（空、破損、不適切な形式）をチェックするツール |
| check_paths.py | 検証チェックのパス引数（/com.android/... 等の絶対パス）をカレントディレクトリ基準の相対パスに正規化し、存在を確認するユーティリティ |
| check_pr.py | PR送信前チェックリストスクリプト |
| check_recovery.py | 役割: ログ読み取りエラー時の復旧メッセージを個別エラーケースで呼び出し、各メッセージが安定して出力されることを確認し、最後に RECOVERY_OK を出力する。 |
| check_regex.py | （説明なし） |
| check_safety_stop_log.py | 安全停止時ログ出力形式確認スクリプト |
| check_schedule.py | スケジュール管理機能の動作確認を行う簡易スクリプト |
| check_step.py | check_step.py: world.py を import し World を初期化して刻みを 1 回進め、住人数と時刻を出力する確認スクリプト |
| check_syntax.py | Pythonソースコードの構文をpy_compileを用いてチェックするスクリプト |
| check_task_size.py | 作業の大きさを事前判定する道具 |
| check_templates.py | 役割: utterance_templates.json を読み込み、種類ごとの件数と合計を表示するチェッカー |
| check_tool_repetition.py | ツール呼び出しの反復検知スクリプト。 |
| check_workspace.py | workspace 健全性チェック（試作） |
| checklist.md | 役割: 作業前に必ず確認する自己点検チェックリスト（初回合格率向上用）。workspace ルートで実行し、各項目がすべてクリアできてから検証を出す。 |
| checklist_draft.md | 作業前チェックリスト（30秒・1ページ） |
| checklist_tool_sig.md | ツール呼び出し署名重複の予防チェックリスト |
| checklist_usage_rule.md | チェックリスト運用ルール（checklist_usage_rule.md） |
| checklist_verification.md | チェックリスト原稿 検証 |
| checkpoint.txt | （説明なし） |
| ci_run_tests.sh | CI 用テストラッパー: unittest スイートを実行し、結果 JSON を生成して OK を確認する |
| ci_syntax_check.py | ci_syntax_check.py - CI syntax check for rewrite scripts. |
| classify_failures.py | 失敗記録からカテゴリを判定する関数を提供する |
| cleanup_backups.py | 保持数N（デフォルト5）を超える古いバックアップを削除し、削除名を "Deleted: <filename>" で出力する. |
| cleanup_logs.py | 役割: 指定日数より古い自己診断ログ（logs/ 直下の .log）を自動削除するスクリプト |
| cleanup_temp.py | 指定されたパターンにマッチする一時ファイルを削除するヘルパー |
| clear_stale.py | 停滞タスク状態の自動解消スクリプト |
| cli.py | CLI引数パーサ: argparseで引数受け取り、JSON読み込みと評価結果出力スクリプト |
| clock_wrap.py | 役割: 既存の世界時計モジュール world_clock.WorldClock を読み込んで使う小さなラッパー（Clock: 現在時の取得と advance(hours)） |
| code_task_log.json | （説明なし） |
| collect_errors.py | エラーログを収集し、エラーの種類と発生回数をまとめて出力するスクリプト |
| compare_output.py | 出力比較スクリプト: 元ファイル(sample.py)と圧縮ファイル(sample_compressed.py)を実行し、実行結果を既存の記録形式(EXIT_CODE=)で results/ に書き出 |
| compare_size.py | ファイルサイズ比較スクリプト：元ファイルと圧縮ファイルのサイズと圧縮率を表示する。 |
| completion_check.py | 完了判定スクリプト。 |
| completion_checklist.md | 作業完了確認チェックリスト |
| completion_sample.txt | （説明なし） |
| compress_context.py | 役割: 大規模コンテキストを圧縮し、トークン数を削減する関数 |
| compress_utils.py | gzipモジュールを用いたバイト列の圧縮・解凍ユーティリティ |
| config.json | （説明なし） |
| config.py | 役割: ダッシュボード用設定モジュール - エラー集計JSONの保存先パスを1箇所で定義する。 |
| config.yaml | 役割: プロジェクトの既定設定 (パスや初期時刻をここに集約し、コード側はハードコーディングしない) |
| config_loader.py | バックアップ設定（保存先ディレクトリ名と保持世代数）を JSON から読み込み、既定値でフォールバックする |
| conflict_detector.py | conflict_detector.py - Detect overlapping edit conflicts among pending rewrite patches. |
| context_compress.py | 役割: 文字列の圧縮・展開（zlib ベースの可逆圧縮）を行うシンプルなユーティリティ |
| conversation_log.json | （説明なし） |
| conversation_sim.py | 1往復の会話シミュレーション: 住人2人が1回ずつ発言し、会話履歴に保存してコンソールに出力する |
| conversation_stub.py | 会話の結合用スタブ: make_conversation(speaker, listener, topic) が固定の会話辞書を返す |
| conversation_trigger.py | 会話トリガー判定: 直前の発言者の次に話す住人を1名返す |
| count_error_codes.py | 失敗コードをファイル別に集計するスクリプト |
| create_data_dir.py | （説明なし） |
| create_log.sh | 失敗ログ用ディレクトリの作成（存在しない場合のみ） |
| created.txt | （説明なし） |
| criteria_outline.md | 評価基準書アウトライン |
| csv_analysis_memo.txt | （説明なし） |
| csv_fail_memo.txt | （説明なし） |
| csv_learn.py | CSVデータ型判定と数値変換の学習用コード |
| csv_numeric_convert.py | CSV 1 行の辞書から指定項目を数値に変換し、変換できない値は None にする。 |
| csv_sum.py | 役割: [列名, 値] 形式の行リストから、数値列を項目（列名）ごとに合計する小さなユーティリティ |
| csv_sum_edgecases.md | CSV項目合計のエッジケース学習メモ |
| csv_sum_func.py | csv_sum_func.py |
| csv_sum_memo.md | CSV 項目合計 復習メモ |
| csv_sum_notes.md | CSV項目合計の練習メモ |
| csv_sum_practice.py | CSV format string split by column and sum each column |
| csv_sum_util.py | CSV column sum utility. |
| csv_to_intlist.py | CSV形式の文字列を整数のリストに変換するモジュール |
| daily_cycle.py | 住人の一日を過ごす日次サイクル。状態を見て行動を選び、結果を次の日に反映する。 |
| daily_token_log.py | 実行ごとのトークン使用量と日時を token_log.csv に追記する。 |
| dash_summary.py | 役割: エラー集計JSONから総エラー数や直近の発生傾向をワンライナーで取得する集計関数 get_error_summary() を提供するモジュール |
| dashboard.py | ダッシュボードアプリ本体: /health と / が応答する最小 HTTP サーバー |
| dashboard_aggregate.py | ダッシュボード エラー集計モジュール |
| dashboard_aggregation.json | （説明なし） |
| dashboard_aggregator.py | 役割: エラーログ(JSONL)と集計JSONを読み込み、種類ごとの発生回数と傾向を集計してダッシュボード用のデータを作る |
| dashboard_app.py | 役割: ダッシュボードメインアプリ。集計モジュール(dashboard/aggregate.py)とルーティング(dashboard_routing.py)を統合し、Flaskアプリとして起動する。 |
| dashboard_error_aggregator.py | 役割: ダッシュボード用エラー集計モジュール。type/count 形式のエントリリストを集計し、エラー種別の出現頻度（件数）を算出する。 |
| dashboard_routing.py | ダッシュボード Flask アプリのルーティング設定モジュール（/health を定義） |
| data.json | （説明なし） |
| data_validation_patterns.md | Python による堅牢なデータ検証パターン（DATA 作業向け） |
| date_regex_practice.py | 役割: 日付形式(YYYY-MM-DD / MM/DD / YYYYMMDD)を正規表現 3 パターンでマッチし、年月日をグループ抽出する練習スクリプト。 |
| day_log.json | （説明なし） |
| debug.sh | （説明なし） |
| decide_action.py | 住人の行動ルール表から次の行動を返す decide_action(resident, tick) を提供する |
| dedup_log_util.py | 役割: 自己診断ログから重複行を除去し、ログサイズを削減するユーティリティ（既存版を堅牢化） |
| dedupe_log.py | Utility to remove duplicate lines from logs while preserving order. |
| demo.py | demo.py: デモ起動ファイル |
| demo_backup.sh | demo_backup.sh: 保存→バックアップ→一覧→復元→一致確認の一連の流れを一時作業フォルダ内で例示する |
| demo_replace.py | 正規表現置換の実践課題：日付フォーマット変換 / URLパラメータ抽出 / CSVクオート除去 |
| design_doc_draft1.md | 再帰的自己改善（RSI）デザインドキュメント草案 #1 |
| detect_compressed.py | 圧縮済みファイル検出スクリプト：作業場所内の *_compressed.py を走査してパス一覧を出力する。 |
| detect_repeat.py | 同じ出力の繰り返しを検出するスクリプト |
| diag.log | （説明なし） |
| diag_log.py | 自己診断ログを stdout と diag.log に追記する最小モジュール |
| diag_report.txt | （説明なし） |
| diag_test.sh | 自己診断ログ出力プロトタイプの検証スクリプト |
| diagnose.py | 役割: 内省・失敗ログから共通パターンを自動抽出し、改善ヒントとなる行をマークアップする診断スクリプト（試作） |
| diagnosis_log.txt | （説明なし） |
| diagnosis_metrics.json | （説明なし） |
| diagnosis_report.json | （説明なし） |
| diff_utils.py | self-diagnosis ログの差分を可視化し、変更行を抽出するユーティリティ. |
| difflib_learning.md | difflib 学習メモ |
| disk_space_check.py | ディスク容量チェックモジュール：空き容量を取得し、必要容量未満なら例外を送出 |
| display_state.py | （説明なし） |
| dns_fallback.py | DNS解決のフォールバックラッパー。 |
| dummy.txt | （説明なし） |
| dummy_file | （説明なし） |
| dummy_test | （説明なし） |
| dummy_test2 | （説明なし） |
| dummy_verify | （説明なし） |
| dummy_verify.sha256 | （説明なし） |
| env_check.py | Python 環境チェッカー: バージョンが 3.9 以上かを表示し、主要な依存ライブラリの有無も確認する |
| env_check.txt | （説明なし） |
| env_report.txt | （説明なし） |
| env_triggers.py | 環境（時刻・天候）からきっかけを抽出するモジュール |
| error_aggregator.py | error_aggregator: errors_summary.json を読み込み、エラー種別ごとの発生回数を集計するモジュール |
| error_category_report.txt | （説明なし） |
| error_classifier.py | エラーメッセージを受け取り、ネットワーク切断かモデル応答エラーかを判定するモジュール。 |
| error_collect.log | （説明なし） |
| error_collect.py | 作業中のエラーを自動で記録するスクリプト |
| error_detector_log_format.md | （説明なし） |
| error_recovery_config.json | （説明なし） |
| error_simulation_results.json | （説明なし） |
| error_simulator.py | エラーテストシミュレータ: 故意に例外を投げて回復フローを確認し、エラーログとリトライ動作を可視化する |
| error_trend.json | （説明なし） |
| error_type_mapping.json | （説明なし） |
| error_wait_config.json | （説明なし） |
| eval_edge_cases.md | 数式評価エッジケース学習メモ |
| eval_expr.py | （説明なし） |
| eval_report.json | （説明なし） |
| evaluate_summary.py | 役割: 個別の評価結果JSONファイルを読み込み、平均スコアと採用率を標準出力へ集計表示する |
| evaluation_criteria.md | 評価基準書（Proposal Evaluation Criteria） |
| evaluation_failure_analysis.md | 評価 CLI 失敗原因整理メモ |
| evaluator.py | CODEタスクのログからstdoutを読み込み、末尾改行を1つ残してトリムしmetrics.jsonへ出力する。 |
| evaluator_skeleton.py | 役割: 提案評価ロジックのスケルトン（スコア算出関数と判定関数の2つ） |
| event_log.py | イベントログ（logs/events.jsonl に JSON 1 行を追記する軽量モジュール） |
| example_backup_flow.sh | example_backup_flow.sh: backup_state.py を使った「バックアップ作成 -> 復元 -> 復元検証」の使用例を順に実行する |
| exception_best_practices.md | 例外処理のベストプラクティスまとめ |
| exception_hierarchy.txt | Python標準例外クラスの継承関係調査メモ（構造図と説明） |
| exception_memo.md | Python 例外クラスの継承関係と捕捉推奨メモ |
| export_improvements.py | export_improvements.py: JSON improvement records to CSV (title,start,end,result) with header |
| export_improvements_csv.py | export_improvements_csv.py: data/improvements.json を読み込み、タイトル同名の拡張子 csv ファイル（改善記録.csv）に title,start, |
| expression_eval.py | 役割: 数学式の文字列を安全に計算し、エッジケース（ゼロ除算・不正な式など）を ExpressionError にまとめて処理する。 |
| extract_emails_practice.py | メールアドレス抽出の練習用モジュール: extract_emails(text) が正規表現でメールをリスト返す。 |
| extract_todos.py | 役割: ソースコードをスキャンし「# TODO:」を含む行を一覧表示し、抽出したTODOの数を表示する。 |
| fail_classify.py | 失敗記録をエラー種類ごとに分類し、件数を出力するスクリプト。 |
| fail_pattern_template.md | 失敗パターン記録テンプレート |
| fail_patterns.md | 失敗パターン4つ（原因と対策） |
| fail_record.json | （説明なし） |
| failure-template.txt | （説明なし） |
| failure_analysis_report.md | 初回合格率低下因子の分析レポート |
| failure_categories.json | （説明なし） |
| failure_cause_log.txt | （説明なし） |
| failure_causes_memo.md | 失敗作業の原因分析メモ |
| failure_format_sample.json | （説明なし） |
| failure_log.txt | （説明なし） |
| failure_log_classifier.py | 役割: 失敗ログファイルを読み込み、エラーの種類ごとに分類して集計結果を出力する |
| failure_memo.txt | （説明なし） |
| failure_patterns.md | 失敗パターンと軽減策のメモ |
| failure_patterns_minimal.json | （説明なし） |
| failure_summary.txt | 失敗作業の自動要約（作成日: 2026-12-28 JST） |
| failure_type_table.py | 失敗記録から失敗種類ごとの件数表を Markdown で出力する |
| final_attempt.txt | （説明なし） |
| final_check.md | 最終チェックリストの実再実行結果（中期目標：ログ安全読み取りと要約抽出の基盤完成） |
| find_unused_imports.py | find_unused_imports.py - Python ファイル内の未使用 import を ast で検出し、未使用リストを出力するスクリプト |
| first_attempt.py | 初回だけを数える道具: 記録リストから作業ごとの初回行のみを抽出する |
| free_space.py | バックアップ保存先の空き容量を shutil.disk_usage で確認する道具。 |
| gen_test_data.py | ランダムな関係値データを JSON 形式で生成するテスト用スクリプト |
| generate_agents.py | 役割: 3件のサンプルエージェント（id, name, x, y）を含むJSON配列を agents.json に書き出す生成スクリプト |
| generate_backup_name.py | 役割: ベースファイル名を受け取り、タイムスタンプ付きの一意なバックアップファイル名を返す |
| generate_dummy_agents.py | 3人分の簡易residentダミーデータをagents_dummy.jsonに生成するスクリプト |
| generate_git_failure_report.py | Git作業失敗レポート生成スクリプト。 |
| generate_test_agents.py | 役割: テスト用の住人データ3名分を agents_test.json に書き出す生成スクリプト |
| generated_meta_prompt.txt | （説明なし） |
| get_data_path.py | ダッシュボード用にデータファイルの保存先絶対パスを一元管理する |
| git_alt.py | Git 代替コマンドの代替スクリプト。 |
| git_failures.md | git 関連の失敗コマンド記録（原因と次の代替方法） |
| git_large_repo_strategy.md | 大容量リポジトリ向けGit分岐・複製戦略レポート（Android環境） |
| git_send.sh | git_send.sh - 変更したファイルを専用ブランチに送信し、PR を出せる状態にする |
| git_send_test_change.txt | （説明なし） |
| git_training_drill.py | GIT トレーニングドリル (Python版) |
| git_training_drill.sh | GIT トレーニングドリル |
| git_workflow_checklist.md | Git 操作の手順チェックリスト（スマートフォン向け） |
| guard_stream.py | Stream repetition guard script. |
| gzip_backup.py | gzip_backup.py: 指定ファイルを gzip で backup/ 配下に .gz として圧縮保存し、読み戻して元の内容と一致することを検証する。 |
| health_check.py | Environment health check script. |
| help_check.py | CLI ヘルプ表示確認スクリプト：backup_state.py と restore_state.py の -h 出力に "usage:" が含まれるか検証する |
| history_log.py | （説明なし） |
| id_dup_check.py | 住人ID重複検査道具 — residents.json を読み、重複IDを理由つきで一覧出し、正常ならOKを出す |
| idempotency_patterns.md | 冪等（idempotent）スクリプト設計ガイドライン |
| improvement_eval_design.md | 役割: メモリによる自己改善が「実際に機能したか」を判定する定量的評価指標の設計（データモデル・指標定義・判定基準・評価プロトコル・参照実装） |

先頭に説明の無いファイルが 129 件あります（役割が分からないもの）。
