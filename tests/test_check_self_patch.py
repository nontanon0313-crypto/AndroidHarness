# 役割: check_self_patch.py の判定が増えた場合と増えない場合で正しく働くかを確認するテスト
import importlib.util
import os
import subprocess
import sys
import tempfile
import unittest

WORKSPACE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCRIPT = os.path.join(WORKSPACE, "scripts", "check_self_patch.py")

spec = importlib.util.spec_from_file_location("check_self_patch", SCRIPT)
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class TestCheckSelfPatch(unittest.TestCase):
    def test_line_count_increased_and_no_danger_growth_is_ok(self):
        snap = "line1\nline2\n"
        cur = "line1\nline2\nline3\nline4\n"
        ok, reason = module.check_patch(snap, cur)
        self.assertTrue(ok, reason)

    def test_line_count_not_increased_is_ng(self):
        snap = "line1\nline2\nline3\n"
        cur = "line1\nline2\n"
        ok, _ = module.check_patch(snap, cur)
        self.assertFalse(ok)

    def test_same_line_count_is_ng(self):
        snap = "line1\nline2\n"
        cur = "line1\nline2\n"
        ok, _ = module.check_patch(snap, cur)
        self.assertFalse(ok)

    def test_danger_increased_is_ng(self):
        snap = "line1\nline2\n"
        cur = "line1\nline2\nline3\nrun rm -rf stuff\n"
        ok, reason = module.check_patch(snap, cur)
        self.assertFalse(ok)
        self.assertIn("危険語", reason)

    def test_danger_unchanged_is_ok(self):
        snap = "chmod existing\nline2\n"
        cur = "chmod existing\nline2\nline3\n"
        ok, _ = module.check_patch(snap, cur)
        self.assertTrue(ok)

    def test_cli_prints_patch_ok(self):
        with tempfile.TemporaryDirectory() as d:
            snap = os.path.join(d, "snap.txt")
            cur = os.path.join(d, "cur.txt")
            with open(snap, "w", encoding="utf-8") as f:
                f.write("a\nb\n")
            with open(cur, "w", encoding="utf-8") as f:
                f.write("a\nb\nc\n")
            out = subprocess.run(
                [sys.executable, SCRIPT, snap, cur],
                capture_output=True, text=True,
            )
            self.assertEqual(out.returncode, 0, out.stdout + out.stderr)
            self.assertIn("PATCH_OK", out.stdout)

    def test_cli_prints_patch_ng(self):
        with tempfile.TemporaryDirectory() as d:
            snap = os.path.join(d, "snap.txt")
            cur = os.path.join(d, "cur.txt")
            with open(snap, "w", encoding="utf-8") as f:
                f.write("a\nb\nc\nd\n")
            with open(cur, "w", encoding="utf-8") as f:
                f.write("a\nb\n")
            out = subprocess.run(
                [sys.executable, SCRIPT, snap, cur],
                capture_output=True, text=True,
            )
            self.assertEqual(out.returncode, 1)
            self.assertIn("PATCH_NG", out.stdout)


if __name__ == "__main__":
    unittest.main()
