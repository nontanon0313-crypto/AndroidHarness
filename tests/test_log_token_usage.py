# 役割: log_token_usage.py がモックされたトークン環境で token_usage.csv を正しく作成することを検証する
import csv
import os
import shutil
import subprocess
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT / "log_token_usage.py"

MOCK_ENV = {
    "TOKEN_USAGE_PROVIDER": "mock-provider",
    "TOKEN_USAGE_MODEL": "mock-model-1",
    "TOKEN_USAGE_INPUT_TOKENS": "123",
    "TOKEN_USAGE_OUTPUT_TOKENS": "45",
}


class TestLogTokenUsage(unittest.TestCase):
    def setUp(self):
        self.scratch = ROOT / ".harness-scratch" / "test_log_token_usage"
        if self.scratch.exists():
            shutil.rmtree(self.scratch)
        self.scratch.mkdir(parents=True)

    def tearDown(self):
        if self.scratch.exists():
            shutil.rmtree(self.scratch)

    def test_csv_created_with_mocked_values(self):
        env = dict(os.environ)
        env.update(MOCK_ENV)
        r = subprocess.run(
            [sys.executable, str(SCRIPT)],
            cwd=self.scratch,
            env=env,
            capture_output=True,
            text=True,
        )
        self.assertEqual(r.returncode, 0, msg=r.stderr)

        csv_path = self.scratch / "token_usage.csv"
        self.assertTrue(csv_path.exists())

        with csv_path.open(newline="", encoding="utf-8") as f:
            reader = csv.reader(f)
            header = next(reader)
            data_rows = list(reader)

        self.assertEqual(header, ["timestamp", "provider", "model",
                                  "input_tokens", "output_tokens", "total_tokens"])
        self.assertEqual(len(data_rows), 1)
        row = data_rows[0]
        self.assertEqual(row[1], MOCK_ENV["TOKEN_USAGE_PROVIDER"])
        self.assertEqual(row[2], MOCK_ENV["TOKEN_USAGE_MODEL"])
        self.assertEqual(row[3], MOCK_ENV["TOKEN_USAGE_INPUT_TOKENS"])
        self.assertEqual(row[4], MOCK_ENV["TOKEN_USAGE_OUTPUT_TOKENS"])
        self.assertEqual(row[5], str(int(MOCK_ENV["TOKEN_USAGE_INPUT_TOKENS"])
                                     + int(MOCK_ENV["TOKEN_USAGE_OUTPUT_TOKENS"])))
        self.assertTrue(row[0])  # timestamp is not empty


if __name__ == "__main__":
    unittest.main()
