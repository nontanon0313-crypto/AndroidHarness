#!/usr/bin/env bash
# 役割: PR作成後に差分（diff）を標準出力またはファイルへ書き出し、人間がレビューしやすくするスクリプト
set -euo pipefail

PROG="diff_viewer.sh"

usage() {
  cat <<EOF
usage: $PROG [options] [git-diff-options]

PR 作成後の差分表示用ユーティリティ。
ベースブランチとの差分を標準出力またはファイルへ書き出す。

options:
  --help              このヘルプを表示して終了
  --repo DIR          対象のリポジトリ（既定: カレントディレクトリ）
  --base REF          比較基準のブランチ/コミット（既定: main、無ければ HEAD）
  --head REF          比較対象のブランチ/コミット（既定: カレントの HEAD）
  --output, -o FILE   差分を標準出力の代わりに FILE へ書き出す
  --stat              差分の統計（--stat）を表示
  --name-only         差分のファイル名一覧のみ表示
  --no-color          色分け無効（レビュー用ログ保存時に推奨）
  -q, --quiet         進捗メッセージを出さない
args:
  git-diff-options    上記以外の引数はそのまま git diff に渡される
                      例: diff_viewer.sh --base main -- output/*.py

動作例:
  bash $PROG --base main                 # main との差分を標準出力へ
  bash $PROG -o diffs/pr_review.diff     # 差分をファイルへ書き出し
  bash $PROG --stat --name-only          # 変更ファイルと統計だけ表示

EOF
}

# --- 引数パース ---
REPO_DIR="."
BASE_REF=""
HEAD_REF=""
OUTPUT_FILE=""
DIFF_OPTS=()
STAT=0
NAME_ONLY=0
NO_COLOR=0
QUIET=0

while [ $# -gt 0 ]; do
  case "$1" in
    --help)
      usage
      exit 0
      ;;
    --repo)
      REPO_DIR="$2"; shift 2
      ;;
    --base)
      BASE_REF="$2"; shift 2
      ;;
    --head)
      HEAD_REF="$2"; shift 2
      ;;
    --output|-o)
      OUTPUT_FILE="$2"; shift 2
      ;;
    --stat)
      STAT=1; shift
      ;;
    --name-only)
      NAME_ONLY=1; shift
      ;;
    --no-color)
      NO_COLOR=1; shift
      ;;
    -q|--quiet)
      QUIET=1; shift
      ;;
    --)
      shift
      while [ $# -gt 0 ]; do DIFF_OPTS+=("$1"); shift; done
      ;;
    -*)
      DIFF_OPTS+=("$1"); shift
      ;;
    *)
      DIFF_OPTS+=("$1"); shift
      ;;
  esac
done

log() { [ "$QUIET" -eq 1 ] || echo "[info] $*" >&2; }

# --- リポジトリ確認 ---
if ! cd "$REPO_DIR" 2>/dev/null; then
  echo "[error] ディレクトリに入れません: $REPO_DIR" >&2
  exit 1
fi
if ! git rev-parse --git-dir >/dev/null 2>&1; then
  echo "[error] git リポジトリではありません: $REPO_DIR" >&2
  exit 1
fi

# --- 基準リポジトリの決定 ---
# --base 未指定時は main があれば使い、無ければ最初のコミット（初期コミット）と比較する
if [ -z "$BASE_REF" ]; then
  if git rev-parse --verify --quiet main >/dev/null; then
    BASE_REF="main"
  elif git rev-parse --verify --quiet origin/main >/dev/null; then
    BASE_REF="origin/main"
  else
    BASE_REF="$(git rev-list --max-parents=0 HEAD | tail -n 1)"
    log "ベース指定なしのため初期コミット ($BASE_REF) と比較します"
  fi
elif ! git rev-parse --verify --quiet "$BASE_REF" >/dev/null; then
  echo "[error] ベース参照が見つかりません: $BASE_REF" >&2
  exit 1
fi

if [ -n "$HEAD_REF" ] && ! git rev-parse --verify --quiet "$HEAD_REF" >/dev/null; then
  echo "[error] ヘッド参照が見つかりません: $HEAD_REF" >&2
  exit 1
fi

# --- 差分生成 ---
DIFF_RANGE="$BASE_REF"
if [ -n "$HEAD_REF" ]; then
  DIFF_RANGE="$BASE_REF..$HEAD_REF"
fi

DIFF_ARGS=()
[ "$STAT" -eq 1 ] && DIFF_ARGS+=("--stat")
[ "$NAME_ONLY" -eq 1 ] && DIFF_ARGS+=("--name-only")
[ "$NO_COLOR" -eq 1 ] && DIFF_ARGS+=("--no-color")

TMP_DIFF="$(mktemp "${TMPDIR:-.}/diff_viewer.XXXXXX")"
trap 'rm -f "$TMP_DIFF"' EXIT

git diff ${DIFF_ARGS[@]+"${DIFF_ARGS[@]}"} "$DIFF_RANGE" -- ${DIFF_OPTS[@]+"${DIFF_OPTS[@]}"} > "$TMP_DIFF"

# 差分が空なら空である旨をメモする
if [ ! -s "$TMP_DIFF" ]; then
  {
    echo "# 差分なし: $BASE_REF と $HEAD_REF(=HEAD) の間に変更はありません"
    echo
  } > "$TMP_DIFF"
fi

# --- 出力先へ書き出し ---
if [ -n "$OUTPUT_FILE" ]; then
  OUT_DIR="$(dirname "$OUTPUT_FILE")"
  [ -d "$OUT_DIR" ] || mkdir -p "$OUT_DIR"
  {
    echo "# PR レビュー用差分"
    echo "# generated: $(date '+%Y-%m-%d %H:%M:%S')"
    echo "# base: $BASE_REF  head: ${HEAD_REF:-HEAD}"
    echo "# repo: $(pwd)"
    echo "#"
    cat "$TMP_DIFF"
  } > "$OUTPUT_FILE"
  log "差分を $OUTPUT_FILE に書き出しました（$(wc -c < "$OUTPUT_FILE") bytes）"
else
  cat "$TMP_DIFF"
fi

log "完了: base=$BASE_REF head=${HEAD_REF:-HEAD} stat=$STAT name_only=$NAME_ONLY"
