# 差分パッチを一時ディレクトリにコピーして適用し、構文エラーが無いかを確認するシミュレーターテスト
import importlib.util
import os
import pathlib
import shutil
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parent.parent
SIMULATOR_PATH = ROOT / "self" / "patch_simulator.py"
TARGET_FILE = ROOT / "self" / "test_target.py"
PATCH_FILE = ROOT / "self" / "test.patch"

_spec = importlib.util.spec_from_file_location("patch_simulator", SIMULATOR_PATH)
patch_simulator = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(patch_simulator)


class TestDiffSimulator(unittest.TestCase):
    """一時ディレクトリでパッチを適用し、結果に構文エラーが無いかを検証する。"""

    def setUp(self):
        scratch = ROOT / ".harness-scratch"
        scratch.mkdir(exist_ok=True)
        self.tmpdir = tempfile.mkdtemp(prefix="diffsim_", dir=scratch)
        # self/ から対象ファイルとパッチを一時ディレクトリにコピーする
        self.target_copy = os.path.join(self.tmpdir, "test_target.py")
        self.patch_copy = os.path.join(self.tmpdir, "test.patch")
        shutil.copyfile(str(TARGET_FILE), self.target_copy)
        shutil.copyfile(str(PATCH_FILE), self.patch_copy)

    def tearDown(self):
        shutil.rmtree(self.tmpdir, ignore_errors=True)

    def test_patch_applied_result_has_no_syntax_error(self):
        """パッチ適用後の結果が有効な Python としてコンパイルできることを確認する。"""
        result = patch_simulator.simulate(self.target_copy, self.patch_copy)
        self.assertTrue(
            result.startswith("SUCCESS"),
            "パッチ適用シミュレーションに失敗しました: %s" % result,
        )

    def test_patched_result_is_valid_python(self):
        """apply_hunks の結果を手動でコンパイルし、構文エラーが無いことを確認する。"""
        with open(self.target_copy, "r", encoding="utf-8") as f:
            source_lines = f.read().splitlines()
        with open(self.patch_copy, "r", encoding="utf-8") as f:
            hunks = patch_simulator.parse_patch(f.read())
        new_lines = patch_simulator.apply_hunks(source_lines, hunks)
        patched_code = "\n".join(new_lines) + "\n"
        # compile が例外を投げないこと（構文エラーがないこと）を検証
        compile(patched_code, "patched_target.py", "exec")
        # 元の行が変更されていることも確認
        self.assertNotEqual(new_lines, source_lines)

    def test_missing_target_fails_gracefully(self):
        """対象ファイルが無い場合は FAILURE を返すことを確認する。"""
        missing = os.path.join(self.tmpdir, "does_not_exist.py")
        result = patch_simulator.simulate(missing, self.patch_copy)
        self.assertTrue(result.startswith("FAILURE"), result)

    def test_missing_patch_fails_gracefully(self):
        """パッチファイルが無い場合は FAILURE を返すことを確認する。"""
        missing = os.path.join(self.tmpdir, "no_such.patch")
        result = patch_simulator.simulate(self.target_copy, missing)
        self.assertTrue(result.startswith("FAILURE"), result)


if __name__ == "__main__":
    unittest.main()
