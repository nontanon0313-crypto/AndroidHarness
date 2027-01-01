# 集計（count_failures/summarize）のユニットテスト: 4 種の失敗パターン件数が正しく数えられるか確認
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from self.failure_manager import (
    FAILURE_TYPES,
    add_record,
    count_failures,
    new_failure_dict,
    new_record,
    summarize,
)


def _make_records(path, data):
    """テスト専用の failure_records JSON を一時ファイルに書く。"""
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(data, fh, ensure_ascii=False)


class TestNewRecord(unittest.TestCase):
    """new_record が意図したフィールドだけを持つレコードを作るか。"""

    def test_unknown_type_raises(self):
        with self.assertRaises(ValueError):
            new_record("NOT_A_TYPE", "task")

    def test_fields_present(self):
        for ftype in FAILURE_TYPES:
            rec = new_record(ftype, "task", "detail", "evidence")
            self.assertEqual(rec["type"], ftype)
            self.assertEqual(rec["task"], "task")
            self.assertEqual(rec["detail"], "detail")
            self.assertEqual(rec["evidence"], "evidence")
            self.assertIn("timestamp", rec)
            self.assertIn("epoch", rec)


class TestSummarize(unittest.TestCase):
    """summarize が種類ごとの件数と合計を正しく返すか。"""

    def test_empty(self):
        counts = summarize(new_failure_dict())
        self.assertEqual(counts["total"], 0)
        for ftype in FAILURE_TYPES:
            self.assertEqual(counts[ftype], 0)

    def test_counts_per_type(self):
        records = new_failure_dict()
        for _ in range(3):
            add_record(records, "VERIFICATION_FAILED", "t")
        add_record(records, "API_ERROR", "t")
        counts = summarize(records)
        self.assertEqual(counts["VERIFICATION_FAILED"], 3)
        self.assertEqual(counts["API_ERROR"], 1)
        self.assertEqual(counts["RESTART_STOPPED"], 0)
        self.assertEqual(counts["REPETITION_DETECTED"], 0)
        self.assertEqual(counts["total"], 4)


class TestCountFailures(unittest.TestCase):
    """count_failures が JSON ファイルから読み込んで集計するか。"""

    def test_from_file(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, "records.json")
            _make_records(path, {
                "VERIFICATION_FAILED": [new_record("VERIFICATION_FAILED", "a")],
                "RESTART_STOPPED": [
                    new_record("RESTART_STOPPED", "b"),
                    new_record("RESTART_STOPPED", "b"),
                ],
                "API_ERROR": [],
                "REPETITION_DETECTED": [],
                "unknown_key": [{"type": "unknown"}],
            })
            counts = count_failures(path)
            self.assertEqual(counts["VERIFICATION_FAILED"], 1)
            self.assertEqual(counts["RESTART_STOPPED"], 2)
            self.assertEqual(counts["API_ERROR"], 0)
            self.assertEqual(counts["REPETITION_DETECTED"], 0)
            self.assertEqual(counts["total"], 3)

    def test_missing_file_zero(self):
        counts = count_failures("/nonexistent/path/records.json")
        self.assertEqual(counts["total"], 0)


if __name__ == "__main__":
    unittest.main()
