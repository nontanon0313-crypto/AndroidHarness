# self/tools/diff_report.py の単体テスト（サンプル自己リポジトリで行数・compile 判定・壊れた差分の error 判定を検証）
import difflib
import importlib.util
import os
import pathlib
import shutil
import sys
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parent.parent
MODULE_PATH = ROOT / "self" / "tools" / "diff_report.py"
FIXTURE_DIR = ROOT / "tests" / "fixtures"

_spec = importlib.util.spec_from_file_location("diff_report", MODULE_PATH)
diff_report = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(diff_report)

if str(FIXTURE_DIR) not in sys.path:
    sys.path.insert(0, str(FIXTURE_DIR))
import sample_self_repo


class DiffReportTestBase(unittest.TestCase):
    """テストごとにサンプル自己リポジトリへ変更を加えて使う基底クラス。"""

    def setUp(self):
        scratch = ROOT / ".harness-scratch"
        scratch.mkdir(exist_ok=True)
        self.tmpdir = tempfile.mkdtemp(dir=scratch)
        self.paths = sample_self_repo.write_sample_repo(self.tmpdir)
        self.target = self.paths[0]  # alpha_module.py

    def tearDown(self):
        shutil.rmtree(self.tmpdir, ignore_errors=True)

    def make_diff(self, before_text, after_text):
        """before -> after の unified diff テキストを作る。"""
        return "".join(difflib.unified_diff(
            before_text.splitlines(keepends=True),
            after_text.splitlines(keepends=True),
            fromfile=self.target, tofile=self.target,
        ))


class TestLineCountsAndCompileOk(DiffReportTestBase):
    """行数が数えられ、反映後内容が compile を通る差分は ok 判定になることを検証する。"""

    def test_added_function_counts_and_compiles(self):
        """関数を1つ追加する差分で追加行数が数えられ compile が通る。"""
        with open(self.target, encoding="utf-8") as fh:
            before = fh.read()
        after = before + "\n\ndef clamp_safe(value):\n    return max(min(value, 10), 0)\n"
        diff_text = self.make_diff(before, after)

        report = diff_report.build_report(self.target, diff_text)

        self.assertEqual(report["status"], "ok")
        self.assertTrue(report["compile_passed"])
        self.assertEqual(report["added_lines"], 4)  # 空行2 + def + return
        self.assertEqual(report["removed_lines"], 0)
        self.assertIn("clamp_safe", report["functions"])
        self.assertIn("scale_ratio", report["functions"])  # 末尾の文脈で範囲が重なる
        self.assertIsNone(report["error"])

    def test_removed_lines_counted(self):
        """行を削除する差分で削除行数が数えられる。"""
        with open(self.target, encoding="utf-8") as fh:
            before = fh.read()
        after = before.replace("    if value > high:\n        return high\n", "")
        diff_text = self.make_diff(before, after)

        report = diff_report.build_report(self.target, diff_text)

        self.assertEqual(report["status"], "ok")
        self.assertEqual(report["removed_lines"], 2)
        self.assertEqual(report["added_lines"], 0)


class TestBrokenDiffGivesError(DiffReportTestBase):
    """壊れた差分は error 判定になることを検証する。"""

    def test_unparsable_diff_is_error(self):
        """@@ ヘッダを含まないただの文章は error 判定。"""
        report = diff_report.build_report(self.target, "これは差分ではありません\n")
        self.assertEqual(report["status"], "error")
        self.assertFalse(report["compile_passed"])
        self.assertTrue(report["error"])

    def test_context_mismatch_is_error(self):
        """前提行が一致しない差分（存在しない行を削除しようとする）は error 判定。"""
        broken_diff = (
            "--- a.py\n"
            "+++ b.py\n"
            "@@ -1,3 +1,1 @@\n"
            "-def nonexistent_function(value):\n"
            "-    return value\n"
            " ok\n"
        )
        report = diff_report.build_report(self.target, broken_diff)
        self.assertEqual(report["status"], "error")
        self.assertFalse(report["compile_passed"])
        self.assertTrue(report["error"])

    def test_syntax_broken_patch_is_error(self):
        """差分は適用できるが内容が壊れて compile を通らない場合は error 判定。"""
        with open(self.target, encoding="utf-8") as fh:
            before = fh.read()
        after = before + "\n\ndef broken(:\n    pass\n"
        diff_text = self.make_diff(before, after)

        report = diff_report.build_report(self.target, diff_text)

        self.assertEqual(report["status"], "error")
        self.assertFalse(report["compile_passed"])
        self.assertTrue(report["error"])


if __name__ == "__main__":
    unittest.main()
