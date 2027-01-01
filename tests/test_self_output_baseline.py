# 役割: self/failure_summarizer.py の render_summary の今の出力を固定する基準テスト（改善前の基準点）
import importlib.util
import os
import unittest
_SPEC = importlib.util.spec_from_file_location(
    "failure_summarizer",
    os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                 "self", "failure_summarizer.py"),
)
_MOD = importlib.util.module_from_spec(_SPEC)
_SPEC.loader.exec_module(_MOD)

def _render(records):
    return _MOD.render_summary(records, _MOD.group_failures(records))

def _case_empty():
    return []

def _case_single():
    return [{
        "timestamp": "2027-01-02T00:00:01Z",
        "error_type": "timeout",
        "message": "コマンド「pytest」が失敗しました: timeout",
        "details": {"command": "pytest -q"},
    }]

def _case_multi():
    return [
        {"timestamp": "2027-01-02T00:00:01Z", "error_type": "timeout",
         "message": "コマンド「pytest -q」がタイムアウトしました",
         "details": {"command": "pytest -q"}},
        {"timestamp": "2027-01-02T00:00:02Z", "error_type": "timeout",
         "message": "コマンド「pytest -q」がタイムアウトしました",
         "details": {"command": "pytest -q"}},
        {"timestamp": "2027-01-02T00:00:03Z", "error_type": "not_found",
         "message": "コマンド「ls」が失敗しました: no such file",
         "details": {"command": "ls missing"}},
    ]

class TestSelfOutputBaseline(unittest.TestCase):
    
    def test_empty_input(self):
        self.assertEqual(_render(_case_empty()),
            "=== 検証失敗 自動要約 ===\n"
            "総失敗件数: 0 件 / パターン数: 0\n"
            "データなし: 失敗ログが見つからないか、0 件です。\n"
            "要約: 失敗記録なし (正常状態)")
    
    def test_single_failure(self):
        self.assertEqual(_render(_case_single()),
            "=== 検証失敗 自動要約 ===\n"
            "総失敗件数: 1 件 / パターン数: 1\n"
            "繰り返し失敗 (同じ失敗 2 回以上): 0 パターン\n"
            "\n"
            "--- 上位失敗パターン ---\n"
            "1. [回数 1] カテゴリ: timeout\n"
            "   コマンド: pytest -q\n"
            "   エラー例: コマンド「pytest」が失敗しました: timeout\n"
            "   初回: 2027-01-02T00:00:01Z / 最終: 2027-01-02T00:00:01Z\n"
            "\n"
            "--- カテゴリ別集計 ---\n"
            "- timeout: 1 件\n"
            "\n"
            "--- 対策ヒント ---\n"
            "- [timeout x1] タイムアウト失敗が多い: コマンドを分割・短くするか、待機時間を確認する。\n"
            "\n"
            "要約: 繰り返し失敗なし。単発失敗 1 件。")
    
    def test_multiple_failures(self):
        self.assertEqual(_render(_case_multi()),
            "=== 検証失敗 自動要約 ===\n"
            "総失敗件数: 3 件 / パターン数: 2\n"
            "繰り返し失敗 (同じ失敗 2 回以上): 1 パターン\n"
            "\n"
            "--- 上位失敗パターン ---\n"
            "1. [回数 2] カテゴリ: timeout\n"
            "   コマンド: pytest -q\n"
            "   エラー例: コマンド「pytest -q」がタイムアウトしました\n"
            "   初回: 2027-01-02T00:00:01Z / 最終: 2027-01-02T00:00:02Z\n"
            "2. [回数 1] カテゴリ: not_found\n"
            "   コマンド: ls missing\n"
            "   エラー例: コマンド「ls」が失敗しました: no such file\n"
            "   初回: 2027-01-02T00:00:03Z / 最終: 2027-01-02T00:00:03Z\n"
            "\n"
            "--- カテゴリ別集計 ---\n"
            "- timeout: 2 件\n"
            "- not_found: 1 件\n"
            "\n"
            "--- 対策ヒント ---\n"
            "- [timeout x2] タイムアウト失敗が多い: コマンドを分割・短くするか、待機時間を確認する。\n"
            "- [not_found x1] ファイル/パス不存在が多い: 実行前にパスの存在を確かめる (検証側の環境差異に注意)。\n"
            "\n"
            "要約: 繰り返し失敗 1 パターン (最多: timeout x2) に注意。")
if __name__ == "__main__":
    unittest.main()
