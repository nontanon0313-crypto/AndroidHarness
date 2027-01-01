#!/usr/bin/env python3
"""AST で関数定義を数えて出力するスクリプト（self/ の単一ファイルを引数で受け取る）。"""
import ast
import sys


def count_functions(path: str) -> int:
    """指定パスの Python ファイルを AST 解析し、関数定義の数を返す。"""
    with open(path, "r", encoding="utf-8") as f:
        source = f.read()
    tree = ast.parse(source, filename=path)
    count = 0
    for node in ast.walk(tree):
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            count += 1
    return count


def main() -> None:
    if len(sys.argv) != 2:
        print(f"usage: {sys.argv[0]} <file.py>", file=sys.stderr)
        sys.exit(1)
    path = sys.argv[1]
    print(count_functions(path))


if __name__ == "__main__":
    main()
