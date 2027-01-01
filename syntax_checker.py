# 構文エラー自動検知器: 修正適用後の .py がインポート可能か（ast.parse / compileall）を確認する第一段階ガード
import argparse
import ast
import contextlib
import io
import os
import sys


def check_syntax(path):
    # 1 ファイルを ast.parse で検査する。正常なら True、SyntaxError・読み込み失敗なら False。
    try:
        with open(path, "r", encoding="utf-8") as fh:
            source = fh.read()
    except OSError:
        return False
    try:
        ast.parse(source, filename=path)
        return True
    except SyntaxError:
        return False


def check_file_compile(path):
    # 1 ファイルを compileall相当（ast.compile）で検査する。
    # 正常なら None、構文エラーならエラー内容を含む文字列を返す。
    try:
        with open(path, "r", encoding="utf-8") as fh:
            source = fh.read()
    except OSError as e:
        return "cannot read %s: %s" % (path, e)
    try:
        compile(source, path, "exec")
    except SyntaxError as e:
        return "%s:%s:%s: %s" % (path, e.lineno, e.offset, e.msg)
    except ValueError as e:
        return "%s: %s: %s" % (path, type(e).__name__, e)
    return None


def collect_files(paths):
    # 引数（ファイル or ディレクトリ）以下の全 .py を集める。存在しないパスは None を返す。
    files = []
    for p in paths:
        if os.path.isdir(p):
            for root, dirs, names in os.walk(p):
                dirs[:] = [d for d in dirs if d not in ("__pycache__", ".harness-scratch", ".git")]
                for n in sorted(names):
                    if n.endswith(".py"):
                        files.append(os.path.join(root, n))
        elif os.path.isfile(p):
            files.append(p)
        else:
            return None
    return files


def run_check(paths):
    # paths 以下の全 .py を検査する。返り値: (検査数, エラーリスト)
    files = collect_files(paths)
    if files is None:
        return None, ["path not found"]
    errors = []
    for f in files:
        err = check_file_compile(f)
        if err is not None:
            errors.append(err)
    return len(files), errors


def self_test():
    # 正常コードと構文エラーコードを一時ファイルに書き、検知できることを確認する。
    import tempfile
    with tempfile.TemporaryDirectory() as td:
        good = os.path.join(td, "good.py")
        bad = os.path.join(td, "bad.py")
        with open(good, "w", encoding="utf-8") as fh:
            fh.write("def ok(x):\n    return x + 1\n")
        with open(bad, "w", encoding="utf-8") as fh:
            fh.write("def broken(:\n    pass\n")
        n_good, errs_good = run_check([good])
        n_bad, errs_bad = run_check([bad])
        assert n_good == 1 and not errs_good, "valid file should pass: %r" % errs_good
        assert n_bad == 1 and errs_bad, "broken file should fail"


def build_parser():
    p = argparse.ArgumentParser(
        prog="syntax_checker.py",
        description="修正適用後の .py ファイルの構文検査（第一段階ガード）。"
                    "引数なしでは自己テストを実行する。",
    )
    p.add_argument("paths", nargs="*", help="検査対象のファイルまたはディレクトリ（省略時は自己テスト）")
    p.add_argument("--self-test", action="store_true", help="自己テストのみ実行")
    p.add_argument("-q", "--quiet", action="store_true", help="成功時の出力を抑止")
    return p


def main(argv=None):
    args = build_parser().parse_args(argv)
    if not args.paths and not args.self_test:
        # 引数なし: 自己テストを実行して OK を出力する
        self_test()
        print("OK: syntax_checker self-test passed (syntax checker works)")
        return 0
    if args.self_test:
        self_test()
        if not args.quiet:
            print("OK: self-test passed")
        return 0
    count, errors = run_check(args.paths)
    if count is None:
        print("ERROR: path not found", file=sys.stderr)
        return 2
    if errors:
        print("SYNTAX ERRORS found (%d files checked):" % count)
        for e in errors:
            print("  -", e)
        return 1
    if not args.quiet:
        print("OK: no syntax errors in %d file(s)" % count)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
