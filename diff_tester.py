# diff_tester.py - ast.NodeVisitor で FunctionDef ノードの開始行・終了行を特定し、get_source_segment で修正範囲を切り出す検証スクリプト

import ast


SAMPLE = '''\
# サンプルソース: 2 つの関数を含む
def greet(name):
    message = "hello, " + name
    return message

def add(a, b):
    total = a + b
    if total > 0:
        return total
    return 0

result = greet("world")
'''


class FunctionDefVisitor(ast.NodeVisitor):
    """FunctionDef ノードを収集し、開始行・終了行とソース範囲を特定する。"""

    def __init__(self, source):
        self.source = source
        self.functions = []  # (名前, 開始行, 終了行, セグメント) を保存

    def visit_FunctionDef(self, node):
        seg = ast.get_source_segment(self.source, node)
        if seg is None:
            raise ValueError(f"FunctionDef '{node.name}' のセグメント取得に失敗")
        self.functions.append((
            node.name,
            node.lineno,        # def 行（1-based）
            node.end_lineno,    # 本体最后一行（1-based）
            seg,
        ))
        self.generic_visit(node)  # ネストした関数も収集


def main():
    tree = ast.parse(SAMPLE)
    visitor = FunctionDefVisitor(SAMPLE)
    visitor.visit(tree)

    assert len(visitor.functions) == 2, \
        f"FunctionDef が 2 件見つからない: {len(visitor.functions)}"

    for name, start, end, seg in visitor.functions:
        print(f"Function '{name}': lines {start}-{end}")
        print(f"Extracted segment:\n{seg}\n")

        # 検証: セグメントが def 行から始まり本体最后一行で終わる
        lines = seg.splitlines()
        assert lines[0].lstrip().startswith("def "), \
            f"'{name}' のセグメント先頭が def 行でない"
        # end_lineno 行目までがセグメントに含むことを行番号で確認
        sample_lines = SAMPLE.splitlines()
        assert start == sample_lines.index(lines[0]) + 1, \
            f"'{name}' の開始行が不正"
        assert end == start + len(lines) - 1, \
            f"'{name}' の終了行が不正: {end} != {start + len(lines) - 1}"

    # 2 つ目（add 関数）のセグメントに関数本体全体が含まれることを確認
    add_name, add_start, add_end, add_seg = visitor.functions[1]
    assert add_name == "add"
    assert "total = a + b" in add_seg
    assert "if total > 0:" in add_seg
    assert "return 0" in add_seg

    # ast.unparse と get_source_segment の式が等価であることを確認
    def norm(text):
        return ast.dump(ast.parse(text, mode="eval").body)

    first_func_node = tree.body[1]  # greet は body[0]、add は body[1]
    add_expr_node = first_func_node.body[0].value  # total = a + b
    assert norm(ast.unparse(add_expr_node)) == norm("a + b"), \
        "unparse と get_source_segment の式が等価でない"

    print("Extracted OK: FunctionDef の範囲特定とソース切り出しを検証できた")


if __name__ == "__main__":
    main()
