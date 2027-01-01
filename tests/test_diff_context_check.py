# 役割: diff_context_check.py の単体テスト（正しい差分・行ずれ差分・別ファイル差分と CLI 出力を検証）
import difflib
import subprocess
import sys
import unittest
from pathlib import Path

from self.tools import diff_context_check

ROOT = Path(__file__).resolve().parents[1]

TARGET = "alpha\nbeta\ngamma\ndelta\nepsilon\n"
OTHER = "one\ntwo\nthree\nfour\nfive\nsix\nseven\n"


def make_diff(before: str, after: str) -> str:
    """before→after の unified diff を生成する（行番号付きの見本 diff）。"""
    lines = difflib.unified_diff(
        before.splitlines(keepends=True),
        after.splitlines(keepends=True),
        fromfile="a/sample.txt", tofile="b/sample.txt")
    return "".join(lines)


class TestCorrectDiff(unittest.TestCase):
    """正しい差分は全 hunk が一致し ok になること。"""

    def test_matching_diff_is_ok(self):
        after = "alpha\nbeta\nGAMMA\ndelta\nepsilon\n"
        diff = make_diff(TARGET, after)
        result = diff_context_check.check_context(TARGET, diff)
        self.assertTrue(result["ok"])
        self.assertEqual(result["mismatched"], 0)
        self.assertEqual(result["shifted"], 0)
        self.assertGreater(result["matched"], 0)
        for hunk in result["hunks"]:
            self.assertEqual(hunk["status"], "match")
            self.assertEqual(hunk["shift"], 0)


class TestShiftedDiff(unittest.TestCase):
    """対象ファイルの行数がずれた diff は shifted として検出されること。"""

    def test_shifted_lines_are_detected(self):
        after = "alpha\nbeta\nGAMMA\ndelta\nepsilon\n"
        diff = make_diff(TARGET, after)
        # diff の主張する位置より上に 3 行追加された状態の対象テキスト
        shifted_target = "new1\nnew2\nnew3\n" + TARGET
        result = diff_context_check.check_context(shifted_target, diff)
        self.assertFalse(result["ok"])
        self.assertGreater(result["shifted"], 0)
        self.assertEqual(result["mismatched"], 0)
        self.assertTrue(any(h["status"] == "shift" and h["shift"] == 3
                            for h in result["hunks"]))


class TestOtherFileDiff(unittest.TestCase):
    """別のファイルの差分は不一致として検出されること。"""

    def test_foreign_diff_is_mismatch(self):
        after = "one\ntwo\nTHREE\nfour\nfive\nsix\nseven\n"
        diff = make_diff(OTHER, after)
        result = diff_context_check.check_context(TARGET, diff)
        self.assertFalse(result["ok"])
        self.assertGreater(result["mismatched"], 0)
        self.assertTrue(any(h["status"] == "mismatch"
                            for h in result["hunks"]))


class TestCli(unittest.TestCase):
    """コマンド実行で context_ok / context_mismatch と件数が出ること。"""

    def _run_cli(self, target: str, diff: str):
        scratch = ROOT / ".harness-scratch"
        scratch.mkdir(exist_ok=True)
        t = scratch / "cli_target.txt"
        d = scratch / "cli_diff.patch"
        t.write_text(target, encoding="utf-8")
        d.write_text(diff, encoding="utf-8")
        script = ROOT / "self" / "tools" / "diff_context_check.py"
        r = subprocess.run([sys.executable, str(script), str(t), str(d)],
                           capture_output=True, text=True)
        return r

    def test_cli_ok(self):
        after = "alpha\nbeta\nGAMMA\ndelta\nepsilon\n"
        r = self._run_cli(TARGET, make_diff(TARGET, after))
        self.assertEqual(r.returncode, 0)
        self.assertIn("context_ok", r.stdout)

    def test_cli_mismatch(self):
        after = "one\ntwo\nTHREE\nfour\nfive\nsix\nseven\n"
        r = self._run_cli(TARGET, make_diff(OTHER, after))
        self.assertEqual(r.returncode, 1)
        self.assertIn("context_mismatch", r.stdout)
        self.assertIn("mismatched=", r.stdout)


if __name__ == "__main__":
    unittest.main()
