# 役割: impact_scope の絞り込みを「一致0件・1件・複数件」の3パターンで確かめる unittest
"""self/autofix/impact_scope.py の単体テスト。

一時ディレクトリに fixtures（変更候補のソースとテストファイル）を作り、
- どのテストにも使われない関数 → 一致0件で impact_scope が空
- 1つのテストだけが使う関数 → 1件のテストだけが残る
- 複数のテストが使う関数 → 使い側のテストが全部残る
の3パターンを unittest で確認する。あわせて語境界マッチや
ファイルが読めない場合のモジュール名フォールバックも確かめる。
"""

import contextlib
import io
import os
import sys
import tempfile
import unittest

# どの作業ディレクトリから実行しても self パッケージを読めるようにする。
_WORKSPACE_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), os.pardir))
if _WORKSPACE_ROOT not in sys.path:
    sys.path.insert(0, _WORKSPACE_ROOT)

from self.autofix.impact_scope import (  # noqa: E402
    build_impact_scope,
    collect_keywords,
    extract_definitions,
    find_test_files,
    main,
    match_keywords,
    select_tests,
)

# fixtures の中身。関数名とテストの対応关系は次のとおり。
#   add      -> test_calc.py, test_calc_extra.py（複数件）
#   multiply -> test_calc.py, test_calc_extra.py（複数件）
#   area     -> test_shape.py のみ（1件）
#   helper_only_in_src -> どのテストにも無い（0件）
_FIXTURES = {
    "src/calc.py": (
        "def add(a, b):\n"
        "    return a + b\n"
        "\n"
        "\n"
        "def multiply(a, b):\n"
        "    return a * b\n"
    ),
    "src/shape.py": (
        "def area(width, height):\n"
        "    return width * height\n"
    ),
    "src/unused.py": (
        "def helper_only_in_src():\n"
        "    return None\n"
    ),
    "tests/test_calc.py": (
        "from src.calc import add, multiply\n"
        "\n"
        "\n"
        "def test_add():\n"
        "    assert add(1, 2) == 3\n"
        "\n"
        "\n"
        "def test_multiply():\n"
        "    assert multiply(2, 3) == 6\n"
    ),
    "tests/test_calc_extra.py": (
        "from src.calc import multiply\n"
        "\n"
        "\n"
        "def test_multiply_extra():\n"
        "    assert multiply(3, 3) == 9\n"
    ),
    "tests/test_shape.py": (
        "from src.shape import area\n"
        "\n"
        "\n"
        "def test_area():\n"
        "    assert area(2, 3) == 6\n"
    ),
    # 'address' は 'add' の一部分だが、語境界マッチでは一致してはいけない。
    "tests/test_unrelated.py": (
        "def test_address_handling():\n"
        "    address = '1-2'\n"
        "    assert address == '1-2'\n"
    ),
    # *_test.py パターン側も拾えるようにする。
    "tests/runner_test.py": (
        "def test_runner():\n"
        "    assert True\n"
    ),
    # 読めない変更ファイル向けのフォールバック確認用（モジュール名 'ghost' を含む）。
    "tests/test_ghost.py": (
        "# ghost モジュールの削除済みテスト。名残りとしてだけ言及する。\n"
        "def test_placeholder():\n"
        "    assert True\n"
    ),
    # テスト名パターンに合致しない通常ファイル（find_test_files では拾われない）。
    "tests/helper.py": (
        "def helper():\n"
        "    return None\n"
    ),
}


class ImpactScopeFixture(unittest.TestCase):
    """fixtures を一時ディレクトリに展開して使うための基底クラス。"""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory(prefix="impact_scope_")
        self.root = tmp.name
        self.addCleanup(tmp.cleanup)
        for relpath, content in _FIXTURES.items():
            path = os.path.join(self.root, relpath)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(content)

    def p(self, relpath):
        """fixtures 内の相対パスを絶対パスに変換する。"""
        return os.path.join(self.root, relpath)


class TestExtractDefinitions(unittest.TestCase):
    """ソースから定義名を抜く処理の検証。"""

    def test_extracts_function_and_class_names(self):
        source = (
            "import os\n"
            "\n"
            "class Calculator:\n"
            "    pass\n"
            "\n"
            "def add(a, b):\n"
            "    return a + b\n"
            "\n"
            "async def fetch(url):\n"
            "    return url\n"
        )
        self.assertEqual(
            extract_definitions(source),
            {"Calculator", "add", "fetch"},
        )


class TestFindTestFiles(ImpactScopeFixture):
    """テストファイルの列挙の検証。"""

    def test_picks_both_patterns_and_skips_non_test_files(self):
        found = find_test_files([self.p("tests")])
        names = [os.path.basename(path) for path in found]
        self.assertIn("test_calc.py", names)
        self.assertIn("runner_test.py", names)  # *_test.py パターン
        self.assertNotIn("helper.py", names)  # テスト名パターンに合わないファイル

    def test_accepts_single_file_root(self):
        found = find_test_files([self.p("tests/test_shape.py")])
        self.assertEqual(found, [self.p("tests/test_shape.py")])


class TestZeroMatch(ImpactScopeFixture):
    """一致0件パターン: どのテストにも使われない変更は impact_scope が空。"""

    def test_changed_file_used_by_no_test_yields_empty_scope(self):
        test_paths = find_test_files([self.p("tests")])
        scope = build_impact_scope([self.p("src/unused.py")], test_paths)
        self.assertEqual(scope, {})

    def test_select_tests_end_to_end_zero_match(self):
        scope = select_tests([self.p("src/unused.py")], [self.p("tests")])
        self.assertEqual(scope, {})


class TestSingleMatch(ImpactScopeFixture):
    """1件パターン: 1つのテストだけが使う関数はそのテストだけを当之する。"""

    def test_only_the_using_test_is_selected(self):
        test_paths = find_test_files([self.p("tests")])
        scope = build_impact_scope([self.p("src/shape.py")], test_paths)
        # 'area' は test_shape.py にしか無い → ちょうど1件だけ残る。
        self.assertEqual(list(scope.keys()), [self.p("tests/test_shape.py")])
        self.assertEqual(scope[self.p("tests/test_shape.py")], ["area"])

    def test_word_boundary_does_not_match_substrings(self):
        # 'add' は 'address' の部分文字列なので一致してはいけない。
        keywords = collect_keywords(self.p("src/calc.py"))
        self.assertIn("add", keywords)
        with open(self.p("tests/test_unrelated.py"), encoding="utf-8") as fh:
            source = fh.read()
        self.assertEqual(match_keywords(source, keywords), [])


class TestMultipleMatch(ImpactScopeFixture):
    """複数件パターン: 複数のテストが使う関数は使い側のテストが全部残る。"""

    def test_all_using_tests_are_selected(self):
        test_paths = find_test_files([self.p("tests")])
        scope = build_impact_scope([self.p("src/calc.py")], test_paths)
        # 'add'/'multiply' は test_calc.py と test_calc_extra.py の両方に出現する。
        self.assertEqual(
            sorted(scope.keys()),
            [self.p("tests/test_calc.py"), self.p("tests/test_calc_extra.py")],
        )
        self.assertIn("add", scope[self.p("tests/test_calc.py")])
        self.assertIn("multiply", scope[self.p("tests/test_calc_extra.py")])

    def test_several_changed_files_union_of_hits(self):
        test_paths = find_test_files([self.p("tests")])
        scope = build_impact_scope(
            [self.p("src/calc.py"), self.p("src/shape.py")], test_paths
        )
        self.assertEqual(
            sorted(scope.keys()),
            [
                self.p("tests/test_calc.py"),
                self.p("tests/test_calc_extra.py"),
                self.p("tests/test_shape.py"),
            ],
        )


class TestFallbacksAndHelpers(ImpactScopeFixture):
    """追加の関数指定とフォールバックの検証。"""

    def test_explicit_functions_select_without_reading_definitions(self):
        # 存在しない変更ファイルを指定しても、追加した関数名で当之できる。
        scope = build_impact_scope(
            [self.p("src/does_not_exist.py")],
            find_test_files([self.p("tests")]),
            functions=["multiply"],
        )
        self.assertEqual(
            sorted(scope.keys()),
            [self.p("tests/test_calc.py"), self.p("tests/test_calc_extra.py")],
        )

    def test_unreadable_changed_file_falls_back_to_module_stem(self):
        # ソースが読めない変更ファイルはモジュール名（ghost）で当之する。
        scope = build_impact_scope(
            [self.p("src/ghost.py")], find_test_files([self.p("tests")])
        )
        self.assertEqual(list(scope.keys()), [self.p("tests/test_ghost.py")])

    def test_collect_keywords_lists_defined_names(self):
        keywords = collect_keywords(self.p("src/calc.py"))
        self.assertEqual(sorted(keywords), ["add", "multiply"])

    def test_cli_main_prints_scope_and_returns_zero(self):
        stdout = io.StringIO()
        with contextlib.redirect_stdout(stdout):
            exit_code = main(
                [self.p("src/shape.py"), "--test-root", self.p("tests")]
            )
        self.assertEqual(exit_code, 0)
        output = stdout.getvalue()
        self.assertIn("test_shape.py", output)
        self.assertIn("area", output)
        self.assertNotIn("test_calc.py", output)


if __name__ == "__main__":
    unittest.main()
