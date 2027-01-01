#!/usr/bin/env python3
# 役割: tools/check_handbook_refs.py が無効な参照（無いファイル名・無いコマンド名）を落とすことを確かめる単体テスト
"""Tests for tools/check_handbook_refs.py.

A fake handbook sentence containing one nonexistent name must make the
checker fail (exit code 1, missing refs listed).  Both missing files and
missing commands must be caught, and a sentence whose references all
exist must pass.
"""

from __future__ import annotations

import contextlib
import importlib.util
import io
import shutil
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
TOOL_PATH = ROOT / "tools" / "check_handbook_refs.py"


def _load_tool():
    """Load tools/check_handbook_refs.py by path (no package needed)."""
    spec = importlib.util.spec_from_file_location("check_handbook_refs", TOOL_PATH)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


check_handbook_refs = _load_tool()


class TestMissingFileReference(unittest.TestCase):
    """存在しないファイル名を1つ書いた仮の文は不合格になる。"""

    FAKE_DOC = (
        "# 仮の手順書\n\n"
        "1. `docs/autonomy/DOES_NOT_EXIST_ANYWHERE.md` を開くこと。\n"
    )

    def test_missing_file_is_detected(self):
        missing = check_handbook_refs.find_missing(self.FAKE_DOC, base_dir=ROOT)
        names = [ref.name for ref in missing]
        self.assertIn("docs/autonomy/DOES_NOT_EXIST_ANYWHERE.md", names,
                      f"無いファイル名が検出されません: {missing}")

    def test_fake_doc_is_rejected(self):
        # main() が仮の文に対して失敗（exit code 1）になる。
        with tempfile.TemporaryDirectory() as tmp:
            doc = Path(tmp) / "fake.md"
            doc.write_text(self.FAKE_DOC, encoding="utf-8")
            stdout = io.StringIO()
            with contextlib.redirect_stdout(stdout):
                code = check_handbook_refs.main([str(doc), "--base", tmp])
        self.assertEqual(1, code, "無効な参照の文が合格になっていません")
        out = stdout.getvalue()
        self.assertIn("MISSING FILE", out)
        self.assertIn("DOES_NOT_EXIST_ANYWHERE.md", out)


class TestMissingCommandReference(unittest.TestCase):
    """存在しないコマンド名を1つ書いた仮の文は不合格になる。"""

    FAKE_DOC = (
        "# 仮の手順書\n\n"
        "1. `totally-not-a-real-command-xyzzy987 --check` を実行すること。\n"
    )

    def test_missing_command_is_detected(self):
        missing = check_handbook_refs.find_missing(self.FAKE_DOC)
        names = [ref.name for ref in missing]
        self.assertIn("totally-not-a-real-command-xyzzy987", names,
                      f"無いコマンド名が検出されません: {missing}")

    def test_fake_doc_is_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            doc = Path(tmp) / "fake.md"
            doc.write_text(self.FAKE_DOC, encoding="utf-8")
            stdout = io.StringIO()
            with contextlib.redirect_stdout(stdout):
                code = check_handbook_refs.main([str(doc)])
        self.assertEqual(1, code, "無効なコマンド参照の文が合格になっていません")
        self.assertIn("MISSING COMMAND", stdout.getvalue())


class TestExistingReferencesPass(unittest.TestCase):
    """実在する参照だけの文は合格する。"""

    def test_existing_file_and_command_pass(self):
        with tempfile.TemporaryDirectory() as tmp:
            (Path(tmp) / "real_note.md").write_text("メモ\n", encoding="utf-8")
            text = (
                "# 仮の手順書\n\n"
                "1. `real_note.md` を開くこと。\n"
                "2. `python3 --version` を実行すること。\n"
            )
            doc = Path(tmp) / "fake.md"
            doc.write_text(text, encoding="utf-8")
            stdout = io.StringIO()
            with contextlib.redirect_stdout(stdout):
                code = check_handbook_refs.main([str(doc), "--base", tmp])
        self.assertEqual(0, code, f"実在する参照で不合格: {stdout.getvalue()}")
        self.assertIn("OK", stdout.getvalue())


class TestExtraction(unittest.TestCase):
    def test_urls_are_not_file_references(self):
        text = "例: https://example.com/docs/page.md を見ること。"
        refs = check_handbook_refs.extract_refs(text)
        self.assertNotIn(check_handbook_refs.Ref("file", "page.md"), refs)
        self.assertNotIn(check_handbook_refs.Ref("file", "docs/page.md"), refs)

    def test_dedup_and_sort(self):
        text = "`a.py` と `b.md` と `a.py`\n"
        refs = check_handbook_refs.extract_refs(text)
        files = [ref.name for ref in refs if ref.kind == "file"]
        self.assertEqual(["a.py", "b.md"], files)


if __name__ == "__main__":
    unittest.main()
