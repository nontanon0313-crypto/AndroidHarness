# test_file_selector.py — 修正候補ファイル選定ロジック(file_selector_base.select_files)のユニットテスト。
"""file_selector_base の選定ロジックを unittest で検証する。

役割:
  一時ディレクトリに fixture（正常ファイル・欠落ファイル・非 .py・除外ディレクトリ）
  を作成し、指定ディレクトリ内の .py ファイルが正しくスキャンされ、
  合致ファイルの「リスト」が期待どおり返るかを確認する。

実行:
  python3 -m unittest test_file_selector.py
"""

import os
import shutil
import tempfile
import unittest

import file_selector_base as fsb

# fixture 用のソース
CLEAN_SRC = '''\
"""Clean module with full hints."""


def add(a: int, b: int) -> int:
    """Return the sum."""
    return a + b
'''

DIRTY_SRC = '''\
def mul(a, b):
    x = a * b
    return x
'''

NO_FUNC_SRC = '''\
"""Module without functions."""

VALUE = 42
'''


class SelectFilesTest(unittest.TestCase):
    """select_files がディレクトリを走査しリストを返すことを検証する。"""

    def setUp(self) -> None:
        self.root = tempfile.mkdtemp(prefix="file_selector_test_")
        self._write("clean.py", CLEAN_SRC)
        self._write("dirty.py", DIRTY_SRC)
        self._write("no_func.py", NO_FUNC_SRC)
        self._write("notes.txt", "not python")          # 非 .py は無視
        self._write(os.path.join("__pycache__", "junk.py"), "no docstring\n")

    def tearDown(self) -> None:
        shutil.rmtree(self.root, ignore_errors=True)

    def _write(self, rel: str, content: str) -> str:
        path = os.path.join(self.root, rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(content)
        return path

    # -- iter_py_files: .py のみ・除外ディレクトリ除いてスキャン ----------

    def test_iter_py_files_lists_only_py_files(self) -> None:
        rels = sorted(fsb.normalize_rel(p, self.root)
                      for p in fsb.iter_py_files(self.root))
        self.assertEqual(rels, ["clean.py", "dirty.py", "no_func.py"])

    def test_iter_py_files_skips_pycache(self) -> None:
        rels = [fsb.normalize_rel(p, self.root)
                for p in fsb.iter_py_files(self.root)]
        self.assertNotIn(os.path.join("__pycache__", "junk.py"), rels)

    # -- select_files: リストが返る・合致が正しい --------------------------

    def test_select_files_returns_list(self) -> None:
        result = fsb.select_files(self.root)
        self.assertIsInstance(result, list)
        self.assertTrue(all(isinstance(r, fsb.FileInspection) for r in result))

    def test_default_patterns_selects_dirty_and_no_func(self) -> None:
        # デフォルトは全パターン。dirty(ヒント欠落)と no_func(関数なし)の両方が合致する。
        matched = {r.rel for r in fsb.select_files(self.root)}
        self.assertEqual(matched, {"dirty.py", "no_func.py"})

    def test_no_docstring_pattern(self) -> None:
        matched = {r.rel for r in fsb.select_files(self.root, patterns=["no_docstring"])}
        self.assertEqual(matched, {"dirty.py"})

    def test_missing_type_hints_pattern(self) -> None:
        matched = {r.rel for r in fsb.select_files(self.root, patterns=["missing_type_hints"])}
        self.assertEqual(matched, {"dirty.py"})

    def test_no_functions_pattern(self) -> None:
        matched = {r.rel for r in fsb.select_files(self.root, patterns=["no_functions"])}
        self.assertEqual(matched, {"no_func.py"})

    def test_empty_patterns_falls_back_to_all(self) -> None:
        # 不明なパターン名のみのときは全パターン扱いになる
        matched = {r.rel for r in fsb.select_files(self.root, patterns=["no_such_pattern"])}
        self.assertEqual(matched, {"dirty.py", "no_func.py"})

    def test_limit_caps_results(self) -> None:
        self.assertEqual(fsb.select_files(self.root, limit=0), [])
        self.assertEqual(len(fsb.select_files(self.root, limit=1)), 1)

    def test_results_sorted_by_reason_count_then_path(self) -> None:
        # dirty.py は全パターン合致で理由が最も多い → 先頭
        result = fsb.select_files(self.root)
        self.assertEqual(result[0].rel, "dirty.py")

    def test_broken_file_is_skipped(self) -> None:
        self._write("broken.py", "def (:\n")
        matched = {r.rel for r in fsb.select_files(self.root)}
        self.assertNotIn("broken.py", matched)
        self.assertEqual(matched, {"dirty.py", "no_func.py"})

    def test_empty_directory_returns_empty_list(self) -> None:
        empty = tempfile.mkdtemp(prefix="file_selector_empty_")
        try:
            self.assertEqual(fsb.select_files(empty), [])
        finally:
            shutil.rmtree(empty, ignore_errors=True)


if __name__ == "__main__":
    unittest.main()
