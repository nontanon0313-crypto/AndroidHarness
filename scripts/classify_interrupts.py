#!/usr/bin/env python3
# 中断ログ解析スクリプト: 中断原因をパターンマッチで分類する

import json
import argparse
import sys
import os
import re
from pathlib import Path

# 中断原因パターン定義
INTERRUPT_PATTERNS = {
    "high_demand": [r"rate_limit", r"429"],
    "connection_abort": [r"socket timeout", r"network unreachable", r"503"],
    "output_loop": [r"output_loop", r"repeated identical output"],
    "token_limit": [r"context overflow", r"max_tokens", r"truncation"]
}


def classify_record(message: str) -> str:
    """メッセージをパターンに従って分類する"""
    for category, patterns in INTERRUPT_PATTERNS.items():
        for p in patterns:
            if re.search(p, message, re.IGNORECASE):
                return category
    return "other"


def load_interrupts(json_path: Path) -> list:
    """中断ログJSONファイルを安全に読み込む"""
    try:
        with open(json_path, 'r', encoding='utf-8') as f:
            data = json.load(f)
        if not isinstance(data, list):
            raise ValueError(f"Expected list, got {type(data).__name__}")
        return data
    except FileNotFoundError:
        print(f"Error: File not found: {json_path}", file=sys.stderr)
        sys.exit(1)
    except json.JSONDecodeError as e:
        print(f"Error: Invalid JSON in {json_path}: {e}", file=sys.stderr)
        sys.exit(1)
    except Exception as e:
        print(f"Error: Failed to load {json_path}: {e}", file=sys.stderr)
        sys.exit(1)


def main():
    parser = argparse.ArgumentParser(description='Classify interrupt logs')
    parser.add_argument('--check-load', action='store_true', help='Load JSON and print record count')
    parser.add_argument('--test-classify', action='store_true', help='Classify and count patterns')
    parser.add_argument('--input', type=Path, default=Path('logs/raw/interrupts.json'), help='Input JSON file path')
    parser.add_argument('--output', type=Path, default=Path('self/interrupt_stats.txt'), help='Output stats file path')
    args = parser.parse_args()

    records = load_interrupts(args.input)

    counts = {cat: 0 for cat in INTERRUPT_PATTERNS.keys()}
    counts["other"] = 0
    for r in records:
        cat = classify_record(r)
        counts[cat] += 1

    if args.check_load:
        print(f"Records: {len(records)}")
        return 0

    if args.test_classify:
        print("Classification complete")
        for cat, count in counts.items():
            print(f"{cat}: {count}")
        return 0

    # 既定動作: 分類結果を stats ファイルに書き出す
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with open(args.output, 'w', encoding='utf-8') as f:
        f.write("INTERRUPT STATS\n")
        for cat, count in counts.items():
            f.write(f"- {cat}: {count}\n")
    print(f"Stats written to {args.output}")
    return 0


if __name__ == '__main__':
    sys.exit(main())
