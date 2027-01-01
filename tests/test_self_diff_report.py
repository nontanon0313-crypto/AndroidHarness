#!/usr/bin/env python3
"""self_diff_report.py の挙動を固定する unittest。一時ファイルは作業場所内に作成し後片付けする。"""
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

WORKSPACE = Path(__file__).resolve().parents[1]
SCRIPT = WORKSPACE / "scripts" / "self_diff_report.py"

sys.path.insert(0, str(WORKSPACE))
from scripts.self_diff_report import count_diff  # noqa: E402


class SelfDiffReportTest(unittest.TestCase):
    def setUp(self):
        scratch = WORKSPACE / ".harness-scratch"
        scratch.mkdir(exist_ok=True)
        self.tmp = Path(tempfile.mkdtemp(prefix="self_diff_test_", dir=scratch))

    def tearDown(self):
        for f in self.tmp.iterdir():
            f.unlink()
        self.tmp.rmdir()

    def _write(self, name, lines):
        path = self.tmp / name
        path.write_text("\n".join(lines) + ("\n" if lines else ""), encoding="utf-8")
        return path

    def test_identical_files(self):
        before = ["a", "b", "c"]
        self.assertEqual(count_diff(before, list(before)), (0, 0, 0))

    def test_pure_addition(self):
        before = ["a", "b"]
        after = ["a", "b", "c", "d"]
        self.assertEqual(count_diff(before, after), (2, 0, 0))

    def test_pure_deletion(self):
        before = ["a", "b", "c", "d"]
        after = ["a", "b"]
        self.assertEqual(count_diff(before, after), (0, 2, 0))

    def test_single_line_change(self):
        before = ["a", "b", "c"]
        after = ["a", "x", "c"]
        self.assertEqual(count_diff(before, after), (1, 1, 1))

    def test_unequal_replace_block(self):
        before = ["a", "b"]
        after = ["c"]
        self.assertEqual(count_diff(before, after), (1, 2, 1))

    def test_cli_output(self):
        before = self._write("before.txt", ["a", "b", "c"])
        after = self._write("after.txt", ["a", "x", "c", "d"])
        result = subprocess.run(
            [sys.executable, str(SCRIPT), str(before), str(after)],
            capture_output=True, text=True,
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("増えた行数: 2", result.stdout)
        self.assertIn("減った行数: 1", result.stdout)
        self.assertIn("変わった行数: 1", result.stdout)

    def test_cli_empty_file(self):
        before = self._write("before.txt", [])
        after = self._write("after.txt", ["only"])
        result = subprocess.run(
            [sys.executable, str(SCRIPT), str(before), str(after)],
            capture_output=True, text=True,
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("増えた行数: 1", result.stdout)
        self.assertIn("減った行数: 0", result.stdout)
        self.assertIn("変わった行数: 0", result.stdout)


if __name__ == "__main__":
    unittest.main()
