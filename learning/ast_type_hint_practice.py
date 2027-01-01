# ast.NodeVisitor で FunctionDef の引数型ヒント有無を判定する練習スクリプト
"""FunctionDef を訪問し、各引数（posonlyargs/args/kwonlyargs/vararg/kwarg）ごとに
型ヒントの有無（node.annotation is not None）を判定して表示する。

注釈の文字列化は ast.unparse を使う（Python 3.9+ 前提）。
過去の教訓: ast.Name だけでなく ast.Constant（None 注釈や文字列注釈）も
正しく注釈として扱う。有無判定は annotation ノードそのものの None 比較で行う。
"""

import ast

SAMPLE_SOURCE = '''\
def hinted(a: int, b: str = "x", *args: int, c: float = 1.5, **kwargs: str) -> bool:
    return True


def no_hints(a, b, *args, **kwargs):
    return None


def defaults_only(x=1, y="two"):
    return x


def constant_annotations(value: None, note: "SomeType"):
    return value
'''


class TypeHintVisitor(ast.NodeVisitor):
    """FunctionDef を訪れ、引数ごとの型ヒント有無を self.report に蓄積する。"""

    def __init__(self):
        # list of (関数名, 行番号, 引数情報行の list)
        self.report = []

    def visit_FunctionDef(self, node: ast.FunctionDef):
        self.report.append((node.name, node.lineno, self._analyze(node.args)))
        self.generic_visit(node)

    # --- 内部ヘルパ ---

    def _analyze(self, args: ast.arguments):
        rows = []
        # posonlyargs と通常 args を連結して位置引数として扱う
        positional = list(getattr(args, "posonlyargs", [])) + list(args.args)
        defaults = list(args.defaults)
        pad = len(positional) - len(defaults)
        for i, arg in enumerate(positional):
            default = defaults[i - pad] if i >= pad else None
            rows.append(self._row(arg, default))
        if args.vararg is not None:
            rows.append(self._row(args.vararg, prefix="*"))
        kw_defaults = list(args.kw_defaults)
        for i, arg in enumerate(args.kwonlyargs):
            default = kw_defaults[i] if i < len(kw_defaults) else None
            rows.append(self._row(arg, default))
        if args.kwarg is not None:
            rows.append(self._row(args.kwarg, prefix="**"))
        return rows

    def _row(self, arg: ast.arg, default=None, prefix=""):
        # 有無判定は annotation ノードの有無。Constant（None 注釈・文字列注釈）も対象。
        has_hint = arg.annotation is not None
        return {
            "name": f"{prefix}{arg.arg}",
            "has_hint": has_hint,
            "annotation": ast.unparse(arg.annotation) if has_hint else "-",
            "default": ast.unparse(default) if default is not None else "-",
        }


def render_report(report):
    lines = []
    for name, lineno, rows in report:
        lines.append(f"関数 {name} (line {lineno})")
        for row in rows:
            hint_flag = "ヒント有" if row["has_hint"] else "ヒント無"
            lines.append(
                f"  - {row['name']:<8} {hint_flag}  "
                f"annotation={row['annotation']}  default={row['default']}"
            )
    return "\n".join(lines)


def main():
    tree = ast.parse(SAMPLE_SOURCE)
    visitor = TypeHintVisitor()
    visitor.visit(tree)
    print(render_report(visitor.report))
    print("AST_TYPE_HINT_PRACTICE_OK")


if __name__ == "__main__":
    main()
