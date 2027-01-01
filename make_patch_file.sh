#!/usr/bin/env bash
# 役割: 差分ファイルを self/patches/ 以下へ yyyymmdd_HHMMSS.diff 形式（または任意の名前）で書き出す。
set -euo pipefail

# このスクリプトの位置基準で保存先を決定する（実行ディレクトリに依存しない）。
SCRIPT_PATH="${BASH_SOURCE[0]}"
SCRIPT_DIR="$(cd "$(dirname "$SCRIPT_PATH")" && pwd)"
PATCH_DIR="$SCRIPT_DIR/self/patches"
mkdir -p "$PATCH_DIR"

# 第1引数 = 任意のファイル名（省略時はタイムスタンプ yyyymmdd_HHMMSS）。
# 非対話の標準入力には差分本文をパイプで渡せる（空ならプレースホルダを書き出す）。
CUSTOM_NAME="${1:-}"

if [ -n "$CUSTOM_NAME" ]; then
  # 名前をサニタイズ: 空白や危険な文字はアンダースコアに置換する。
  SAFE_NAME="$(printf '%s' "$CUSTOM_NAME" | sed 's/[^A-Za-z0-9._-]/_/g')"
  OUT_NAME="${SAFE_NAME}.diff"
else
  OUT_NAME="$(date +%Y%m%d_%H%M%S).diff"
fi

OUT_FILE="$PATCH_DIR/$OUT_NAME"

# 本文の決定: TTY でなく stdin にデータがあればそれを差分として保存する。
BODY=""
if [ ! -t 0 ]; then
  BODY="$(cat 2>/dev/null || true)"
fi

if [ -n "$BODY" ]; then
  printf '%s\n' "$BODY" > "$OUT_FILE"
else
  DESC="${CUSTOM_NAME:-auto}"
  {
    printf '# make_patch_file placeholder diff: %s\n' "$DESC"
    printf '# generated: %s\n' "$(date '+%Y-%m-%d %H:%M:%S')"
    printf -- '--- a/self/patches/%s\n' "$OUT_NAME"
    printf -- '+++ b/self/patches/%s\n' "$OUT_NAME"
    printf '@@ -0,0 +1 @@\n'
    printf '+%s\n' "$DESC"
  } > "$OUT_FILE"
fi

# 検証・ログ用の相対パスを表示する。
echo "self/patches/$OUT_NAME"
