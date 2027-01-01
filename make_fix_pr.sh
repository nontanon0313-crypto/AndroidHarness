#!/usr/bin/env bash
# 役割: 修正作業用のブランチ作成 → 変更の add → commit → ai/ ブランチへの push を一括実行する実験用ヘルパースクリプト。

set -euo pipefail

# --- 既定値（環境変数や引数で上書き可能） ---
BRANCH_PREFIX="${BRANCH_PREFIX:-ai/}"
BRANCH_NAME=""
COMMIT_MSG=""
STAGE_ALL=0
DRY_RUN=0
REMOTE="${REMOTE:-origin}"
BASE_REF=""          # 空なら現在の HEAD から分岐
ALLOW_EMPTY=0

usage() {
  cat <<'EOF'
使い方: ./make_fix_pr.sh [オプション]
  -b, --branch NAME    作成するブランチ名（prefix を含まない場合は ai/ が付く）
  -m, --message MSG    コミットメッセージ
  -a, --all            ワーキングツリーの変更をすべて add する
  -f, --files ...      add するファイルを列挙（-a と排他、末尾以外で指定）
      --base REF       分岐元のコミット/ブランチ（既定: 現在の HEAD）
      --prefix P       ブランチ接頭辞（既定: ai/）
      --remote NAME    push 先リモート（既定: origin）
      --empty          変更がない場合も続行（空コミット可）
  -n, --dry-run        実行せずに行う内容を表示するだけ
  -h, --help           このヘルプを表示

例:
  ./make_fix_pr.sh -b fix-login -m "ログイン不具合の修正" -a
  ./make_fix_pr.sh -b fix-login -m "修正" -f src/a.py src/b.py --dry-run
EOF
}

err() { printf 'エラー: %s\n' "$*" >&2; exit 1; }
info() { printf '[make_fix_pr] %s\n' "$*"; }
run() {
  # dry-run 時は表示のみ、そうでなければ実行
  if [[ "$DRY_RUN" -eq 1 ]]; then
    printf '  (dry-run) %s\n' "$*"
  else
    "$@"
  fi
}

# --- 引数解析 ---
FILES=()
while [[ $# -gt 0 ]]; do
  case "$1" in
    -b|--branch)  [[ $# -ge 2 ]] || err "$1 には値が必要です"; BRANCH_NAME="$2"; shift 2 ;;
    -m|--message) [[ $# -ge 2 ]] || err "$1 には値が必要です"; COMMIT_MSG="$2"; shift 2 ;;
    -a|--all)     STAGE_ALL=1; shift ;;
    -f|--files)   shift
                  while [[ $# -gt 0 && "$1" != -* ]]; do FILES+=("$1"); shift; done ;;
    --base)       [[ $# -ge 2 ]] || err "--base には値が必要です"; BASE_REF="$2"; shift 2 ;;
    --prefix)     [[ $# -ge 2 ]] || err "--prefix には値が必要です"; BRANCH_PREFIX="$2"; shift 2 ;;
    --remote)     [[ $# -ge 2 ]] || err "--remote には値が必要です"; REMOTE="$2"; shift 2 ;;
    --empty)      ALLOW_EMPTY=1; shift ;;
    -n|--dry-run) DRY_RUN=1; shift ;;
    -h|--help)    usage; exit 0 ;;
    *) err "不明な引数: $1（--help で使い方を表示）" ;;
  esac
done

# --- 事前チェック ---
git rev-parse --is-inside-work-tree >/dev/null 2>&1 || err "git リポジトリの内で実行してください"

# ブランチ名の決定（prefix を含まなければ付与、空ならタイムスタンプで自動生成）
if [[ -z "$BRANCH_NAME" ]]; then
  BRANCH_NAME="fix-$(date +%Y%m%d-%H%M%S)"
  info "ブランチ名が未指定のため自動生成: ${BRANCH_PREFIX}${BRANCH_NAME}"
fi
case "$BRANCH_NAME" in
  "${BRANCH_PREFIX}"*) FULL_BRANCH="$BRANCH_NAME" ;;
  *) FULL_BRANCH="${BRANCH_PREFIX}${BRANCH_NAME}" ;;
esac

if [[ -z "$COMMIT_MSG" ]]; then
  COMMIT_MSG="修正: ${FULL_BRANCH}"
  info "コミットメッセージが未指定のため自動生成: ${COMMIT_MSG}"
fi

if [[ "$STAGE_ALL" -eq 1 && ${#FILES[@]} -gt 0 ]]; then
  err "--all と -f は同時に使えません"
fi

# staged 以外の未コミット変更があるか確認（--empty 指定時はスキップ）
if [[ "$ALLOW_EMPTY" -eq 0 ]]; then
  if [[ -z "$(git status --porcelain)" ]]; then
    err "コミットable な変更がありません（--empty で続行可能）"
  fi
fi

# --- 手順表示 ---
info "以下の手順を実行します${DRY_RUN:+（dry-run）}"
info "  1. ブランチ作成: ${FULL_BRANCH}${BASE_REF:+（基点: ${BASE_REF}）}"
info "  2. 変更を add"
info "  3. コミット: ${COMMIT_MSG}"
info "  4. push: ${REMOTE}/${FULL_BRANCH}"

# --- 実行 ---
current_branch="$(git rev-parse --abbrev-ref HEAD)"
start_point="${BASE_REF:-HEAD}"

info "ステップ 1/4: ブランチ ${FULL_BRANCH} を ${start_point} から作成"
run git checkout -b "$FULL_BRANCH" "$start_point"

info "ステップ 2/4: 変更を add"
if [[ "$STAGE_ALL" -eq 1 ]]; then
  run git add -A
elif [[ ${#FILES[@]} -gt 0 ]]; then
  run git add -- "${FILES[@]}"
else
  info "  add 対象の指定なし（staged をそのまま使う）"
fi

info "ステップ 3/4: コミット"
if [[ "$ALLOW_EMPTY" -eq 1 ]]; then
  run git commit -m "$COMMIT_MSG" --allow-empty
else
  run git commit -m "$COMMIT_MSG"
fi

info "ステップ 4/4: push（${REMOTE}/${FULL_BRANCH}）"
if [[ "$DRY_RUN" -eq 1 ]]; then
  printf '  (dry-run) git push -u %s %s\n' "$REMOTE" "$FULL_BRANCH"
else
  info "リモート ${REMOTE} への push を実行します"
  git push -u "$REMOTE" "$FULL_BRANCH"
fi

info "完了: ${FULL_BRANCH} にコミットし ${REMOTE} へ push しました"
if [[ "$DRY_RUN" -eq 0 ]]; then
  info "PR の作成はリモートのページ（compare ${current_branch}...${FULL_BRANCH}）から行ってください"
fi
