# 役割: self/autofix/patch_planner.py の入金（入力検証）と出力形式（差分列表）を確認する unittest。
"""patch_planner のテスト: 3 種の直し方（注釈追記・戻り値注釈修正・引数の型統一）と
入力検証、unified diff の出力形式を確かめる。実ファイルは読み込まない。"""

import unittest

from self.autofix import patch_planner as pp

#  Fixture: 検出スクリプトが対象にするサンプルソース（行列表）。
SAMPLE_SOURCE = [
    "def add(a, b):",                # 1: 戻り値注釈の追記対象
    "    return a + b",              # 2
    "",                              # 3
    "def greet(name):",              # 4: 引数の注釈追記対象
    '    return "hi " + name',       # 5
    "",                              # 6
    "def scale(x: int) -> str:",     # 7: 戻り値注釈の修正対象
    "    return str(x)",             # 8
    "",                              # 9
    "def process(x: int):",          # 10: 引数の型統一対象
    "    return x",                  # 11
]

SOURCES = {"sample.py": list(SAMPLE_SOURCE)}


class TestParseFindings(unittest.TestCase):
    """入力の入金: 正常系の解析と不正入力での ValueError。"""

    def test_parse_valid_lines(self):
        text = (
            "# comment\n"
            "\n"
            "sample.py:1:missing_return:add:-:int\n"
            "sample.py:4:missing_arg:name:-:str\n"
            "sample.py:7:wrong_return:scale:str:int\n"
            "sample.py:10:arg_mismatch:x:int:str\n"
        )
        findings = pp.parse_findings(text)
        self.assertEqual(len(findings), 4)
        self.assertEqual(findings[0].file, "sample.py")
        self.assertEqual(findings[0].lineno, 1)
        self.assertEqual(findings[0].kind, "missing_return")
        self.assertEqual(findings[0].actual, "int")
        self.assertEqual(findings[2].expected, "str")
        self.assertEqual(findings[3].name, "x")

    def test_parse_rejects_bad_kind(self):
        with self.assertRaises(ValueError):
            pp.parse_findings("sample.py:1:unknown_kind:f:-:int")

    def test_parse_rejects_bad_lineno(self):
        with self.assertRaises(ValueError):
            pp.parse_findings("sample.py:abc:wrong_return:f:int:int")
        with self.assertRaises(ValueError):
            pp.parse_findings("sample.py:0:wrong_return:f:int:int")

    def test_parse_rejects_wrong_field_count(self):
        with self.assertRaises(ValueError):
            pp.parse_findings("sample.py:1:wrong_return:f:int")

    def test_parse_rejects_missing_actual(self):
        with self.assertRaises(ValueError):
            pp.parse_findings("sample.py:7:wrong_return:scale:str:-")

    def test_parse_rejects_expected_on_missing_kind(self):
        # missing 系に期待型を書いた入力は入金エラー
        with self.assertRaises(ValueError):
            pp.parse_findings("sample.py:1:missing_return:add:str:int")

    def test_parse_rejects_missing_expected_on_fix_kinds(self):
        with self.assertRaises(ValueError):
            pp.parse_findings("sample.py:7:wrong_return:scale:-:int")


class TestStrategies(unittest.TestCase):
    """3 種の直し方の生成と最小差分の出力形式。"""

    def _plan(self, line):
        plans = pp.plan_from_text(line, sources=SOURCES)
        self.assertEqual(len(plans), 1)
        return plans[0]

    def test_add_annotation_return(self):
        p = self._plan("sample.py:1:missing_return:add:-:int")
        self.assertTrue(p.ok)
        self.assertEqual(p.strategy, "add_annotation")
        self.assertEqual(p.old_line, "def add(a, b):")
        self.assertEqual(p.new_line, "def add(a, b) -> int:")

    def test_add_annotation_arg(self):
        p = self._plan("sample.py:4:missing_arg:name:-:str")
        self.assertTrue(p.ok)
        self.assertEqual(p.strategy, "add_annotation")
        self.assertEqual(p.new_line, "def greet(name: str):")

    def test_fix_return(self):
        p = self._plan("sample.py:7:wrong_return:scale:str:int")
        self.assertTrue(p.ok)
        self.assertEqual(p.strategy, "fix_return")
        self.assertEqual(p.new_line, "def scale(x: int) -> int:")

    def test_unify_arg(self):
        p = self._plan("sample.py:10:arg_mismatch:x:int:str")
        self.assertTrue(p.ok)
        self.assertEqual(p.strategy, "unify_arg")
        self.assertEqual(p.new_line, "def process(x: str):")

    def test_diff_format(self):
        # unified diff の出力形式: ---/+++ 2 行 + @@ -l,1 +l,1 @@ + 本文 2 行
        p = self._plan("sample.py:7:wrong_return:scale:str:int")
        expected = (
            "--- a/sample.py\n"
            "+++ b/sample.py\n"
            "@@ -7,1 +7,1 @@\n"
            "-def scale(x: int) -> str:\n"
            "+def scale(x: int) -> int:\n"
        )
        self.assertEqual(p.diff(), expected)

    def test_all_three_strategies_in_one_report(self):
        text = (
            "sample.py:1:missing_return:add:-:int\n"
            "sample.py:7:wrong_return:scale:str:int\n"
            "sample.py:10:arg_mismatch:x:int:str\n"
        )
        plans = pp.plan_from_text(text, sources=SOURCES)
        self.assertEqual([p.strategy for p in plans],
                         ["add_annotation", "fix_return", "unify_arg"])
        report = pp.render_report(plans)
        self.assertIn("## sample.py:1 [add_annotation] OK", report)
        self.assertIn("## sample.py:7 [fix_return] OK", report)
        self.assertIn("## sample.py:10 [unify_arg] OK", report)
        self.assertIn("提案数: 3（OK 3 / NG 0）", report)


class TestFailurePlans(unittest.TestCase):
    """読めない・範囲外・置換先なしのケースは ok=False になり差分は空。"""

    def test_missing_file(self):
        plans = pp.plan_from_text("nope.py:1:wrong_return:f:int:str", sources=SOURCES)
        self.assertFalse(plans[0].ok)
        self.assertEqual(plans[0].diff(), "")
        self.assertIn("nope.py", plans[0].reason)

    def test_lineno_out_of_range(self):
        plans = pp.plan_from_text("sample.py:999:wrong_return:f:int:str", sources=SOURCES)
        self.assertFalse(plans[0].ok)
        self.assertIn("範囲外", plans[0].reason)

    def test_return_annotation_not_on_line(self):
        # 7 行目に '-> str' がないので NG
        plans = pp.plan_from_text("sample.py:6:wrong_return:scale:str:int", sources=SOURCES)
        self.assertFalse(plans[0].ok)
        self.assertEqual(plans[0].diff(), "")

    def test_sources_not_modified(self):
        # 実ファイルを書き換えない: sources を渡しても内容が変わらない
        snapshot = list(SAMPLE_SOURCE)
        pp.plan_from_text(
            "sample.py:1:missing_return:add:-:int\n"
            "sample.py:7:wrong_return:scale:str:int\n",
            sources=SOURCES,
        )
        self.assertEqual(SAMPLE_SOURCE, snapshot)


if __name__ == "__main__":
    unittest.main()
