#!/usr/bin/env bash
# create_snapshot.sh - コード修正前のファイル状態を snapshots/ に保存し、失敗時に元へ戻せるようにする
set -euo pipefail

# 役割: 修正前の作業ツリー全体をタイムスタンプ付きディレクトリへコピー（tar）し、
#       修正失敗時に --restore で元の状態へ戻せるようにする。

WORKSPACE="$(cd "$(dirname "$0")" && pwd)"
SNAP_DIR="$WORKSPACE/snapshots"
STAMP="$(date +%Y%m%d_%H%M%S)"
TARGET="$SNAP_DIR/snapshot_$STAMP.tar"

# 写さないもの: .git, 一時/作業用ディレクトリ、スナップショット本体（再帰防止）
EXCLUDES=(
  --exclude='./.git'
  --exclude='./.harness-scratch'
  --exclude='./.harness-probe'
  --exclude='./.sandbox-work'
  --exclude='./snapshots'
  --exclude='./node_modules'
  --exclude='./__pycache__'
  --exclude='*/__pycache__'
)

usage() {
  cat <<'EOF'
使い方:
  bash create_snapshot.sh              # 現在の状態のスナップショットを作成
  bash create_snapshot.sh --list       # 保存済みスナップショット一覧
  bash create_snapshot.sh --restore <パス>  # 指定スナップショットを作業ツリーへ戻す
EOF
}

cmd_list() {
  if [ -d "$SNAP_DIR" ] && ls "$SNAP_DIR"/snapshot_*.tar >/dev/null 2>&1; then
    ls -lh "$SNAP_DIR"/snapshot_*.tar
  else
    echo "（スナップショットはありません）"
  fi
}

cmd_restore() {
  local src="${1:?--restore にはスナップショットのパスを指定してください}"
  if [ ! -f "$src" ]; then
    echo "restore_failed: $src が見つかりません" >&2
    exit 1
  fi
  # 展開先を確認してから現在の work/ 相当を退避して戻す
  local backup="$SNAP_DIR/pre_restore_backup_$STAMP.tar"
  ( cd "$WORKSPACE" && tar "${EXCLUDES[@]}" -cf "$backup" . ) 2>/dev/null || true
  tar -xf "$src" -C "$WORKSPACE"
  echo "restored_from: $src"
  echo "（復元前の状態は $backup に退避しました）"
}

case "${1:-}" in
  --help|-h) usage; exit 0 ;;
  --list) cmd_list; exit 0 ;;
  --restore) cmd_restore "${2:-}"; exit 0 ;;
  "") ;;
  *) usage; exit 1 ;;
esac

mkdir -p "$SNAP_DIR"

# スナップショット本体を作成（相対パスで保存し、展開側の位置に依存しない）
( cd "$WORKSPACE" && tar "${EXCLUDES[@]}" -cf "$TARGET" . )

# 検証: 作成したアーカイブを読み戻してファイル数を数える
COUNT="$(tar -tf "$TARGET" | grep -vc '/$' || true)"
if [ ! -s "$TARGET" ] || [ "${COUNT:-0}" -eq 0 ]; then
  echo "snapshot_failed: アーカイブが空です" >&2
  exit 1
fi

# 一覧用のインデックス行も残す（後から検索しやすくする）
echo "$STAMP $(du -h "$TARGET" | cut -f1) files=$COUNT" >> "$SNAP_DIR/index.log"

echo "snapshot_path: $TARGET"
echo "snapshot_files: $COUNT"
echo "snapshot_created"
