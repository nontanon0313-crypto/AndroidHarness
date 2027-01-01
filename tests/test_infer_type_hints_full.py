"""suggest() 既定値・引数名・代入値の 3 手掛かりから型候補を返すテスト（関数・クラス・メソッドの計5ケース）。"""
import sys
import os
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
from self.tools.infer_type_hints import suggest


class TestSuggestFull(unittest.TestCase):
    def test_function_defaults(self):
        lines = [
            "def foo(a=1, b='x', flag=True):",
            "    pass",
        ]
        result = suggest(lines)
        self.assertEqual(result, ["bool", "int"])

    def test_name_suffix_hints(self):
        lines = [
            "def load(user_id, config_path, name):",
            "    pass",
        ]
        result = suggest(lines)
        # 名前だけから：user_id -> int, config_path -> str, name -> (接尾辞なし) 
        self.assertIn("int", result)
        self.assertIn("str", result)

    def test_assignment_value_inference(self):
        lines = [
            "def build(timeout):",
            "    timeout = 30",
            "    return timeout",
        ]
        result = suggest(lines)
        self.assertEqual(result, ["int"])

    def test_class_method_mixed_hints(self):
        lines = [
            "class Bar:",
            "    def baz(self, item_path, ratio=0.5):",
            "        item_path = '/tmp/x'",
            "        return ratio",
        ]
        result = suggest(lines)
        self.assertIn("str", result)
        self.assertIn("float", result)

    def test_max_two_deduped(self):
        lines = [
            "def qux(a=1, count=2, b=2.5, label='s', mode=True, items=[1]):",
            "    pass",
        ]
        result = suggest(lines)
        self.assertLessEqual(len(result), 2)
        self.assertEqual(len(result), len(set(result)))


if __name__ == "__main__":
    unittest.main()
