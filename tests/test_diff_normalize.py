# 役割: diff_normalize.py の単体テスト（CRLF・行末空白・末尾改行の正規化と行数不変を検証）
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

import diff_normalize

# 完了条件の样例: CRLF と末尾空白を含まない整った差分。
CLEAN_DIFF = (
    "--- a/sample.txt\n"
    "+++ b/sample.txt\n"
    "@@ -1,3 +1,3 @@\n"
    " alpha\n"
    "-beta\n"
    "+BETA\n"
    " gamma\n"
)

# 荒い差分样例: CRLF、行末空白、末尾改行欠けを混ぜたもの。
DIRTY_DIFF = (
    "--- a/sample.txt\r\n"
    "+++ b/sample.txt\r\n"
    "@@ -1,3 +1,3 @@\r\n"
    " alpha   \t\r\n"
    "-beta\t\n"
    "+BETA \r\n"
    " gamma"  # 末尾改行なし
)


class TestCountLines(unittest.TestCase):
    """行数 counting の基本。"""

    def test_empty_is_zero(self):
        self.assertEqual(diff_normalize.count_lines(""), 0)

    def test_lf_lines(self):
        self.assertEqual(diff_normalize.count_lines("a\nb\n"), 2)
        self.assertEqual(diff_normalize.count_lines("a\nb"), 2)

    def test_trailing_newline_does_not_add_line(self):
        self.assertEqual(
            diff_normalize.count_lines("a\nb\n"),
            diff_normalize.count_lines("a\nb"),
        )


class TestNormalizeCleanDiff(unittest.TestCase):
    """完了条件: CRLF と末尾空白を含まない样例はそのまま、行数も同じ。"""

    def test_clean_diff_unchanged_and_same_line_count(self):
        before = diff_normalize.count_lines(CLEAN_DIFF)
        normalized, preserved = diff_normalize.normalize_and_verify(CLEAN_DIFF)
        self.assertTrue(preserved)
        self.assertEqual(normalized, CLEAN_DIFF)
        self.assertEqual(
            diff_normalize.count_lines(normalized), before)


class TestNormalizeDirtyDiff(unittest.TestCase):
    """荒い差分は正規化され、行数は変わらない。"""

    def test_dirty_diff_normalized(self):
        normalized, preserved = diff_normalize.normalize_and_verify(DIRTY_DIFF)
        self.assertTrue(preserved)
        self.assertNotIn("\r", normalized)
        self.assertEqual(
            normalized,
            "--- a/sample.txt\n"
            "+++ b/sample.txt\n"
            "@@ -1,3 +1,3 @@\n"
            " alpha\n"
            "-beta\n"
            "+BETA\n"
            " gamma\n",
        )

    def test_line_count_preserved(self):
        for text in (DIRTY_DIFF, CLEAN_DIFF, "", "\n", "only line"):
            with self.subTest(text=repr(text)):
                _, preserved = diff_normalize.normalize_and_verify(text)
                self.assertTrue(preserved)

    def test_idempotent(self):
        once = diff_normalize.normalize_diff_text(DIRTY_DIFF)
        twice = diff_normalize.normalize_diff_text(once)
        self.assertEqual(once, twice)

    def test_leading_whitespace_kept(self):
        text = "    indented line   \n"
        normalized = diff_normalize.normalize_diff_text(text)
        self.assertEqual(normalized, "    indented line\n")

    def test_empty_unchanged(self):
        self.assertEqual(diff_normalize.normalize_diff_text(""), "")


class TestNormalizeFile(unittest.TestCase):
    """ファイル上書きと CLI の Smoke テスト。"""

    def test_file_roundtrip(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "sample.diff"
            path.write_bytes(DIRTY_DIFF.encode("utf-8"))
            self.assertTrue(diff_normalize.normalize_file(path))
            data = path.read_bytes()
            self.assertNotIn(b"\r", data)
            self.assertTrue(data.endswith(b"\n"))

    def test_cli_stdin(self):
        proc = subprocess.run(
            [sys.executable, str(ROOT / "diff_normalize.py")],
            input=DIRTY_DIFF, capture_output=True, text=True)
        self.assertEqual(proc.returncode, 0, proc.stderr)
        self.assertNotIn("\r", proc.stdout)
        self.assertTrue(proc.stdout.endswith("\n"))


if __name__ == "__main__":
    unittest.main()
