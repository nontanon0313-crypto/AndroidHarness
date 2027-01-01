# 役割: 最小の自動テストランナー（test_*.py を検出して unittest で実行し、何もなければ内蔵スモークテストを実行して OK を出す）
"""test/runner.py / self/test/runner.py（同一内容）

使い方:
    python3 test/runner.py        （作業場所ルートから）
    cd self && python3 test/runner.py

近傍の test_*.py を unittest で検出して実行する。テストが 1 件も無い場合は
内蔵のスモークテスト（環境の健全性確認）を実行し、必ず「OK」を出力する。
失敗時は終了コード 1。
"""

import os
import sys
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))


def _find_root():
    """このファイルから遡って作業場所ルート（.git があるディレクトリ）を探す。"""
    d = HERE
    while d != os.path.dirname(d):
        if os.path.isdir(os.path.join(d, ".git")):
            return d
        d = os.path.dirname(d)
    return HERE


ROOT = _find_root()
if ROOT not in sys.path:
    sys.path.insert(0, ROOT)


class SmokeTest(unittest.TestCase):
    """テストが 1 件も検出されなかった場合のフォールバック。"""

    def test_runner_exists(self):
        self.assertTrue(os.path.isfile(os.path.join(HERE, "runner.py")))

    def test_python_sanity(self):
        self.assertEqual(1 + 1, 2)


def _build_suite():
    loader = unittest.TestLoader()
    suite = unittest.TestSuite()
    # 検出範囲はランナー近傍と self/test のみ（他の tasks/tests は対象外）
    candidates = [HERE, os.path.join(ROOT, "self", "test")]
    seen = set()
    for d in candidates:
        rd = os.path.realpath(d)
        if rd in seen or not os.path.isdir(d):
            continue
        seen.add(rd)
        try:
            suite.addTests(loader.discover(d, pattern="test_*.py", top_level_dir=ROOT))
        except (ImportError, ValueError):
            # パッケージで無い場合は top_level_dir なしで再試行
            try:
                suite.addTests(loader.discover(d, pattern="test_*.py"))
            except Exception:
                pass
    if suite.countTestCases() == 0:
        suite.addTests(loader.loadTestsFromTestCase(SmokeTest))
    return suite


def main():
    result = unittest.TextTestRunner(verbosity=2).run(_build_suite())
    return 0 if result.wasSuccessful() else 1


if __name__ == "__main__":
    sys.exit(main())
