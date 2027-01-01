#!/usr/bin/env python3
# 役割: tools/lint_handbook_style.py が悪い文例を正しく指摘し、良い文例を通すことを確かめる単体テスト
"""Tests for tools/lint_handbook_style.py.

The bad sample (tests/fixtures/handbook_bad_sample.md) must trigger all
three rules (END_KOTO, HEADING_DEPTH, LONG_PARAGRAPH) and the good sample
must be clean.  main() must return exit code 1 for the bad file and 0 for
the good file.
"""

from __future__ import annotations

import contextlib
import importlib.util
import io
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
TOOL_PATH = ROOT / "tools" / "lint_handbook_style.py"
BAD_SAMPLE = ROOT / "tests" / "fixtures" / "handbook_bad_sample.md"
GOOD_SAMPLE = ROOT / "tests" / "fixtures" / "handbook_good_sample.md"


def _load_tool():
    """Load tools/lint_handbook_style.py by path (no package needed)."""
    spec = importlib.util.spec_from_file_location("lint_handbook_style", TOOL_PATH)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


lint_handbook_style = _load_tool()


def rules_of(issues):
    return [issue.rule for issue in issues]


class TestBadSample(unittest.TestCase):
    def setUp(self):
        self.assertTrue(BAD_SAMPLE.exists(), f"悪い文例が見つかりません: {BAD_SAMPLE}")
        self.issues = lint_handbook_style.lint_file(BAD_SAMPLE)

    def test_flags_missing_koto_ending(self):
        # 「設定を開きます」と「保存ボタンを押す。」は「こと」で終わらない。
        count = rules_of(self.issues).count(lint_handbook_style.RULE_END_KOTO)
        self.assertGreaterEqual(count, 2, f"END_KOTO の指摘が不足: {self.issues}")

    def test_flags_deep_heading(self):
        # 「#### 深すぎる見出し」は level 4 で深すぎる。
        self.assertIn(lint_handbook_style.RULE_HEADING_DEPTH, rules_of(self.issues),
                      f"HEADING_DEPTH の指摘が出ません: {self.issues}")

    def test_flags_long_paragraph(self):
        # 意図的に長く書いた段落が LONG_PARAGRAPH として指摘される。
        self.assertIn(lint_handbook_style.RULE_LONG_PARAGRAPH, rules_of(self.issues),
                      f"LONG_PARAGRAPH の指摘が出ません: {self.issues}")


class TestGoodSample(unittest.TestCase):
    def test_clean(self):
        self.assertTrue(GOOD_SAMPLE.exists(), f"良い文例が見つかりません: {GOOD_SAMPLE}")
        issues = lint_handbook_style.lint_file(GOOD_SAMPLE)
        self.assertEqual([], issues, f"良い文例で指摘が出ました: {issues}")


class TestLintTextEdgeCases(unittest.TestCase):
    def test_code_fences_are_ignored(self):
        text = "\n".join([
            "# 題",
            "",
            "```text",
            "1. 検査されない手順文",
            "#### 検査されない見出し",
            "```",
            "",
        ])
        self.assertEqual([], lint_handbook_style.lint_text(text))

    def test_step_continuation_lines_are_joined(self):
        # 手順文の続きの行を伴っても、「こと」で終われば通る。
        text = "\n".join([
            "1. 内容を保存する",
            "   こと。",
            "",
        ])
        self.assertEqual([], lint_handbook_style.lint_text(text))

    def test_custom_limits(self):
        text = "#### 見出し\n\n短い段落\n"
        issues = lint_handbook_style.lint_text(
            text, max_heading_depth=2, max_paragraph_chars=2)
        self.assertIn(lint_handbook_style.RULE_HEADING_DEPTH, rules_of(issues))
        self.assertIn(lint_handbook_style.RULE_LONG_PARAGRAPH, rules_of(issues))


class TestMainExitCodes(unittest.TestCase):
    def _run_main(self, path):
        stdout = io.StringIO()
        with contextlib.redirect_stdout(stdout):
            code = lint_handbook_style.main([str(path)])
        return code, stdout.getvalue()

    def test_bad_sample_exit_1(self):
        code, out = self._run_main(BAD_SAMPLE)
        self.assertEqual(1, code)
        self.assertIn("END_KOTO", out)
        self.assertIn("HEADING_DEPTH", out)
        self.assertIn("LONG_PARAGRAPH", out)

    def test_good_sample_exit_0(self):
        code, out = self._run_main(GOOD_SAMPLE)
        self.assertEqual(0, code)
        self.assertIn("OK", out)


if __name__ == "__main__":
    unittest.main()
