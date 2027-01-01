# tests/fixtures/sample_self_repo.py の書き出し検証テスト。
import os
import py_compile
import sys
import tempfile
import unittest

try:
    # 作業場所の一番上から実行される標準的な読み込み方（tests/ をパッケージ化済み）。
    from tests.fixtures import sample_self_repo  # noqa: F401
except ImportError:
    # 直下からの実行など、最上位パスが通っていない環境向けのフォールバック。
    sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "fixtures"))
    import sample_self_repo  # noqa: E402


class SampleSelfRepoTest(unittest.TestCase):
    def test_writes_two_files_that_compile(self):
        scratch = os.path.join(os.path.dirname(os.path.dirname(__file__)), ".harness-scratch")
        os.makedirs(scratch, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=scratch) as base:
            repo_dir = os.path.join(base, "repo")
            paths = sample_self_repo.write_sample_repo(repo_dir)
            self.assertEqual(len(paths), 2)
            for name in sample_self_repo.SAMPLE_FILES:
                path = os.path.join(repo_dir, name)
                self.assertTrue(os.path.exists(path), path)
                with open(path, encoding="utf-8") as fh:
                    src = fh.read()
                compile(src, path, "exec")
                py_compile.compile(path, doraise=True)

    def test_sample_files_length_is_two(self):
        self.assertEqual(len(sample_self_repo.SAMPLE_FILES), 2)


if __name__ == "__main__":
    unittest.main()
