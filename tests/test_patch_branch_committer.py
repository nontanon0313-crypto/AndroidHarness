# patch_branch_committer のテスト: ブランチ名生成と既存ブランチ扱い、既定非実行を確認する。
import unittest

from patch_branch_committer import branch_name, build_commands, resolve_branch


class TestBranchName(unittest.TestCase):
    def test_branch_name_basic_format(self):
        self.assertEqual(branch_name("20270117"), "feature/self-patch-20270117")

    def test_branch_name_strips_separators(self):
        self.assertEqual(branch_name("2027-01-17"), "feature/self-patch-20270117")
        with self.assertRaises(ValueError):
            branch_name("not-a-date")


class TestBuildCommands(unittest.TestCase):
    def test_commands_sequence_for_clean_branch(self):
        commands, branch, executed = build_commands("2027-01-17")
        self.assertEqual(branch, "feature/self-patch-20270117")
        self.assertFalse(executed)
        self.assertEqual(len(commands), 5)
        self.assertTrue(commands[0].startswith("git clone"))
        self.assertIn("self", commands[0])
        self.assertIn("feature/self-patch-20270117", commands[2])
        self.assertTrue(commands[2].startswith("git checkout -b"))
        self.assertTrue(commands[3].startswith("git add"))
        self.assertTrue(commands[4].startswith("git commit"))

    def test_existing_branch_gets_suffix(self):
        existing = ["feature/self-patch-20270117", "feature/self-patch-20270117-2"]
        commands, branch, _ = build_commands(
            "20270117", existing_branches=existing
        )
        self.assertEqual(branch, "feature/self-patch-20270117-3")
        self.assertIn("feature/self-patch-20270117-3", commands[2])

    def test_default_does_not_execute(self):
        # 既定は実行せず命令列を返すだけ: execute フラグは False のまま返る。
        commands, _, executed = build_commands("20270117", message="it's a test")
        self.assertFalse(executed)
        self.assertIsInstance(commands, list)
        self.assertTrue(all(isinstance(c, str) for c in commands))
        # シングルクォート入りメッセージもエスケープされて壊れない。
        self.assertIn("git commit", commands[4])
        self.assertEqual(resolve_branch("feature/x", None), "feature/x")


if __name__ == "__main__":
    unittest.main()
