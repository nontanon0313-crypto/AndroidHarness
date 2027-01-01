# 役割: Python 標準の ast モジュールで「関数名 -> 開始行/終了行」を特定する調査スクリプト
"""AST を使ってソース中の関数定義の行範囲（開始行・終了行）を特定する。

調査のねらい:
  自律的なコード修正では「どの関数を、どこからどこまで書き換えるか」が必要。
  既存の解析用パーサー（標準 ast）を使い、FunctionDef / AsyncFunctionDef /
  ClassDef の lineno と end_lineno（Python 3.8+）から行範囲を取得できるか試す。

使い方:
  python3 ast_range_study.py                 # 全定義の一覧を表示
  python3 ast_range_study.py <関数名> [...]   # 指定した関数名の行範囲を表示
"""
import ast
import sys
from pathlib import Path

# 検証用のサンプルソース（クラス2つ・asyncメソッド・入れ子の関数を含む）
SAMPLE_SOURCE = '''\
import os

CONSTANT = 42

def top_level(a, b):
    """モジュールレベルの関数"""
    return a + b

def outer(x):
    def inner(y):
        return y * 2
    return inner(x) + 1

class Alpha:
    def method_a(self):
        return "A"

    async def method_b(self, delay):
        return delay

class Beta(Alpha):
    def __init__(self):
        self.value = None

    async def fetch(self, url):
        async def helper():
            return url
        return await helper()

def broken_syntax(:
'''

TARGET_KINDS = (
    ast.FunctionDef,
    ast.AsyncFunctionDef,
    ast.ClassDef,
)


def iter_definitions(tree: ast.AST):
    """ツリー全体を walk し、関数・非同期関数・クラス定義を順に返すイテレータ。"""
    for node in ast.walk(tree):
        if isinstance(node, TARGET_KINDS):
            yield node


def describe(node: ast.AST) -> str:
    """定義ノード1つを行範囲付きの1行文字列にする。"""
    kind = type(node).__name__
    start = node.lineno
    end = getattr(node, "end_lineno", None)  # Python 3.8+
    end_s = str(end) if end is not None else "?"
    decorators = getattr(node, "decorator_list", [])
    deco_s = f" (装飾子 {len(decorators)} 個)" if decorators else ""
    return f"{kind:<18} {node.name:<12} 開始行={start} 終了行={end_s}{deco_s}"


def find_by_name(tree: ast.AST, name: str):
    """関数名（またはクラス名）に一致する定義をすべて返す。"""
    return [n for n in iter_definitions(tree) if n.name == name]


def extract_source_lines(source: str, start: int, end: int):
    """開始行〜終了行（1始まり、両端含む）のソース本文を切り出す。"""
    lines = source.splitlines()
    return lines[start - 1:end]


def main(argv):
    names = argv[1:]
    try:
        tree = ast.parse(SAMPLE_SOURCE)
    except SyntaxError as e:
        print(f"[注意] 意図的に壊した構文の検出に成功: {e.msg} (行 {e.lineno})")
        # 壊れた行を除いて再解析し、残りの関数範囲取得を確かめる
        fixed = "\n".join(
            line for i, line in enumerate(SAMPLE_SOURCE.splitlines(), 1)
            if i != e.lineno
        )
        tree = ast.parse(fixed)
        source_for_range = fixed
    else:
        source_for_range = SAMPLE_SOURCE

    print("=== 検出された定義（種別 / 名前 / 開始行 / 終了行） ===")
    for node in sorted(iter_definitions(tree), key=lambda n: (n.lineno, n.end_lineno or 0)):
        print(describe(node))

    if not names:
        print("\n(関数名を渡すと該当定義の行範囲と本文を抽出します)")
        return 0

    rc = 0
    for name in names:
        matches = find_by_name(tree, name)
        if not matches:
            print(f"\n[NG] '{name}' は見つかりません")
            rc = 1
            continue
        for node in matches:
            print(f"\n=== '{name}' の詳細 ===")
            print(describe(node))
            end = getattr(node, "end_lineno", None)
            if end is None:
                continue
            body = extract_source_lines(source_for_range, node.lineno, end)
            print(f"--- 行 {node.lineno}..{end} の本文 ({len(body)} 行) ---")
            for i, line in enumerate(body, start=node.lineno):
                print(f"{i:>3}: {line}")
    return rc


if __name__ == "__main__":
    sys.exit(main(sys.argv))
