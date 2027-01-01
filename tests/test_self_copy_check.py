# 役割: scripts/self_copy_check.py の照合結果（STALE / NO- / 無出力）を固定するテスト。
import importlib.util
import shutil
import tempfile
import unittest
from pathlib import Path

# scripts/self_copy_check.py を場所によらず直接読み込む（sys.path 非依存）
ROOT = Path(__file__).resolve().parent.parent
_SPEC = importlib.util.spec_from_file_location(
    "self_copy_check", ROOT / "scripts" / "self_copy_check.py"
)
scc = importlib.util.module_from_spec(_SPEC)
_SPEC.loader.exec_module(scc)


class SelfCopyCheckTest(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp, True)
        self.root = self.tmp / "root"
        self.self_dir = self.root / "self"
        (self.self_dir / "sub").mkdir(parents=True)

    def write(self, path, text):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")

    def test_identical_copy_has_no_output(self):
        # (c) 完全一致の場合: 何も出力しない
        self.write(self.root / "a.txt", "same\n")
        self.write(self.self_dir / "a.txt", "same\n")
        results = scc.check_copies(self.self_dir, self.root)
        self.assertEqual(results, [])
        self.assertEqual(scc.format_lines(results), [])

    def test_content_difference_is_stale(self):
        # (a) 内容差がある場合: STALE 行
        self.write(self.root / "b.txt", "new version\n")
        self.write(self.self_dir / "b.txt", "old version\n")
        results = scc.check_copies(self.self_dir, self.root)
        self.assertEqual([(k, str(r)) for k, r in results],
                         [(scc.STALE, "b.txt")])
        lines = scc.format_lines(results)
        self.assertEqual(lines, ["STALE self/b.txt"])

    def test_missing_main_is_no_line(self):
        # (b) 本体側が無い場合: NO- 行
        self.write(self.self_dir / "sub" / "c.txt", "only in self\n")
        results = scc.check_copies(self.self_dir, self.root)
        self.assertEqual([(k, str(r)) for k, r in results],
                         [(scc.NO_MAIN, "sub/c.txt")])
        lines = scc.format_lines(results)
        self.assertEqual(lines, ["NO-self/sub/c.txt"])

    def test_mixed_tree(self):
        # 混在ツリー: 同一は無出力、差は STALE、本体なしは NO-
        self.write(self.root / "same.txt", "x\n")
        self.write(self.self_dir / "same.txt", "x\n")
        self.write(self.root / "diff.txt", "main\n")
        self.write(self.self_dir / "diff.txt", "copy\n")
        self.write(self.self_dir / "orphan.txt", "no main\n")
        results = scc.check_copies(self.self_dir, self.root)
        kinds = {str(rel): kind for kind, rel in results}
        self.assertNotIn("same.txt", kinds)
        self.assertEqual(kinds["diff.txt"], scc.STALE)
        self.assertEqual(kinds["orphan.txt"], scc.NO_MAIN)
        # 出力は self 側相対パスの辞書順（diff.txt → orphan.txt）
        self.assertEqual(scc.format_lines(results),
                         ["STALE self/diff.txt", "NO-self/orphan.txt"])


if __name__ == "__main__":
    unittest.main()
