# tests/test_scanner.py: hint_scanner の候補選定ロジック（存在・空・ヒント不足）を検証する
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))

from hint_scanner import (  # noqa: E402
    REASON_ALREADY_ANNOTATED,
    REASON_EMPTY,
    REASON_NOT_A_FILE,
    REASON_NO_FUNCTIONS,
    REASON_SYNTAX_ERROR,
    check_candidate,
    count_hint_gaps,
    is_effectively_empty,
    scan_candidates,
    scan_with_reasons,
)


def write_tmp(dirpath, name, content):
    path = os.path.join(dirpath, name)
    with open(path, "w", encoding="utf-8") as f:
        f.write(content)
    return path


class TestCheckCandidate(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.dir = self._tmp.name
        self.addCleanup(self._tmp.cleanup)

    def test_missing_file_rejected(self):
        ok, reason = check_candidate(os.path.join(self.dir, "nope.py"))
        self.assertFalse(ok)
        self.assertEqual(reason, REASON_NOT_A_FILE)

    def test_empty_file_rejected(self):
        path = write_tmp(self.dir, "empty.py", "")
        ok, reason = check_candidate(path)
        self.assertFalse(ok)
        self.assertEqual(reason, REASON_EMPTY)

    def test_whitespace_only_file_rejected(self):
        path = write_tmp(self.dir, "blank.py", "\n   \n\t\n")
        ok, reason = check_candidate(path)
        self.assertFalse(ok)
        self.assertEqual(reason, REASON_EMPTY)

    def test_syntax_error_rejected(self):
        path = write_tmp(self.dir, "bad.py", "def broken(:\n")
        ok, reason = check_candidate(path)
        self.assertFalse(ok)
        self.assertEqual(reason, REASON_SYNTAX_ERROR)

    def test_no_functions_rejected(self):
        path = write_tmp(self.dir, "consts.py", "X = 1\nY = 'a'\n")
        ok, reason = check_candidate(path)
        self.assertFalse(ok)
        self.assertEqual(reason, REASON_NO_FUNCTIONS)

    def test_fully_annotated_file_rejected(self):
        src = (
            "def add(a: int, b: int) -> int:\n"
            "    return a + b\n"
        )
        path = write_tmp(self.dir, "full.py", src)
        ok, reason = check_candidate(path)
        self.assertFalse(ok)
        self.assertEqual(reason, REASON_ALREADY_ANNOTATED)

    def test_unannotated_arg_accepted(self):
        src = "def add(a, b):\n    return a + b\n"
        path = write_tmp(self.dir, "partial.py", src)
        ok, reason = check_candidate(path)
        self.assertTrue(ok)
        self.assertEqual(reason, "ok")

    def test_missing_return_accepted(self):
        src = "def add(a: int, b: int):\n    return a + b\n"
        path = write_tmp(self.dir, "noreturn.py", src)
        ok, reason = check_candidate(path)
        self.assertTrue(ok)

    def test_async_function_missing_return_accepted(self):
        src = "async def fetch(url: str):\n    return url\n"
        path = write_tmp(self.dir, "async_.py", src)
        ok, reason = check_candidate(path)
        self.assertTrue(ok)

    def test_self_cls_not_counted(self):
        src = (
            "class C:\n"
            "    def m(self) -> int:\n"
            "        return 1\n"
        )
        path = write_tmp(self.dir, "cls.py", src)
        ok, reason = check_candidate(path)
        self.assertFalse(ok)
        self.assertEqual(reason, REASON_ALREADY_ANNOTATED)


class TestCountHintGaps(unittest.TestCase):
    def test_gaps_count(self):
        src = (
            "def f(a, b: int, *args, c=1, **kw) -> int:\n"
            "    return 1\n"
        )
        # 欠落: a, args, c, kw = 4
        self.assertEqual(count_hint_gaps(src), 4)

    def test_syntax_error_returns_none(self):
        self.assertIsNone(count_hint_gaps("def f(:\n"))

    def test_is_effectively_empty(self):
        self.assertTrue(is_effectively_empty(""))
        self.assertTrue(is_effectively_empty("  \n\t"))
        self.assertFalse(is_effectively_empty("x = 1"))


class TestScanCandidates(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.dir = self._tmp.name
        self.addCleanup(self._tmp.cleanup)

    def test_scan_filters_and_sorts_by_input_order(self):
        good1 = write_tmp(self.dir, "g1.py", "def f(a):\n    return a\n")
        empty = write_tmp(self.dir, "e.py", "")
        full = write_tmp(self.dir, "f.py", "def f(a: int) -> int:\n    return a\n")
        good2 = write_tmp(self.dir, "g2.py", "def g(x, y):\n    return x, y\n")
        missing = os.path.join(self.dir, "gone.py")
        result = scan_candidates([missing, empty, full, good1, good2])
        self.assertEqual(result, [good1, good2])

    def test_empty_input_returns_empty_list(self):
        self.assertEqual(scan_candidates([]), [])

    def test_scan_with_reasons_reports_each(self):
        good = write_tmp(self.dir, "g.py", "def f(a):\n    return a\n")
        empty = write_tmp(self.dir, "e.py", "  \n")
        results = scan_with_reasons([os.path.join(self.dir, "x.py"), empty, good])
        self.assertEqual(
            results,
            [
                (os.path.join(self.dir, "x.py"), REASON_NOT_A_FILE),
                (empty, REASON_EMPTY),
                (good, "ok"),
            ],
        )

    def test_all_rejected_returns_empty_list(self):
        empty = write_tmp(self.dir, "e.py", "")
        self.assertEqual(scan_candidates([empty]), [])


if __name__ == "__main__":
    unittest.main()
