役割: self/ の修正を適用する手順と、失敗時のロールバック手順のまとめ

# 修正手順・ロールバック手順

## はじめに

本ドキュメントは、自己修正エージェントが `self/` 配下（コード・ドキュメント）を修正する際の標準手順を定めます。
修正後の検証結果に応じて、正常完了時と失敗時の両方のフローを網羅しています。

---

## 1. 修正適用手順（ブランチ作成からPR送信まで）

### 前提確認

以下のドキュメントを確認してから作業を開始してください：

- `self/docs/autonomy/self_modify_scope.md`：触ってよい範囲
- `self/docs/autonomy/CHANGE_CHECKLIST.md`：5点の点検表
- `self/docs/autonomy/FAILURE_CAUSES.md`：過去の失敗パターン
- `self/docs/autonomy/BRANCH_COMMIT_RULES.md`：枝名・コミットメッセージのルール
- `self/docs/autonomy/fix_history.md`：修正履歴

### 手順

#### Step 1: 事前準備（読む）

```bash
# 1. 変更前の状態を確認
git status --short
git diff --stat

# 2. Before 検証を実行（修正前の成否を記録）
python3 self/scripts/check_procedure_consistency.py
# または該当するテスト
python3 -m pytest tests/ -v  # 例
```

#### Step 2: 修正枝の作成

```bash
# 1. 作業用ブランチを作成
# 枝名は `ai/<内容を表す短い名詞句>` の形式（小文字・ハイフンのみ）
git checkout -b ai/fix-<内容>

# 2. 変更を適用（修正箇所は50行以内・削除0行）
# 例: Pythonコードの修正
sed -i 's/修正前/修正後/' self/target_file.py
```

#### Step 3: 修正の検証

```bash
# 1. 構文チェック
python3 -c "import self.target_file"

# 2. 変更箇所の確認
git diff

# 3. テスト実行
python3 self/scripts/check_procedure_consistency.py
# または該当テスト
python3 -m pytest tests/test_*.py
```

#### Step 4: コミット

```bash
# 1. 変更をステージング
git add <変更ファイル>

# 2. コミット（50字以内・過去形・理由・検証を本文3行以内）
git commit -m "<対象>: <変更内容1行>" -m "- 理由: <背景>" -m "- 検証: <コマンド> → 合格"
```

#### Step 5: PR 作成（隔離版）

```bash
# 1. PR作成スクリプト実行（harness側でネットワーク処理を行う）
# 注: このワークスペースにはネットワークがないため、isolated_git_push を使用
# 実際のPR作成は利用者側で行うか、harnessのツールを通じて行う
```

---

## 2. ロールバック手順（修正失敗時の取り消し方）

### ケース1: 修正直前の状態に戻したい場合（soft reset）

```bash
# 1. 直前のコミットを取り消してワークツリーをリセット
git reset --soft HEAD~1

# 2. 変更を確認
git status --short
```

### ケース2: 直前のコミットを取り消して変更も取り除く場合（hard reset）

```bash
# ⚠危険：作業内容が失われるので注意
# 1. 直前のコミットを取り消す
git reset --hard HEAD~1

# 2. ワークツリーが元の状態に戻ったことを確認
git status --short
```

### ケース3: 特定のコミットまで戻す場合

```bash
# 1. 指定したコミットハッシュまでReset
git reset --hard <コミットハッシュ>

# 例:
git reset --hard 78b36c4
```

### ケース4: プルリクエスト関連

```bash
# 1. リモートのブランチを削除（PR用ブランチの場合）
git push origin --delete ai/fix-xxx

# 2. ローカルブランチを削除
git branch -D ai/fix-xxx

# 3. 元のブランチに戻る
git checkout main  # または元のブランチ名
```

### ケース5: マージ済みの変更を取り消す場合（revert）

```bash
# 1. 指定したコミットの逆コミットを作成
git revert <コミットハッシュ>

# 2. 新しいコミットとして元に戻す
git push origin main
```

---

## 3. 失敗時のチェックポイント

### 3.1 一時ファイルの確認

```bash
# パッチ適用失敗の残留ファイルを確認
python3 self/rollback_check.py --strict

# 手動確認
find . -name "*.orig" -o -name "*.rej" -o -name "*.bak"
```

### 3.2 Git状態の確認

```bash
# マージコンフリクトの有無
git status --short

# 変更ファイル数の確認
git diff --name-only | wc -l

# 総行数の確認
git diff --stat
```

### 3.3 ロールバック後の再検証

```bash
# 1. 構文確認
python3 -c "import self.target_file"

# 2. テスト実行
python3 self/scripts/check_procedure_consistency.py

# 3. 修正履歴に記録
# fix_history.md に「ロールバック」レコードを追記
```

---

## 4. 変更記録の残し方

### 修正完了時

`self/docs/autonomy/fix_history.md` に次の形式で記録してください：

```markdown
## [YYYY-MM-DD HH:MM] fix <短いタイトル>

- **対象**: <変更ファイル>
- **理由**: <なぜ直したか>
- **変更内容**: <何をどう変えたか>
- **検証**: <実行したコマンド> → <結果>
- **影響範囲**: <他への波及, またはなし>
- **記録者**: <作業者・タスク名>
- **状態**: 検証済み | 未検証 | rolled back
```

### ロールバック時

```markdown
## [YYYY-MM-DD HH:MM] revert <修正タイトル>

- **対象**: <変更ファイル>
- **理由**: <なぜロールバックしたか>
- **変更内容**: <ロールバックの方法>
- **検証**: <再検証の結果>
- **影響範囲**: なし
- **記録者**: <作業者・タスク名>
- **状態**: rolled back
- **関連**: <元の修正記録の日付>
```

---

## 5. 要点まとめ

| フェーズ | 主なコマンド | 目的 |
|---------|-------------|------|
| 準備 | `git status`, `git diff` | 現状把握 |
| 枝作成 | `git checkout -b ai/xxx` | 作業用ブランチ |
| コミット | `git add`, `git commit` | 変更保存 |
| ロールバック | `git reset --hard HEAD~1` | 元に戻す |
| 取り消し | `git revert` | マージ取り消し |

---

## 6. 注意事項

1. **削除は禁じます**（削除行0行を維持）
2. **行数制限**：1修正50行以内、1ファイル400行以内
3. **ネットワーク不可**：PR pushは `isolated_git_push` ツールを使用
4. **検証必須**：修正後は必ずテスト実行してください
