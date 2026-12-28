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
| sitecustomize.py | （説明なし） |
| test_exceptions.log | （説明なし） |
| test_history.log | （説明なし） |
| test_reflection.json | （説明なし） |
| verify_mem.py | 役割: メモリ軽量化手法（ジェネレータ／ del と gc ／ __slots__ と个小データ構造）の実効性を検証するスクリプト |
| verify_slots.py | 役割: __slots__ によるメモリ削減を実例10万件で検証するスクリプト |

#### .harness-scratch/tmp_ytl0fr5
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| state_003.bak | （説明なし） |
| state_004.bak | （説明なし） |

#### ai
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | ai package initialization |
| action_candidates.json | （説明なし） |
| auto_recover_design.txt | （説明なし） |
| backup_rotator.py | ai/backup_rotator.py - 直近N世代のバックアップだけを残して古いものを削除するローテーションモジュール |
| battery_check.py | 役割: スマートフォンのバッテリー残量を確認する簡易スクリプト |
| behavior_memo.txt | 記憶に基づく行動選択の仕組み |
| behavior_selection_memo.txt | 記憶に基づく行動選択アルゴリズムの調査メモ |
| behavior_selection_research.txt | （説明なし） |
| behavior_weight.py | role: 住人の性格パラメータに基づき行動の重みを計算する試作モジュール |
| check_completion.py | check_completion: 作業完了時の必要ファイル存在・中身を確認するスクリプト |
| cleaner.py | ai/cleaner.py - 世代管理されたバックアップファイルのうち古いものを削除する掃除モジュール |
| data_format_memo.txt | （説明なし） |
| exception_hierarchy_memo.txt | Python 例外の継承関係と try-except の書き方（メモ） |
| exception_logger.py | ai/exception_logger.py - シミュレーション中の例外発生時にスタックトレースと時刻をファイルへ記録するロガー |
| exceptions.py | 状態管理用例外クラス |
| functional_basics.py | 関数を値として扱い、高階関数とラムダ式で処理を抽象化する学習スクリプト |
| introspection_log.jsonl | （説明なし） |
| introspection_sim.py | role: 住人の内省プロセス・シミュレーション |
| load_state.py | 指定した JSON ファイルから状態データを読み出して返すスクリプト。 |
| re_group_practice.py | 住人の行動ログから名前と行動を正規表現のグループ化で抽出するスクリプト |
| read_reflection_logs.py | 役割: 内省ログ(introspection_log.jsonl)の読み込みと解析 |
| reflection_log_spec.txt | 役割: 住人の内省プロセス（思考→行動選択）を後から分析するためのログ出力フォーマット仕様 |
| rel_test.json | （説明なし） |
| restart_failure_memo.txt | 自動再開の失敗傾向メモ |
| safe_io.py | ai/safe_io.py - 一時ファイル経由でアトミックにJSON保存する安全入出力モジュール |
| save_format_memo.txt | （説明なし） |
| save_json_practice.py | JSONファイルに辞書データを保存する練習スクリプト |
| save_state.py | State saving script: writes a dict to ai/state/initial.json as JSON. |
| stat_log.py | Role: lightweight logger for recovery process success/failure and exceptions |
| state.py | 役割: 状態の保存と読み出しを行う |
| state_recovery_guide.txt | （説明なし） |
| state_saver.py | 役割: 状態の保存と読み出しを行う（AI作業中断・再開用自動保存システム） |
| state_serializer.py | 役割: シミュレーション上の住人や環境の状態データを安全にJSON形式へシリアライズし、ディスクへ書き出す |
| state_validator.py | 役割: 保存された状態データの破損チェック（必須キーの欠損・型違いを検出） |
| sudoku_study.txt | 数独の解法メモ |
| test_introspection_context.py | Role: 住人の内省コンテキスト構築関数の入力検証と単体テスト |
| test_state_integration.py | 役割: 保存関数と書き出したファイルを読み出し関数で読み戻し、中身が一致するか確認する統合テスト |
| thought_engine.py | 役割: 住人の内省プロセスを経て行動を決定するエンジン |
| trial_record.py | 作業の試行結果を記録するスクリプト |
| validator.py | 状態データの基本検証用関数を定義するモジュール。 |
| verification_failure_analysis.txt | 検証失敗（VERIFICATION_FAILED）パターンの分類と対策 |

#### ai/ai/state
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| initial.json | （説明なし） |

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

#### config
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| default_config.json | （説明なし） |
| exclude_files.txt | 役割: 圧縮対象外のファイルパスを列挙する除外リスト。1行1パス。先頭が#の行と空行は無視される。 |
| load_weights.py | 優先度重みの読み込み関数。JSONファイルから要素ごとの重みを読み込み、欠けているキーは既定値を返す。 |
| priority_weights.json | （説明なし） |
| recovery_config.json | （説明なし） |

#### dashboards
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| json_exp_dashboard.html | （説明なし） |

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
| learn_re.md | re 標準ライブラリ学習メモ |

#### learning
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| exception_handling_memo.txt | （説明なし） |
| exception_hierarchy_memo.txt | （説明なし） |
| exception_sample.py | try-except構文を用いたエラー復帰の試作コード（独自例外の定義と捕捉を含む） |
| recovery_procedure_memo.txt | （説明なし） |
| safe_data_load_memo.txt | 住人データの安全な読み込み調査メモ |
| state_output.txt | （説明なし） |

#### reflection_logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| reflection.log | （説明なし） |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| review.md | （説明なし） |
| .gitignore | （説明なし） |
| .pythonrc | （説明なし） |
| BACKUP_USAGE.md | バックアップ道具の使い方説明書 |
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
| analyze_fails.py | 役割: 検証失敗ログ(result_log.txt)を解析し、エラーの種類ごとの回数と合計を集計する。 |
| analyze_failures.py | 失敗ログ分類・集計スクリプト: 自己診断ログ(JSON / JSON Lines)を読み、原因カテゴリ別に件数を集計して上位3件を表示する。 |
| analyze_performance.py | 役割: 作業成績分析 — 初回合格率と最終成功率を比較し、弱点を特定する（入力: logs/finished.json, logs/failed.json; 出力: 標準出力 + reports/pe |
| analyze_stream_repetition.py | 失敗ログから「Stream repetition」パターンを抽出・分析し、回数をカウントする。 |
| android_python_path_research.md | Android Python パス設定調査メモ |
| api_retry.py | API呼び出しの一時的な失敗に備えた簡単なリトライラッパー。 |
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
| battery_check.py | バッテリー残量を確認し、再開失敗を防ぐための簡易診断スクリプトです。 |
| battery_check.sh | 役割: Android スマートフォンの電池残量パーセントを画面に表示する |
| battery_check_trial.py | 電池残量を取得してパーセント表示する試作スクリプト |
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
| check_battery.py | システム電池残量診断ヘルパー：現在の電池残量を出力し、再開判断の基準にする。 |
| check_battery_warn.py | バッテリー残量が規定値以下の時に警告を出すスクリプト |
| check_cli_help.sh | CLIヘルプ表示確認スクリプト：backup_state.py と restore_state.py の --help で usage を含む出力があるか判定する |
| check_compressed_imports.py | スクリプトの役割: 圧縮後の Python コードから import されるモジュール名を抽出し、ワークスペース内に存在するかを確認し、import 破損を検出する。 |
| check_compressed_syntax.py | スクリプトの役割: 圧縮後の Python コードが ast.parse で構文エラーなく読み込めるかを確認する |
| check_compression_behavior.py | Check that the original sample code and its compressed version produce identical stdout and exit cod |
| check_disk_space.py | ディスク空き容量を取得・表示するスクリプト |
| check_done.py | 作業完了確認スクリプト |
| check_env.py | Python実行環境の健全性確認（sys インポートとバージョン出力） |
| check_git_workspace.py | Git送信前のワークスペース健全性チェックツール。 |
| check_json_output.sh | check_json_output.sh — JSON出力ファイルの存在確認スクリプト |
| check_log_integrity.py | ログファイルの整合性（空、破損、不適切な形式）をチェックするツール |
| check_paths.py | 検証チェックのパス引数（/com.android/... 等の絶対パス）をカレントディレクトリ基準の相対パスに正規化し、存在を確認するユーティリティ |
| check_pr.py | PR送信前チェックリストスクリプト |
| check_regex.py | （説明なし） |
| check_schedule.py | スケジュール管理機能の動作確認を行う簡易スクリプト |
| check_step.py | check_step.py: world.py を import し World を初期化して刻みを 1 回進め、住人数と時刻を出力する確認スクリプト |
| check_syntax.py | Pythonソースコードの構文をpy_compileを用いてチェックするスクリプト |
| check_task_size.py | 作業の大きさを事前判定する道具 |
| check_templates.py | 役割: utterance_templates.json を読み込み、種類ごとの件数と合計を表示するチェッカー |
| check_tool_repetition.py | ツール呼び出しの反復検知スクリプト。 |
| check_workspace.py | workspace 健全性チェック（試作） |
| checklist.md | 役割: 作業前に必ず確認する自己点検チェックリスト（初回合格率向上用）。workspace ルートで実行し、各項目がすべてクリアできてから検証を出す。 |
| checklist_tool_sig.md | ツール呼び出し署名重複の予防チェックリスト |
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
| detect_compressed.py | 圧縮済みファイル検出スクリプト：作業場所内の *_compressed.py を走査してパス一覧を出力する。 |
| detect_repeat.py | 同じ出力の繰り返しを検出するスクリプト |
| diag.log | （説明なし） |
| diag_log.py | 自己診断ログを stdout と diag.log に追記する最小モジュール |
| diag_report.txt | （説明なし） |
| diag_test.sh | 自己診断ログ出力プロトタイプの検証スクリプト |
| diagnosis_log.txt | （説明なし） |
| diagnosis_metrics.json | （説明なし） |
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
| error_classifier.py | エラーメッセージを受け取り、ネットワーク切断かモデル応答エラーかを判定するモジュール。 |
| error_collect.log | （説明なし） |
| error_collect.py | 作業中のエラーを自動で記録するスクリプト |
| error_recovery_config.json | （説明なし） |
| error_simulation_results.json | （説明なし） |
| error_simulator.py | エラーテストシミュレータ: 故意に例外を投げて回復フローを確認し、エラーログとリトライ動作を可視化する |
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
| improvement_template.md | 自己改善提案テンプレート |
| index.html | （説明なし） |
| index.html style.css script.js が存在する.html | （説明なし） |
| inhabitants.json | （説明なし） |
| inhabitants_many.json | （説明なし） |
| integrate_backup_flow.sh | 役割: 保存（save_state）→ バックアップ（backup_state）→ プレビュー（preview_restore）→ 集計（backup_summary）を順に実行し、結果をまとめて出力 |
| integrity_check | （説明なし） |
| integrity_check.sha256 | （説明なし） |
| interrupt_count.json | （説明なし） |
| interrupt_count.py | 役割: 作業の中断回数をファイルに記録・読み込みする仕組み（中断原因のデータも収集する） |
| interrupt_history.jsonl | （説明なし） |
| invalid_state.json | （説明なし） |
| json_fixer.py | JSON 構文ミス自動修正モジュール。 |
| json_learning.py | json モジュールを使って辞書データをファイルに保存して読み戻す学習スクリプト |
| json_sample.py | 役割: 標準ライブラリ json の学習メモ（辞書の保存と読み戻しのサンプル） |
| json_sample_data.json | （説明なし） |
| json_serialize_test.py | dataclassインスタンスをJSON文字列に変換し、逆に復元できるかを確認する実験スクリプト. |
| kind_rules.py | 記録行のパスや内容から作業種別（CODE/DATA/GIT等）を判定するルール定義 |
| learning_json_nested.txt | JSONネストした辞書の操作学習メモ |
| libs.txt | （説明なし） |
| life_cycle_record_design.md | 住人生活サイクル記録モジュール 設計メモ |
| list_backups.py | バックアップフォルダの中のファイル名を一覧表示するスクリプト。 |
| list_backups.sh | backup/ 内の状態ファイル履歴を番号付きで一覧表示するスクリプト（外部コマンド不使用） |
| list_files.py | list_files.py: ワークスペース直下のファイル名一覧を出力する。world.py と agent.py の存在を確認する。 |
| list_files.sh | list_files.sh: python3 で list_files.py を実行する。失敗してもシェル組み込みでファイル一覧を出力する。 |
| list_improvements.py | Lists improvement records from data/improvements.json, one numbered line each. |
| list_python_functions.py | 指定ディレクトリ内のPythonファイルから関数名を抽出して表示する |
| list_recent_failures.py | list_recent_failures.py — 失敗記録フォルダから直近の失敗ファイル名を最大5件出力する。 |
| load_events.py | 住民出来事JSON読み込みスクリプト |
| load_json_state.py | 状態読み込み用のJSON読み取り試作。 |
| load_memories.py | 役割: JSON ファイルから住民の記憶データを読み込み、住民ごとに本文と時刻を表示するスクリプト |
| load_people.py | 住人データを JSON から読み込み、ハーネス内（メモリ + JSON ファイル）に格納する機能。 |
| load_resume.py | resume.txt の中身を読み出して表示する。 |
| load_state.py | 役割: 保存した住人状態 JSON を読み込み、住人オブジェクトとして復元して検証する |
| log.json | （説明なし） |
| log_backup.py | log_backup.py: バックアップ操作の履歴（操作の種類・対象ファイル・日時）を backup_log.csv に1行として追記する記録モジュール |
| log_cleanup_test_report.md | 役割: ログクリーンアップ動作検証のテスト結果レポート（2026-12-28） |
| log_extractor_proto.py | 役割: 冗長ログを抽出・削減し、トークン消費を抑えるログ抽出ユーティリティのプロトタイプ |
| log_failure.py | 失敗ログ記録用スクリプト |
| log_save_location_memo.md | 自己診断ログ保存先メモ（Android / ハーネス） |
| log_tokens.py | ログ出力：トークン使用量・所要秒数をCSVに追記する |
| log_trial.log | （説明なし） |
| log_trial.py | 試作スクリプト: ログファイル作成と書き込みの仕組みだけを試す。 |
| log_trimmer.py | ログ抽出ユーティリティ: エラーキーワード周辺のみを抽出しコンテキストを最小化する |
| log_validator.py | 役割: 住人の1日行動ログ(JSON)を読み込み、時刻の逆転・同時複数位置・形式不正を検出する論理整合性バリデータ |
| logs_merged.json | （説明なし） |
| loop_breaker_sketch.py | （説明なし） |
| loop_check.py | 出力ループ停止検知機能の試作。 |
| loop_history.json | （説明なし） |
| main.py | 役割: 仮想世界1ターンのシミュレーション実行（初期化→時刻進行→結果出力） |
| make_agents.py | 役割: 件数を指定してサンプル住人の JSON を生成・保存し、読み戻して件数を表示するスクリプト |
| make_backup_dir.sh | 役割: バックアップ保存先となる backup ディレクトリを作成する |
| make_failure_list.py | make_failure_list.py — 作業場所の失敗記録から直近の失敗10件と理由を表示する。 |
| make_min_save.sh | 最小保存スクリプト: relations/space.json に関係値の最初の1組を保存・読込する |
| make_prompt.py | 与えられた目標を読み、それを小さな手順に分けるメタプロンプト自動作成プログラム |
| make_sample.py | 役割: CODE 12件・DATA 6件・RESEARCH 3件のサンプル記録CSV（sample_records.csv）を決定論的に書き出す道具 |
| make_test_data.py | テスト用サンプル状態ファイル生成：save_state.py 形式（JSON 辞書）のサンプルを sample_state/ に作る |
| make_token_report.py | 日付ごとのトークン使用量を集計し、合計と日平均を出力するレポート生成スクリプト。 |
| masked_date_regex.md | マスク日付正規表現 |
| masked_date_regex_patterns.md | マスク日付正規表現パターン集 |
| match_check.py | （説明なし） |
| math_eval_edgecases2.md | 数式評価のエッジケース追加学習 |
| memo.txt | （説明なし） |
| memo_compression.md | 中期目標「メモリ節約のコード圧縮案」調査メモ |
| memo_difflib.md | Python 標準ライブラリ difflib 学習メモ |
| meta_prompt_generator.py | メタプロンプトを自動生成してファイルに保存するスクリプト |
| meta_prompt_patterns.md | メタプロンプト設計パターン調査メモ |
| metadata.json | （説明なし） |
| metrics.json | （説明なし） |
| metrics.py | メトリクス収集スクリプトの骨格。 |
| metrics_collector.py | メトリクス収集スクリプト + 簡易グラフ表示機能。 |
| metrics_graph.txt | （説明なし） |
| metrics_history.json | （説明なし） |
| mid_check_1d73e7f2.md | 中期目標の残り整理と完了条件メモ |
| model_error_classifier.py | モデル応答のエラーメッセージを timeout/rate_limit/invalid_response/unknown に分類する最小試作 |
| model_error_detect.py | 文字列にエラー系キーワードが含まれるかを判定し、bool を返すモジュール。 |
| model_probe.py | モデル可用性プローブ: 各モデルへ軽いテキスト生成リクエストを送り応答可否と遅延を記録 |
| mypy.ini | 役割: mypy の型チェック設定（プロジェクト全体の Python コードを strict モードで検査する） |
| name_gen.py | 役割: 住人の名前（姓+名）を random.Random(種) で重複なく自動生成する道具 |
| netcut_detect.py | ネットワーク切断検知関数: TCP接続テスト/簡易Pingで切断を判定しフラグを返す |
| network_error_test_notes.md | ネットワーク断絶パターンの調査とシミュレーション手法 |
| normalize.py | 住人データの正規化: name / age / role を規定形式に整えて返す |
| notify_stagnation.py | 停滞が検出された際に通知ファイルを作成するスクリプト。 |
| nvidia_resolve.py | Nvidiaホスト解決スクリプト |
| operation_log.csv | （説明なし） |
| operation_log.py | 役割: バックアップ作成と復元の操作履歴を CSV ファイルに追記する。 |
| output_loop_stop_check.py | 出力ループ停止の軽量チェック実装。 |
| parser_basics.md | 再帰下降パーサーの基礎 |
| patterns_memo.txt | （説明なし） |
| people_state.json | （説明なし） |
| perf.log | （説明なし） |
| perf_check.py | perf_check.py: 住人100人のシード作成・パフォーマンス測定・結果のperf_result.txt出力を行うスクリプト。 |
| perf_log.csv | （説明なし） |
| perf_monitor.py | perf_monitor.py |
| perf_result.txt | （説明なし） |
| perf_seed_100.json | （説明なし） |
| performance_visualization.html | （説明なし） |
| positions.py | 住人の座標（x, y）と東西南北1マス移動の最小モデル。 |
| practice_error.py | Python 例外処理の練習スクリプト：意図的なエラーを try/except でキャッチし、落ちずに続行する |
| practice_regex.py | 正規表現の一致判定の復習スクリプト。 |
| precheck.py | 確認コマンドの事前実行チェッカー: checks の command を実行し text/path で合格/不合格を表示する |
| preview_restore.py | preview_restore.py: バックアップ履歴のプレビュー表示スクリプト |
| priority.py | 候補行動の優先度スコア：住人状態（数値辞書）と記憶（文字列リスト）から重み合計で候補行動にスコア付けし、pick_top が得点順で返す |
| profit-combo-notes.txt | （説明なし） |
| progress_logger.py | 長時間実行スクリプト用の進捗（チェックポイント）記録ユーティリティ。 |
| proposal-template.md | 提案書テンプレート |
| proposal_schema.md | 提案スキーマ |
| prune_backups.py | 古いバックアップの自動削除: backup/ 配下のディレクトリを日付順に並べ、最新 N 件（デフォルト 5）より古いものを削除して PRUNE_OK を表示 |
| pull_request_guide.md | ハーネス改善から Pull Request 作成までの手順メモ |
| push_log.txt | （説明なし） |
| puzzle4x4.py | 4x4 数独の最小ソルバー。初期盤面と候補セットをその場で計算し、合法な解を OK とともに表示する。 |
| rate_by_parent.py | logs/finished.json を読み、親目標ごとの成功率を集計して |
| recent_fail_log.json | （説明なし） |
| reconnect_steps.md | 接続中断時の再開手順メモ |
| record_improvement.py | Records task improvement (title, start/end times, result) to data/improvements.json; supports --coun |
| record_loader.py | 役割: 集計が読む記録（JSONL）を壊れ行（空行・無効JSON・必須項目欠如・無効status）を読み飛ばしながら読み込み、(rows, n_skipped) を返す |
| record_resume_start.py | 再開開始をJSONLで記録するスクリプト。 |
| recovery.log | （説明なし） |
| recovery_config_loader.py | 役割: recovery_config.json を読み込み、欠損キーを既定値で補って辞書を返す |
| recovery_format.json | （説明なし） |
| recovery_log_summary.py | 役割: 復旧ログ各行からエラー種別を数え、種別ごとの件数を辞書で返す summarize_recovery_log を提供する。 |
| recovery_logger.py | 復旧ログ記録モジュール：エラー発生と復旧の履歴をログファイルに記録する |
| recovery_procedure_memo.txt | （説明なし） |
| redundancy_checker.py | redundancy_checker: セルフチェック用失敗パターン検知器（テキスト重複度の簡易計算）。 |
| reflection_log_format_memo.txt | 役割: 住人の内省ログの形式（記録方法）をまとめた検討メモ |
| reflection_viewer.py | 役割: 保存された内省ログ（reflection_logs/reflection.log）を読み込み、最新のエントリーを画面に表示する簡易スクリプト |
| regex-practice.txt | （説明なし） |
| regex_advanced_data.py | （説明なし） |
| regex_basic.py | （説明なし） |
| regex_basic_practice.py | 正規表現の基本メタ文字（., *, +, ?, ^, $）と文字クラスの再学習スクリプト。 |
| regex_check.py | （説明なし） |
| regex_date_mask.py | 仮想世界の日付処理向け、マスクされた日付文字列（例：2026-XX-XX）にマッチする正規表現の試作スクリプト |
| regex_email_check.py | テスト文字列中のメールアドレスを正規表現で抽出して件数と一致文字列を print する確認スクリプト |
| regex_grader.py | 正規表現解答の自動採点用モジュール。 |
| regex_group_memo.txt | 役割: Pythonのreモジュールにおける正規表現グループ化機能の学習と具体例をまとめたメモ |
| regex_groups_practice.py | 正規表現のグループ抽出と置換の練習(6問、reのみ使用) |
| regex_hints.py | 正規表現問題のヒント表示機能。 |
| regex_learn.py | 役割: 正規表現による簡単な文字列一致の学習スクリプト |
| regex_match_data.py | 電話番号、メールアドレス、IPv4 アドレスなどの形式判定練習データ。 |
| regex_match_memo.md | 正規表現一致 復習メモ |
| regex_matcher.py | 正規表現マッチング関数のユーティリティ |
| regex_memo.md | 正規表現メモ |
| regex_named_groups.py | 名前付きグループ（?P<name>...）を使った抽出練習データ。 |
| regex_notes.md | 正規表現（Python re モジュール）基本メモ |
| regex_practice.py | Role: 正規表現実習スクリプト（練習問題データ・採点関数・CLI/デモ実行。学習用） |
| regex_practice_difficulty3.md | 正規表現練習問題（難易度 3）復習セット |
| regex_practice_masked_date.py | マスクされた日付形式(YYYY-MM-DD の一部を XX にマスク)の正規表現練習 |
| regex_regex_match_proto.py | 文字列の正規表現マッチ試作（re.match の使用例） |
| regex_repeat_practice.py | re 繰り返し練習：re.findall で繰り返しを含む正規表現を 3 つ以上試し、一致リストを出力する |
| regex_samples.py | 実習用サンプルデータ集。 |
| regex_sheet.py | 正規表現 実習シート（自動生成スクリプト）。 |
| regex_sub_data.py | regex_sub_data.py |
| regex_test.py | Simple regex test for email addresses. |
| regex_tester.py | Regex pattern tester. |
| regex_ui.py | 正規表現実習用CLI選択メニューの骨組み。 |
| regex_warmup.py | （説明なし） |

先頭に説明の無いファイルが 144 件あります（役割が分からないもの）。
