# 役割: self/ 配下の Python を ast で走査し、型注釈欠落の関数行を out/candidates.json に書き出すCLI
"""Extract functions with missing type-hint annotations as diff-generation candidates.

Usage:
    python3 self_patch_candidates.py [root_dir] [--out PATH]

Walks every *.py file under ``root_dir`` (default: ``self/``) using the
``ast`` module and records, for each function/method definition, which side
of its signature lacks annotations: ``引数`` (arguments) and/or ``戻り値``
(return). Results are written as JSON (default ``out/candidates.json``) so
the existing diff-generation driver can consume the list without manual
selection. Each record:

    {"file": "self/example.py", "line": 10, "function": "name",
     "missing": ["引数", "戻り値"]}

Files that fail to parse are reported on stderr and skipped.
"""

from __future__ import annotations

import argparse
import ast
import json
import os
import sys

MISSING_ARGS = "引数"
MISSING_RETURN = "戻り値"

# 走査から除外するディリレクトリ名
SKIP_DIRS = {"__pycache__", ".git", ".harness-scratch", "out", "logs"}

# メソッドの最初の引数として扱う名前（型注釈は不要とみなす）
IMPLICIT_FIRST_ARGS = {"self", "cls"}


def _missing_for_arguments(node: ast.FunctionDef | ast.AsyncFunctionDef) -> bool:
    """self/cls 以外の引数に注釈が1つでも欠けていれば True。"""
    a = node.args
    positional = list(a.posonlyargs) + list(a.args)
    # 最初の引数が self/cls なら除外する（メソッド定義）
    if positional and positional[0].arg in IMPLICIT_FIRST_ARGS:
        positional = positional[1:]
    candidates = (
        positional
        + list(a.kwonlyargs)
        + ([a.vararg] if a.vararg else [])
        + ([a.kwarg] if a.kwarg else [])
    )
    return any(arg.annotation is None for arg in candidates)


def _missing_for_return(node: ast.FunctionDef | ast.AsyncFunctionDef) -> bool:
    """戻り値の注釈が欠けていれば True。"""
    return node.returns is None


def analyze_source(filename: str, source: str) -> list[dict]:
    """1ファイルの文字列を解析し、欠落候補のレコード一覧を返す。

    構文エラーの場合は空リストを返し、stderr に警告を出す。
    """
    try:
        tree = ast.parse(source, filename=filename)
    except SyntaxError as exc:
        print(f"[skip] {filename}: 構文エラー ({exc.msg} @ line {exc.lineno})",
              file=sys.stderr)
        return []

    records: list[dict] = []
    for node in ast.walk(tree):
        if not isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            continue
        missing: list[str] = []
        if _missing_for_arguments(node):
            missing.append(MISSING_ARGS)
        if _missing_for_return(node):
            missing.append(MISSING_RETURN)
        if missing:
            records.append({
                "file": filename,
                "line": node.lineno,
                "function": node.name,
                "missing": missing,
            })
    return records


def scan_directory(root: str) -> list[dict]:
    """root 配下の全 *.py を走査し、欠落候補レコード一覧を返す。"""
    records: list[dict] = []
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = sorted(d for d in dirnames if d not in SKIP_DIRS)
        for name in sorted(filenames):
            if not name.endswith(".py"):
                continue
            path = os.path.join(dirpath, name)
            try:
                with open(path, "r", encoding="utf-8") as fh:
                    source = fh.read()
            except OSError as exc:
                print(f"[skip] {path}: 読み取り失敗 ({exc})", file=sys.stderr)
                continue
            records.extend(analyze_source(path, source))
    return records


def write_json(records: list[dict], out_path: str) -> None:
    """候補一覧を JSON として out_path に書き出す。"""
    parent = os.path.dirname(out_path)
    if parent:
        os.makedirs(parent, exist_ok=True)
    payload = {"count": len(records), "candidates": records}
    with open(out_path, "w", encoding="utf-8") as fh:
        json.dump(payload, fh, ensure_ascii=False, indent=2)
        fh.write("\n")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="型注釈欠落の関数候補を JSON に書き出す")
    parser.add_argument("root", nargs="?", default="self",
                        help="走査対象ディレクトリ（デフォルト: self）")
    parser.add_argument("--out", default="out/candidates.json",
                        help="出力 JSON パス（デフォルト: out/candidates.json）")
    args = parser.parse_args(argv)

    if not os.path.isdir(args.root):
        print(f"[error] ディレクトリが存在しません: {args.root}", file=sys.stderr)
        return 2

    records = scan_directory(args.root)
    write_json(records, args.out)
    print(f"{len(records)} 件の候補を {args.out} に書き出しました")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
