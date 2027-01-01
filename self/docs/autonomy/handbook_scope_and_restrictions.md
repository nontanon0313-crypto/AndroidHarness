# 手順書の適用範囲・制限事項（handbook_scope_and_restrictions）

役割: 手順書（SELF_MODIFY_GUIDE・CHANGE_CHECKLIST 等）を適用する際に見るべき「禁止事項（RESTRICTIONS）」と「注意が必要なファイル群」をリスト形式で明文化したもの。不注意な修正を防ぐ門番として、修正着手前に必ずこの 1 枚を読む。

## RESTRICTIONS（禁止事項）

### 操作の禁止事項

1. **削除・リネーム禁止**: ファイルの削除、リネーム、ディレクトリの削除を伴う変更はすべて行わない。
2. **自動生成物の手編集禁止**: 自動生成・自動追記されるファイル（インデックス・ログ・スナップショット・集計結果）は手編集しない。
3. **`.git/` 配下への書き込み禁止**: 履歴・設定を壊すため、`.git/` 配下とワークスペース直下の `git` 実行ファイルには一切触れない。
4. **ハーネス管理フォルダへの書き込み禁止**: `.harness-probe/`, `.ai/`, `.harness-scratch/` などのハーネス管理フォルダは変更しない（scratch は確認の写し対象外）。
5. **行数制限の厳守**: 1 回の修正は変更行数 50 行以内（`self_patch_safety_rules.py` の MAX_CHANGED_LINES）、1 ファイル 400 行以内。既存行の削除は 0 行を維持する。
6. **リスト外パスへの修正禁止**: 触ってよい範囲は `self/docs/autonomy/self_modify_scope.md` の「触ってよいもの」に明記されたものだけ。明記されていなければ範囲外で止まる。
7. **安全の仕組み自体の改造禁止**: SAFETY_PATHS（問題集・評価・違和感の規則・CI・書き戻し・ExecutorVerifier などの安全・測る仕組み）は触らない。
8. **検証なしの完了宣言禁止**: 修正後に検証コマンド（該当テスト、または `python3 -c "import ..."`）を実行・合格確認するまで「完了」と言わない。
9. **秘密情報の読み書き禁止**: `.env` 系・トークン・キーファイルなどの認証情報は開かない・書かない・コピーしない。
10. **点検スキップ禁止**: `CHANGE_CHECKLIST.md` の 5 点（読んだ文件・今通的か・範囲内か・どこを触るか・直後にどう確かめるか）に理由なしの「未」を残したまま修正に入らない。

### 判断の禁止事項

11. **範囲外疑いの独断進行禁止**: 迷ったファイルを「多分大丈夫」と独自判断で進めない。危険側として止め、利用者に判断を仰ぐ（request_user_decision）。待っての再試行もしない。
12. **同一失敗の再実行禁止**: 同じコマンド・同じ修正を結果未確定のまま繰り返さない。ループ検知に掛かる前に自分で止める（詳細は `self/docs/autonomy/RETRY_POLICY.md`）。

## 注意が必要なファイル群（CARE LIST）

以下は「禁止」ではないが、触る前に必ず依存確認・バックアップ確認を行うファイル群。

| 区分 | ファイル・群 | 注意内容 |
|------|-------------|---------|
| 参照のみ（書かない） | `self/.harness-self.json`, `file_index.json`, `cross_candidates.json` | 自動生成のインデックス。手修正すると整合性が壊れる |
| 参照のみ（書かない） | `logs/`, `self/research_experiment.log`, `failure_log.txt`, `self/tests/debug_log.txt` | 実行ログ。自動追記物。手編集禁止 |
| 上書き厳禁 | `self/backups/`, `snapshots/` | 復元用スナップショット。上書きすると復元手段を失う |
| 触る前に読む | `self_patch_safety_rules.py`, `self/patch_safety_guard.py` | 安全性の規則の定義元。ALLOWED_SELF_DIRS・行数制限の根拠 |
| 触る前に読む | `self/docs/autonomy/self_modify_scope.md` | 許可パスの正（ ただし）。迷ったらここが基準 |
| 触ると波及が広い | `utils/` 配下の汎用ユーティリティ | 多くのスクリプトが依存。修正前に呼び出し元を grep で確認する |
| 触ると波及が広い | `self/loop_detector.py`, `failure_summarizer.py` など self 直下の .py | 他ツールから import される。`python3 -c "import ..."` と関連テストで確認 |
| 触らない（基盤） | ハーネス本体・実行環境の設定（app UID、scratch パス、パッケージ管理） | 環境そのものを壊す。いかなる場合も触らない |
| 注意（文字化け・エンコーディング） | 日本語ファイル名の .py / .md（例: `self/停止条件カウンタ.py`） | パスはクォートして扱う。grep は `self/docs/autonomy` などに path を絞る（backups の旧写しが混ざる） |

## 適用範囲（このリストが見るべき場面）

1. **修正着手前**: 必ず `CHANGE_CHECKLIST.md` の点検 3「範囲内か」と併せてこの RESTRICTIONS を確認する。
2. **手順書の適用中**: SELF_MODIFY_GUIDE・SUBMIT_FIX_PROCEDURE・RETRY_POLICY のいずれを適用していても、この禁止事項が優先する（手順書と矛盾したら Restrictions 側が勝つ）。
3. **迷ったとき**: 上のいずれかに該当・疑う場合は「触らない」側として止め、利用者に判断を仰ぐ。

## 記録

- 2027-01-02: 初版作成。禁止事項 12 項目と注意ファイル群（CARE LIST）をリスト形式で明文化。根拠は `self/docs/autonomy/self_modify_scope.md`・`self_patch_safety_rules.py`・`self/ 安全な修正対象一覧.md`。
