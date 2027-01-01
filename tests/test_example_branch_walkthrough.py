# 役割: 枝を1本作る実例の書き起こし（EXAMPLE_BRANCH_WALKTHROUGH.md）に「読む・直す・出す」と git・python3 のコマンド例が含まれることを確かめる単体テスト
"""実例の枝書き起こしドキュメントの3段階とコマンド例の存在を検証するテスト。"""

from __future__ import annotations

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DOC_PATH = ROOT / "self" / "docs" / "autonomy" / "EXAMPLE_BRANCH_WALKTHROUGH.md"

# 自己修正ループの3段階。この3語が実例に書かれていることが必須。
REQUIRED_STAGES = ("読む", "直す", "出す")

# git のコマンド例（枝の作成・記録・確認）。
REQUIRED_GIT_EXAMPLES = ("git checkout -b", "git commit", "git log")

# python3 のコマンド例（出現数カウント・テスト実行）。
REQUIRED_PYTHON3_EXAMPLES = ("python3 ", "python3 -m unittest")


class TestExampleBranchWalkthrough(unittest.TestCase):
    """実例ドキュメントが存在し、3段階とコマンド例をすべて含むことを確かめる。"""

    def setUp(self) -> None:
        self.assertTrue(
            DOC_PATH.is_file(),
            f"{DOC_PATH} がありません: 実例の書き起こしが作られていない",
        )
        self.text = DOC_PATH.read_text(encoding="utf-8")

    def test_three_stages_present(self) -> None:
        """「読む」「直す」「出す」の3段階がすべて含まれる。"""
        for stage in REQUIRED_STAGES:
            with self.subTest(stage=stage):
                self.assertIn(stage, self.text, f"段階「{stage}」が含まれていません")

    def test_git_examples_present(self) -> None:
        """git のコマンド例（枝作成・コミット・ログ）が含まれる。"""
        for example in REQUIRED_GIT_EXAMPLES:
            with self.subTest(example=example):
                self.assertIn(
                    example, self.text, f"git コマンド例 '{example}' が含まれていません"
                )

    def test_python3_examples_present(self) -> None:
        """python3 のコマンド例（カウント・unittest 実行）が含まれる。"""
        for example in REQUIRED_PYTHON3_EXAMPLES:
            with self.subTest(example=example):
                self.assertIn(
                    example, self.text, f"python3 コマンド例 '{example}' が含まれていません"
                )

    def test_branch_name_recorded(self) -> None:
        """実例で使った枝名が記録されている（BRANCH_COMMIT_RULES の文字ルールに準拠した小文字英数ハイフン）。"""
        self.assertIn("ai-fix-guide-typo", self.text)


if __name__ == "__main__":
    unittest.main()
