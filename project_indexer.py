# 役割: Pythonプロジェクトのディレクトリツリーを走査し、関数・クラス・メソッド・トップレベル定数などの定義を収集する簡易インデクサ。

from __future__ import annotations

import argparse
import ast
import json
import os
import shutil
import sys
import tempfile

# 隠しディレクトリ besides these known names are always skipped during the walk.
SKIP_DIR_NAMES = {"node_modules", "__pycache__"}


def should_skip_dir(name: str) -> bool:
    """隠しディレクトリ（.git / .harness-* / .sandbox-work など）や既知の除外ディレクトリか判定する。"""
    if name in SKIP_DIR_NAMES:
        return True
    if name.startswith("."):
        return True
    return False


def iter_py_files(root: str):
    """root 以下を再帰走査し、.py ファイルの正規化パスを返す（除外ディレクトリはスキップ）。"""
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = sorted(d for d in dirnames if not should_skip_dir(d))
        for fn in sorted(filenames):
            if fn.endswith(".py"):
                yield os.path.normpath(os.path.join(dirpath, fn))


def extract_definitions(tree: ast.AST):
    """AST から (lineno, name, kind) の一覧を取り出す。kind は function/class/method/constant。"""
    results = []
    for node in tree.body:
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            results.append((node.lineno, node.name, "function"))
        elif isinstance(node, ast.ClassDef):
            results.append((node.lineno, node.name, "class"))
            for sub in node.body:
                if isinstance(sub, (ast.FunctionDef, ast.AsyncFunctionDef)):
                    results.append((sub.lineno, sub.name, "method"))
        elif isinstance(node, ast.Assign):
            for target in node.targets:
                if isinstance(target, ast.Name):
                    results.append((node.lineno, target.id, "constant"))
        elif isinstance(node, ast.AnnAssign):
            if isinstance(node.target, ast.Name):
                results.append((node.lineno, node.target.id, "constant"))
    results.sort(key=lambda item: item[0])
    return results


def index_project(root: str):
    """root 以下の全 .py を索引し、{file,line,name,kind} の dict リストを返す。構文エラーは警告してスキップ。"""
    entries = []
    for path in iter_py_files(root):
        try:
            with open(path, "r", encoding="utf-8") as fh:
                source = fh.read()
        except (OSError, UnicodeDecodeError) as exc:
            print(f"warning: cannot read {path}: {exc}", file=sys.stderr)
            continue
        try:
            tree = ast.parse(source, filename=path)
        except (SyntaxError, ValueError) as exc:
            print(f"warning: skipping {path}: {exc}", file=sys.stderr)
            continue
        for lineno, name, kind in extract_definitions(tree):
            entries.append({"file": path, "line": lineno, "name": name, "kind": kind})
    return entries


def self_test() -> int:
    """内蔵自己テスト。.harness-scratch に一時フィクスチャを作成し、検査後にクリーンアップする。"""
    scratch = os.path.join(".harness-scratch")
    try:
        os.makedirs(scratch, exist_ok=True)
        fixture_dir = tempfile.mkdtemp(prefix="projidx_", dir=scratch)
    except OSError as exc:
        print(f"SELFTEST FAILED: cannot create scratch dir: {exc}", file=sys.stderr)
        return 1
    try:
        fixture_path = os.path.join(fixture_dir, "sample.py")
        # 行番号は 1 始まり: TOP_CONST=3, Widget=5, build=6, helper=9
        source = (
            "import os\n"
            "\n"
            "TOP_CONST = 42\n"
            "\n"
            "class Widget:\n"
            "    def build(self):\n"
            "        return 1\n"
            "\n"
            "def helper(x):\n"
            "    return x + 1\n"
        )
        with open(fixture_path, "w", encoding="utf-8") as fh:
            fh.write(source)

        entries = index_project(fixture_dir)
        found = {}
        for entry in entries:
            key = (os.path.basename(entry["file"]), entry["name"], entry["kind"])
            found[key] = entry["line"]
        expected = {
            ("sample.py", "TOP_CONST", "constant"): 3,
            ("sample.py", "Widget", "class"): 5,
            ("sample.py", "build", "method"): 6,
            ("sample.py", "helper", "function"): 9,
        }
        for key, want_line in expected.items():
            if key not in found:
                raise AssertionError(f"missing definition {key}")
            if found[key] != want_line:
                raise AssertionError(
                    f"{key} reported at line {found[key]}, expected {want_line}"
                )

        print("SELFTEST OK")
        return 0
    except Exception as exc:  # noqa: BLE001 - self-test must report any failure
        print(f"SELFTEST FAILED: {exc}", file=sys.stderr)
        return 1
    finally:
        shutil.rmtree(fixture_dir, ignore_errors=True)


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(
        description="Simple Python project indexer built on the ast module."
    )
    parser.add_argument("root_dir", nargs="?", default=".",
                        help="root directory to scan (default: .)")
    parser.add_argument("--json", metavar="OUT",
                        help="also write a JSON list of {file,line,name,kind} objects to OUT")
    parser.add_argument("--self-test", action="store_true",
                        help="run the built-in self test and exit")
    args = parser.parse_args(argv)

    if args.self_test:
        return self_test()

    entries = index_project(args.root_dir)
    for entry in entries:
        print(f"{entry['file']}:{entry['line']}: {entry['name']} ({entry['kind']})")
    if args.json:
        with open(args.json, "w", encoding="utf-8") as fh:
            json.dump(entries, fh, ensure_ascii=False, indent=2)
            fh.write("\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
