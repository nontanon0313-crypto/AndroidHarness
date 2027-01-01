<!-- 役割: self/ 写しの中で変更してはいけないファイル・操作のリストと安全な変更範囲をまとめた安全性チェックリスト。 -->
# 変更の安全性チェックリスト（self/ 写し）

目的: self/ 写しの中で変更してはいけないファイルや操作を 1 ファイルにまとめ、変更してよい範囲を明確にする。
根拠: self/安全な修正対象一覧.md、self/.harness-self.json（ハーネス写しの扱い）、self/patch_safety_guard.py（危険操作の検出ルール）。

## 変更禁止ファイル・パス（触らない）

- [ ] `.git/` 配下（履歴・設定。この写しには存在しないが、root 側にあっても触らない）
- [ ] `self/.harness-self.json`（ハーネスが管理する写しの管理情報。手編集禁止）
- [ ] `file_index.json`, `cross_candidates.json`, `failure_patterns.json`, `中断理由分類結果.json`, `self/reports/*.json`, `self/scripts/anomaly_history.json` などハーネス/インデックス/自動生成JSON
- [ ] `self/backups/` 配下（復元用スナップショット。上書きすると復元手段を失う）
- [ ] `self/research_experiment.log`, `logs/`, `failure_log.txt`, `tests/debug_log.txt` などの実行ログ（自動追記物。手編集禁止）
- [ ] `snapshots/` 配下（状態スナップショット。作らない・上書かない）
- [ ] `.env`, `*.pem`, `*.key`, token/secret/credentials を含むファイル（秘密情報）
- [ ] `self` と root ワークスペース外のファイル（`.harness-scratch/` 以外の絶対パスへの書き込み）

## 変更禁止操作（やらない）

- [ ] 削除系: `rm -rf`, `rm -r`, `shutil.rmtree`, `find ... -delete`, `git rm -r`（まとめ消し）
- [ ] 権限・所有権系: `chmod`/`chown`/`setfacl`/`setenforce`、`sudoers`/`/etc/passwd`/`/etc/shadow` などシステム認証ファイルの変更
- [ ] 外部通信系: `curl`/`wget`/`nc`/`ssh`/`scp`/`rsync`/`ftp`、HTTP 送信・POST/upload のパターン（外部送信）
- [ ] 脱走系: `../../` など親ディレクトリ脱走、`/system`/`/vendor`/`/data/data/<他アプリ>`/`/proc`/`/sys` への書き込み
- [ ] 大量ファイルのリネーム/移動を伴う変更（追加中心を保つ）
- [ ] 自動生成・自動追記ファイルへの手編集（上記JSON/ログ/インデックス/バックアップ）
- [ ] `.harness-self.json` をまたぐ「直してよい範囲（include）外」への変更。写しは直す提案として出す前提

## 安全な変更範囲（この中なら直してよい）

- [ ] `self/` 配下の .py / .md / .txt / .json（許可ディレクトリ配下のソースとドキュメント）
- [ ] `self/docs/` 配下の .md（設計・調査メモ。追記中心）
- [ ] `self/tools/`, `self/monitoring/`, `self/scripts/`, `self/sim/`, `self/proto/`, `self/tests/`, `self/test/`, `self/utils/` 配下のファイル
- [ ] 1 回の修正は変更行数 50 行以内、削除行数 0 行（既存行は残す）
- [ ] 修正後は syntax 確認（`python3 -c "import ..."` または該当テスト）

## 迷ったとき

- [ ] 判断がつかないファイル・操作は「危険」側として扱い、利用者に判断を仰ぐ
- [ ] `self/patch_safety_guard.py` が危険と判定した変更は絶対に適用しない

## 確認項目（このリストを作る/使う際に必ず確かめる）

- [ ] 変更予定のファイルが上の「変更禁止」リストに載っていないことを確認する
- [ ] 変更内容が変更行数 50 行以内・削除 0 行で安全範囲（許可ディレクトリ配下）に収まることを確認する
