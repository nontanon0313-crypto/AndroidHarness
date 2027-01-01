# 役割: self_scan_coverage.py の単体テスト（走査・失敗の継続・集計・JSON書き出しを検証）
import json
import shutil
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

import self_scan_coverage as ssc  # noqa: E402

SCRATCH = ROOT / ".harness-scratch"


def make_sample_tree(base: Path) -> Path:
    """正常2件・構文エラー1件・非UTF-8 1件・除外ディレクトリ1件のサンプルを作る。"""
    root = base / "sample_self"
    (root / "sub").mkdir(parents=True)
    # 正常: 4行
    (root / "good.py").write_text(
        "import os\n\ndef f():\n    return os\n", encoding="utf-8")
    # 正常: 1行
    (root / "sub" / "ok2.py").write_text("x = 1\n", encoding="utf-8")
    # 構文エラー: 1行
    (root / "broken.py").write_text("def f(:\n", encoding="utf-8")
    # 非UTF-8: 読み込み例外になる
    (root / "binary.py").write_bytes(b"\xff\xfe\x00bad")
    # __pycache__ 配下は走査対象外
    (root / "__pycache__").mkdir()
    (root / "__pycache__" / "skip.py").write_text("x = (\n", encoding="utf-8")
    return root


class ScanFileTest(unittest.TestCase):
    """scan_file の単体挙動（成功・構文エラー・デコード失敗）。"""

    def setUp(self):
        SCRATCH.mkdir(exist_ok=True)
        self.tmp = Path(tempfile.mkdtemp(dir=SCRATCH))
        self.root = make_sample_tree(self.tmp)

    def tearDown(self):
        shutil.rmtree(self.tmp, ignore_errors=True)

    def test_good_file_ok_with_lines(self):
        entry = ssc.scan_file(self.root / "good.py")
        self.assertTrue(entry["ok"])
        self.assertIsNone(entry["error"])
        self.assertEqual(entry["lines"], 4)

    def test_syntax_error_recorded_not_raised(self):
        entry = ssc.scan_file(self.root / "broken.py")
        self.assertFalse(entry["ok"])
        self.assertIn("syntax", entry["error"])
        self.assertEqual(entry["lines"], 1)

    def test_decode_error_recorded(self):
        entry = ssc.scan_file(self.root / "binary.py")
        self.assertFalse(entry["ok"])
        self.assertTrue(entry["error"].startswith("decode"))


class ScanTreeTest(unittest.TestCase):
    """scan_tree / build_report の集計（成功数・失敗数・総行数）。"""

    def setUp(self):
        SCRATCH.mkdir(exist_ok=True)
        self.tmp = Path(tempfile.mkdtemp(dir=SCRATCH))
        self.root = make_sample_tree(self.tmp)

    def tearDown(self):
        shutil.rmtree(self.tmp, ignore_errors=True)

    def test_counts_and_lines(self):
        entries = ssc.scan_tree(self.root)
        # __pycache__ はスキップされ、計4件
        self.assertEqual(len(entries), 4)
        report = ssc.build_report(self.root, entries)
        self.assertEqual(report["total_files"], 4)
        self.assertEqual(report["parsed_ok"], 2)
        self.assertEqual(report["parse_failed"], 2)
        # good(4) + ok2(1) + broken(1) + binary(0)
        self.assertEqual(report["total_lines"], 6)
        self.assertEqual(report["parsed_lines"], 5)
        self.assertEqual(report["coverage_percent"], 50.0)

    def test_failures_have_short_reasons(self):
        entries = ssc.scan_tree(self.root)
        report = ssc.build_report(self.root, entries)
        reasons = {f["file"]: f["error"] for f in report["failures"]}
        self.assertIn("broken.py", reasons)
        self.assertIn("binary.py", reasons)
        self.assertTrue(reasons["broken.py"].startswith("syntax"))
        self.assertTrue(reasons["binary.py"].startswith("decode"))
        for reason in reasons.values():
            self.assertLess(len(reason), 200)

    def test_failed_files_do_not_stop_scan(self):
        """壊れたファイルが先把頭にあっても後半の正常ファイルは拾える。"""
        bad = self.root / "aaa_bad.py"
        bad.write_text("def f(:\n", encoding="utf-8")
        entries = ssc.scan_tree(self.root)
        ok_files = [e["file"] for e in entries if e["ok"]]
        self.assertIn("good.py", ok_files)
        self.assertIn("sub/ok2.py", ok_files)


class MainCliTest(unittest.TestCase):
    """main() の CLI 挙動（JSON出力・対象なしの扱い）。"""

    def setUp(self):
        SCRATCH.mkdir(exist_ok=True)
        self.tmp = Path(tempfile.mkdtemp(dir=SCRATCH))
        self.root = make_sample_tree(self.tmp)

    def tearDown(self):
        shutil.rmtree(self.tmp, ignore_errors=True)

    def test_main_writes_readable_json(self):
        out_path = self.tmp / "nested" / "coverage.json"
        rc = ssc.main(["--root", str(self.root), "--out", str(out_path)])
        self.assertEqual(rc, 0)
        report = json.loads(out_path.read_text(encoding="utf-8"))
        self.assertEqual(report["total_files"], 4)
        self.assertEqual(report["parsed_ok"], 2)
        self.assertEqual(report["parse_failed"], 2)
        self.assertEqual(report["total_lines"], 6)

    def test_missing_root_returns_1(self):
        rc = ssc.main(["--root", str(self.tmp / "nope"),
                       "--out", str(self.tmp / "coverage.json")])
        self.assertEqual(rc, 1)


if __name__ == "__main__":
    unittest.main()
