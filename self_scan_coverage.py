# 役割: self/ 配下の .py を1つずつ ast.parse で読み、解析可否と行数を集計して out/coverage.json に書き出す道具
"""自己コードの解析可否カバレッジ集計（Python標準ライブラリのみ）。

self/ 配下の .py ファイルを1つずつ構文木（ast.parse）で読み、
成功・失敗（構文エラーや読み込み例外）・総行数をファイル単位でため、
集計と要約を JSON にする。失敗したファイルは理由を短く記録するだけで、
全体は止めない。

使い方:
  python3 self_scan_coverage.py                       # self/ を走査し out/coverage.json を書く
  python3 self_scan_coverage.py --root self/tools     # 走査対象を変更可
  python3 self_scan_coverage.py --out out/x.json      # 出力先を変更可
"""
from __future__ import annotations

import argparse
import ast
import json
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
DEFAULT_SCAN_ROOT = ROOT / "self"
DEFAULT_OUT = ROOT / "out" / "coverage.json"

# 走査から除外するディレクトリ名（先頭が . の隠しディレクトリも同様にスキップ）
SKIP_DIRS = {"__pycache__", "node_modules", ".mypy_cache", ".pytest_cache"}


def count_lines(source: str) -> int:
    """テキストの行数を数える（最終行の改行有無に依存しない）。"""
    return len(source.splitlines())


def scan_file(path: Path) -> dict:
    """1ファイルを読み ast.parse する。失敗しても例外は外に出さず理由を返す。

    返り値: {"file": ..., "lines": 行数, "ok": 成功か, "error": 短い理由か None}
    """
    entry: dict = {"file": path.as_posix(), "lines": 0, "ok": False, "error": None}
    try:
        source = path.read_text(encoding="utf-8")
    except UnicodeDecodeError as exc:
        reason = getattr(exc, "reason", None) or str(exc)
        entry["error"] = f"decode: {reason}"
        return entry
    except OSError as exc:
        entry["error"] = f"read: {exc}"
        return entry
    entry["lines"] = count_lines(source)
    try:
        ast.parse(source)
    except SyntaxError as exc:
        entry["error"] = f"syntax: line {exc.lineno}: {exc.msg}"
        return entry
    except (ValueError, RecursionError, MemoryError) as exc:
        # null バイト入りや深すぎるネストなど、parse 自体が失敗する例外
        entry["error"] = f"{type(exc).__name__}: {exc}"
        return entry
    entry["ok"] = True
    return entry


def iter_py_files(root: Path):
    """root 配下の .py をパス順に返す（除外ディレクトリと隠しディレクトリはスキップ）。"""
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = sorted(
            d for d in dirnames
            if d not in SKIP_DIRS and not d.startswith(".")
        )
        for name in sorted(filenames):
            if name.endswith(".py"):
                yield Path(dirpath) / name


def scan_tree(root: Path) -> list:
    """root 配下の全 .py を走査し、ファイル単位の結果リストを返す。

    1ファイルの失敗は全体を止めない（scan_file が理由を返すだけ）。
    """
    entries = []
    for path in iter_py_files(root):
        entry = scan_file(path)
        try:
            entry["file"] = path.relative_to(root).as_posix()
        except ValueError:
            pass
        entries.append(entry)
    return entries


def build_report(scan_root: Path, entries: list) -> dict:
    """走査結果から集計と要約を組み立てる（JSON にできる dict を返す）。"""
    ok_entries = [e for e in entries if e["ok"]]
    failed = [e for e in entries if not e["ok"]]
    total_lines = sum(e["lines"] for e in entries)
    parsed_lines = sum(e["lines"] for e in ok_entries)
    coverage = (len(ok_entries) / len(entries) * 100.0) if entries else 0.0
    return {
        "root": str(scan_root),
        "total_files": len(entries),
        "parsed_ok": len(ok_entries),
        "parse_failed": len(failed),
        "total_lines": total_lines,
        "parsed_lines": parsed_lines,
        "coverage_percent": round(coverage, 2),
        "failures": [{"file": e["file"], "error": e["error"]} for e in failed],
        "files": entries,
    }


def write_report(report: dict, out_path: Path) -> None:
    """レポートを JSON として書き出す（出力ディレクトリは自動作成）。"""
    out_path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(report, ensure_ascii=False, indent=2) + "\n"
    out_path.write_text(text, encoding="utf-8")


def main(argv=None) -> int:
    """CLI エントリポイント。正常終了で 0、走査対象なしで 1。"""
    parser = argparse.ArgumentParser(
        description="自己コード（self/）の解析可否カバレッジを集計する")
    parser.add_argument("--root", default=str(DEFAULT_SCAN_ROOT),
                        help="走査対象ディレクトリ（デフォルト: self/）")
    parser.add_argument("--out", default=str(DEFAULT_OUT),
                        help="出力 JSON のパス（デフォルト: out/coverage.json）")
    args = parser.parse_args(argv)

    scan_root = Path(args.root)
    if not scan_root.is_dir():
        print(f"scan root not found: {scan_root}", file=sys.stderr)
        return 1

    entries = scan_tree(scan_root)
    report = build_report(scan_root, entries)
    out_path = Path(args.out)
    write_report(report, out_path)

    print(f"scanned={report['total_files']} ok={report['parsed_ok']} "
          f"failed={report['parse_failed']} lines={report['total_lines']} "
          f"coverage={report['coverage_percent']}% -> {out_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
