# 役割: pr_selfcheck の合格・行数超過・無関係ファイル混在の3ケースを unittest で確かめる。
import os
import sys
import unittest

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if ROOT not in sys.path:
    sys.path.insert(0, ROOT)

from self.autofix import pr_selfcheck  # noqa: E402


def _make_huge_diff(n_added: int) -> str:
    """型ヒント行のみで n_added 行分の追加を含む差分を作る。"""
    lines = [
        "diff --git a/self/big.py b/self/big.py",
        "--- a/self/big.py",
        "+++ b/self/big.py",
        "@@ -1,1 +1,%d @@" % (1 + n_added),
    ]
    for i in range(n_added):
        lines.append("+def func_%d(x: int) -> int:" % i)
    return "\n".join(lines) + "\n"


class TestPrSelfCheck(unittest.TestCase):
    def test_pass_case(self):
        """合格ケース: 1ファイル・行数以内・型ヒントのみ・テスト合格。"""
        diff = (
            "diff --git a/self/sample.py b/self/sample.py\n"
            "--- a/self/sample.py\n"
            "+++ b/self/sample.py\n"
            "@@ -1,2 +1,2 @@\n"
            "-def greet(name):\n"
            "+def greet(name: str) -> str:\n"
            "     return 'hi ' + name\n"
        )
        result = pr_selfcheck.check_diff(diff, tests_passed=True)
        self.assertTrue(result.ok)
        self.assertEqual(result.problems, [])
        self.assertEqual(len(result.files), 1)

    def test_line_limit_exceeded(self):
        """行数超過ケース: 100 行超の変更で不合格。"""
        diff = _make_huge_diff(120)
        result = pr_selfcheck.check_diff(diff, tests_passed=True)
        self.assertFalse(result.ok)
        self.assertTrue(
            any("変更行数" in p for p in result.problems),
            "行数超過の理由が列挙されていない: %r" % result.problems,
        )

    def test_unrelated_file_mixed_in(self):
        """無関係ファイル混在ケース: 3ファイル変更＋ドキュメント混入で不合格。"""
        diff = (
            "diff --git a/self/a.py b/self/a.py\n"
            "--- a/self/a.py\n"
            "+++ b/self/a.py\n"
            "@@ -1,1 +1,1 @@\n"
            "-def f(x):\n"
            "+def f(x: int) -> int:\n"
            "diff --git a/self/b.py b/self/b.py\n"
            "--- a/self/b.py\n"
            "+++ b/self/b.py\n"
            "@@ -1,1 +1,1 @@\n"
            "-def g(y):\n"
            "+def g(y: str) -> str:\n"
            "diff --git a/docs/readme.md b/docs/readme.md\n"
            "--- a/docs/readme.md\n"
            "+++ b/docs/readme.md\n"
            "@@ -1,1 +1,1 @@\n"
            "-old\n"
            "+new\n"
        )
        result = pr_selfcheck.check_diff(diff, tests_passed=True)
        self.assertFalse(result.ok)
        self.assertTrue(any("変更ファイル数" in p for p in result.problems))
        self.assertTrue(
            any("無関係なファイル" in p and "readme.md" in p for p in result.problems),
            "無関係ファイル混在の理由が列挙されていない: %r" % result.problems,
        )

    def test_tests_not_passed_is_failure(self):
        """テスト未合格なら不合格になる。"""
        diff = (
            "diff --git a/self/sample.py b/self/sample.py\n"
            "--- a/self/sample.py\n"
            "+++ b/self/sample.py\n"
            "@@ -1,1 +1,1 @@\n"
            "-def greet(name):\n"
            "+def greet(name: str) -> str:\n"
        )
        result = pr_selfcheck.check_diff(diff, tests_passed=False)
        self.assertFalse(result.ok)
        self.assertTrue(any("テスト" in p for p in result.problems))

    def test_non_type_hint_change_flagged(self):
        """型ヒント以外の修正行は理由に列挙される。"""
        diff = (
            "diff --git a/self/sample.py b/self/sample.py\n"
            "--- a/self/sample.py\n"
            "+++ b/self/sample.py\n"
            "@@ -1,1 +1,1 @@\n"
            "-return compute(x)\n"
            "+print(compute(x))\n"
        )
        result = pr_selfcheck.check_diff(diff, tests_passed=True)
        self.assertFalse(result.ok)
        self.assertTrue(
            any("型ヒント以外の修正" in p for p in result.problems),
            "型ヒント以外の修正が検出されていない: %r" % result.problems,
        )


if __name__ == "__main__":
    unittest.main()
