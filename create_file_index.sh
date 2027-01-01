#!/usr/bin/env bash
# create_file_index.sh - 修正対象のPythonファイルを走査し、ファイルごとに定義されている関数・クラスのインデックス（file_index.json / file_index.md）を作成する
set -euo pipefail
cd "$(dirname "$0")"

python3 - <<'PYEOF'
# 役割: ワークスペース内の .py を ast で走査し、ファイル→関数/クラス定義のインデックスを出力する
import ast
import json
import os
import sys

ROOT = os.path.dirname(os.path.abspath(__file__))
EXCLUDE_DIRS = {".git", ".harness-scratch", ".harness-probe", ".sandbox-work", "snapshots", "out", "__pycache__", "node_modules"}
EXCLUDE_FILES = {"ast.py"}  # 練習用の標準ライブラリ模倣ファイルは対象外

def collect_py_files(root):
    result = []
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = sorted(d for d in dirnames if d not in EXCLUDE_DIRS)
        for name in sorted(filenames):
            if not name.endswith(".py"):
                continue
            path = os.path.join(dirpath, name)
            rel = os.path.relpath(path, root)
            if name in EXCLUDE_FILES and rel == name:
                continue
            result.append((rel, path))
    return result

def index_file(rel, path):
    try:
        with open(path, "r", encoding="utf-8", errors="replace") as f:
            source = f.read()
    except OSError as e:
        return {"path": rel, "error": str(e), "functions": [], "classes": []}
    try:
        tree = ast.parse(source)
    except SyntaxError as e:
        return {"path": rel, "error": "syntax: %s" % e, "functions": [], "classes": []}
    functions, classes = [], []
    def visit(body, prefix=""):
        for node in body:
            if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
                functions.append({"name": prefix + node.name, "line": node.lineno})
                visit(node.body, prefix + node.name + ".")
            elif isinstance(node, ast.ClassDef):
                classes.append({"name": prefix + node.name, "line": node.lineno})
                visit(node.body, prefix + node.name + ".")
    visit(tree.body)
    functions.sort(key=lambda x: x["line"])
    classes.sort(key=lambda x: x["line"])
    return {"path": rel, "error": None, "functions": functions, "classes": classes}

def main():
    files = collect_py_files(ROOT)
    index = {"root": ROOT, "files": []}
    total_funcs = total_classes = 0
    for rel, path in files:
        entry = index_file(rel, path)
        index["files"].append(entry)
        total_funcs += len(entry["functions"])
        total_classes += len(entry["classes"])
    index["summary"] = {"file_count": len(files), "function_count": total_funcs, "class_count": total_classes}

    json_path = os.path.join(ROOT, "file_index.json")
    with open(json_path, "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, indent=2)
        f.write("\n")

    md_path = os.path.join(ROOT, "file_index.md")
    with open(md_path, "w", encoding="utf-8") as f:
        f.write("# ファイルインデックス（修正対象ファイルと定義されている関数・クラス）\n\n")
        f.write("- ファイル数: %d\n- 関数数: %d\n- クラス数: %d\n\n" % (len(files), total_funcs, total_classes))
        for entry in index["files"]:
            if entry["error"]:
                f.write("## %s\n\n（解析エラー: %s）\n\n" % (entry["path"], entry["error"]))
                continue
            f.write("## %s\n\n" % entry["path"])
            if entry["classes"]:
                f.write("- クラス: " + ", ".join("%s (L%d)" % (c["name"], c["line"]) for c in entry["classes"]) + "\n")
            if entry["functions"]:
                f.write("- 関数:\n")
                for fn in entry["functions"]:
                    f.write("  - %s (L%d)\n" % (fn["name"], fn["line"]))
            if not entry["functions"] and not entry["classes"]:
                f.write("- （定義なし）\n")
            f.write("\n")

    print("indexed %d files, %d functions, %d classes" % (len(files), total_funcs, total_classes))
    print("wrote file_index.json and file_index.md")

if __name__ == "__main__":
    main()
PYEOF

echo "file_index_created"
