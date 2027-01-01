# 型ヒント差分適用後の構文・import検証ラッパー
import ast
import importlib.util
import json
import os
import sys


def check_syntax(path):
    """ast.parse による構文検査。成功時 None, 失敗時エラーメッセージを返す。"""
    try:
        with open(path, "r", encoding="utf-8") as f:
            source = f.read()
    except OSError as exc:
        return f"read failed: {exc.__class__.__name__}: {exc}"
    try:
        ast.parse(source, filename=path)
        return None
    except SyntaxError as exc:
        return f"syntax error: {exc.__class__.__name__}: {exc}"


def try_import(path):
    """spec_from_file_location + module_from_spec + exec_module での読み込み試行。

    成否を (import_ok, error) で返す。依存解決に失敗して import_ok=False
    になることは正常な結果として扱う。
    """
    module_name = os.path.splitext(os.path.basename(path))[0]
    parent_dir = os.path.dirname(os.path.abspath(path))

    # 自己import系テストが成功しやすくなるよう、親ディレクトリを一時追加
    added = False
    if parent_dir and parent_dir not in sys.path:
        sys.path.insert(0, parent_dir)
        added = True

    try:
        spec = importlib.util.spec_from_file_location(module_name, path)
        if spec is None or spec.loader is None:
            raise ImportError(f"cannot build module spec for {path}")
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        return True, None
    except Exception as exc:
        return False, f"import failed: {exc.__class__.__name__}: {exc}"
    finally:
        if added:
            try:
                sys.path.remove(parent_dir)
            except ValueError:
                pass


def main(argv):
    if len(argv) != 2:
        print("usage: verify_patch.py <path-to-py-file>", file=sys.stderr)
        return 2

    target = argv[1]
    result = {"target": target, "syntax_ok": False, "import_ok": False, "error": None}

    # (1) 構文検査。失敗なら JSON を出して終了（終了コード 0）
    syntax_error = check_syntax(target)
    if syntax_error is not None:
        result["error"] = syntax_error
        print(json.dumps(result))
        return 0
    result["syntax_ok"] = True

    # (2) モジュール読み込みの試行
    import_ok, import_error = try_import(target)
    result["import_ok"] = import_ok
    result["error"] = import_error

    # (3) 結果を JSON で標準出力へ（デフォルト区切り: "syntax_ok": true 形式）
    print(json.dumps(result))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
