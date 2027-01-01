# 役割: 差分適用プレビュー機能（self/diff_previewer.py と self/tools/diff_preview.py）の単体テスト。
# 意図しないファイルパスの出力や、誤った diff 形式でのクラッシュ・誤集計を防ぐことを検証する。
import os
import shutil
import unittest

from self.diff_previewer import (
    DEMO_DIFF,
    check_hunk_applies,
    parse_hunks,
    preview,
    diff_two_files,
)
from self.tools.diff_preview import format_diff_preview, print_diff_preview

SAMPLE_DIFF = """--- a/example.py
+++ b/example.py
@@ -1,6 +1,7 @@
 def add(a, b):
-    return a - b
+    return a + b


 def main():
-    print(add(1, 2))
+    print(add(1, 2))  # fixed sign
"""

DEMO_SOURCE = [
    "def add(a, b):",
    "    return a - b",
    "",
    "",
    "def main():",
    "    print(add(1, 2))",
]


class TestParseHunks(unittest.TestCase):
    """parse_hunks: unified diff の hunk 分解が正しいか。"""

    def test_sample_diff_has_one_hunk(self):
        hunks = parse_hunks(SAMPLE_DIFF)
        self.assertEqual(len(hunks), 1)
        self.assertEqual(hunks[0]["old_start"], 1)
        self.assertEqual(hunks[0]["new_start"], 1)

    def test_hunk_body_counts(self):
        hunks = parse_hunks(SAMPLE_DIFF)
        body = hunks[0]["body"]
        adds = [ln for ln in body if ln.startswith("+")]
        dels = [ln for ln in body if ln.startswith("-")]
        self.assertEqual(len(adds), 2)
        self.assertEqual(len(dels), 2)

    def test_multiple_hunks(self):
        patch = (
            "--- a/f.py\n+++ b/f.py\n"
            "@@ -1,2 +1,2 @@\n x\n-a\n+b\n"
            "@@ -10,2 +10,3 @@\n y\n+y\n+z\n"
        )
        hunks = parse_hunks(patch)
        self.assertEqual(len(hunks), 2)
        self.assertEqual(hunks[0]["old_start"], 1)
        self.assertEqual(hunks[1]["old_start"], 10)
        self.assertEqual(hunks[1]["new_start"], 10)

    def test_empty_text_has_no_hunks(self):
        self.assertEqual(parse_hunks(""), [])
        self.assertEqual(parse_hunks("ただのテキスト\n"), [])


class TestCheckHunkApplies(unittest.TestCase):
    """check_hunk_applies: 文脈一致チェックの妥当性。"""

    def test_matching_source_is_applicable(self):
        hunks = parse_hunks(SAMPLE_DIFF)
        self.assertTrue(check_hunk_applies(DEMO_SOURCE, hunks[0]))

    def test_wrong_source_is_rejected(self):
        hunks = parse_hunks(SAMPLE_DIFF)
        wrong = ["完全な", "別の", "中身", "の", "ファイル"]
        self.assertFalse(check_hunk_applies(wrong, hunks[0]))

    def test_no_removes_is_always_applicable(self):
        hunk = {"old_start": 1, "new_start": 1, "header": "@@ -1,1 +1,2 @@", "body": ["+x"]}
        self.assertTrue(check_hunk_applies([], hunk))


class TestPreview(unittest.TestCase):
    """preview: 統計・表示内容・意図しないパスの混入がないか。"""

    def test_stats_line(self):
        out = preview(SAMPLE_DIFF)
        self.assertIn("hunk=1", out)
        self.assertIn("+2", out)
        self.assertIn("-2", out)

    def test_output_mentions_readonly(self):
        out = preview(SAMPLE_DIFF)
        self.assertIn("読み取り専用", out)

    def test_no_unintended_paths(self):
        # diff に現れないパスがプレビュー出力に漏れていないこと
        out = preview(SAMPLE_DIFF)
        for secret in ["/etc/", "/data/", "secret", "password"]:
            self.assertNotIn(secret, out)

    def test_only_diff_paths_appear(self):
        out = preview(SAMPLE_DIFF)
        # 入力 diff が指すパスはヘッダ表示として現れてよいが、他は出ない
        self.assertNotIn("bad_path.py", out)
        self.assertNotIn("no_such_file", out)

    def test_empty_diff_message(self):
        out = preview("")
        self.assertIn("diff が検出されませんでした", out)

    def test_with_source_marks_applicable(self):
        out = preview(SAMPLE_DIFF, DEMO_SOURCE)
        self.assertIn("適用可能", out)

    def test_with_wrong_source_marks_warning(self):
        wrong = ["x"] * 20
        out = preview(SAMPLE_DIFF, wrong)
        self.assertIn("文脈不一致に注意", out)

    def test_demo_diff_preview(self):
        out = preview(DEMO_DIFF, DEMO_SOURCE)
        self.assertIn("hunk=1", out)


class TestFormatDiffPreview(unittest.TestCase):
    """self.tools.diff_preview.format_diff_preview: 見出し・統計・警告。"""

    def test_header_contains_given_path_only(self):
        text = format_diff_preview("src/app.py", SAMPLE_DIFF)
        self.assertIn("差分プレビュー: src/app.py", text)
        # 渡されたパス以外のファイル名が勝手に見出しへ出ないこと
        self.assertNotIn("no_such", text)

    def test_stats(self):
        text = format_diff_preview("a.py", SAMPLE_DIFF)
        self.assertIn("+2 / -2", text)
        self.assertIn("1 個の hunk", text)

    def test_before_after_blocks(self):
        text = format_diff_preview("a.py", SAMPLE_DIFF)
        self.assertIn("【修正前（Old）】", text)
        self.assertIn("【修正後（New）】", text)
        self.assertIn("return a - b", text)
        self.assertIn("return a + b", text)

    def test_invalid_diff_warns_without_crash(self):
        bad = "これは diff ではありません\nただの文章です\n"
        text = format_diff_preview("x.py", bad)
        self.assertIn("警告", text)
        self.assertIn("プレビュー終了", text)

    def test_empty_diff_message(self):
        text = format_diff_preview("x.py", "")
        self.assertIn("差分は空です", text)

    def test_non_string_raises(self):
        with self.assertRaises(TypeError):
            format_diff_preview("x.py", 123)  # type: ignore[arg-type]

    def test_print_wrapper_writes_stdout(self, ):
        import io
        import contextlib
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            print_diff_preview("a.py", SAMPLE_DIFF)
        self.assertIn("差分プレビュー: a.py", buf.getvalue())


class TestDiffTwoFiles(unittest.TestCase):
    """diff_two_files: a/ と b/ 接頭辞の正しいパス生成（一時ディレクトリ使用）。"""

    @classmethod
    def setUpClass(cls):
        cls.dir = os.path.join(".harness-scratch", "test_diff_two_files")
        os.makedirs(cls.dir, exist_ok=True)
        cls.old = os.path.join(cls.dir, "old.py")
        cls.new = os.path.join(cls.dir, "new.py")
        with open(cls.old, "w", encoding="utf-8") as f:
            f.write("x = 1\ny = 2\n")
        with open(cls.new, "w", encoding="utf-8") as f:
            f.write("x = 1\ny = 3\n")

    @classmethod
    def tearDownClass(cls):
        shutil.rmtree(cls.dir, ignore_errors=True)

    def test_generated_diff_uses_a_b_prefix(self):
        import contextlib, io
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            patch = diff_two_files(self.old, self.new)
        self.assertTrue(patch.startswith("--- a/old.py"))
        self.assertIn("+++ b/new.py", patch)
        self.assertIn("-y = 2", patch)
        self.assertIn("+y = 3", patch)


if __name__ == "__main__":
    unittest.main()
