# repro_check のテスト: 同じ入力2回の一致例と、1行が違う例の2通り。
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import repro_check

DIFF_BODY = """--- a/example.py
+++ b/example.py
@@ -1,3 +1,3 @@
 def add(a, b):
-    return a - b
+    return a + b
"""


class TestReproCheck(unittest.TestCase):
    def test_same_input_twice_reports_match(self):
        # 同じ入力から2回差分を作った例: 内容は同一なので「一致」
        with tempfile.TemporaryDirectory() as d:
            a = os.path.join(d, "diff_a.patch")
            b = os.path.join(d, "diff_b.patch")
            with open(a, "w", encoding="utf-8") as f:
                f.write(DIFF_BODY)
            with open(b, "w", encoding="utf-8") as f:
                f.write(DIFF_BODY)

            match, notes = repro_check.compare_files(a, b)
            self.assertTrue(match)
            self.assertEqual(notes, [])
            self.assertEqual(repro_check.format_report(match, notes), "一致")

    def test_one_line_difference_reports_lines(self):
        # 1行が違う例: 相違が行番号付きで出ること
        with tempfile.TemporaryDirectory() as d:
            a = os.path.join(d, "diff_a.patch")
            b = os.path.join(d, "diff_b.patch")
            other = DIFF_BODY.replace("return a + b", "return a * b")
            with open(a, "w", encoding="utf-8") as f:
                f.write(DIFF_BODY)
            with open(b, "w", encoding="utf-8") as f:
                f.write(other)

            match, notes = repro_check.compare_files(a, b)
            self.assertFalse(match)
            self.assertTrue(notes, "相違の説明が空ではいけない")
            # 行番号（6行目の +return 行の差）が説明に含まれること
            self.assertTrue(any("6" in n for n in notes), notes)
            report = repro_check.format_report(match, notes)
            self.assertIn("不一致", report)


if __name__ == "__main__":
    unittest.main()
