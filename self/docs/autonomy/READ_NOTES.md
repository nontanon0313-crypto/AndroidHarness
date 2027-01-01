# 読むメモ（READ_NOTES）

役割: 手順1「読む」の成果物。自分のソースや手順書を順に開いたときのメモを日付見出し付きで残す（既存のメモは上書きしない）。

## 2027-01-02（手順書初読・ドライラン）

手順書（SELF_MODIFY_GUIDE.md）だけを読んで「読む→直す→出す」の一巡をした時のメモ。
注意: 読み始め時（03:10 頃）と読み終わり時（03:22 頃）で手順書本体が別タスクにより変更されていた（手順3が「枝へ保存して PR を出す」版に差し替わった）。メモは現在の版に基づく。

### 読んだ順のメモ（パス / 役割 / 主な定義 / 危険な箇所）

1. `self/docs/autonomy/SELF_MODIFY_GUIDE.md` / 自己修正ループの正本手順書（読む→直す→出す） / 手順1〜3・検証タイミング・記録 / 危険箇所なし（ドキュメント）。参照切れあり（後述のつまずき）。
2. `self/docs/CODEMAP.md` / 自動生成のソース地図（861 ファイル・186956 行） / ファイル・行数・役割・主な宣言の表 / 丸ごと読めず、目的のファイルの行を引く用法にした（手順書には絞り方の記載なし）。
3. `self/docs/autonomy/CODE_LAYOUT.md` / ファイル分割・命名のきまり（1 ファイル 400 行・先頭に役割） / 決まり 1〜6・進め方 / なし。
4. `self/安全な修正対象一覧.md` / 安全・危険ファイルの区分 / 安全側 3 ルール・危険側 3 ルール / `self/docs/` 配下 .md は安全側（追記が基本）と明記。
5. `self/docs/autonomy/CHANGE_CHECKLIST.md` / 変更前 5 点の点検表 / 点検表・写し埋め使い方 / なし。「読んだ文件」は「読んだファイル」の誤記（手順書にも同じ誤記あり）。
6. `self/docs/autonomy/self_modify_scope.md` / 触ってよい範囲の記録 / 範囲・迷ったら / `.harness-probe/` は触らない対象。
7. `self/docs/autonomy/FAILURE_CAUSES.md` / 失敗原因の登録簿 / 見分け方・原因・対策・状態の表 / 「作るはずのファイルが無い」の行が今回の READ_NOTES 不在と関係あり。
8. `self/停止条件カウンタ.py` / 停止条件の発生回数を数える / _read_count・_save_count・record_stop_condition・get_count / ファイル書き込み（停止条件カウンタ記録.json）。git 履歴なし（未追跡）。
9. `self/中断理由分類.py` / 中断理由のキーワード分類 / RULES・classify・load_records・main / 結果 JSON への書き込み。git 履歴なし（未追跡）。同名の先頭空白付きファイル（`self/ 中断理由分類.py`）が並存。
10. `self/loop_detector.py` / 出力ループ検出 / normalize_line・detect_line_runs・detect_block_repeats・detect_loop・main / なし（読み取りのみ）。docstring の「THRESHOLD」は実体名 REPEAT_THRESHOLD と不一致。
11. `self/failure_summarizer.py` / 失敗ログの集計（冒頭のみ確認） / 失敗シグネチャでのグループ化 / self/logs/ 配下の読み取り。
12. `self/ 失敗記録の形式.md`（先頭空白付きが実体） / コマンド失敗時の 3 項目記録形式 / ひな形・運用ルール / 記録は `self/失敗記録/` 配下と書くがそのディレクトリは存在しない。
13. `self/failure_patterns.json` / 既知の失敗パターン / sample_typed.py の不整合 3 件（return_mismatch・annotation_mismatch・default_mismatch） / 今回読んだファイルには該当なし（sample_typed.py は「意図的な不一致を含む」サンプルのため修正対象外と判断）。
14. `self/docs/autonomy/fix_history.md` / 修正記録の正本 / 記録ルールの節・記録（時系列・新しい順） / 追記専用で安全。

### 変更履歴（手順1・3 の git 確認）

- `git log --oneline -5` はリポジトリ直下で動作（self/ はリポジトリ内サブディレクトリ）。
- 手順書・CHANGE_CHECKLIST・scope・fix_history は履歴あり（01/02 に集中して更新）。停止条件カウンタ.py・中断理由分類.py は未追跡で履歴なし → 手順の「git log で直近の変更を読む」は未追跡ファイルには効かない。
- 現在のブランチは `PR/self-fix-type-hint`（main ではない）。並行作業の枝が刺さった状態で手順書を読むことになった。

### 照合結果

- failure_patterns.json: 該当なし（上記 13）。
- 参照切れ・不整合（手順書初読で見つけたもの）:
  - 手順3 の失敗記録参照 `self/失敗記録の形式.md` は実在しない。実体は先頭空白付きの `self/ 失敗記録の形式.md`。
  - 手順2「直した後の確認」の `python3 .harness-probe/self_diff.py` は存在しない（.harness-probe/ には self_unpack.py 等のみ）。
  - 手順3 の `python3 scripts/render_pr_body.py` はワークスペース直下の scripts/ にあり、self/ 基準では動かない（基準ディレクトリの記載なし）。
  - `self/失敗記録/` ディレクトリは失敗記録の形式.md が参照するのに存在しない。
