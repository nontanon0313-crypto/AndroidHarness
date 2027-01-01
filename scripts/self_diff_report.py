#!/usr/bin/env python3
"""変更前後の2テキストを比較し、増えた・減った・変わった行数を印字する小型道具。"""
import argparse
import difflib
import sys


def read_lines(path):
    with open(path, "r", encoding="utf-8") as f:
        return f.read().splitlines()


def count_diff(before, after):
    """before と after の行リストから (増えた行数, 減った行数, 変わった行数) を返す。

    - 増えた行数: insert 部分 + replace 部分の after 側行数
    - 減った行数: delete 部分 + replace 部分の before 側行数
    - 変わった行数: replace 部分ごとの min(before 行数, after 行数) の合計
    """
    added = removed = changed = 0
    matcher = difflib.SequenceMatcher(None, before, after, autojunk=False)
    for tag, i1, i2, j1, j2 in matcher.get_opcodes():
        before_block = before[i1:i2]
        after_block = after[j1:j2]
        if tag == "insert":
            added += len(after_block)
        elif tag == "delete":
            removed += len(before_block)
        elif tag == "replace":
            removed += len(before_block)
            added += len(after_block)
            changed += min(len(before_block), len(after_block))
    return added, removed, changed


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="before/after の2つのテキストを比較し、増えた・減った・変わった行数を印字する"
    )
    parser.add_argument("before", help="変更前テキストのパス")
    parser.add_argument("after", help="変更後テキストのパス")
    args = parser.parse_args(argv)
    before = read_lines(args.before)
    after = read_lines(args.after)
    added, removed, changed = count_diff(before, after)
    print(f"増えた行数: {added}")
    print(f"減った行数: {removed}")
    print(f"変わった行数: {changed}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
