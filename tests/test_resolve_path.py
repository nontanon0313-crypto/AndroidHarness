# tests for self/tools/resolve_path.py (resolve_path helper)
import os
import sys
import unittest

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# Support running from the workspace root (self/tools) or inside self/ (tools).
for _candidate in (
    os.path.join(ROOT, "self", "tools"),
    os.path.join(ROOT, "tools"),
):
    if os.path.isdir(_candidate) and _candidate not in sys.path:
        sys.path.insert(0, _candidate)

from resolve_path import resolve_path


class ResolvePathTest(unittest.TestCase):
    def test_absolute_path_unchanged(self):
        self.assertEqual(resolve_path("/data/local"), "/data/local")

    def test_relative_path_joined_with_base(self):
        result = resolve_path("sub/file.txt", base="/data/data")
        self.assertEqual(result, os.path.join("/data/data", "sub/file.txt"))

    def test_dotdot_normalized(self):
        result = resolve_path("b/../c", base="/base")
        self.assertEqual(result, "/base/c")

    def test_dot_normalized(self):
        result = resolve_path("./a/./b", base="/base")
        self.assertEqual(result, "/base/a/b")

    def test_base_defaults_to_cwd(self):
        cwd = os.getcwd()
        self.assertEqual(resolve_path("rel.txt"), os.path.join(cwd, "rel.txt"))

    def test_tilde_expanded(self):
        result = resolve_path("~/file.txt", base="/base")
        self.assertNotIn("~", result)
        self.assertTrue(result.startswith(os.path.expanduser("~")))

    def test_base_relative_to_cwd(self):
        cwd = os.getcwd()
        result = resolve_path("x.txt", base="relbase")
        self.assertEqual(result, os.path.join(cwd, "relbase", "x.txt"))

    def test_none_raises(self):
        with self.assertRaises(ValueError):
            resolve_path(None)

    def test_pathlike_accepted(self):
        import pathlib
        result = resolve_path(pathlib.PurePosixPath("/abs/path"))
        self.assertEqual(result, "/abs/path")


if __name__ == "__main__":
    unittest.main()

