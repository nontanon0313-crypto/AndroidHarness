# 型ヒント文字列の文法妥当性を検証するユーティリティ
"""is_valid_hint(hint_str) が、hint_str が Python の型ヒントとして文法的に正しい場合に True を返す。

- ast.parse を mode="eval" として試す。
- 構文エラーがあれば False。
- 型として妥当な AST ノード（Name, Subscript, BinOp(|), UnaryOp(Not),
  Constant, Attribute, Call, Tuple, 等）のみ認める。
"""
from __future__ import annotations

import ast
import typing


_VALID_NODE_TYPES: tuple[type[ast.AST], ...] = (
    ast.Name,
    ast.Subscript,
    ast.BinOp,
    ast.UnaryOp,
    ast.Constant,
    ast.Attribute,
    ast.Call,
    ast.Tuple,
    ast.List,
    ast.Set,
    ast.Dict,
)


def _is_valid_annotation_node(node: ast.AST) -> bool:
    """与えられたノードが型ヒントとして妥当かどうかを再帰的にチェックする。"""
    if node in _VALID_NODE_TYPES or isinstance(node, tuple(_VALID_NODE_TYPES)):
        return True

    # Subscript のスライスを検証（List[str] の [str] 部分）
    if isinstance(node, ast.Subscript):
        return (
            _is_valid_annotation_node(node.value)
            and _is_valid_annotation_node(node.slice)
        )

    # BinOp を検証（int | str のように結合）
    if isinstance(node, ast.BinOp):
        return (
            _is_valid_annotation_node(node.left)
            and _is_valid_annotation_node(node.right)
        )

    # UnaryOp を検証（Not 等）
    if isinstance(node, ast.UnaryOp):
        return _is_valid_annotation_node(node.operand)

    # Call を検証（typing.Optional[int]() のような呼び出し）
    if isinstance(node, ast.Call):
        if not _is_valid_annotation_node(node.func):
            return False
        return all(_is_valid_annotation_node(a) for a in node.args)

    # Tuple を検証（int, str の組み合わせ）
    if isinstance(node, ast.Tuple):
        return all(_is_valid_annotation_node(e) for e in node.elts)

    # Constant を検証（str, int, None, True 等）
    if isinstance(node, ast.Constant):
        return True

    # Attribute を検証（typing.List のようなもの）
    if isinstance(node, ast.Attribute):
        return _is_valid_annotation_node(node.value)

    # Name（int, str, List, 等）
    if isinstance(node, ast.Name):
        return True

    # Subscript の slice が Index 形式（Python < 3.9 互換）
    if isinstance(node, ast.Index):
        return _is_valid_annotation_node(node.value)

    # Def, Expr, Assign など、型ヒントに使えないノード
    if isinstance(node, (ast.Expr, ast.FunctionDef, ast.Assign)):
        return False

    return True


def is_valid_hint(hint_str: str) -> bool:
    """hint_str が Python の型ヒントとして文法的に正しいかを返す。"""
    if not isinstance(hint_str, str):
        return False
    if not hint_str.strip():
        return False

    try:
        tree = ast.parse(hint_str, mode="eval")
    except SyntaxError:
        return False

    body = tree.body
    # mode="eval" のため body は 1 個だけ
    return _is_valid_annotation_node(body)


def main() -> None:
    """デモ/テスト用。直接実行するとサンプルを検証して表示する。"""
    samples = [
        ("int", True),
        ("List[str]", True),
        ("dict[str, int]", True),
        ("int | str", True),
        ("Optional[int]", True),
        ("tuple[int, str]", True),
        ("1 + 1", True),
        ("x = 1", False),
        ("def f(): pass", False),
        ("", False),
        ("int[str", False),
        ("typing.Annotated[int, 'doc']", True),
        ("Union[int, str]", True),
        ("None", True),
        ("int()", True),
        ("class Foo: pass", False),
    ]
    for s, expected in samples:
        result = is_valid_hint(s)
        status = "OK " if result == expected else "FAIL"
        print(f"[{status}] {s!r:40s} -> {result} (expected {expected})")
        if result != expected:
            print(f"       WARNING: mismatch!")


if __name__ == "__main__":
    main()
