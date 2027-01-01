"""修正影響範囲解析: 関数名を指定すると、その関数を参照/呼び出しているファイル名と行番号を AST と grep で一覧化する。"""
import argparse
import importlib.util
import json
import os
import re
import sys

SKIP_DIRS = {".git", "__pycache__", ".harness-scratch", "node_modules", ".sandbox-work", "snapshots"}


def _load_std_ast():
    """標準ライブラリの ast を明示パスで読み込む。

    作業場所のルートに ast.py（互換シム）があると import ast がそこへ解決され、
    シム側の読み込みに失敗するとツール全体が動かない。名前解決に依存せず、
    既知の候補パスから真正の ast.py を直接探す。見つからなければ None を返し、
    呼び出し側が正規表現 (grep) モードへフォールバックする。
    """
    pyver = "python%d.%d" % sys.version_info[:2]
    candidates = []
    try:
        import sysconfig
        candidates.append(os.path.join(sysconfig.get_paths()["stdlib"], "ast.py"))
    except Exception:
        pass
    candidates.append(os.path.join(sys.prefix, "lib", pyver, "ast.py"))
    for env in ("PREFIX", "TERMUX_PREFIX"):
        p = os.environ.get(env)
        if p:
            candidates.append(os.path.join(p, "lib", pyver, "ast.py"))
    candidates.append("/usr/lib/%s/ast.py" % pyver)
    candidates.append("/usr/lib/python3/ast.py")
    for path in candidates:
        try:
            if path and os.path.isfile(path):
                spec = importlib.util.spec_from_file_location("ast", path)
                if spec is None or spec.loader is None:
                    continue
                mod = importlib.util.module_from_spec(spec)
                spec.loader.exec_module(mod)
                if hasattr(mod, "parse") and hasattr(mod, "NodeVisitor"):
                    return mod
        except Exception:
            continue
    return None


_ast = _load_std_ast()  # 標準 ast（見つからなければ None → grep モードにフォールバック）


def iter_py_files(root):
    """root 以下の .py ファイルのパスを返す。"""
    if os.path.isfile(root):
        yield os.path.normpath(root)
        return
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        for fn in sorted(filenames):
            if fn.endswith(".py"):
                yield os.path.normpath(os.path.join(dirpath, fn))


if _ast is None:
    FunctionRefFinder = None  # 標準 ast が無い環境: analyze_file が None を返し grep へ
else:

    class FunctionRefFinder(_ast.NodeVisitor):
        """AST を走査し、指定関数名の def / 呼び出し / 参照の位置を集める。"""

        def __init__(self, func_name):
            self.func_name = func_name
            self.refs = []  # (lineno, col, kind)  kind: def|call|ref
            self._seen = set()  # 同じ位置の重複記録 (call+ref 等) を避ける

        def _record(self, node, kind):
            key = (node.lineno, node.col_offset)
            if key in self._seen:
                return
            self._seen.add(key)
            self.refs.append((node.lineno, node.col_offset, kind))

        def visit_FunctionDef(self, node):
            if node.name == self.func_name:
                self._record(node, "def")
            # 引数のデフォルト値等も走査したいので generic_visit を続ける
            self.generic_visit(node)

        visit_AsyncFunctionDef = visit_FunctionDef

        def visit_Call(self, node):
            f = node.func
            if isinstance(f, _ast.Name) and f.id == self.func_name:
                self._record(f, "call")
            elif isinstance(f, _ast.Attribute) and f.attr == self.func_name:
                self._record(f, "call")
            self.generic_visit(node)

        def visit_Name(self, node):
            if node.id == self.func_name:
                self._record(node, "ref")
            self.generic_visit(node)

        def visit_Attribute(self, node):
            if node.attr == self.func_name:
                self._record(node, "ref")
            self.generic_visit(node)


def analyze_file(path, func_name):
    """1 ファイルを AST 解析し参照位置リストを返す。構文エラーなら None。"""
    if _ast is None or FunctionRefFinder is None:
        return None  # 標準 ast が無い環境では grep モードへ
    try:
        with open(path, "r", encoding="utf-8", errors="replace") as fh:
            src = fh.read()
        tree = _ast.parse(src, filename=path)
    except (SyntaxError, ValueError):
        return None
    finder = FunctionRefFinder(func_name)
    finder.visit(tree)
    return finder.refs


def grep_references(path, func_name):
    """AST で読めない場合のフォールバック。正規表現で行番号を返す。"""
    pat = re.compile(r"\b" + re.escape(func_name) + r"\b")
    results = []
    try:
        with open(path, "r", encoding="utf-8", errors="replace") as fh:
            for lineno, line in enumerate(fh, 1):
                if pat.search(line):
                    kind = "ref"
                    if re.search(r"^\s*(async\s+)?def\s+" + re.escape(func_name) + r"\b", line):
                        kind = "def"
                    elif re.search(r"\b" + re.escape(func_name) + r"\s*\(", line):
                        kind = "call"
                    results.append((lineno, 0, kind))
    except OSError:
        return None
    return results


def collect(root, func_name, use_grep=False):
    """全ファイルを走査し {path: [(lineno, col, kind), ...]} を返す。"""
    results = {}
    for path in iter_py_files(root):
        refs = None
        if not use_grep:
            refs = analyze_file(path, func_name)
            if refs is None:
                refs = grep_references(path, func_name)
        else:
            refs = grep_references(path, func_name)
        if refs:
            results[path] = refs
    return results


def print_text(results, func_name):
    """人間可読な出力。ファイル名と行番号を列表する。"""
    total = 0
    for path in sorted(results):
        refs = results[path]
        total += len(refs)
        print(f"{path}:")
        for lineno, _col, kind in refs:
            marker = {"def": "定義", "call": "呼び出し", "ref": "参照"}[kind]
            print(f"  L{lineno}  [{marker}]")
    print(f"\n合計: {len(results)} ファイル / {total} 箇所 (関数名: {func_name})")


def main(argv=None):
    parser = argparse.ArgumentParser(
        prog="impact_analyzer.py",
        description="関数名を指定すると、その関数を参照/呼び出しているファイル名と行番号を AST と grep で一覧化するツール",
    )
    parser.add_argument("func_name", help="影響を調べたい関数名")
    parser.add_argument("root", nargs="?", default=".", help="走査対象のパス (既定: カレントディレクトリ)")
    parser.add_argument("--grep", action="store_true", help="AST の代わりに正規表現 (grep 風) で検索する")
    parser.add_argument("--json", action="store_true", help="JSON 形式で出力する")
    parser.add_argument("--no-def", action="store_true", help="関数定義自身 (def) を結果から除外する")
    args = parser.parse_args(argv)

    if not os.path.exists(args.root):
        print(f"エラー: パスが存在しません: {args.root}", file=sys.stderr)
        return 2

    results = collect(args.root, args.func_name, use_grep=args.grep)
    if args.no_def:
        results = {p: [r for r in refs if r[2] != "def"] for p, refs in results.items()}
        results = {p: refs for p, refs in results.items() if refs}

    if args.json:
        payload = {
            "func_name": args.func_name,
            "root": args.root,
            "files": {p: [{"line": ln, "col": c, "kind": k} for ln, c, k in refs]
                      for p, refs in results.items()},
        }
        print(json.dumps(payload, ensure_ascii=False, indent=2))
    else:
        if not results:
            print(f"参照が見つかりません: {args.func_name} (対象: {args.root})")
        else:
            print_text(results, args.func_name)
    return 0


if __name__ == "__main__":
    sys.exit(main())
