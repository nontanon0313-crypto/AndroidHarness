"""役割: ast で FunctionDef を走査し、引数・戻り値に型ヒントがない関数を検出するスクリプト（試作）。"""
# 使い方:
#   python3 missing_hints.py            # デフォルト対象（self/ があれば self/、なければ cwd）を走査
#   python3 missing_hints.py <path>...  # 指定パス（ディレクトリ or .py ファイル）を走査
import ast
import os
import sys


def iter_python_files(root):
    """root 配下の .py ファイルを辞書順に返す（__pycache__・隠しディレクトリは除外）。"""
    if os.path.isfile(root):
        if root.endswith(".py"):
            yield root
        return
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = sorted(d for d in dirnames
                             if d != "__pycache__" and not d.startswith("."))
        for name in sorted(filenames):
            if name.endswith(".py"):
                yield os.path.join(dirpath, name)


def missing_hints_in_tree(tree, filename):
    """FunctionDef を走査し、ヒント欠落の情報を (ファイル, 行, 関数名, 不足項目リスト) のタプルで返す。"""
    results = []
    for node in ast.walk(tree):
        if not isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            continue
        missing = []
        # 引数: self / cls は対象外。デフォルト値のある引数も未ヒントとして扱う。
        all_args = list(node.args.posonlyargs) + list(node.args.args) \
            + list(node.args.kwonlyargs)
        if node.args.vararg is not None:
            all_args.append(node.args.vararg)
        if node.args.kwarg is not None:
            all_args.append(node.args.kwarg)
        untyped = []
        for a in all_args:
            if a.arg in ("self", "cls"):
                continue
            if a.annotation is None:
                untyped.append(a.arg)
        if untyped:
            missing.append("args(" + ", ".join(untyped) + ")")
        # 戻り値
        if node.returns is None:
            missing.append("returns")
        if missing:
            results.append((filename, node.lineno, node.name, missing))
    return results


def scan(paths):
    """複数パスを走査し、全検出結果のリストを返す。構文エラーは警告してスキップ。"""
    results = []
    for path in paths:
        for pyfile in iter_python_files(path):
            try:
                with open(pyfile, "r", encoding="utf-8") as f:
                    source = f.read()
                tree = ast.parse(source, filename=pyfile)
            except (SyntaxError, ValueError, OSError) as e:
                print(f"[skip] {pyfile}: parse error: {e}", file=sys.stderr)
                continue
            results.extend(missing_hints_in_tree(tree, pyfile))
    return results


def default_targets():
    """引数なし実行時の走査対象を決める。"""
    if os.path.isdir("self"):
        return ["self"]
    return ["."]


def main(argv):
    paths = argv[1:] if len(argv) > 1 else default_targets()
    results = scan(paths)
    for filename, lineno, name, missing in results:
        print(f"{filename}:{lineno}: def {name} -> missing: {', '.join(missing)}")
    print(f"Found {len(results)} function(s) missing type hints "
          f"in target(s): {', '.join(paths)}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
