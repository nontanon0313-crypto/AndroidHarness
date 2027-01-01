# ast.get_source_segment でノードのソース範囲（行・列）を特定する練習・検証スクリプト

import ast

SAMPLE = '''\
def greet(name):
    message = "hello, " + name
    return message

x = greet("world")
'''


def get_segment_lines(source, node):
    """ノードが元のソースの何行目〜何行目（1-based）かを取得する。"""
    seg = ast.get_source_segment(source, node)
    assert seg is not None, "get_source_segment が None を返した"
    start_line = node.lineno
    end_line = node.end_lineno
    return start_line, end_line, seg


def main():
    tree = ast.parse(SAMPLE)

    # 1. FunctionDef ノード：def 行から関数本体の最后一行まで
    func = tree.body[0]
    assert isinstance(func, ast.FunctionDef)
    s1, e1, seg1 = get_segment_lines(SAMPLE, func)
    assert s1 == 1 and e1 == 3, f"FunctionDef 範囲が不正: {s1}-{e1}"
    assert seg1.startswith("def greet(name):"), "FunctionDef のセグメント先頭が不正"
    assert "return message" in seg1, "FunctionDef のセグメントに関数本体が含まれない"

    # 2. Assign ノードの値（文字列リテラル "world"）
    assign = tree.body[1]
    assert isinstance(assign, ast.Assign)
    lit = assign.value.args[0]
    s2, e2, seg2 = get_segment_lines(SAMPLE, lit)
    assert seg2 == '"world"', f"リテラルのセグメントが不正: {seg2!r}"
    assert s2 == 5, f"リテラルの行番号が不正: {s2}"

    # 3. 引数名ノード（1 行内の列範囲）: lineno == col_offset + 1 になる
    arg = func.args.args[0]
    seg3 = ast.get_source_segment(SAMPLE, arg)
    assert seg3 == "name", f"引数名のセグメントが不正: {seg3!r}"

    # 4. 式全体（name + "..." の Add 式）も取得できる
    msg_assign = func.body[0]
    add_expr = msg_assign.value
    seg4 = ast.get_source_segment(SAMPLE, add_expr)
    assert seg4 == '"hello, " + name', f"Add 式のセグメントが不正: {seg4!r}"

    # 5. ast.unparse（3.9+）はクォートを正規化するが、式としては get_source_segment
    #    と等価（AST が一致）であることを確認する
    def norm(expr_text):
        return ast.dump(ast.parse(expr_text, mode="eval").body)

    assert norm(ast.unparse(add_expr)) == norm(seg4), \
        "unparse と get_source_segment の式が等価でない"

    # 6. 列範囲（col_offset / end_col_offset）が lineno と組み合わせて位置を特定する
    #    "hello, " の開始位置は Assign 行の col_offset から数えられる
    str_node = add_expr.left
    prefix = "    message = "  # 4 スペース + "message = " の 14 文字
    assert str_node.lineno == 2
    assert str_node.col_offset == len(prefix), \
        f"リテラルの col_offset が不正: {str_node.col_offset}"
    seg6 = ast.get_source_segment(SAMPLE, str_node)
    assert seg6 == '"hello, "', f"文字列リテラルのセグメントが不正: {seg6!r}"

    # 7. 複数行にまたがるノードの end_lineno で正確に切り出す
    #    Return 文は単一行だが、IF 文のように複数行ノードでも end_lineno が正しい
    sample2 = "if True:\n    a = 1\n    b = 2\n"
    tree2 = ast.parse(sample2)
    if_node = tree2.body[0]
    s7, e7, seg7 = get_segment_lines(sample2, if_node)
    assert s7 == 1 and e7 == 3, f"IF 文の範囲が不正: {s7}-{e7}"
    assert seg7 == sample2.rstrip("\n"), "IF 文のセグメントが元ソースと一致しない"

    print("OK: ast.get_source_segment による行・列範囲特定を検証できた")


if __name__ == "__main__":
    main()
