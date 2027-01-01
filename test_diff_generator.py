# 役割: diff_generator.generate_unified_diff の出力形式を検証する unittest
import unittest

from diff_generator import generate_unified_diff


class TestUnifiedDiffFormat(unittest.TestCase):
    def test_simple_change_line2(self):
        old = "line1\nline2\nline3\n"
        new = "line1\nline2 modified\nline3\n"
        diff = generate_unified_diff(old, new)
        self.assertEqual(
            diff,
            "--- original\n"
            "+++ new\n"
            "@@ -1,3 +1,3 @@\n"
            " line1\n"
            "-line2\n"
            "+line2 modified\n"
            " line3\n",
        )

    def test_identical_inputs_give_empty_diff(self):
        text = "a\nb\nc\n"
        self.assertEqual(generate_unified_diff(text, text), "")

    def test_single_line_change_omits_count(self):
        # git style: count of 1 is omitted -> "@@ -1 +1 @@"
        diff = generate_unified_diff("old text\n", "new text\n")
        lines = diff.splitlines()
        self.assertEqual(lines[0], "--- original")
        self.assertEqual(lines[1], "+++ new")
        self.assertEqual(lines[2], "@@ -1 +1 @@")
        self.assertEqual(lines[3], "-old text")
        self.assertEqual(lines[4], "+new text")
        self.assertEqual(len(lines), 5)

    def test_added_lines_at_end(self):
        old = "a\nb\n"
        new = "a\nb\nc\nd\n"
        diff = generate_unified_diff(old, new)
        lines = diff.splitlines()
        self.assertEqual(lines[2], "@@ -1,2 +1,4 @@")
        self.assertEqual(lines[3:], [" a", " b", "+c", "+d"])

    def test_deleted_lines_at_start(self):
        old = "x\ny\nz\n"
        new = "z\n"
        diff = generate_unified_diff(old, new)
        lines = diff.splitlines()
        self.assertEqual(lines[0], "--- original")
        self.assertEqual(lines[1], "+++ new")
        self.assertEqual(lines[2], "@@ -1,3 +1 @@")
        self.assertEqual(lines[3:], ["-x", "-y", " z"])

    def test_two_hunks_with_header_gap(self):
        old = "".join(f"l{i}\n" for i in range(1, 21))  # l1..l20
        new_lines = [f"l{i}\n" for i in range(1, 21)]
        new_lines[1] = "CHANGED2\n"    # line 2
        new_lines[17] = "CHANGED18\n"  # line 18
        diff = generate_unified_diff(old, "".join(new_lines))
        hunks = [ln for ln in diff.splitlines() if ln.startswith("@@")]
        self.assertEqual(len(hunks), 2)
        self.assertEqual(hunks[0], "@@ -1,5 +1,5 @@")
        self.assertEqual(hunks[1], "@@ -15,6 +15,6 @@")

    def test_custom_labels(self):
        diff = generate_unified_diff("a\n", "b\n",
                                     old_name="file_a.py",
                                     new_name="file_b.py")
        self.assertTrue(diff.startswith("--- file_a.py\n+++ file_b.py\n"))

    def test_no_trailing_newline_handling(self):
        diff = generate_unified_diff("a\nb", "a\nB")
        lines = diff.splitlines()
        self.assertIn("-b", lines)
        self.assertIn("+B", lines)

    def test_empty_old_file(self):
        diff = generate_unified_diff("", "hello\n")
        lines = diff.splitlines()
        self.assertEqual(lines[2], "@@ -0,0 +1 @@")
        self.assertEqual(lines[3], "+hello")


if __name__ == "__main__":
    unittest.main()
