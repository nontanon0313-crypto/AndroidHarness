"""golden_diff_match のテスト: 小さな関数の型注釈1箇所の期待差分で一致と相違を確かめる。"""

import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))

from golden_diff_match import compare_diffs, describe, parse_diff_lines

# 小さな関数の型注釈1箇所の期待差分
# def greet(name): -> def greet(name: str) -> str:
GOLDEN_DIFF = """--- a/greet.py
+++ b/greet.py
@@ -1,2 +1,2 @@
-def greet(name):
+def greet(name: str) -> str:
     return name
"""

# 同じ期待差分に余計な1行（空行の追加）が混ざった自動差分
ACTUAL_DIFF_WITH_EXTRA = """--- a/greet.py
+++ b/greet.py
@@ -1,2 +1,3 @@
-def greet(name):
+def greet(name: str) -> str:
+
     return name
"""


class ParseDiffLinesTest(unittest.TestCase):
    def test_parse_extracts_added_and_removed(self):
        added, removed = parse_diff_lines(GOLDEN_DIFF)
        self.assertEqual(added, ["def greet(name: str) -> str:"])
        self.assertEqual(removed, ["def greet(name):"])

    def test_parse_ignores_headers_and_hunks(self):
        added, removed = parse_diff_lines(GOLDEN_DIFF)
        for line in added + removed:
            self.assertFalse(line.startswith("+++") or line.startswith("---"))


class CompareDiffsTest(unittest.TestCase):
    def test_identical_diff_matches(self):
        result = compare_diffs(GOLDEN_DIFF, GOLDEN_DIFF)
        self.assertTrue(result["match"])
        self.assertEqual(describe(result), "一致")

    def test_extra_line_reports_mismatch(self):
        result = compare_diffs(ACTUAL_DIFF_WITH_EXTRA, GOLDEN_DIFF)
        self.assertFalse(result["match"])
        # 余計な1行が「余計な追加行」として切り分けられる
        self.assertEqual(result["extra_added"], [""])
        self.assertEqual(result["missing_added"], [])
        self.assertEqual(result["extra_removed"], [])
        self.assertEqual(result["missing_removed"], [])
        self.assertIn("相違", describe(result))
        self.assertIn("余計な追加行", describe(result))

    def test_missing_line_reports_mismatch(self):
        # 自動差分から削除行が抜けている場合（足りない変更）
        actual = """--- a/greet.py
+++ b/greet.py
@@ -1,2 +1,2 @@
+def greet(name: str) -> str:
     return name
"""
        result = compare_diffs(actual, GOLDEN_DIFF)
        self.assertFalse(result["match"])
        self.assertEqual(result["missing_removed"], ["def greet(name):"])
        self.assertIn("足りない削除行", describe(result))


if __name__ == "__main__":
    unittest.main()
