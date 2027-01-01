# 役割: self_patch_safety_rules.check_diff の単体テスト（良い差分3件・悪い差分3件）
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from self_patch_safety_rules import check_diff  # noqa: E402


# --- 良い差分（全条件を満たす） ---

# 1件目: 許可パス配下の .py で純追加のみ、行数も上限内
GOOD_1 = """\
diff --git a/self/hello.py b/self/hello.py
--- a/self/hello.py
+++ b/self/hello.py
@@ -1,3 +1,5 @@
 def hello():
     pass
+    print("hi")
+    return 1
"""

# 2件目: 2ファイルの純追加
GOOD_2 = """\
diff --git a/utils/a.py b/utils/a.py
--- a/utils/a.py
+++ b/utils/a.py
@@ -1,2 +1,3 @@
 x = 1
+y = 2
diff --git a/utils/b.py b/utils/b.py
--- a/utils/b.py
+++ b/utils/b.py
@@ -1,2 +1,3 @@
 z = 1
+w = 2
"""

# 3件目: 空差分（変更なし）
GOOD_3 = ""


# --- 悪い差分（いずれか1条件を満たさない） ---

# 4件目: 未許可パス
BAD_1 = """\
diff --git a/src/secret.py b/src/secret.py
--- a/src/secret.py
+++ b/src/secret.py
@@ -1,2 +1,3 @@
 x = 1
+y = 2
"""

# 5件目: 削除行数が 0 超
BAD_2 = """\
diff --git a/self/hello.py b/self/hello.py
--- a/self/hello.py
+++ b/self/hello.py
@@ -1,3 +1,3 @@
 def hello():
-    pass
+    print("hi")
"""

# 6件目: 変更行数が上限超過（51行追加）
BAD_3 = """\
diff --git a/self/big.py b/self/big.py
--- a/self/big.py
+++ b/self/big.py
@@ -1,1 +1,52 @@
 x = 1
""" + "".join(f"+line{i} = {i}\n" for i in range(51))


class TestGoodDiff(unittest.TestCase):
    """安全条件を満たす差分が ok=True を返す。"""

    def test_good_1_single_file_append(self):
        r = check_diff(GOOD_1)
        self.assertTrue(r.ok, r.reasons)
        self.assertEqual(r.reasons, [])

    def test_good_2_multi_file_append(self):
        r = check_diff(GOOD_2)
        self.assertTrue(r.ok, r.reasons)

    def test_good_3_empty_diff(self):
        r = check_diff(GOOD_3)
        self.assertTrue(r.ok, r.reasons)


class TestBadDiff(unittest.TestCase):
    """安全条件を満たさない差分が ok=False を返す。"""

    def test_bad_1_disallowed_path(self):
        r = check_diff(BAD_1)
        self.assertFalse(r.ok)
        self.assertTrue(any("未許可パス" in reason for reason in r.reasons))

    def test_bad_2_deletion_lines(self):
        r = check_diff(BAD_2)
        self.assertFalse(r.ok)
        self.assertTrue(any("削除行数" in reason for reason in r.reasons))

    def test_bad_3_exceeds_line_limit(self):
        r = check_diff(BAD_3)
        self.assertFalse(r.ok)
        self.assertTrue(any("変更行数" in reason for reason in r.reasons))


if __name__ == "__main__":
    unittest.main()
