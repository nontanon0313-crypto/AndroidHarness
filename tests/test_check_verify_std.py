"""check_verify_std.py のテスト。正例1件・違反2件。"""

import unittest

from check_verify_std import check_verify_std


class TestCheckVerifyStd(unittest.TestCase):
    def test_all_valid_no_violation(self):
        checks = [
            {"type": "command", "text": "python3 -m unittest tests/test_check_verify_std.py"},
            {"type": "text", "text": "OK"},
        ]
        self.assertEqual(check_verify_std(checks), [])

    def test_unknown_type(self):
        checks = [{"type": "unknown", "text": "something"}]
        violations = check_verify_std(checks)
        self.assertEqual(len(violations), 1)
        self.assertIn("unknown type", violations[0]["violation"])

    def test_command_empty_text(self):
        checks = [{"type": "command", "text": ""}]
        violations = check_verify_std(checks)
        self.assertEqual(len(violations), 1)
        self.assertIn("command text is empty", violations[0]["violation"])


if __name__ == "__main__":
    unittest.main()
