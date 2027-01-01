# 役割: self_patch_candidates.py の単体テスト（ast 解析と CLI・JSON 出力を検証）
import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT / "self_patch_candidates.py"

sys.path.insert(0, str(ROOT))
import self_patch_candidates as spc  # noqa: E402

SAMPLE_WITH_ONE_MISSING = '''\
def add(a, b):
    """引数も戻り値も注釈なし。"""
    return a + b


def typed(x: int) -> int:
    """注釈が揃っている関数。"""
    return x
'''


class TestAnalyzeSource(unittest.TestCase):
    """analyze_source が欠落側を正しく報告すること。"""

    def test_missing_both_sides_reported(self):
        records = spc.analyze_source("sample.py", SAMPLE_WITH_ONE_MISSING)
        self.assertEqual(len(records), 1)
        rec = records[0]
        self.assertEqual(rec["function"], "add")
        self.assertEqual(rec["line"], 1)
        self.assertEqual(rec["file"], "sample.py")
        self.assertEqual(sorted(rec["missing"]), sorted(["引数", "戻り値"]))

    def test_fully_annotated_function_ignored(self):
        records = spc.analyze_source("sample.py", SAMPLE_WITH_ONE_MISSING)
        names = [r["function"] for r in records]
        self.assertNotIn("typed", names)

    def test_method_self_excluded(self):
        src = "class C:\n    def m(self, a: int) -> None:\n        pass\n"
        records = spc.analyze_source("sample.py", src)
        self.assertEqual(records, [])

    def test_missing_return_only(self):
        src = "def half(x: int):\n    return x / 2\n"
        records = spc.analyze_source("sample.py", src)
        self.assertEqual(len(records), 1)
        self.assertEqual(records[0]["missing"], ["戻り値"])

    def test_syntax_error_skipped(self):
        records = spc.analyze_source("bad.py", "def (:\n")
        self.assertEqual(records, [])


class TestCliEndToEnd(unittest.TestCase):
    """CLI 実行で out/candidates.json が期待内容になること（完了条件）。"""

    def test_one_missing_function_produces_one_json_entry(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            scan = root / "self"
            scan.mkdir()
            (scan / "sample.py").write_text(SAMPLE_WITH_ONE_MISSING, encoding="utf-8")
            out_path = root / "out" / "candidates.json"

            result = subprocess.run(
                [sys.executable, str(SCRIPT), str(scan), "--out", str(out_path)],
                capture_output=True, text=True, cwd=str(ROOT))
            self.assertEqual(result.returncode, 0, result.stderr)

            data = json.loads(out_path.read_text(encoding="utf-8"))
            self.assertEqual(data["count"], 1)
            self.assertEqual(len(data["candidates"]), 1)
            rec = data["candidates"][0]
            self.assertEqual(rec["function"], "add")
            self.assertEqual(rec["line"], 1)
            self.assertTrue(rec["file"].endswith("sample.py"))

    def test_missing_root_directory_exits_nonzero(self):
        result = subprocess.run(
            [sys.executable, str(SCRIPT), "no_such_dir_xyz",
             "--out", os.devnull],
            capture_output=True, text=True, cwd=str(ROOT))
        self.assertNotEqual(result.returncode, 0)


if __name__ == "__main__":
    unittest.main()
