#!/usr/bin/env python3
# 役割: summary_last6h.py の単体テスト（一時 failure_log.txt を作り直近6時間の失敗件数 JSON を検証）
import json
import subprocess
import sys
import tempfile
import unittest
from datetime import datetime, timedelta, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT / "summary_last6h.py"
JST = timezone(timedelta(hours=9))

NOW = datetime(2027, 1, 17, 20, 0, 0, tzinfo=JST)


def iso(dt: datetime) -> str:
    return dt.isoformat(timespec="seconds")


class TestSummaryLast6h(unittest.TestCase):
    """summary_last6h.py の CLI 実行を検証する。"""

    def _run_script(self, log_path: Path) -> dict:
        """一時ログでスクリプトを起動し JSON 出力を返す。"""
        r = subprocess.run(
            [sys.executable, str(SCRIPT),
             "--log", str(log_path),
             "--now", iso(NOW)],
            capture_output=True, text=True, cwd=str(ROOT))
        self.assertEqual(r.returncode, 0, r.stderr)
        return json.loads(r.stdout)

    def _write_log(self, tmp: Path, entries: list[dict]) -> Path:
        """known timestamps を持つ failure_log.txt を一時ディレクトリへ作る。"""
        log = tmp / "failure_log.txt"
        with open(log, "w", encoding="utf-8") as fh:
            for entry in entries:
                fh.write(json.dumps(entry, ensure_ascii=False) + "\n")
        return log

    def test_counts_within_6h(self):
        """6 時間以内の失敗だけ集計し、期外・成功エントリは数えない。"""
        outside = NOW - timedelta(hours=7)
        entries = [
            {"timestamp": iso(NOW - timedelta(hours=1)),
             "reason": "output_loop_aborted"},
            {"timestamp": iso(NOW - timedelta(hours=5, minutes=59)),
             "reason": "token_limit_reached"},
            {"timestamp": iso(NOW - timedelta(hours=3)),
             "status": "failed"},
            {"timestamp": iso(NOW - timedelta(hours=3)),
             "reason": "weird_unknown_reason", "status": "failed"},
            # 期外（6 時間より前）→ 数えない
            {"timestamp": iso(outside), "reason": "output_loop_aborted"},
            {"timestamp": iso(NOW - timedelta(hours=8)), "status": "failed"},
            # 成功エントリ → 数えない
            {"timestamp": iso(NOW - timedelta(hours=2)), "status": "success"},
        ]
        with tempfile.TemporaryDirectory() as tmp:
            log = self._write_log(Path(tmp), entries)
            result = self._run_script(log)

        within = result["within_6h"]
        self.assertEqual(within["total"], 4)
        by_reason = within["by_reason"]
        self.assertEqual(by_reason.get("出力ループ中断"), 1)
        self.assertEqual(by_reason.get("トークン制限中断"), 1)
        self.assertEqual(by_reason.get("その他中断"), 2)
        self.assertEqual(set(by_reason),
                         {"出力ループ中断", "トークン制限中断", "その他中断"})

    def test_empty_window(self):
        """期外エントリだけなら total=0・by_reason 空になる。"""
        entries = [
            {"timestamp": iso(NOW - timedelta(hours=9)), "status": "failed"},
            {"timestamp": iso(NOW - timedelta(hours=10)),
             "reason": "output_loop_aborted"},
        ]
        with tempfile.TemporaryDirectory() as tmp:
            log = self._write_log(Path(tmp), entries)
            result = self._run_script(log)

        self.assertEqual(result["within_6h"]["total"], 0)
        self.assertEqual(result["within_6h"]["by_reason"], {})


if __name__ == "__main__":
    unittest.main()
