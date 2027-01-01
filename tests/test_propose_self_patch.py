# 役割: propose_self_patch.py の単体テスト（PR 番号生成と CLI 出力を検証）
import subprocess
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT / "self_tools" / "propose_self_patch.py"
sys.path.insert(0, str(ROOT / "self_tools"))


class TestMakePrNumber(unittest.TestCase):
    def test_range(self):
        import propose_self_patch
        n = propose_self_patch.make_pr_number()
        self.assertGreaterEqual(n, 10000)
        self.assertLess(n, 100000)

    def test_stable(self):
        import propose_self_patch
        self.assertEqual(propose_self_patch.make_pr_number(),
                         propose_self_patch.make_pr_number())


class TestCli(unittest.TestCase):
    def test_dry_run_prints_pr(self):
        r = subprocess.run([sys.executable, str(SCRIPT), "--dry-run"],
                           capture_output=True, text=True)
        self.assertEqual(r.returncode, 0)
        self.assertIn("PR #", r.stdout)
        self.assertIn("dry-run", r.stdout)

    def test_missing_args_fails(self):
        r = subprocess.run([sys.executable, str(SCRIPT)],
                           capture_output=True, text=True)
        self.assertNotEqual(r.returncode, 0)


if __name__ == "__main__":
    unittest.main()
