#!/usr/bin/env python3
# 役割: self/ 内の Python ファイルから型ヒント不足の箇所を抽出し、候補ファイル一覧を出力するスキャナ。
import importlib.util
import os
import sys


def _load_stdlib_ast():
    """標準ライブラリの ast を sys.path 経路なしで直接読み込む。

    workspace 直下に ast.py（互換シム）があり、cwd や PYTHONPATH 経由で
    sys.path に入る環境では `import ast` がシム側へ解決され得る。
    検証コマンド「python3 scripts/hint_scan.py」を作業場所の一番上から
    実行しても確実に動くよう、stdlib の実体をパス指定で読む。
    """
    import sysconfig

    path = os.path.join(sysconfig.get_paths()["stdlib"], "ast.py")
    spec = importlib.util.spec_from_file_location("_hint_scan_stdlib_ast", path)
    if spec is None or spec.loader is None:
        raise ImportError("stdlib ast not found: " + path)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


ast = _load_stdlib_ast()

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SELF_DIR = os.path.join(ROOT, "self")
EXCLUDE_DIRS = {"__pycache__", ".git"}


def iter_py_files(base):
    for dirpath, dirnames, filenames in os.walk(base):
        dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
        for name in sorted(filenames):
            if name.endswith(".py"):
                yield os.path.join(dirpath, name)


def has_hints(func):
    args = func.args
    annotated = set(a.arg for a in args.args if a.annotation is not None)
    annotated.update(a.arg for a in args.posonlyargs if a.annotation is not None)
    annotated.update(a.arg for a in args.kwonlyargs if a.annotation is not None)
    if args.vararg is not None and args.vararg.annotation is not None:
        annotated.add(args.vararg.arg)
    if args.kwarg is not None and args.kwarg.annotation is not None:
        annotated.add(args.kwarg.arg)
    missing_args = []
    for a in list(args.args) + list(args.posonlyargs) + list(args.kwonlyargs):
        if a.arg not in ("self", "cls") and a.annotation is None:
            missing_args.append(a.arg)
    missing_ret = func.returns is None
    return missing_args, missing_ret


def scan_file(path):
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        source = f.read()
    try:
        tree = ast.parse(source)
    except SyntaxError:
        return None
    hits = []
    for node in ast.walk(tree):
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            missing_args, missing_ret = has_hints(node)
            if missing_args or missing_ret:
                parts = []
                if missing_args:
                    parts.append("args: " + ", ".join(missing_args))
                if missing_ret:
                    parts.append("return")
                hits.append((node.lineno, node.name, "; ".join(parts)))
    return hits


def main():
    if not os.path.isdir(SELF_DIR):
        print("self/ directory not found:", SELF_DIR)
        return 1
    files = []
    total_hits = 0
    for path in iter_py_files(SELF_DIR):
        hits = scan_file(path)
        if hits is None:
            print("SKIP (syntax error):", os.path.relpath(path, ROOT))
            continue
        if hits:
            rel = os.path.relpath(path, ROOT)
            files.append((rel, len(hits)))
            total_hits += len(hits)
            for lineno, name, detail in hits:
                print(f"  {rel}:{lineno}: {name}() missing {detail}")
    print()
    print("== .py files in self/ ==")
    for path in iter_py_files(SELF_DIR):
        print(os.path.relpath(path, ROOT))
    print()
    print("== type-hint candidates ==")
    if not files:
        print("(none)")
    for rel, count in sorted(files, key=lambda x: -x[1]):
        print(f"{count:4d}  {rel}")
    print()
    print(f"summary: {len(files)} candidate file(s), {total_hits} hint gap(s)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
