#!/usr/bin/env python3
# 中断ログ解析スクリプト: JSONファイルを読み込んでレコード件数を出力

import json
import argparse
import sys
from pathlib import Path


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
    parser.add_argument('--input', type=Path, default=Path('logs/raw/interrupts.json'), help='Input JSON file path')
    args = parser.parse_args()

    if args.check_load:
        records = load_interrupts(args.input)
        print(f"Records: {len(records)}")
        return 0

    parser.print_help()
    return 1


if __name__ == '__main__':
    sys.exit(main())
