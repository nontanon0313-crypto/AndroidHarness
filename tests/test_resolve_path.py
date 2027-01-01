# tests for self/tools/resolve_path.py (resolve_path helper)
# Import strategy: load the module directly from its file location so the
# test works from the workspace root and from inside self/.
import importlib.util
import os
import unittest


def _find_resolve_path_file():
    here = os.path.dirname(os.path.abspath(__file__))
    candidates = []
    # tests/ at workspace root -> ../self/tools/resolve_path.py
    # tests/ inside self/      -> ../tools/resolve_path.py
    candidates.append(os.path.normpath(os.path.join(here, os.pardir, "self", "tools", "resolve_path.py")))
    candidates.append(os.path.normpath(os.path.join(here, os.pardir, "tools", "resolve_path.py")))
    # Fallback: walk up from this file's directory looking for either layout.
    d = here
    for _ in range(6):
        d = os.path.dirname(d)
        if not d or d == os.path.dirname(d):
            break
        candidates.append(os.path.join(d, "self", "tools", "resolve_path.py"))
        candidates.append(os.path.join(d, "tools", "resolve_path.py"))
    for cand in candidates:
        if os.path.isfile(cand):
            return cand
    raise RuntimeError(
        "resolve_path.py not found; looked in:\n  " + "\n  ".join(candidates)
    )


def _load_resolve_path():
    path = _find_resolve_path_file()
    spec = importlib.util.spec_from_file_location("resolve_path", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


_resolve_path = _load_resolve_path()
resolve_path = _resolve_path.resolve_path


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
