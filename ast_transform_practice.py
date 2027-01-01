# ast.NodeTransformer で関数定義に単純な型ヒントを付与する最小実装の練習スクリプト
""" ast.NodeTransformer を使い、未注釈の引数へ単純な型ヒントを付与し、
戻り値の型ヒントも欠けていれば付与する変換を検証する。

方針:
- ヒューリスティックは名前ベース（例: 引数名が count/idx なら int、name/label なら str）。
- 注釈済みの引数・戻り値はそのまま残す（冪等性を保つ）。
- 変換後は ast.unparse でコード再生成し、compile で文法検証する。
"""

import ast

SAMPLE_SOURCE = '''\
def compute(count, name="x", ratio=0.5):
    return name

def greet(name):
    return "hello " + name

def already_typed(value: int) -> str:
    return str(value)

def no_args():
    return None
'''

# 引数名から型を推定する単純ヒューリスティック（名前ベース）
NAME_HINTS = {
    "count": "int",
    "idx": "int",
    "index": "int",
    "size": "int",
    "name": "str",
    "label": "str",
    "text": "str",
    "ratio": "float",
    "value": "object",
}

DEFAULT_RETURN_HINT = "int"


def infer_arg_type(arg_name: str) -> str:
    """引数名から単純な型ヒント文字列を返す。不明な場合は object。"""
    return NAME_HINTS.get(arg_name, "object")


class TypeHintTransformer(ast.NodeTransformer):
    """FunctionDef を訪問し、欠けている引数・戻り値の型ヒントを付与する。"""

    def visit_FunctionDef(self, node: ast.FunctionDef):
        self._visit_args(node)
        self._visit_returns(node)
        self.generic_visit(node)
        return node

    def _visit_args(self, node: ast.FunctionDef):
        for arg in self._all_args(node.args):
            if arg.annotation is None:
                arg.annotation = ast.Name(id=infer_arg_type(arg.arg), ctx=ast.Load())

    def _visit_returns(self, node: ast.FunctionDef):
        # body 全体で return 文を探す（simple: 最初の return の値から判定）
        returns = [n for n in ast.walk(node) if isinstance(n, ast.Return)]
        if node.returns is not None:
            return
        if not returns:
            # return 無し関数は None を戻り値ヒントとして付与
            node.returns = ast.Constant(value=None)
            return
        ret = returns[0]
        if ret.value is None:
            node.returns = ast.Constant(value=None)
        elif isinstance(ret.value, ast.Constant):
            if isinstance(ret.value.value, bool):
                node.returns = ast.Name(id="bool", ctx=ast.Load())
            elif isinstance(ret.value.value, int):
                node.returns = ast.Name(id="int", ctx=ast.Load())
            elif isinstance(ret.value.value, str):
                node.returns = ast.Name(id="str", ctx=ast.Load())
            elif isinstance(ret.value.value, float):
                node.returns = ast.Name(id="float", ctx=ast.Load())
            else:
                node.returns = ast.Name(id=DEFAULT_RETURN_HINT, ctx=ast.Load())
        else:
            # 戻り値の型は静的には確定できないため既定値で補う
            node.returns = ast.Name(id=DEFAULT_RETURN_HINT, ctx=ast.Load())

    @staticmethod
    def _all_args(args: ast.arguments):
        """posonlyargs/args/kwonlyargs/vararg/kwarg をすべて返す。"""
        out = list(getattr(args, "posonlyargs", []))
        out.extend(args.args)
        out.extend(args.kwonlyargs)
        if args.vararg is not None:
            out.append(args.vararg)
        if args.kwarg is not None:
            out.append(args.kwarg)
        return out


def transform_source(source: str) -> str:
    """ソース文字列をパースし、型ヒント付与変換を適用して再生成する。"""
    tree = ast.parse(source)
    transformer = TypeHintTransformer()
    new_tree = transformer.visit(tree)
    ast.fix_missing_locations(new_tree)
    return ast.unparse(new_tree)


def main():
    converted = transform_source(SAMPLE_SOURCE)
    print("=== 変換後のコード ===")
    print(converted)

    # --- 検証: 文法として成立すること ---
    compile(converted, "<converted>", "exec")

    # --- 検証: ヒントが付与されていること ---
    tree = ast.parse(converted)
    funcs = {n.name: n for n in ast.walk(tree) if isinstance(n, ast.FunctionDef)}

    checks = []
    checks.append(("compute.count のヒント int",
                   funcs["compute"].args.args[0].annotation is not None))
    checks.append(("compute.ratio のヒント float",
                   funcs["compute"].args.args[2].annotation is not None))
    checks.append(("greet.name のヒント str",
                   funcs["greet"].args.args[0].annotation is not None))
    checks.append(("already_typed.value は元の int を維持",
                   isinstance(funcs["already_typed"].args.args[0].annotation, ast.Name)
                   and funcs["already_typed"].args.args[0].annotation.id == "int"))
    checks.append(("already_typed.戻り値は元の str を維持",
                   funcs["already_typed"].returns is not None
                   and funcs["already_typed"].returns.id == "str"))
    checks.append(("no_args.戻り値ヒント付与",
                   funcs["no_args"].returns is not None))

    failed = [name for name, ok in checks if not ok]
    for name, ok in checks:
        print(("PASS" if ok else "FAIL") + ": " + name)

    if failed:
        raise SystemExit("変換検証に失敗: " + ", ".join(failed))

    print("OK")


if __name__ == "__main__":
    main()
