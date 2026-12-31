# 例外発生時のスタックトレースをログに記録するユーティリティ
import traceback
import os
import datetime

def log_exception(exc, log_path="self/logs/errors.log"):
    """例外のスタックトレースを指定されたパスに書き込む"""
    os.makedirs(os.path.dirname(log_path), exist_ok=True)
    with open(log_path, "a", encoding="utf-8") as f:
        f.write(f"--- {datetime.datetime.now()} ---\n")
        traceback.print_exception(type(exc), exc, exc.__traceback__, file=f)
        f.write("\n")
