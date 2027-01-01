# AST を使った簡易型ヒント不一致検知: 関数定義と呼び出しの型ヒントを ast で照合する
"""
Python の ast モジュールだけで、関数の「呼び出し」と「定義」の間のおおよその型不一致を検出する練習。

仕組み:
1. ast.parse で AST を得る。
2. 関数定義 (FunctionDef) から、引数名 -> 型ヒント の名前空間を作る（デコレータ/クラス内は簡略化）。
3. 呼び出し (Call) ごとに、引数名か位置で渡された実引数 ast 式を「推定型」に丸める。
4. 定義側の型ヒントと食い違えば mismatch として報告する。

推定型は字面量・f-string・変数などから粗略に決めるだけで、mypy のような本格的な推論はしない。
未知の型は "*"（ anything と相容する）として扱い、誤検知を減らす。

実行例:
    python3 ast_type_check_study.py
（組み込みのデモコードを自分でチェックして結果を表示する）
"""
import ast
import sys

# --------------------------------------------------------------------------
# 1. ast 式から「推定型名」を求める（粗略版）
# --------------------------------------------------------------------------
def estimate_type(node):
    """ast 式おおよその型名を返す。決まらなければ "*"。"""
    if isinstance(node, ast.Constant):
        if isinstance(node.value, bool):
            return "bool"
        if isinstance(node.value, int):
            return "int"
        if isinstance(node.value, float):
            return "float"
        if isinstance(node.value, str):
            return "str"
        if node.value is None:
            return "None"
    if isinstance(node, ast.List):
        return "list"
    if isinstance(node, ast.Tuple):
        return "tuple"
    if isinstance(node, ast.Dict):
        return "dict"
    if isinstance(node, ast.Set):
        return "set"
    if isinstance(node, ast.Name):
        # 変数名から推測はせず "*"（未知）扱い。名前が int 等と一致する場合のみ救う。
        if node.id in ("int", "str", "float", "bool", "list", "dict", "tuple", "set"):
            return node.id
    if isinstance(node, ast.Call):
        # 名前付きコンストラクタ呼び出しは戻り値の型として名刺を使う
        if isinstance(node.func, ast.Name) and node.func.id in (
            "int", "str", "float", "bool", "list", "dict", "tuple", "set",
        ):
            return node.func.id
    if isinstance(node, ast.JoinedStr):
        return "str"  # f-string
    if isinstance(node, ast.BinOp):
        # 数値演算は int+int -> int、それ else は "*"
        left = estimate_type(node.left)
        right = estimate_type(node.right)
        if node.op in (ast.Add, ast.Sub, ast.Mult):
            if left in ("int", "float") and right in ("int", "float"):
                return "float" if "float" in (left, right) else "int"
        if isinstance(node.op, (ast.Div, ast.FloorDiv, ast.Mod, ast.Pow)):
            return "*"
    return "*"


def type_name_to_set(node):
    """型ヒント AST（例: int, str, int | None, list[int]）を集合に正規化する。"""
    if node is None:
        return {"*"}
    if isinstance(node, ast.Name):
        return {node.id}
    if isinstance(node, ast.Constant) and node.value is None:
        return {"None"}
    if isinstance(node, ast.BinOp) and isinstance(node.op, ast.BitOr):
        # PEP 604: int | None
        out = type_name_to_set(node.left) | type_name_to_set(node.right)
        return out
    if isinstance(node, ast.Attribute):
        return {node.attr}
    if isinstance(node, ast.Subscript):
        # list[int] -> list
        base = node.value
        if isinstance(base, ast.Name):
            return {base.id}
    if isinstance(node, ast.Tuple):
        # タプル注記 (int, str) は和集合とみなす
        out = set()
        for elt in node.elts:
            out |= type_name_to_set(elt)
        return out
    if isinstance(node, ast.Index):  # 旧 Python 用
        return type_name_to_set(node.value)
    return {"*"}


def compatible(declared, actual):
    """宣言側型集合 declared と 実引数推定型 actual が両立するか。"""
    if "*" in declared or "*" in actual:
        return True  # 未知は問わない
    if actual in declared:
        return True
    # int は float に代入可能という緩いルール（Pep484 の数値塔）
    if "float" in declared and actual == "int":
        return True
    return False


# --------------------------------------------------------------------------
# 2. 関数定義を集める: 名前 -> [(引数名: 型集合), ...]（オーバーロード簡略）
# --------------------------------------------------------------------------
class FunctionTable:
    def __init__(self):
        self.funcs = {}   # name -> list of param-spec dicts
        self.module_vars = {}  # 変数名 -> 推定型（簡易: 代入から拾う）

    def add_function(self, node):
        params = []
        defaults = node.args.defaults
        # デフォルト値ありの引数は位置で後ろから対応付け
        pad = [None] * (len(node.args.args) - len(defaults)) + defaults
        for arg, dflt in zip(node.args.args, pad):
            t = type_name_to_set(arg.annotation)
            if t == {"*"} and dflt is not None:
                t = {estimate_type(dflt)}
            params.append({"name": arg.arg, "types": t})
        self.funcs.setdefault(node.name, []).append({
            "params": params,
            "returns": type_name_to_set(node.returns),
            "node": node,
        })

    def collect(self, tree):
        for node in ast.walk(tree):
            if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
                self.add_function(node)
            elif isinstance(node, ast.Assign):
                for tgt in node.targets:
                    if isinstance(tgt, ast.Name):
                        self.module_vars[tgt.id] = estimate_type(node.value)
        return self


# --------------------------------------------------------------------------
# 3. 呼び出し検査: 実引数を対応づくめて定義と突き合わせる
# --------------------------------------------------------------------------
def check_call(call, table, path):
    """Call ノード 1 つを検査し、不一致メッセージのリストを返す。"""
    problems = []
    fname = None
    if isinstance(call.func, ast.Name):
        fname = call.func.id
    elif isinstance(call.func, ast.Attribute):
        fname = call.func.attr
    if fname is None or fname not in table.funcs:
        return problems  # 未知の関数・メソッドはチェックしない

    for spec in table.funcs[fname]:
        params = spec["params"]
        pos_names = [p["name"] for p in params]
        # 実引数と定義引数を対応づける
        pairs = []  # (param-spec-or-None, arg-node, how)
        n_pos = 0
        for kw in call.args:
            if isinstance(kw, ast.Starred):
                continue  # *args 展開は検査しない
            name = pos_names[n_pos] if n_pos < len(pos_names) else None
            param = next((p for p in params if p["name"] == name), None)
            pairs.append((param, kw, "pos"))
            n_pos += 1
        for kw in call.keywords:
            if kw.arg is None:
                continue  # **kwargs 展開は検査しない
            param = next((p for p in params if p["name"] == kw.arg), None)
            pairs.append((param, kw.value, "kw"))

        for param, argnode, how in pairs:
            if param is None:
                continue
            declared = param["types"]
            actual = estimate_type(argnode)
            if not compatible(declared, actual):
                problems.append(
                    f"{path}: 呼び出し {fname}() の引数 '{param['name']}' に "
                    f"型 {actual!r} を渡 but 宣言は {sorted(declared)} ({how})"
                )
    return problems


def check_source(source, path="<source>"):
    """ソース文字列全体を検査し、問題リストを返す。"""
    tree = ast.parse(source)
    table = collect(tree)
    problems = []
    for node in ast.walk(tree):
        if isinstance(node, ast.Call):
            problems.extend(check_call(node, table, path))
    return problems


def collect(tree):
    return FunctionTable().collect(tree)


# --------------------------------------------------------------------------
# 4. デモ: 型不一致を含むサンプルコードをチェックする
# --------------------------------------------------------------------------
DEMO_SOURCE = '''
def greet(name: str, times: int) -> str:
    out = ""
    for _ in range(times):
        out += name
    return out

def add(a: int, b: int) -> int:
    return a + b

def show(item: float | None) -> None:
    pass

# --- ここから下はチェックしたい呼び出し ---
greet("hello", 3)      # OK
greet(42, "many")      # NG: 第1引数 int <- str, 第2引数 str <- int
greet("hi", times=2)   # OK (キーワード指定)
add(1, 2)              # OK
add(1, "x")            # NG: b に str
show(None)             # OK (None 許可)
show("s")              # NG: str <- float | None
show(unknown_value)    # OK: 未知の型は判定しない
'''


def main():
    print("=== AST 簡易型ヒント不一致検知デモ ===")
    print("対象コード:")
    print("-" * 50)
    print(DEMO_SOURCE.strip())
    print("-" * 50)
    problems = check_source(DEMO_SOURCE, path="DEMO_SOURCE")
    if problems:
        print(f"検出: {len(problems)} 件の不一致")
        for p in problems:
            print("  -", p)
    else:
        print("不一致は検出されませんでした")

    # 期待どおり検出されるかの自己テスト
    expected_hits = 4  # greet の 2 件 + add の 1 件 + show の 1 件
    status = "OK" if len(problems) == expected_hits else "MISMATCH"
    print(f"\n自己テスト: 期待 {expected_hits} 件 / 実際 {len(problems)} 件 -> {status}")

    # 追加: コマンドラインでファイルが渡されればそちらも検査
    if len(sys.argv) > 1:
        for fn in sys.argv[1:]:
            with open(fn, encoding="utf-8") as f:
                probs = check_source(f.read(), path=fn)
            print(f"\n--- {fn}: {len(probs)} 件 ---")
            for p in probs:
                print("  -", p)
    return 0 if status == "OK" else 1


if __name__ == "__main__":
    sys.exit(main())
