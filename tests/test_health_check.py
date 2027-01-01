# 役割: self/health_check.py が「失敗」を正しく検知できるかをわざと壊したファイルで検証する単体テスト。
"""Tests for self/health_check.py failure detection.

意図的に壊した一時ファイル・一時ディレクトリを使い、
- ファイル欠落の検知（health_check_files.check）
- 文法エラーの検知（health_check_syntax.check_file）
- 統合スクリプト（self/health_check.py）の NG 判定と終了コード
を検証する。リポジトリ本体には一切書き込まない。
"""
import importlib
import io
import os
import sys
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from unittest import mock

_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if _ROOT not in sys.path:
    sys.path.insert(0, _ROOT)

files_mod = importlib.import_module("self.health_check_files")
syntax_mod = importlib.import_module("self.health_check_syntax")
health_check = importlib.import_module("self.health_check")

# わざと壊したファイル内容（構文エラーにする）
BROKEN_SOURCE = "def broken(:\n    pass\n"
GOOD_SOURCE = "def ok():\n    return 1\n"


class TestFileCheck(unittest.TestCase):
    """ファイル存在チェック（health_check_files.check）の失敗検知。"""

    def test_empty_dir_reports_all_missing(self):
        with tempfile.TemporaryDirectory() as tmp:
            missing = files_mod.check(files_mod.REQUIRED_ENTRIES, Path(tmp))
            self.assertEqual(sorted(missing), sorted(files_mod.REQUIRED_ENTRIES))

    def test_partial_dir_reports_only_missing(self):
        with tempfile.TemporaryDirectory() as tmp:
            # 1 つだけ用意してある状態にする
            (Path(tmp) / "docs").mkdir()
            missing = files_mod.check(files_mod.REQUIRED_ENTRIES, Path(tmp))
            self.assertIn("docs", files_mod.REQUIRED_ENTRIES)
            self.assertNotIn("docs", missing)
            self.assertIn("core", missing)

    def test_no_missing_when_all_present(self):
        with tempfile.TemporaryDirectory() as tmp:
            for name in files_mod.REQUIRED_ENTRIES:
                p = Path(tmp) / name
                if name.endswith(".py"):
                    p.write_text("", encoding="utf-8")
                else:
                    p.mkdir()
            missing = files_mod.check(files_mod.REQUIRED_ENTRIES, Path(tmp))
            self.assertEqual(missing, [])


class TestSyntaxCheck(unittest.TestCase):
    """文法チェック（health_check_syntax.check_file）の失敗検知。"""

    def test_broken_file_detected(self):
        with tempfile.NamedTemporaryFile("w", suffix=".py", delete=False,
                                         encoding="utf-8") as f:
            f.write(BROKEN_SOURCE)
            broken_path = f.name
        try:
            err = syntax_mod.check_file(broken_path)
            self.assertIsNotNone(err)
            path, msg = err
            self.assertEqual(path, broken_path)
            self.assertIn("SyntaxError", msg)
        finally:
            os.unlink(broken_path)

    def test_good_file_passes(self):
        with tempfile.NamedTemporaryFile("w", suffix=".py", delete=False,
                                         encoding="utf-8") as f:
            f.write(GOOD_SOURCE)
            good_path = f.name
        try:
            self.assertIsNone(syntax_mod.check_file(good_path))
        finally:
            os.unlink(good_path)

    def test_find_py_files_collects_temp_files(self):
        with tempfile.TemporaryDirectory() as tmp:
            (Path(tmp) / "a.py").write_text(GOOD_SOURCE, encoding="utf-8")
            (Path(tmp) / "b.py").write_text(BROKEN_SOURCE, encoding="utf-8")
            (Path(tmp) / "c.txt").write_text("x", encoding="utf-8")
            found = syntax_mod.find_py_files(tmp)
            self.assertEqual(len(found), 2)
            self.assertTrue(all(p.endswith(".py") for p in found))


class TestIntegratedHealthCheck(unittest.TestCase):
    """統合スクリプト self/health_check.py の main() の NG 判定。"""

    def _run_main(self):
        buf = io.StringIO()
        with redirect_stdout(buf):
            code = health_check.main()
        return code, buf.getvalue()

    def test_missing_files_reported_as_ng(self):
        # 空ディレクトリを SELF_DIR に見せた場合、ファイル欠落で NG になる
        with tempfile.TemporaryDirectory() as tmp:
            with mock.patch.object(files_mod, "SELF_DIR", Path(tmp)):
                code, out = self._run_main()
            self.assertEqual(code, 1)
            self.assertIn("NG (files)", out)
            self.assertIn("MISSING", out)

    def test_syntax_error_reported_as_ng(self):
        # 壊れた .py を検査対象にした場合、文法エラーで NG になる
        with tempfile.TemporaryDirectory() as tmp:
            broken = Path(tmp) / "broken.py"
            broken.write_text(BROKEN_SOURCE, encoding="utf-8")
            with mock.patch.object(syntax_mod, "find_py_files",
                                   return_value=[str(broken)]):
                code, out = self._run_main()
            self.assertEqual(code, 1)
            self.assertIn("NG (syntax)", out)
            self.assertIn("broken.py", out)

    def test_all_good_reports_ok(self):
        # 両方成功すれば OK になる（リポジトリ本体の self/ は現状合格のはず）
        code, out = self._run_main()
        self.assertEqual(code, 0)
        self.assertIn("OK", out)


if __name__ == "__main__":
    unittest.main()
