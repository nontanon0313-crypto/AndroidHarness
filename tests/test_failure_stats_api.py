# 役割: self/failure_stats.py の FAILURE_DICT（API_ERROR 含む）と API エラー集計関数のテスト
import tempfile
import unittest
from pathlib import Path

from self import failure_stats


class TestFailureDict(unittest.TestCase):
    def test_failure_dict_has_api_error(self):
        self.assertIn("API_ERROR", failure_stats.FAILURE_DICT)
        for key in ("VERIFICATION_FAILED", "RESTART_STOPPED",
                    "API_ERROR", "REPETITION_DETECTED"):
            self.assertIn(key, failure_stats.FAILURE_DICT)

    def test_add_failure_record_and_counts(self):
        before = len(failure_stats.FAILURE_DICT["API_ERROR"])
        failure_stats.add_failure_record("API_ERROR", "test-task", "timeout")
        try:
            counts = failure_stats.failure_counts()
            self.assertEqual(counts["API_ERROR"], before + 1)
            self.assertEqual(counts["total"],
                             sum(len(v) for v in failure_stats.FAILURE_DICT.values()))
        finally:
            del failure_stats.FAILURE_DICT["API_ERROR"][before]
        with self.assertRaises(ValueError):
            failure_stats.add_failure_record("UNKNOWN_TYPE", "x")


class TestExtractAndCount(unittest.TestCase):
    def test_extract_api_errors(self):
        lines = [
            "2027-01-01T10:00:00Z TIMEOUT connection reset after 30s",
            "garbage line",
            "2027-01-01T10:01:00Z rate limit exceeded (429)",
            "2027-01-01T10:02:00Z TIMEOUT deadlock detected",  # 除外対象
            "",
        ]
        hits = failure_stats.extract_api_errors(lines)
        self.assertEqual(len(hits), 2)

    def test_count_api_errors_window_and_total(self):
        now = 1_800_000_000  # 適当な基準時刻
        recent = time_str(now)
        old = time_str(now - 3 * 86400)
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "api.log"
            path.write_text(
                f"{recent} TIMEOUT api call timed out\n"
                f"{old} TIMEOUT old api timeout\n"
                "no-timestamp rate limited\n"
                "normal line\n",
                encoding="utf-8")
            stats_all = failure_stats.count_api_errors(paths=[path])
            self.assertEqual(stats_all["total"], 3)
            stats_recent = failure_stats.count_api_errors(
                paths=[path], since=failure_stats.WINDOW_SECONDS, now=now)
            self.assertEqual(stats_recent["total"], 2)  # 古い 1 件と normal 行は除外


def time_str(epoch):
    import time
    return time.strftime("%Y-%m-%dT%H:%M:%S", time.localtime(epoch))


if __name__ == "__main__":
    unittest.main()
