#!/usr/bin/env python3
"""役割: self/impact_scan.py の現在出力挙動を記録し、修正後の差分を検知する基準テスト。"""
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = os.path.dirname(os.path.abspath(__file__))
TARGET = os.path.join(ROOT, "self", "impact_scan.py")
SNAPSHOT = os.path.join(ROOT, "baseline_impact_scan.json")
FIXTURE = os.path.join(ROOT, ".harness-scratch", "baseline_fixture")

FIXTURE_FILES = {
    "pkg/__init__.py": "",
    "pkg/core.py": "CONSTANT = 42\ndef helper(x):\n    return x + CONSTANT\n",
    "pkg/util.py": "from pkg.core import helper\n\ndef wrap(v):\n    return helper(v) * 2\n",
    "main.py": "from pkg.core import CONSTANT\nfrom pkg import util\n\ndef run():\n    return util.wrap(CONSTANT)\n",
}


def run_target(args, cwd=None):
    proc = subprocess.run(
        [sys.executable, TARGET] + args,
        cwd=cwd or ROOT,
        capture_output=True, text=True,
        timeout=120,
    )
    return {"exit": proc.returncode, "stdout": proc.stdout, "stderr": proc.stderr}


def sha(text):
    return hashlib.sha256(text.encode("utf-8")).hexdigest()[:16]


def write_fixture():
    if os.path.isdir(FIXTURE):
        shutil.rmtree(FIXTURE)
    for rel, src in FIXTURE_FILES.items():
        path = os.path.join(FIXTURE, rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            f.write(src)
    return FIXTURE


def current_behavior():
    os.makedirs(os.path.dirname(SNAPSHOT), exist_ok=True)
    write_fixture()
    self_test = run_target(["--self-test"])
    fixture_report = run_target(
        [os.path.join(FIXTURE, "pkg", "core.py"), "--root", FIXTURE], cwd=ROOT
    )
    return {
        "self_test": {
            "exit": self_test["exit"],
            "stdout_sha": sha(self_test["stdout"]),
            "stderr_sha": sha(self_test["stderr"]),
            "contains_scan_ok": "SCAN_OK" in self_test["stdout"],
            "stdout_lines": self_test["stdout"].splitlines(),
        },
        "fixture_report": {
            "exit": fixture_report["exit"],
            "stdout_sha": sha(fixture_report["stdout"]),
            "stderr_sha": sha(fixture_report["stderr"]),
            "stdout_lines": fixture_report["stdout"].splitlines(),
        },
    }


def load_snapshot():
    if not os.path.isfile(SNAPSHOT):
        return None
    with open(SNAPSHOT, encoding="utf-8") as f:
        return json.load(f)


def record_snapshot(behavior):
    behavior["recorded_at_utc"] = "2027-01-02 (JST)"
    os.makedirs(os.path.dirname(SNAPSHOT), exist_ok=True)
    with open(SNAPSHOT, "w", encoding="utf-8") as f:
        json.dump(behavior, f, ensure_ascii=False, indent=2)


class BaselineTest(unittest.TestCase):
    def setUp(self):
        self.behavior = current_behavior()

    def test_self_test_runs(self):
        st = self.behavior["self_test"]
        self.assertEqual(st["exit"], 0, f"self-test が exit={st['exit']}: stderr={st['stderr_sha']}")
        self.assertTrue(st["contains_scan_ok"], "SCAN_OK が出力されていません")

    def test_fixture_report_runs(self):
        fr = self.behavior["fixture_report"]
        self.assertEqual(fr["exit"], 0, f"fixture 報告が exit={fr['exit']}")
        self.assertTrue(
            any("pkg/util.py" in ln or "pkg/main.py" in ln or "main.py" in ln for ln in fr["stdout_lines"]),
            "影響範囲レポートが空っぽです: %s" % fr["stdout_lines"],
        )

    def test_matches_or_records_snapshot(self):
        """保存済みスナップショットと一致するか。無ければ現在挙動を記録して合格（基準の作成）。"""
        snap = load_snapshot()
        if snap is None:
            record_snapshot(self.behavior)
            self.skipTest("基準スナップショットを記録しました（次回以降は差分検出）")
        changes = []
        for key in ("self_test", "fixture_report"):
            for field in ("exit", "stdout_sha", "stderr_sha", "contains_scan_ok"):
                if snap[key].get(field) != self.behavior[key].get(field):
                    changes.append(f"{key}.{field}: {snap[key].get(field)!r} -> {self.behavior[key].get(field)!r}")
        if changes:
            self.fail("修正による挙動変化を検知しました:\n  " + "\n  ".join(changes))
        self.assertEqual(snap["self_test"]["stdout_lines"], self.behavior["self_test"]["stdout_lines"])


if __name__ == "__main__":
    unittest.main()
