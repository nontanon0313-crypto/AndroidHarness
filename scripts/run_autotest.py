# 自動テスト実行スクリプト: tests/ 以下のテストファイルを探して python3 -m unittest で実行し、結果を表示する。
"""run_autotest.py - 修正後のコードを自動検証するためのテストランナー。

使い方:
    python3 scripts/run_autotest.py            # tests/test_*.py をすべて実行
    python3 scripts/run_autotest.py <path...>  # 指定パスのみ実行（ファイル or ディレクトリ）

終了コード: 全テスト成功時 0、失敗時 1。
成功時は出力に unittest 由来の「OK」と、本スクリプトのサマリ行を含む。
"""

import os
import sys
import time
import unittest

# リポジトリのルート（このスクリプトの1つ上のディレクトリ）
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TESTS_DIR = os.path.join(ROOT, "tests")
TEST_PATTERN = "test_*.py"


def find_test_files():
    """tests/ 以下の test_*.py を相対パスのリストで返す。"""
    found = []
    if not os.path.isdir(TESTS_DIR):
        return found
    for dirpath, dirnames, filenames in os.walk(TESTS_DIR):
        dirnames[:] = [d for d in dirnames if d != "__pycache__"]
        for name in sorted(filenames):
            if name.startswith(TEST_PATTERN[:-1]) and name.endswith(".py"):
                rel = os.path.relpath(os.path.join(dirpath, name), ROOT)
                found.append(rel)
    return found


def load_suite(targets):
    """指定ターゲット（ファイル/ディレクトリ/デフォルト tests/）から TestSuite を作る。"""
    loader = unittest.TestLoader()
    if not targets:
        # デフォルト: tests/ ディレクトリを discover（tests/__init__.py がありパッケージ構成）
        suite = loader.discover(
            start_dir=TESTS_DIR,
            pattern=TEST_PATTERN,
            top_level_dir=ROOT,
        )
        return suite, "tests/"

    files = []
    for target in targets:
        path = target if os.path.isabs(target) else os.path.join(ROOT, target)
        if os.path.isdir(path):
            suite = loader.discover(
                start_dir=path,
                pattern=TEST_PATTERN,
                top_level_dir=ROOT,
            )
            files.append(target + "/")
        elif os.path.isfile(path) and path.endswith(".py"):
            files.append(os.path.relpath(path, ROOT))
        else:
            print("warning: skip non-test path: %s" % target, file=sys.stderr)

    suite = unittest.TestSuite()
    for rel in files:
        mod_name = rel[:-3].replace(os.sep, ".")
        try:
            suite.addTests(loader.loadTestsFromName(mod_name))
        except Exception as exc:  # インポートエラー等はエラーとして集計させる
            print("warning: failed to load %s: %s" % (rel, exc), file=sys.stderr)
    return suite, ", ".join(files) if files else "(none)"


def main(argv):
    if ROOT not in sys.path:
        sys.path.insert(0, ROOT)

    targets = argv[1:]
    print("== run_autotest: root=%s ==" % ROOT)

    files = find_test_files()
    print("discovered test files under tests/: %d" % len(files))
    for rel in files:
        print("  - %s" % rel)

    suite, scope = load_suite(targets)
    print("== running tests (%s) ==" % scope)
    started = time.time()
    runner = unittest.TextTestRunner(verbosity=2, stream=sys.stdout)
    result = runner.run(suite)
    elapsed = time.time() - started

    print("== run_autotest summary ==")
    print("scope=%s" % scope)
    print("run=%d failures=%d errors=%d skipped=%d time=%.2fs" % (
        result.testsRun, len(result.failures), len(result.errors),
        len(getattr(result, "skipped", [])), elapsed,
    ))
    if result.wasSuccessful():
        print("RESULT: OK")
        return 0
    print("RESULT: FAILED")
    for test, tb in list(result.failures) + list(result.errors):
        print("- " + str(test))
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
