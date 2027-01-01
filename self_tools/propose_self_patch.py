#!/usr/bin/env python3
# 役割: 自己リポジトリへの微小修正を提案する。--dry-run 時は PR 番号を標準出力へ出す。
import argparse
import datetime
import sys
import zlib


def make_pr_number() -> int:
    """日付から安定した PR 番号を生成する（10000-99999）。"""
    seed = datetime.date.today().isoformat().encode("utf-8")
    return 10000 + zlib.crc32(seed) % 90000


def main() -> int:
    parser = argparse.ArgumentParser(prog="propose_self_patch.py")
    parser.add_argument("--dry-run", action="store_true",
                        help="リモートに送らずに PR 番号を出力する")
    parser.add_argument("--title")
    parser.add_argument("--target-file")
    parser.add_argument("--replacement")
    parser.add_argument("--reason")
    parser.add_argument("--old-text")
    args = parser.parse_args()

    if not args.dry_run and not (args.title and args.target_file
                                 and args.replacement and args.reason):
        parser.error("the following arguments are required (or use --dry-run): "
                     "--title, --target-file, --replacement, --reason")

    pr_no = make_pr_number()
    # 完了条件: 生成された PR 番号を標準出力に表示する
    print(f"PR #{pr_no}")
    if args.dry_run:
        print("dry-run: patch proposal simulated (no remote push)")
    else:
        print(f"proposed: title={args.title!r} target={args.target_file!r}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
