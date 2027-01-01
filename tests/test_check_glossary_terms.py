# 役割: check_glossary_terms.py の単体テスト（定義抜けを不合格とすること・実際の用語集と手順書の合格を確認）
import importlib.util
import subprocess
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
# tools/ はパッケージでないため、cwd に依存せず絶対パスで読み込む（他の tools 系テストと同じ方法）。
TOOL_PATH = ROOT / "tools" / "check_glossary_terms.py"
_spec = importlib.util.spec_from_file_location("check_glossary_terms", TOOL_PATH)
cgt = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(cgt)

SAMPLE_GLOSSARY = """# 用語集

## 用語

- **読む**: 写しを開いて現状を把握すること。
- **直す**: 最小差分で修正すること。
"""

# 本文は「読む」「直す」を使い、「出す」は使わない。
SAMPLE_BODY = "まず読む。それから直す。"


class TestParseGlossary(unittest.TestCase):
    """用語集の 1 語 1 行解析。"""

    def test_one_line_definitions_are_extracted(self):
        terms = cgt.parse_glossary(SAMPLE_GLOSSARY)
        self.assertEqual(terms["読む"], "写しを開いて現状を把握すること。")
        self.assertEqual(terms["直す"], "最小差分で修正すること。")

    def test_non_definition_lines_are_ignored(self):
        text = "# 見出し\n読む: 太字なしの行は定義扱いしない。\n- **直す**: 定義。\n"
        terms = cgt.parse_glossary(text)
        self.assertNotIn("読む", terms)
        self.assertIn("直す", terms)

    def test_empty_definition_is_not_a_definition(self):
        text = "- **読む**: \n- **直す**: 定義。\n"
        terms = cgt.parse_glossary(text)
        self.assertNotIn("読む", terms)
        self.assertIn("直す", terms)


class TestCheck(unittest.TestCase):
    """検査関数 check() の判定。"""

    def test_all_used_terms_defined_is_ok(self):
        report = cgt.check(SAMPLE_BODY, SAMPLE_GLOSSARY)
        self.assertTrue(report["ok"])
        self.assertEqual(report["missing"], [])
        self.assertEqual(sorted(report["used"]), sorted(["読む", "直す"]))

    def test_missing_definition_is_failure(self):
        """定義抜けは不合格になること（本テストの要点）。"""
        glossary = "- **読む**: 写しを開いて現状を把握すること。\n"
        report = cgt.check(SAMPLE_BODY, glossary)
        self.assertFalse(report["ok"])
        self.assertEqual(report["missing"], ["直す"])

    def test_empty_definition_counts_as_missing(self):
        glossary = "- **読む**: 写しを開く。\n- **直す**: \n"
        report = cgt.check(SAMPLE_BODY, glossary)
        self.assertFalse(report["ok"])
        self.assertEqual(report["missing"], ["直す"])

    def test_extra_glossary_terms_are_not_failure(self):
        """用語集に本文で使われない語があっても不合格にしない。"""
        glossary = SAMPLE_GLOSSARY + "- **枝**: 並行の作業線。\n"
        report = cgt.check(SAMPLE_BODY, glossary)
        self.assertTrue(report["ok"])
        self.assertEqual(report["unused"], ["枝"])

    def test_unused_body_term_is_not_checked(self):
        """本文にない用語の定義抜けは不合格にならない。"""
        glossary = "- **読む**: 写しを開く。\n"
        report = cgt.check("読むことだけする。", glossary)
        self.assertTrue(report["ok"])


class TestRealFiles(unittest.TestCase):
    """リポジトリの実際の用語集と手順書は合格すること。"""

    def test_real_glossary_and_guide_pass(self):
        glossary_text = cgt.DEFAULT_GLOSSARY.read_text(encoding="utf-8")
        body = cgt.DEFAULT_BODY.read_text(encoding="utf-8")
        report = cgt.check(body, glossary_text)
        self.assertTrue(report["ok"], f"定義抜け: {report['missing']}")
        self.assertGreaterEqual(len(report["used"]), 10)
        self.assertGreaterEqual(len(cgt.TRACKED_TERMS), 10)

    def test_tracked_terms_cover_key_words(self):
        """課題で挙がった語（枝・検証・打ち切り・引き継ぎ）が登録されていること。"""
        for term in ["枝", "検証", "打ち切り", "引き継ぎ"]:
            self.assertIn(term, cgt.TRACKED_TERMS)


class TestCli(unittest.TestCase):
    """CLI の終了コードと出力。"""

    def test_cli_ok_on_real_files(self):
        proc = subprocess.run(
            [sys.executable, str(ROOT / "tools" / "check_glossary_terms.py")],
            capture_output=True, text=True)
        self.assertEqual(proc.returncode, 0, proc.stdout + proc.stderr)
        self.assertIn("GLOSSARY OK", proc.stdout)

    def test_cli_fails_on_missing_definition(self):
        scratch = ROOT / ".harness-scratch"
        scratch.mkdir(exist_ok=True)
        bad = scratch / "test_glossary_missing.md"
        bad.write_text("# 用語集\n\n- **読む**: 写しを開く。\n", encoding="utf-8")
        try:
            proc = subprocess.run(
                [sys.executable, str(ROOT / "tools" / "check_glossary_terms.py"),
                 "--glossary", str(bad)],
                capture_output=True, text=True)
            self.assertEqual(proc.returncode, 1)
            self.assertIn("GLOSSARY FAIL", proc.stdout)
            self.assertIn("定義抜け", proc.stdout)
        finally:
            bad.unlink(missing_ok=True)


if __name__ == "__main__":
    unittest.main()
