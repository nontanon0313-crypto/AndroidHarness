#!/usr/bin/env python3
# 役割: self/ 内の写しと本体側ファイルの古さ（食い違い）を照合し STALE / NO- 行を出す道具。
"""self/ 写しと本体の古さ確認道具。

self/<相対パス> の写しと、根部の本体側ファイル <相対パス> をバイト列
(sha256) で比較する。

出力形式（1 行 1 エントリ、種別名は 1 語）:
  STALE <self 側の相対パス>   本体側があり内容が食い違っている（写しが古い/異なる）
  NO-<self 側の相対パス>     本体側が存在しない
  （同一の場合は何も出力しない）

CLI 例:
  python3 scripts/self_copy_check.py
"""
from __future__ import annotations

import argparse
import hashlib
import sys
from pathlib import Path

STALE = "STALE"
NO_MAIN = "NO"  # 出力時は "NO-<パス>" となる種別名


def _sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def find_self_files(self_dir: Path):
    """self/ 内のファイル（再帰）を self_dir からの相対パスで返す。"""
    return sorted(
        p.relative_to(self_dir)
        for p in self_dir.rglob("*")
        if p.is_file()
    )


def check_copy(self_rel: Path, self_dir: Path, root_dir: Path):
    """写し 1 件を照合し (kind, self_rel) を返す。

    kind は "STALE"（食い違い）または "NO"（本体側なし）。
    完全一致の場合は None を返す。
    """
    main_rel = root_dir / self_rel
    if not main_rel.is_file():
        return (NO_MAIN, self_rel)
    if _sha256(self_dir / self_rel) != _sha256(main_rel):
        return (STALE, self_rel)
    return None


def check_copies(self_dir, root_dir):
    """self/ 全体を照合し [(kind, 相対パス), ...] を返す（相対パスは self 側）。"""
    self_dir = Path(self_dir)
    root_dir = Path(root_dir)
    results = []
    for rel in find_self_files(self_dir):
        res = check_copy(rel, self_dir, root_dir)
        if res is not None:
            results.append(res)
    return results


def format_lines(results):
    """照合結果を出力行（改行なし文字列のリスト）にする。"""
    lines = []
    for kind, rel in results:
        rel_str = rel.as_posix()
        if kind == STALE:
            lines.append(f"{STALE} self/{rel_str}")
        elif kind == NO_MAIN:
            lines.append(f"NO-self/{rel_str}")
    return lines


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="self/ 写しと本体の古さ確認（STALE / NO- 行を出力）"
    )
    parser.add_argument(
        "--self-dir", default=None,
        help="写し側ディレクトリ（既定: このスクリプトの親の親/self）",
    )
    parser.add_argument(
        "--root", default=None,
        help="本体側ルート（既定: このスクリプトの親の親）",
    )
    args = parser.parse_args(argv)

    script_dir = Path(__file__).resolve().parent
    base = script_dir.parent
    self_dir = Path(args.self_dir) if args.self_dir else base / "self"
    root_dir = Path(args.root) if args.root else base

    if not self_dir.is_dir():
        print(f"ERROR: self ディレクトリが見つかりません: {self_dir}", file=sys.stderr)
        return 2

    results = check_copies(self_dir, root_dir)
    for line in format_lines(results):
        print(line)
    return 0


if __name__ == "__main__":
    sys.exit(main())
