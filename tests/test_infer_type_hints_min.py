"""suggest() 既定値から型候補を返す最小版のユニットテスト（関数・クラス・メソッド）。"""
import sys
import os
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
from self.tools.infer_type_hints import suggest


class TestSuggestMin(unittest.TestCase):
    def test_function_defaults(self):
        lines = [
            "def foo(a=1, b='x', flag=True):",
            "    pass",
        ]
        result = suggest(lines)
        self.assertEqual(result, ["bool", "int"])

    def test_class_method_defaults(self):
        lines = [
            "class Bar:",
            "    def baz(self, x=[1, 2], ratio=0.5):",
            "        pass",
        ]
        result = suggest(lines)
        self.assertEqual(result, ["float", "list"])

    def test_multiple_defaults_capped_at_two(self):
        lines = [
            "def qux(a=1, b=2.5, c='s', d=True, e=[3, 4]):",
            "    pass",
        ]
        result = suggest(lines)
        # 文字列でソートして最大2件：[bool, float, int, list, str] → ["bool", "float"]
        self.assertEqual(result, ["bool", "float"])


if __name__ == "__main__":
    unittest.main()
