"""secret_scan.py の単体テスト: キー風の高値は検出、正常な差分は 0 件。"""
import os
import sys
import unittest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '..')))

from secret_scan import scan_diff, format_report  # noqa: E402

RISKY_DIFF = """\
diff --git a/self/app.py b/self/app.py
index 111..222 100644
--- a/self/app.py
+++ b/self/app.py
@@ -1,2 +1,5 @@
 import os
+api_key = "Xk9m2Pq7Ls4Vb8Nw3Ty6Za1Cd"
+password = "***"
+contact = "taro.yamada@example.com"
"""

CLEAN_DIFF = """\
diff --git a/self/diff_dataset/sample_before.py b/self/diff_dataset/sample_after.py
index d53817d..13f90ff 100644
--- a/self/diff_dataset/sample_before.py
+++ b/self/diff_dataset/sample_after.py
@@ -1,3 +1,3 @@
-# Diff検証用：型ヒントなしのダミー関数
-def greet(name):
+# Diff検証用：型ヒントありのダミー関数
+def greet(name: str) -> str:
     return "Hello, " + name
"""


class ScanDiffTest(unittest.TestCase):
    def test_risky_diff_reports_all_lines(self):
        findings = scan_diff(RISKY_DIFF)
        lines = {f['line'] for f in findings}
        kinds = {f['kind'] for f in findings}
        # 3 行すべてが検出される（行 2: キー/パスワード、行 3: パスワード、行 4: メール）
        self.assertIn(2, lines)
        self.assertIn(3, lines)
        self.assertIn(4, lines)
        self.assertIn('long_key', kinds)
        self.assertIn('password', kinds)
        self.assertIn('email', kinds)

    def test_clean_diff_has_zero_findings(self):
        self.assertEqual(scan_diff(CLEAN_DIFF), [])

    def test_deleted_lines_are_not_scanned(self):
        diff = (
            '--- a/x.py\n+++ b/x.py\n@@ -1,1 +1,1 @@\n'
            '-password = "***"\n'
            '+x = 1\n'
        )
        self.assertEqual(scan_diff(diff), [])

    def test_format_report_empty(self):
        self.assertIn('0 件', format_report([]))

    def test_format_report_contains_line_and_kind(self):
        report = format_report(scan_diff(RISKY_DIFF))
        self.assertIn('キー風の高値', report)
        self.assertIn('2', report)


if __name__ == '__main__':
    unittest.main()
