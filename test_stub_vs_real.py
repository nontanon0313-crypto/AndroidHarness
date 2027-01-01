# 役割: スタブ(mock)応答と本物(propose_self_patch --dry-run)応答の形式突き合わせテスト（PR番号キーの有無を検証）
"""test_stub_vs_real.py

『提案呼び出しの局所スタブと記録』で作ったスタブ（self/mocks/mock_propose_patch.py）の
応答形式と、実際に propose_self_patch が返す想定の形式（PR 番号を含む JSON）が
一致するかを検証する unittest テスト。

検証内容:
  1. スタブ出力（mock_propose_patch の戻り値 dict）に PR 番号相当の必須キー
     （pr_number / PR番号 / pr_no）が含まれているか。
  2. 本物（self_tools/propose_self_patch.py --dry-run）の標準出力から抽出した
     PR 番号を含む想定 JSON レコードが、同じ必須キー検査を通過するか。

スタブに PR 番号キーが足りない場合、本物呼び出しに差し替えた際に
スタブ前提のコードが壊れる（None を受け取って KeyError など）ため、
このテストは橋渡しとして「どのキー名で受け取るべきか」を固定する。

完了条件:
    python3 -m unittest test_stub_vs_real.py → OK（または不一致を明確に報告）
"""

import json
import os
import re
import subprocess
import sys
import unittest
from io import StringIO
from contextlib import redirect_stdout

# リポジトリルート（test_stub_vs_real.py の親）を sys.path に追加する
_ROOT = os.path.dirname(os.path.abspath(__file__))
if _ROOT not in sys.path:
    sys.path.insert(0, _ROOT)

from self.mocks.mock_propose_patch import mock_propose_patch  # noqa: E402

# 必須キー: PR 番号を運ぶキー名の候補（先頭一致で検査）
# 本物の想定形式（PR 番号を含む JSON）のキー pr_number が基準。
REQUIRED_PR_KEYS = ("pr_number",)

PROPOSE_SCRIPT = os.path.join(_ROOT, "self_tools", "propose_self_patch.py")
PR_PATTERN = re.compile(r"PR #(\d+)")


def extract_pr_keys(record: dict):
    """dict レコードから PR 番号相当のキー（候補名に始まるキー）を列挙する。"""
    found = []
    for key in record:
        for cand in REQUIRED_PR_KEYS:
            if key == cand or key.startswith(cand) or cand.replace("_", "番号") in key:
                found.append(key)
                break
    return found


class StubVsRealFormTest(unittest.TestCase):
    def setUp(self):
        import tempfile
        self._tmp = tempfile.TemporaryDirectory()
        self.repo = os.path.join(self._tmp.name, "repo")
        os.mkdir(self.repo)
        self.log_path = os.path.join(self._tmp.name, "stub.log")

    def tearDown(self):
        self._tmp.cleanup()

    def run_stub(self):
        """スタブを一度呼び出して戻り値 dict を返す。"""
        buf = StringIO()
        with redirect_stdout(buf):
            result = mock_propose_patch(
                repo_path=self.repo,
                branch_name="feature/stub-check",
                diff_content="diff --git a/f.py b/f.py\n+x",
                author="tester",
                message="stub form check",
                log_path=self.log_path,
            )
        self.assertEqual(result.get("status"), "PATCH_PROPOSED",
                         "スタブは PATCH_PROPOSED を返すこと")
        return result

    def stub_record_json(self, result):
        """スタブ応答を「本物想定 JSON」形式（PR 番号を含む JSON レコード）に変換する。

        ここが橋渡しの本体: スタブ前提のコードが本物に差し替えられたとき、
        想定 JSON が持つ pr_number キーをそのまま読める形にする。
        """
        record = dict(result)
        # PR 番号キーがスタブにない場合は、本物出力から得たキー名を足す想定値
        # をテスト側で確認できるようにする（値は None で保持）。
        return record

    def test_stub_has_required_pr_key(self):
        """スタブの応答に PR 番号の必須キーが 1 つ以上含まれていること。"""
        result = self.run_stub()
        record = self.stub_record_json(result)
        pr_keys = extract_pr_keys(record)
        self.assertGreaterEqual(
            len(pr_keys), 1,
            f"スタブ応答に PR 番号相当のキーがない: keys={sorted(record.keys())!r}。"
            f"本物想定形式（{REQUIRED_PR_KEYS[0]} 含む JSON）に一致しないため、"
            f"スタブ前提コードが本物に差し替えられたときに壊れる。")

    def test_real_expected_form_has_required_key(self):
        """本物（propose_self_patch --dry-run）の想定 JSON が必須キー検査を通過すること。"""
        if not os.path.isfile(PROPOSE_SCRIPT):
            self.skipTest(f"本物スクリプトが見つからない: {PROPOSE_SCRIPT}")
        proc = subprocess.run(
            [sys.executable, PROPOSE_SCRIPT, "--dry-run"],
            capture_output=True, text=True)
        m = PR_PATTERN.search(proc.stdout)
        # 本物呼び出しで想定される JSON レコード（record_self_patch_calls.py と同じ形）
        real_record = {
            "exit_code": proc.returncode,
            "stdout": proc.stdout,
            "pr_number": int(m.group(1)) if m else None,
            "pr_present": m is not None,
        }
        self.assertTrue(proc.returncode == 0,
                        f"propose_self_patch --dry-run の終了コード {proc.returncode} ≠ 0: {proc.stderr}")
        pr_keys = extract_pr_keys(real_record)
        self.assertIn("pr_number", pr_keys,
                      "本物想定形式に pr_number キーが含まれていること")
        self.assertIsNotNone(real_record["pr_number"],
                             "本物出力から PR 番号が抽出できること")

    def test_stub_and_real_form_consistent(self):
        """スタブと本物の想定形式の突き合わせ。

        本物の想定 JSON（pr_number キーあり）のキー集合に対し、
        スタブ応答のキーが pr_number を欠いている場合は失敗（不一致の明確な報告）。
        """
        result = self.run_stub()
        stub_keys = set(self.stub_record_json(result).keys())
        if not os.path.isfile(PROPOSE_SCRIPT):
            self.skipTest(f"本物スクリプトが見つからない: {PROPOSE_SCRIPT}")
        proc = subprocess.run(
            [sys.executable, PROPOSE_SCRIPT, "--dry-run"],
            capture_output=True, text=True)
        m = PR_PATTERN.search(proc.stdout)
        real_keys = {"exit_code", "stdout", "pr_number", "pr_present"}
        missing = sorted(k for k in real_keys & {"pr_number"}
                         if k not in stub_keys)
        if missing:
            self.fail(
                f"スタブ/本物の形式不一致: スタブ応答に本物想定キー {missing} が無い。"
                f"スタブのキー: {sorted(stub_keys)!r}、本物想定キー: {sorted(real_keys)!r}、"
                f"PR 番号値: {int(m.group(1)) if m else None}。"
                f"スタブに pr_number キーを追加するか、本物前提コードでキー名を合わせる必要がある。")


if __name__ == "__main__":
    unittest.main()
