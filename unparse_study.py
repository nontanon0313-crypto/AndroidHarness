# 役割: ast.unparse で AST ノードをソース文字列へ戻す手順（ノード単位・モジュール単位・変更後ノードの再生成）を習得・検証するスクリプト。
"""ast.unparse 習得スクリプト。

Python 3.9 以降の ast.unparse を使い、以下の手順を確認する。

1. 単一ノードの unparse: ast.parse で得たノードをそのまま文字列に戻す
2. モジュール全体の unparse: パース→変換→再パースの往復一致性を確認
3. 変更を加えた AST ノードの unparse: 式ノードを書き換えて新しいコード断片を生成
4. 修正コード全体の生成: 関数本体の式を差し替え、関数丸ごとを再生成

完了条件: すべて成功し、最後に「Success」を出力する。
"""
import ast
import sys


def step1_node_unparse():
    """ステップ1: 特定のノードを文字列に戻す（完了条件の核心）。"""
    tree = ast.parse("def add(a, b):\n    return a + b\n")
    func = tree.body[0]  # FunctionDef ノード
    ret = func.body[0]   # Return ノード
    expr = ret.value     # BinOp ノード

    # 各ノードを unparse して文字列に戻せることを確認
    assert ast.unparse(func) == "def add(a, b):\n    return a + b"
    assert ast.unparse(ret) == "return a + b"
    assert ast.unparse(expr) == "a + b"

    # 逆変換（unparse した文字列を再度パースしても同じ構造になる）
    reparsed = ast.parse(ast.unparse(expr))
    assert isinstance(reparsed.body[0], ast.Expr)

    print("[step1] ノード単位の unparse: OK")
    print("        FunctionDef ->", repr(ast.unparse(func)))
    print("        BinOp       ->", repr(ast.unparse(expr)))


def step2_module_roundtrip():
    """ステップ2: モジュール全体の unparse と往復一致性。"""
    src = (
        "import os\n\n\n"
        "class Greeter:\n"
        "    def greet(self, name: str) -> str:\n"
        "        return f'hello {name}'\n"
    )
    tree = ast.parse(src)
    unparsed = ast.unparse(tree)
    print("[step2] モジュール unparse:\n" + unparsed)

    # 往復: unparse 結果を再パース→再 unparse すると安定する（固定点）
    again = ast.unparse(ast.parse(unparsed))
    assert again == unparsed, "unparse が固定点ではありません"
    print("[step2] 往復一致性（固定点）: OK")


def step3_modified_expression():
    """ステップ3: AST ノードを変更してから unparse し、コード断片を生成する。"""
    tree = ast.parse("x = 1 + 2 * 3")
    assign = tree.body[0]

    # BinOp の右側 (2 * 3) を (10 + 20) に書き換える
    old_expr = assign.value          # 1 + 2 * 3
    new_expr = ast.parse("10 + 20", mode="eval").body
    assign.value = new_expr

    # 変更後ノードを unparse → 新しいコード断片
    fragment = ast.unparse(assign)
    assert fragment == "x = 10 + 20", fragment
    print("[step3] 変更後ノードの unparse（断片生成）: OK ->", repr(fragment))


def step4_modified_function():
    """ステップ4: 関数本体の式を差し替え、修正後の関数全体を再生成する。"""
    tree = ast.parse(
        "def compute(values):\n"
        "    return sum(values)\n"
    )
    func = tree.body[0]

    # return sum(values) の呼び出し対象を len(values) に差し替え（修正コード生成）
    ret = func.body[0]
    call = ret.value
    # 呼び出し对象 sum を len に差し替え（引数はそのまま残る）
    call.func = ast.parse("len", mode="eval").body
    # 型注釈の欠片など欠損ノードがあっても unparse できることを確認
    ast.fix_missing_locations(tree)

    new_src = ast.unparse(func)
    assert new_src == "def compute(values):\n    return len(values)", new_src
    print("[step4] 修正後関数の再生成: OK ->", repr(new_src))

    # 生成したコードが実際に動作することも確認
    ns = {}
    exec(compile(ast.parse(new_src), "<generated>", "exec"), ns)
    assert ns["compute"]([1, 2, 3]) == 3
    print("[step4] 生成コードの実行確認: OK")


def main():
    if sys.version_info < (3, 9):
        print("ast.unparse は Python 3.9 以降が必要です:", sys.version)
        sys.exit(1)

    print("Python:", sys.version.split()[0])
    step1_node_unparse()
    step2_module_roundtrip()
    step3_modified_expression()
    step4_modified_function()
    print("Success")


if __name__ == "__main__":
    main()
