# repair_history_logger.py: repair_attempt_logger の拡張版。どのファイルをどの目的でいつ修正し検証に成功したかを時系列テキストログ logs/repair_history.log に記録する。
"""repair_history_logger.py — 修正履歴の時系列テキストログ。

repair_attempt_logger.py（機械可読 JSONL）の拡張版として、人間が追える
1 行 1 エントリの時系列ログ logs/repair_history.log を記録する。

行フォーマット:
  <YYYY-MM-DD HH:MM:SS> | <OK/FAIL> | file=<対象ファイル> | purpose=<目的>[ | detail=<補足>]

使い方:
  from repair_history_logger import log_repair_event
  log_repair_event("foo.py", "バグ修正", verification_ok=True, detail="rc=0")

  python3 repair_history_logger.py   # 自身で 1 件記録して/logs を確認（初期エントリ作成）
"""
import os
from datetime import datetime

HERE = os.path.dirname(os.path.abspath(__file__))
LOG_PATH = os.path.join(HERE, "logs", "repair_history.log")


def log_repair_event(target_file, purpose, verification_ok, detail="", log_path=LOG_PATH):
    """1 件の修正履歴を logs/repair_history.log に追記し、記録した行を返す。"""
    ts = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
    status = "OK" if verification_ok else "FAIL"
    line = "%s | %s | file=%s | purpose=%s" % (ts, status, target_file, purpose)
    if detail:
        line += " | detail=%s" % detail
    line += "\n"
    os.makedirs(os.path.dirname(log_path), exist_ok=True)
    with open(log_path, "a", encoding="utf-8") as f:
        f.write(line)
    return line


def read_history(log_path=LOG_PATH):
    """記録済みの全行を古い順に返す（検証・集計用）。"""
    if not os.path.exists(log_path):
        return []
    with open(log_path, "r", encoding="utf-8") as f:
        return [ln.rstrip("\n") for ln in f if ln.strip()]


def main():
    line = log_repair_event(
        "repair_history_logger.py",
        "修正履歴の時系列管理用ログ作成",
        verification_ok=True,
        detail="初期エントリ（自己テスト）",
    )
    print("logged:", line.strip())
    print("history lines:", len(read_history()))
    print("exists:", os.path.exists(LOG_PATH))


if __name__ == "__main__":
    main()
