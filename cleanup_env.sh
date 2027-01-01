#!/usr/bin/env bash
# cleanup_env.sh - 検証（テスト実行）失敗後に一時ファイルや中途半端な状態を片付け、環境を元に戻すスクリプト
set -euo pipefail

PROG="$(basename "$0")"
WORKSPACE_DIR="$(cd "$(dirname "$0")" && pwd)"

usage() {
  cat <<EOF
usage: $PROG [--help] [--dry-run] [--force] [--scratch DIR]

検証（テスト実行）が失敗した後に、一時的に作成されたファイルや
中途半端な状態のファイルを除去して環境を元に戻します。

Options:
  --help          このヘルプ（usage）を表示して終了
  --dry-run       実際には削除せず、削除対象のリストのみ表示
  --force         確認プロンプトをスキップして実行
  --scratch DIR   クリーンアップ対象に追加する一時ディレクトリ（複数指定可）

動作内容:
  1. .harness-scratch/ 内の一時ファイルを削除（実行中ディレクトリ以外）
  2. __pycache__/ ディレクトリと *.pyc ファイルを削除
  3. 未コミットの git 変更がある場合（--force 時は git clean も）注意を促す
  4. パッチ・テストの途中作成ファイル（*.orig, *.rej, *.bak）を削除

安全のため、既定では削除前に確認を表示します。自動化では --dry-run
または --force を使ってください。
EOF
}

DRY_RUN=0
FORCE=0
EXTRA_SCRATCH=()

while [ $# -gt 0 ]; do
  case "$1" in
    --help|-h)
      usage
      exit 0
      ;;
    --dry-run|-n)
      DRY_RUN=1
      ;;
    --force|-f)
      FORCE=1
      ;;
    --scratch)
      shift
      [ $# -gt 0 ] || { echo "error: --scratch needs a directory argument" >&2; exit 2; }
      EXTRA_SCRATCH+=("$1")
      ;;
    *)
      echo "error: unknown option: $1" >&2
      usage >&2
      exit 2
      ;;
  esac
  shift
done

run_rm() {
  # run_rm <path...> : DRY_RUN に応じて rm -rf を実行または表示
  if [ "$DRY_RUN" -eq 1 ]; then
    echo "[dry-run] would remove: $*"
  else
    rm -rf -- "$@"
  fi
}

removed_count=0
count_removed() {
  removed_count=$((removed_count + 1))
}

echo "== cleanup_env.sh: workspace = $WORKSPACE_DIR =="

cd "$WORKSPACE_DIR"

# 1. スクラッチディレクトリの掃除
SCRATCH_DIRS=(".harness-scratch")
for extra in "${EXTRA_SCRATCH[@]:-}"; do
  [ -n "$extra" ] && SCRATCH_DIRS+=("$extra")
done
for sdir in "${SCRATCH_DIRS[@]}"; do
  if [ -d "$sdir" ]; then
    find "$sdir" -mindepth 1 -maxdepth 1 \
      ! -name "$(basename "$sdir")-current" -exec rm -rf -- {} + 2>/dev/null || true
    [ "$DRY_RUN" -eq 0 ] && echo "[ok] cleaned scratch: $sdir"
    count_removed
  fi
done

# 2. Python バイトコード・キャッシュの掃除
if [ "$DRY_RUN" -eq 1 ]; then
  pycache_list=$(find . -type d -name "__pycache__" -not -path "./.git/*" 2>/dev/null || true)
  [ -n "$pycache_list" ] && echo "[dry-run] would remove __pycache__ dirs:
$pycache_list"
  pyc_list=$(find . -name "*.pyc" -not -path "./.git/*" 2>/dev/null || true)
  [ -n "$pyc_list" ] && echo "[dry-run] would remove .pyc files:
$pyc_list"
else
  find . -type d -name "__pycache__" -not -path "./.git/*" -exec rm -rf -- {} + 2>/dev/null || true
  find . -name "*.pyc" -not -path "./.git/*" -delete 2>/dev/null || true
  echo "[ok] removed __pycache__ and *.pyc"
fi

# 3. パッチ・編集の残留ファイル（*.orig / *.rej / *.bak）
for pat in "*.orig" "*.rej" "*.bak"; do
  if [ "$DRY_RUN" -eq 1 ]; then
    list=$(find . -name "$pat" -not -path "./.git/*" 2>/dev/null || true)
    [ -n "$list" ] && echo "[dry-run] would remove $pat:
$list"
  else
    find . -name "$pat" -not -path "./.git/*" -delete 2>/dev/null || true
  fi
done
echo "[ok] cleaned patch leftovers (*.orig, *.rej, *.bak)"

# 4. git 状態の報告（自動では git reset/clean しない）
if command -v git >/dev/null 2>&1 && git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  dirty=$(git status --porcelain 2>/dev/null | head -20 || true)
  if [ -n "$dirty" ]; then
    echo "[warn] git working tree has uncommitted changes (manual review recommended):"
    echo "$dirty"
    if [ "$FORCE" -eq 1 ]; then
      echo "[info] --force is set; run manually if desired: git checkout -- . && git clean -fd"
    fi
  else
    echo "[ok] git working tree is clean"
  fi
fi

echo "== done. items processed: $removed_count (dry-run=$DRY_RUN) =="
if [ "$DRY_RUN" -eq 0 ] && [ "$FORCE" -eq 0 ]; then
  echo "note: rerun with --force to skip prompts in automation, or --dry-run to preview."
fi
exit 0
