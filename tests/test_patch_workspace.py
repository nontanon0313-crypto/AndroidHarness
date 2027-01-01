#!/usr/bin/env python3
# self/tools/patch_workspace.py の unittest: 隔離コピーが元ファイルを読んだまま成り立つか検証
import hashlib
import importlib.util
import os
import shutil
import tempfile
import unittest

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MODULE_PATH = os.path.join(ROOT, "self", "tools", "patch_workspace.py")


def _load_module():
    """self/tools/patch_workspace.py をパスから直接読み込む。"""
    spec = importlib.util.spec_from_file_location("patch_workspace", MODULE_PATH)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


def _sha256(path):
    with open(path, "rb") as f:
        return hashlib.sha256(f.read()).hexdigest()


class TestPatchWorkspace(unittest.TestCase):
    """prepare_workspace の隔离コピー挙動を検証する。"""

    def setUp(self):
        self.pw = _load_module()
        self.base = os.path.join(ROOT, ".harness-scratch", "test_patch_workspace")
        if os.path.exists(self.base):
            shutil.rmtree(self.base)
        os.makedirs(self.base)
        self.src = os.path.join(self.base, "src")
        self.dest = os.path.join(self.base, "dest")
        # 架空の自己リポジトリを作る
        os.makedirs(os.path.join(self.src, "sub"))
        os.makedirs(os.path.join(self.src, ".git"))
        os.makedirs(os.path.join(self.src, "__pycache__"))
        self.src_files = {
            "main.py": "print('main')\n",
            "sub/helper.py": "def helper():\n    return 42\n",
            ".git/config.py": "ignored = True\n",
            "__pycache__/cache.py": "ignored = True\n",
        }
        for rel, content in self.src_files.items():
            path = os.path.join(self.src, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8") as f:
                f.write(content)

    def tearDown(self):
        if os.path.exists(self.base):
            shutil.rmtree(self.base)

    def test_files_list_not_empty(self):
        """写し取りリストが空でないこと。"""
        result = self.pw.prepare_workspace(self.src, self.dest, delete_empty=False)
        self.assertTrue(len(result["files"]) > 0, "files リストが空")
        # .py のみ選ばれること（.git や __pycache__ は除外）
        for rel in result["files"]:
            self.assertTrue(rel.endswith(".py"))
            self.assertNotIn(".git", rel.split("/"))
            self.assertNotIn("__pycache__", rel.split("/"))
        self.assertIn("main.py", result["files"])
        self.assertIn("sub/helper.py", result["files"])

    def test_original_files_unchanged(self):
        """写し作業が元ファイルの内容が変わったまま成り立っていること。"""
        before = {}
        for root, dirs, files in os.walk(self.src):
            for name in files:
                p = os.path.join(root, name)
                before[p] = (os.path.getmtime(p), _sha256(p), os.path.getsize(p))

        result = self.pw.prepare_workspace(self.src, self.dest, delete_empty=False)
        self.assertTrue(len(result["files"]) > 0)

        after = {}
        for root, dirs, files in os.walk(self.src):
            for name in files:
                p = os.path.join(root, name)
                after[p] = (os.path.getmtime(p), _sha256(p), os.path.getsize(p))

        self.assertEqual(before, after, "元ファイルの内容・サイズ・mtime が変わった")
        # モジュール側の検証関数でも確認できる
        ok, changed = self.pw.verify_unchanged(result)
        self.assertTrue(ok, f"元ファイルが変更された: {changed}")

    def test_mapping_points_to_copies(self):
        """対応表の写し元に写し先が対応し、内容が一致していること。"""
        result = self.pw.prepare_workspace(self.src, self.dest, delete_empty=False)
        mapping = result["mapping"]
        self.assertTrue(len(mapping) > 0)
        for src_path, dst_path in mapping.items():
            self.assertTrue(os.path.isfile(src_path))
            self.assertTrue(os.path.isfile(dst_path))
            self.assertEqual(_sha256(src_path), _sha256(dst_path),
                             f"コピー内容が不一致: {src_path}")
            self.assertTrue(dst_path.startswith(os.path.abspath(self.dest)))

    def test_delete_empty_true_still_keeps_originals(self):
        """delete_empty=True でも元ファイルは削除・変更されないこと（安全側）。"""
        before = {}
        for root, dirs, files in os.walk(self.src):
            for name in files:
                p = os.path.join(root, name)
                before[p] = _sha256(p)

        result = self.pw.prepare_workspace(self.src, self.dest, delete_empty=True)
        self.assertTrue(len(result["files"]) > 0)

        for p, digest in before.items():
            self.assertTrue(os.path.isfile(p), f"元ファイルが消えた: {p}")
            self.assertEqual(_sha256(p), digest)

    def test_missing_src_raises(self):
        """存在しない写し元はエラーになること。"""
        with self.assertRaises(NotADirectoryError):
            self.pw.prepare_workspace(os.path.join(self.base, "no_such_dir"), self.dest)


if __name__ == "__main__":
    unittest.main()
