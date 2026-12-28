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

#### .ai
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_relations_sample.json | （説明なし） |

#### .harness-scratch
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| relations_test.json | （説明なし） |
| relations_test2.json | （説明なし） |
| relations_test3.json | （説明なし） |

#### ai
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| generate_test_relations.py | generate_test_relations.py: ランダムな関係値データを生成しJSONに書き出すスクリプト |
| memory_optimization_memo.txt | メモリ管理とデータの軽量化手法 調査メモ |
| personality_check.py | 性格読み込みのスモークチェック |
| personality_reader.py | Personality data reader - load and validate personality JSON files. |
| personality_sample.json | （説明なし） |
| personality_weight_trial.py | role: personality weight trial script |
| read_relation.py | 保存済みの関係値を読み出して表示するスクリプト |
| relation_design.txt | （説明なし） |
| relation_model.py | 関係値を表すデータクラスのモデル |
| relation_store.py | 関係値を JSON として保存するストアクラスの骨子 |
| relation_test_data.json | （説明なし） |
| relationships.json | （説明なし） |
| relationships_reader.py | Relationships JSON reader |
| resident_data.py | Resident data structure |
| resident_data_structure_memo.txt | （説明なし） |
| resident_history_reader.py | 住人の履歴をファイルから読み出し、行動生成で利用できる形式で返すスクリプト |
| resident_history_trimmer.py | 住人の履歴ログを最大保持件数までトリミングし、古い行を削除するモジュール |
| resident_history_writer.py | 住人の履歴をテキストファイルに書き込むためのスクリプト |
| resident_loader.py | Resident loader: safely loads personality and memory data with proper error handling |
| resident_profile.py | 役割: 住人の性格パラメータ（0.0〜1.0 の数値）を定義し JSON 入出力するクラス |
| resident_relation.json | （説明なし） |
| sample_memory.json | （説明なし） |
| sample_personality.json | （説明なし） |

#### ai/data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| relation.json | （説明なし） |

#### ai/relations
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| config.py | 関係値データの保存先パス設定モジュール |
| json_exp.py | JSON serialization experiment for dataclasses |
| make_dir.py | ai_data ディレクトリが存在しない場合に作成し、書き込み可能か確認する |
| path.py | 関係値データの保存先フォルダとファイル名を定数で定義する |
| relation.py | 住人 ID と対象 ID、値を持つ Relation データクラス |
| relation_store.py | （説明なし） |

#### ai/tests
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_personality_reader.py | 性格関数（personality_reader）の単体テスト |
| test_resident_history.py | 住人の履歴書き込み関数の単体テスト |

#### ai/under_introspection_decision
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| sample_memory.json | （説明なし） |
| sample_personality.json | （説明なし） |

#### data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| relation.json | （説明なし） |
| relations.json | （説明なし） |

#### data/relations
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| test_perm.json | （説明なし） |

#### relations
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | （説明なし） |
| config.py | 関係値データの保存先パスを1箇所で管理する定数モジュール |
| make_empty_relations.py | 空のJSONオブジェクト {} を relations/data/relationships.json に書き込む（既存は上書きしない） |
| manager.py | 関係値JSONファイルの読み書きを行うマネージャクラスの骨子 |
| path_def.py | 関係値データの保存先パスを定数として定義するモジュール |
| relation_data.py | 住人の関係データを表すdataclass |
| relation_store.py | 関係値の保存と読み出しを行うストアクラスの骨子 |
| sample_relations.json | （説明なし） |
| space.json | （説明なし） |
| types.py | （説明なし） |

#### relations/data
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| relationships.json | （説明なし） |

#### relationships
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| schema.json | （説明なし） |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| bench_memory_latency.py | メモリ検索遅延ベンチマークスクリプト |
| check_resident_ids.py | 住人IDの重複検査用スクリプト |
| check_residents.py | 役割: 住人シードデータ（JSON）の重複名・必須項目（名前・初期位置・状態）欠け・位置範囲を検査し、問題を一覧表示する検証道具 |
| cli_resident_memory.py | CLI tool to retrieve and display resident memories |
| conversation_memory.json | （説明なし） |
| conversation_memory.py | 住人同士の会話を JSON 形式で保存・読み込む最小クラス（発言者・内容・時間の3項目） |
| demo_world.py | demo_world.py: シード JSON を読み込み、World を 24 刻み進め、住人数と現在時刻を表示する。 |
| design_relationships.json | （説明なし） |
| diag_world_output.py | 診断: subprocess で world.py を実行し、戻り値・標準出力・標準エラーを repr で diag_report.txt に記録する。 |
| generate_residents.py | 役割: 小規模なシードデータ（1人分）から大量の住人データ（例: 100人分）を生成して residents.json に書き出す生成スクリプト |
| measure_memory_compression.py | resource モジュールで Python コード圧縮前後の最大 RSS を測定し差分を出力するスクリプト |
| memory_check.py | 役割: Android 上で動作中の Python プログラムのメモリ使用量（RSS）を標準ライブラリで取得して表示する |
| memory_improvement_metrics.md | （説明なし） |
| memory_investigation.md | Python 軽量メモリプロファイリング調査メモ |
| memory_probe.py | 役割: sys.getsizeof と tracemalloc でデータ構造別のメモリ消費を実測するスクリプト |
| memory_record_format.md | 役割: 過去の失敗をメモリに保存するための標準JSONスキーマと運用ルールをまとめたドキュメント |
| memory_recursion_design.md | メモリ再帰自己改善（RSI）基礎設計 |
| memory_rsi_design.md | 役割: メモリに記録された過去の失敗を読み取り、同じ失敗を繰り返さない改善案を自動で作る仕組みの統合設計書 |
| memory_save.py | 住人の短期記憶を一時ファイルに保存するスクリプト |
| memory_spec.md | 記憶モジュール仕様メモ（sim/resident_memory.py） |
| needs_action.py | 役割: 欲求値（空腹・疲労・社交）の目録を受け取り、最も高い欲求に対応する行動名を返す最小関数。 |
| personality_weight_trial.py | 役割: 性格パラメータを行動の重みに変え、行動選択確率へ影響させる挙動を確認する試行スクリプト |
| relation_config.py | 関係値保存先のパスを一箇所で管理する。 |
| relation_data.py | 住人間の関係値データを保持する dataclass を定義します。 |
| relation_defaults.py | 住人生成時の初期関係値を管理する。 |
| relation_json_design.md | 住人同士の関係値保存用JSON形式設計 |
| relation_logger.py | 住人関係値の変更や読み込みを記録する簡易ロガーです。標準出力とファイルへの記録に対応しています。 |
| relation_manager.py | 関係値を管理するクラス |
| relation_model.py | 関係値を表すデータクラスのモデル |
| relation_store.py | 関係値を JSON として保存するストアクラスの骨子 |
| relation_tracker.py | 関係値を一時的に保持・更新するためのメモリ管理クラス |
| relations.py | 住人2人の関係値を記録・参照し、JSON 形式と相互変換する保存クラス |
| relations_data.json | （説明なし） |
| relationship_loader.py | Load relationship values from JSON file |
| relationship_memory.py | 関係値をメモリ上で一時保存するクラス |
| resident_action.py | resident_action.py: 住人の行動決定ロジック |
| resident_count.py | 役割: ロードされた住人リストから現在の住人数を正確に取得する関数を提供する。 |
| resident_data.py | 仮想世界住民データ：JSON保存・読み込みスクリプト |
| resident_framework.json | （説明なし） |
| resident_history.py | 住人行動履歴の記録クラス: 1件ずつ記録し、住人ごとに時刻順に返す最小実装。 |
| resident_interact.py | 2人の住民が互いの直前の行動を観察し、単純な反応ルールで次の行動を選ぶ交互シミュレーション。 |
| resident_interact_log.txt | （説明なし） |
| resident_log_study.txt | 履歴データ保存のための軽量ログ形式調査メモ |
| resident_memory.py | ResidentMemory module for memory management |
| resident_short_term_memory.json | （説明なし） |
| resident_state.json | （説明なし） |
| resident_state_spec.md | 住人（Resident）の状態変数仕様 |
| resident_status.py | status_at: return resident status string based on hour |

先頭に説明の無いファイルが 33 件あります（役割が分からないもの）。
