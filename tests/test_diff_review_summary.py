#!/usr/bin/env python3
# 役割: diff_review_summary.py の単体テスト（tests/ の差分サンプルの既知の行が要約に出ることを検証）
import os
import shutil
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

import diff_review_summary as drs  # noqa: E402

SAMPLE_DIFF = ROOT / "tests" / "sample.patch"


class TestParseDiff(unittest.TestCase):
    def test_parse_sample_patch(self):
        """tests/sample.patch が 1 ファイル・行内訳を正しく返す。"""
        files = drs.parse_diff(SAMPLE_DIFF.read_text(encoding="utf-8"))
        self.assertEqual(len(files), 1)
        self.assertEqual(files[0]["path"], "self/diff_dataset/sample_after.py")
        self.assertEqual(len(files[0]["added"]), 2)
        self.assertEqual(len(files[0]["removed"]), 2)

    def test_detects_changed_function(self):
        """sample.patch の changed 関数名 greet が検出される。"""
        files = drs.parse_diff(SAMPLE_DIFF.read_text(encoding="utf-8"))
        self.assertIn("greet", files[0]["functions"])


class TestSummarize(unittest.TestCase):
    def test_summary_contains_known_lines(self):
        """tests/ で与えた差分の既知の行（greet と行数）が要約に出る。"""
        bullets = drs.summarize(SAMPLE_DIFF.read_text(encoding="utf-8"))
        text = "\n".join(bullets)
        self.assertIn("greet", text)
        self.assertIn("影響したファイル数: 1", text)
        self.assertIn("追加行: 2 行 / 削除行: 2 行", text)

    def test_summary_from_inline_diff(self):
        """インラインの統一差分でも既知の関数名と行数が要約に出る。"""
        diff = (
            "diff --git a/a.py b/a.py\n"
            "--- a/a.py\n"
            "+++ b/a.py\n"
            "@@ -1,2 +1,3 @@\n"
            " def keep():\n"
            "-old line\n"
            "+new line one\n"
            "+new line two\n"
        )
        text = "\n".join(drs.summarize(diff))
        self.assertIn("keep", text)
        self.assertIn("追加行: 2 行 / 削除行: 1 行", text)
        self.assertIn("影響したファイル数: 1", text)


class TestMainWritesOut(unittest.TestCase):
    def test_main_writes_summary_under_out(self):
        """main が out/ 配下へサマリを書き出し、既知の行を含む。"""
        # 検証環境では .harness-scratch が無い場合があるため、自分で作ってから使う。
        base = ROOT / ".harness-scratch"
        os.makedirs(base, exist_ok=True)
        tmp = tempfile.mkdtemp(dir=str(base))
        try:
            out_path = Path(tmp) / "summary.md"
            rc = drs.main([str(SAMPLE_DIFF), "--out", str(out_path)])
            self.assertEqual(rc, 0)
            self.assertTrue(out_path.exists())
            body = out_path.read_text(encoding="utf-8")
            self.assertIn("greet", body)
            self.assertIn("影響したファイル数: 1", body)
            self.assertIn("# 差分レビューサマリ", body)
        finally:
            shutil.rmtree(tmp, ignore_errors=True)


if __name__ == "__main__":
    unittest.main()
