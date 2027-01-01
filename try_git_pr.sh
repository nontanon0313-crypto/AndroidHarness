#!/usr/bin/env bash
# 役割: 自動PR作成用のGit操作手順（ブランチ作成→ダミー変更→コミット→push）を試作するスクリプト
set -euo pipefail

# --- 設定 ---
REPO_DIR="${1:-.}"
BRANCH="try-git-pr-$(date +%Y%m%d-%H%M%S)"
COMMIT_MSG="chore: automatic PR workflow trial"

cd "$REPO_DIR"

# 既存リポジトリか確認（でなければ初期化）
if [ ! -d .git ]; then
  echo "[info] .git が無いので git init します"
  git init
  git config user.email "harness@example.com"
  git config user.name "AndroidHarness"
  git commit --allow-empty -m "init" >/dev/null
fi

# --- 手順1: 新しいブランチを作成 ---
echo "[step1] ブランチ $BRANCH を作成"
git checkout -b "$BRANCH"

# --- 手順2: ダミーの変更を加える ---
echo "[step2] ダミーの変更ファイルを追加"
echo "dummy change for PR workflow trial" > pr_trial_dummy.txt
git add pr_trial_dummy.txt

# --- 手順3: コミット ---
echo "[step3] コミット"
git commit -m "$COMMIT_MSG"

# --- 手順4: push（自動PR作成の起点） ---
# 注: この隔離ワークスペースにはネットワークが無いため、
#     実際の push はハーネスの isolated_git_push ツールで行う。
#     ここでは push 手順のコマンドを表示し、(--dry-run ではなく) 実行例として記録する。
echo "[step4] push 手順（実環境では次を実行、または isolated_git_push ツール経由）:"
echo "  git push -u origin $BRANCH"
echo "  gh pr create --title \"Auto PR trial\" --body \"Automated PR workflow test\" --base main"

# 手動実行時の参考: 以降は以下で自動PR作成まで進む
#   git push -u origin "$BRANCH" && gh pr create --fill

echo "[done] 試作完了: ブランチ $BRANCH にコミット済み"
