# 提案呼び出しクライアントのテスト: 成功・失敗・再試行の計4ケース
"""propose_patch_client の単体テスト (成功・失敗・再試行の計4ケース)。"""

import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))

from propose_patch_client import MAX_ATTEMPTS, ProposeError, propose_patch  # noqa: E402


class ProposePatchClientTest(unittest.TestCase):
    def test_success_returns_pr_number(self):
        # 成功ケース: 裏側が PR 番号を返す → 1 回で成功し PR 番号が返る
        def backend(diff_path, description):
            return 42

        result = propose_patch("dummy.diff", "修正", backend=backend)
        self.assertTrue(result.ok)
        self.assertEqual(result.pr_number, 42)
        self.assertIsNone(result.reason)
        self.assertEqual(result.attempts, 1)

    def test_failure_returns_none_with_reason(self):
        # 失敗ケース: 裏側が常に例外 → 値なし (None) と理由が返る
        def backend(diff_path, description):
            raise ProposeError("裏側が失敗")

        result = propose_patch("dummy.diff", "修正", backend=backend)
        self.assertFalse(result.ok)
        self.assertIsNone(result.pr_number)
        self.assertIsNotNone(result.reason)
        self.assertIn("裏側が失敗", result.reason)
        self.assertEqual(result.attempts, MAX_ATTEMPTS)

    def test_retry_then_success(self):
        # 再試行ケース: 1・2 回目は失敗、3 回目で成功
        calls = {"n": 0}

        def backend(diff_path, description):
            calls["n"] += 1
            if calls["n"] < 3:
                raise ProposeError("一時エラー")
            return 7

        result = propose_patch("dummy.diff", "修正", backend=backend)
        self.assertTrue(result.ok)
        self.assertEqual(result.pr_number, 7)
        self.assertEqual(result.attempts, 3)
        self.assertEqual(calls["n"], 3)

    def test_retry_stops_at_max_attempts(self):
        # 再試行ケース: 常に失敗 → 高々 MAX_ATTEMPTS 回しか試みない
        calls = {"n": 0}

        def backend(diff_path, description):
            calls["n"] += 1
            raise ProposeError("常に失敗")

        result = propose_patch("dummy.diff", "修正", backend=backend)
        self.assertFalse(result.ok)
        self.assertIsNone(result.pr_number)
        self.assertEqual(calls["n"], MAX_ATTEMPTS)
        self.assertIn(str(MAX_ATTEMPTS), result.reason)


if __name__ == "__main__":
    unittest.main()
