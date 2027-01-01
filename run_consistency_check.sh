#!/usr/bin/env bash
# run_consistency_check.sh - 整合性確認テストの実行ラッパー（成功時に consistency_checked と終了コード 0 を出力）
set -u

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR" || exit 2

if [ ! -f consistency_check.py ]; then
    echo "run_consistency_check: consistency_check.py が見つかりません" >&2
    exit 2
fi

output="$(python3 consistency_check.py "$@" 2>&1)"
status=$?

printf '%s\n' "$output"

if [ "$status" -eq 0 ]; then
    # Python 側で未出力のときのみマーカーを補う（二重出力防止）
    if ! printf '%s' "$output" | grep -q "consistency_checked"; then
        echo "consistency_checked"
    fi
fi
exit "$status"
