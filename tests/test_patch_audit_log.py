# self/tools/patch_audit_log.py の単体テスト（3件追記と読戻し・壊れた行の読み飛ばし・対象ファイルキーの必須性を検証）
import importlib.util
import json
import os
import pathlib
import shutil
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parent.parent
MODULE_PATH = ROOT / "self" / "tools" / "patch_audit_log.py"

_spec = importlib.util.spec_from_file_location("patch_audit_log", MODULE_PATH)
patch_audit_log = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(patch_audit_log)


class PatchAuditLogTestBase(unittest.TestCase):
    """テストごとにワークスペース内の一時ディレクトリを使う基底クラス。"""

    def setUp(self):
        scratch = ROOT / ".harness-scratch"
        scratch.mkdir(exist_ok=True)
        self.tmpdir = tempfile.mkdtemp(dir=scratch)
        self.log_path = os.path.join(self.tmpdir, "patch_audit.jsonl")

    def tearDown(self):
        shutil.rmtree(self.tmpdir, ignore_errors=True)


class TestAppendAndReadThree(PatchAuditLogTestBase):
    """3件追記して3件読めることを検証する。"""

    def test_three_entries_round_trip(self):
        """pass/fail の判定結果を3件追記し、3件そのまま読める。"""
        patch_audit_log.append_entry(
            self.log_path,
            {"target": "self/tools/patch_audit_log.py",
             "diff_hash": patch_audit_log.diff_summary_hash("v1 diff"),
             "verdict": "pass"},
        )
        patch_audit_log.append_entry(
            self.log_path,
            {"target": "self/docs/x.md",
             "diff_hash": patch_audit_log.diff_summary_hash("v2 diff"),
             "verdict": "fail"},
        )
        patch_audit_log.append_entry(
            self.log_path,
            {"target": "utils/retry.py",
             "diff_hash": "0" * 40,
             "verdict": "pass"},
        )

        entries = patch_audit_log.read_entries(self.log_path)
        self.assertEqual(len(entries), 3)
        self.assertEqual([e["target"] for e in entries],
                         ["self/tools/patch_audit_log.py", "self/docs/x.md", "utils/retry.py"])
        self.assertEqual([e["verdict"] for e in entries], ["pass", "fail", "pass"])

    def test_entry_has_timestamp_and_diff_hash(self):
        """書き込んだ行に時刻（ts）と差分の要約ハッシュが入る。"""
        patch_audit_log.append_entry(
            self.log_path,
            {"target": "a.py", "diff": "print('hello')", "verdict": "pass"},
        )
        entries = patch_audit_log.read_entries(self.log_path)
        self.assertEqual(len(entries), 1)
        entry = entries[0]
        self.assertIn("ts", entry)
        self.assertEqual(entry["diff_hash"],
                         patch_audit_log.diff_summary_hash("print('hello')"))
        self.assertNotIn("diff", entry)  # 本文は残さずハッシュだけにする


class TestReadSkipsBrokenLines(PatchAuditLogTestBase):
    """不正な行が混じっても読める分だけ返すことを検証する。"""

    def test_broken_lines_are_skipped(self):
        """正常3件の合間に壊れた行を混ぜても、正常な3件だけ返る。"""
        for i in range(3):
            patch_audit_log.append_entry(
                self.log_path,
                {"target": f"f{i}.py", "diff_hash": f"{i}" * 40, "verdict": "pass"},
            )
        with open(self.log_path, "a", encoding="utf-8") as fh:
            fh.write("not json at all\n")
            fh.write("\n")
            fh.write("[1, 2, 3]\n")  # JSON ではあるがオブジェクトでない行
            fh.write('{"target": "g.py", broken\n')
        # 壊れた行の後に正常な追記を追加する（1行1件の形式を維持）。
        patch_audit_log.append_entry(
            self.log_path,
            {"target": "after.py", "diff_hash": "a" * 40, "verdict": "fail"},
        )

        entries = patch_audit_log.read_entries(self.log_path)
        self.assertEqual(len(entries), 4)
        self.assertEqual(entries[0]["target"], "f0.py")
        self.assertEqual(entries[-1]["target"], "after.py")
        # 各行が有効なJSONの辞書であること。
        for entry in entries:
            self.assertIsInstance(entry, dict)

    def test_missing_file_returns_empty(self):
        """存在しないログは空リストを返す。"""
        self.assertEqual(
            patch_audit_log.read_entries(os.path.join(self.tmpdir, "none.jsonl")),
            [],
        )


class TestTargetKeyAlwaysPresent(PatchAuditLogTestBase):
    """対象ファイルのキーが必ず入ることを検証する。"""

    def test_target_key_added_when_omitted(self):
        """target を指定しなくても記録に行が入る。"""
        entry = patch_audit_log.append_entry(
            self.log_path,
            {"diff_hash": "b" * 40, "verdict": "pass"},
        )
        self.assertIn("target", entry)
        rows = patch_audit_log.read_entries(self.log_path)
        self.assertEqual(len(rows), 1)
        self.assertIn("target", rows[0])

    def test_target_key_preserved_when_given(self):
        """target が与えられた場合はその値がそのまま残る。"""
        patch_audit_log.append_entry(
            self.log_path,
            {"target": "keep.py", "diff_hash": "c" * 40, "verdict": "fail"},
        )
        rows = patch_audit_log.read_entries(self.log_path)
        self.assertEqual(rows[0]["target"], "keep.py")


if __name__ == "__main__":
    unittest.main()
