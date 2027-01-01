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

#### logs
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| propose_self_patch_dryrun.log | （説明なし） |

#### self_tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| propose_self_patch.py | 役割: 自己リポジトリへの微小修正を提案する。--dry-run 時は PR 番号を標準出力へ出す。 |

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
| sample.patch | （説明なし） |
| test_propose_self_patch.py | 役割: propose_self_patch.py の単体テスト（PR 番号生成と CLI 出力を検証） |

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

#### tools
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| gen_interrupt_summary_6h.py | 役割: 直近6時間の中断理由をログから集計し summary_6h_20270117.txt（中断 6h サマリー）へ書き出す。 |
| patcher.py | Diff適用用パッチ実行ラッパー |

#### utils
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| __init__.py | utils パッケージの初期化ファイル |
| backup.py | 安全なファイルバックアップと復元ユーティリティ（.bak コピーとリストア） |
| git_ops.py | Feature ブランチ管理用 Git 操作ユーティリティ（feature/self-patch-<date> の作成・切り替え・確認） |
| pr_gen.py | 自動生成 PR 用 Markdown 本文ジェネレーター（差分情報と修正理由から定型文の PR 本文を作る）。 |

#### （最上位）
| ファイル | 役割（ファイルの先頭の説明） |
|---|---|
| ast.py | 標準astの互換シム: 標準ライブラリのastをそのまま再エクスポートする（self/内でのimport astの挙動は変えない）。 |
| ast_parser.py | AST解析用最小パーサー：Pythonソースから関数定義と行番号を抽出する |
| ast_visualizer.py | 役割: self/ast_visualizer.py へのインポート互換 shim（ワークスペース直下からの `from ast_visualizer import dump_ast` 用） |
| diff_validator.py | 後方互換用シム。実装は self/diff_validator.py にある。 |
| extract_funcs.py | AST で関数定義を数えて出力するスクリプト（self/ の単一ファイルを引数で受け取る）。 |
| git_safety_check.py | Git状態の安全確認ユーティリティ — リポジトリがクリーンなら0/True、変更があれば1/Falseを返す |
| log_analyzer.py | 実行ログファイルから 成功/失敗ステータスとエラー内容を読み込み、サマリーを出力するパーサー |
| patch_simulator.py | パッチ適用シミュレータ: 実ファイルを壊さず一時ディレクトリで unified diff を適用し結果を検証する。 |
| process_logger.py | 自己修正プロセスのロガー入口（実体は self/process_logger.py。ルートからの import 用）。 |
| result_logger.py | 実行結果の成否・詳細をJSON Lines形式でファイルに追記するロガー |
| safe_rename.py | safe_rename.py: self/ 内ファイルをテキスト置換で安全に関数名リネームする（バックアップ作成付き） |
| summary_6h_20270117.txt | 中断理由サマリー（直近 6 時間 / 中断 6h） |
| test.patch | （説明なし） |
| test_target.py | （説明なし） |
| type_hint_validator.py | 型ヒント文字列の文法妥当性を検証するユーティリティ |
| validate_diff.py | 差分ファイルの構文妥当性検証スクリプト: self/docs/self_patch_20270117.diff を読み、パッチ後のコードが ast で構文正しいか検証する |
| improve-data.md | # 原因 |
| improve-code.md | CODE 作業の初回合格を上げるための改善メモ |
| improve-code.md | improve-code.md — CODE 作業の初回合格率（41% / 151 件）改善メモ |
| improve-git.md | # 原因 |
| improve-data.md | improve-data.md — DATA 作業の初回合格率（31% / 32 件）改善メモ |
| improve-git.md | GIT 作業の初回合格率改善（33%） |
| improve-data.md | improve-data.md |
| improve-research.md | RESEARCH 作業の初回合格が低い原因と次からの決まり |

先頭に説明の無いファイルが 14 件あります（役割が分からないもの）。
