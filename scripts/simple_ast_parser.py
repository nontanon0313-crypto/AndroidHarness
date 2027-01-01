"""simple_ast_parser: self/ 内の Python ファイルから関数定義（名前と位置）を抽出する最小 AST パーサー。"""

import ast
import json
import sys
from pathlib import Path

# 解析対象のルート（このファイルの位置から self/ を指す）
SELF_ROOT = Path(__file__).resolve().parent.parent

# 解析から除外するディレクトリ
EXCLUDE_DIRS = {".harness-scratch", "__pycache__", ".git"}


def iter_python_files(root: Path):
    """root 配下の .py ファイルを辞書順に返す（除外ディレクトリはスキップ）。"""
    for path in sorted(root.rglob("*.py")):
        if EXCLUDE_DIRS & set(path.relative_to(root).parts):
            continue
        yield path


def extract_functions(path: Path):
    """Python ファイルから関数定義の (名前, 行番号, 引数リスト) のリストを返す。

    構文エラーになるファイルは None を返す。
    """
    try:
        source = path.read_text(encoding="utf-8")
        tree = ast.parse(source, filename=str(path))
    except (SyntaxError, UnicodeDecodeError):
        return None

    results = []
    for node in ast.walk(tree):
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            args = [a.arg for a in node.args.args]
            results.append({
                "name": node.name,
                "line": node.lineno,
                "end_line": node.end_lineno,
                "args": args,
            })
    return results


def analyze(root: Path = SELF_ROOT):
    """self/ 全体を走査し {相対パス: [関数情報...]} を返す。"""
    report = {}
    for path in iter_python_files(root):
        funcs = extract_functions(path)
        if funcs is None:
            continue  # 構文エラーファイルは静かにスキップ
        rel = path.relative_to(root).as_posix()
        report[rel] = funcs
    return report


def main():
    report = analyze()
    total_files = len(report)
    total_funcs = sum(len(v) for v in report.values())
    print(f"parsed files: {total_files}, functions: {total_funcs}")
    for rel in sorted(report):
        print(f"\n== {rel} ==")
        for f in report[rel]:
            args = ", ".join(f["args"])
            print(f"  {f['name']}({args})  L{f['line']}-L{f['end_line']}")

    # 機械可読な要約も出力（一部環境での確認用に JSON 形式）
    summary = {
        "files": total_files,
        "functions": total_funcs,
        "names": sorted({f["name"] for funcs in report.values() for f in funcs}),
    }
    print("\nSUMMARY_JSON=" + json.dumps(summary, ensure_ascii=False))
    print("DONE")
    return 0


if __name__ == "__main__":
    sys.exit(main())
