# 実行結果の成否・詳細をJSON Lines形式でファイルに追記するロガー
import json


class ResultLogger:
    """差分生成プロセス等の各ステップの結果を標準JSON形式で記録する共通ロガー。"""

    def __init__(self, log_file):
        self.log_file = log_file

    def log(self, status, message, details=None):
        entry = {"status": status, "message": message}
        if details is not None:
            entry["details"] = details
        with open(self.log_file, "a", encoding="utf-8") as f:
            f.write(json.dumps(entry, ensure_ascii=False) + "\n")

    def success(self, message, details=None):
        self.log("success", message, details)

    def failure(self, message, details=None):
        self.log("failure", message, details)
