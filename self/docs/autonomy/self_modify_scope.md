# 触ってよい範囲の記録

役割: 自分で直してよいもの・絶対に触らないもの・迷ったときの扱いを 1 か所にまとめた記録。
根拠: `self/ 安全な修正対象一覧.md` と `self_patch_safety_rules.py`（ALLOWED_SELF_DIRS・変更 50 行以内・削除 0 行）。

## 範囲

### 触ってよいもの（自分で直してよい）

下記の許可パス配下の .py と、docs 配下の .md に限る。
- `self/` 配下の .py（loop_detector.py、failure_summarizer.py、patch_safety_guard.py など）
- `self/tools/`, `self/monitoring/`, `self/scripts/`, `self/sim/`, `self/proto/`, `self/tests/`, `self/test/` 配下の .py
- `self_tools/` 配下の .py
- `tests/` 配下の .py（テストコード）
- `utils/` 配下の .py（汎用ユーティリティ）
- `self/docs/` 配下の .md（設計・調査メモ。追記が基本で安全。この記録もここに入る）

触ってよい変更の共通ルール:
1. 変更は追加中心。既存行の削除は 0 行を維持する。
2. 1 回の修正は変更行数 50 行以内（`self_patch_safety_rules.py` の MAX_CHANGED_LINES）。
3. 修正後は該当テスト、または `python3 -c "import ..."` で構文確認する。
4. 触ってよい範囲は上のリストに明記されたものだけ。リストに無いパスは範囲外。

### 絶対に触らないもの

- `.git/` 配下全部（履歴・設定を壊す）と、ワークスペース直下の `git` 実行ファイル
- `.harness-probe/`, `.ai/` などのハーネス管理フォルダ
- `self/.harness-self.json`, `file_index.json`, `cross_candidates.json` などのハーネス/インデックス管理ファイル（自動生成物を手修正すると整合性が壊れる）
- `self/backups/` 配下（復元用スナップショット。上書きすると復元手段を失う）
- `logs/`, `self/research_experiment.log`, `failure_log.txt`, `self/tests/debug_log.txt` などの実行ログ（自動追記物。手編集禁止）
- `snapshots/` 配下（状態のスナップショット）
- ハーネス本体・実行環境の設定（app UID、scratch パス、パッケージ管理などの基盤ファイル）
- 秘密情報・認証情報を含むファイル（`.env` 系、トークン、キーファイル）
- SAFETY_PATHS（安全の仕組み・測る仕組み：問題集・評価・違和感の規則・CI・書き戻し、ExecutorVerifier）

触らない側の共通ルール:
1. 自動生成・自動追記のファイルは手編集しない。
2. 削除・リネーム・ファイル削除を伴う変更はすべて行わない。
3. `.harness-scratch` は確認の写し対象外（写さない）。

## 迷ったら（範囲に書かれていない場合の扱い）

1. まず「触ってよいもの」のリストに明記されているかを確認する。明記されていなければ範囲外。
2. 範囲に迷うファイルは「危険」側として扱い、変更を止める。
3. 止めたうえで、利用者に判断を仰ぐ（request_user_decision）。待って再試行はしない。
4. 迷ったことをこの記録の末尾（## 記録）に 1 行追記し、次のために残す。

## 記録

- 2027-01-02: 初版作成。`self/ 安全な修正対象一覧.md` と `self_patch_safety_rules.py` に基づく。
