# ast.NodeTransformer で FunctionDef の引数に型ヒントを付与して unparse する練習スクリプト
import ast

SOURCE = '''
def add(a, b):
    return a + b

def greet(name):
    print("hello", name)
    return None

def multiply(x, y=2):
    return x * y
'''

# 引数名から付与する型ヒントの対応表（練習用の単純なルール）
HINTS = {
    "a": "int", "b": "int",
    "name": "str",
    "x": "int", "y": "int",
}


class AddTypeHints(ast.NodeTransformer):
    """FunctionDef を見つけたら、引数に型ヒント（注釈）を追加する。"""

    def visit_FunctionDef(self, node):
        self.generic_visit(node)  # まず子ノードを再帰的に処理
        for arg in node.args.args:
            if arg.annotation is None and arg.arg in HINTS:
                # ast.Name で型名を表すノードを作る
                arg.annotation = ast.Name(id=HINTS[arg.arg], ctx=ast.Load())
                ast.copy_location(arg.annotation, arg)
                ast.fix_missing_locations(arg)
        # 引数に注釈が付いたのに戻り値の注釈が無い場合、int を付与する例
        if node.returns is None:
            node.returns = ast.Name(id="int", ctx=ast.Load())
            ast.fix_missing_locations(node)
        return node


def main():
    # 1) 文字列をパースして AST にする
    tree = ast.parse(SOURCE)
    print("--- 元ソース ---")
    print(SOURCE.strip())

    # 2) NodeTransformer で新しい AST に変換する
    transformer = AddTypeHints()
    new_tree = transformer.visit(tree)
    ast.fix_missing_locations(new_tree)

    # 3) 新しい AST を unparse してコード文字列に戻す
    new_source = ast.unparse(new_tree)
    print("--- 型ヒント付与後 (unparse) ---")
    print(new_source)

    # 4) 変換結果を検証する（簡易チェック）
    reparsed = ast.parse(new_source)
    for fn in [n for n in ast.walk(reparsed) if isinstance(n, ast.FunctionDef)]:
        assert all(a.annotation is not None for a in fn.args.args), f"{fn.name} に注釈なしの引数が残った"
        assert fn.returns is not None, f"{fn.name} に戻り値注釈がない"

    print("OK")


if __name__ == "__main__":
    main()
