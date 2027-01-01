#!/usr/bin/env bash
# 役割: 統合ヘルスチェック（ファイル存在確認＋Python文法検証）を自動実行し、成功時に「OK」を出力するラッパースクリプト。
#
# 使い方:
#   bash run_health_check.sh        # 通常実行（定期実行・トリガー実行の両用）
# 成功時: 終了コード 0、標準出力の最終行に「OK」
# 失敗時: 終了コード 非 0、原因を標準出力に出力
set -u

# スクリプトの場所を基準にリポジトリルートを決定（どの cwd から実行しても動作するようにする）
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR" || exit 1

INTEGRATED_CHECK="$SCRIPT_DIR/self/health_check.py"

# 1) 統合ヘルスチェック（self/health_check.py）が存在して実行できる場合: その出力をそのまま採用
if [ -f "$INTEGRATED_CHECK" ] && command -v python3 >/dev/null 2>&1; then
    OUTPUT="$(python3 "$INTEGRATED_CHECK" 2>&1)"
    STATUS=$?
    printf '%s\n' "$OUTPUT"
    if [ "$STATUS" -eq 0 ] && printf '%s' "$OUTPUT" | grep -q '^OK$'; then
        exit 0
    fi
    echo "NG: integrated health check failed (exit=$STATUS)"
    exit 1
fi

# 2) フォールバック: 統合チェックが無い・python3 が無い場合の最低限の基本チェック
FAILED=0

# 2a) 必須ディレクトリの存在確認
for DIR in self scripts; do
    if [ -d "$DIR" ]; then
        echo "dir $DIR: OK"
    else
        echo "NG: missing directory $DIR"
        FAILED=1
    fi
done

# 2b) 基本ツールの存在確認
for TOOL in bash python3; do
    if command -v "$TOOL" >/dev/null 2>&1; then
        echo "tool $TOOL: OK"
    else
        echo "NG: missing tool $TOOL"
        FAILED=1
    fi
done

if [ "$FAILED" -eq 0 ]; then
    echo "OK"
    exit 0
fi
exit 1
