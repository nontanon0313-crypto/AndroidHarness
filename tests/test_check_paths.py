"""tools/check_paths.py の単体テスト。

一時フォルダ（ワークスペース内）にファイルを作り、存在判定が正しいことを
確かめる unittest 2件。
"""

import os
import tempfile
import unittest

from tools.check_paths import check_paths


class TestCheckPaths(unittest.TestCase):
    def setUp(self):
        # 一時フォルダはワークスペース内（tests/tmp_test）に作る
        base = os.path.join(os.path.dirname(os.path.abspath(__file__)), "tmp_test")
        os.makedirs(base, exist_ok=True)
        self.tmpdir = tempfile.mkdtemp(prefix="check_paths_", dir=base)

    def tearDown(self):
        for name in os.listdir(self.tmpdir):
            os.remove(os.path.join(self.tmpdir, name))
        os.rmdir(self.tmpdir)

    def test_existing_path(self):
        path = os.path.join(self.tmpdir, "exists.txt")
        with open(path, "w") as f:
            f.write("x")
        lines = check_paths([path])
        self.assertEqual(len(lines), 1)
        self.assertIn("存在する", lines[0])
        self.assertIn(path, lines[0])

    def test_missing_path(self):
        path = os.path.join(self.tmpdir, "missing.txt")
        self.assertFalse(os.path.exists(path))
        lines = check_paths([path])
        self.assertEqual(len(lines), 1)
        self.assertIn("しない", lines[0])
        self.assertIn(path, lines[0])


if __name__ == "__main__":
    unittest.main()
