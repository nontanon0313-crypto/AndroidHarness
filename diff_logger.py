# diff_logger.py - 差分生成結果（成功/失敗と内容）をJSONLログに記録する仕組み
"""差分生成結果のログ記録機構。

差分が生成されるたびに、次の情報をログファイル（JSONL 形式）へ追記する:
- タイムスタンプ
- 差分の識別子（patch_id / 説明文）
- 対象ファイルと差分内容（ unified diff テキスト、またはその要約）
- 成功か失敗か、失敗時の理由（reason）、試行回数

これにより後から「なぜ失敗したか」を分析できるデータ基盤を作る。
"""

import json
import os
import sys
from datetime import datetime

LOG_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "logs")
LOG_FILE = os.path.join(LOG_DIR, "diff_generation.log.jsonl")


def _now_iso():
    return datetime.now().strftime("%Y-%m-%dT%H:%M:%S")


def ensure_log_dir(log_dir=LOG_DIR):
    """ログ保存ディレクトリを作成して返す。"""
    os.makedirs(log_dir, exist_ok=True)
    return log_dir


def record_diff_result(
    patch_id,
    target_files,
    diff_text="",
    status="success",
    reason=None,
    attempts=1,
    log_file=LOG_FILE,
):
    """1件の差分生成結果をログに追記する。

    status: "success" または "failure"
    reason: 失敗理由（成功時は None）
    返り値: 書き出したログエントリ（dict）
    """
    if status not in ("success", "failure"):
        raise ValueError("status must be 'success' or 'failure'")

    entry = {
        "timestamp": _now_iso(),
        "patch_id": patch_id,
        "target_files": list(target_files),
        "diff_text": diff_text,
        "diff_lines": diff_text.count("\n") if diff_text else 0,
        "status": status,
        "reason": reason,
        "attempts": attempts,
    }

    os.makedirs(os.path.dirname(log_file), exist_ok=True)
    with open(log_file, "a", encoding="utf-8") as f:
        f.write(json.dumps(entry, ensure_ascii=False) + "\n")
    return entry


def read_log(log_file=LOG_FILE):
    """ログファイル全体をエントリのリストとして読み返す。"""
    if not os.path.exists(log_file):
        return []
    entries = []
    with open(log_file, "r", encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            try:
                entries.append(json.loads(line))
            except json.JSONDecodeError:
                continue
    return entries


def summarize_log(entries=None):
    """ログを集計して {成功数, 失敗数, 失敗理由ごとの件数} を返す。"""
    if entries is None:
        entries = read_log()
    success = sum(1 for e in entries if e.get("status") == "success")
    failures = [e for e in entries if e.get("status") == "failure"]
    reasons = {}
    for e in failures:
        r = e.get("reason") or "unknown"
        reasons[r] = reasons.get(r, 0) + 1
    return {
        "total": len(entries),
        "success": success,
        "failure": len(failures),
        "failure_reasons": reasons,
    }


def _demo():
    """デモ: 成功1件・失敗1件を記録して、ログ内容を確認する。"""
    log_file = os.path.join(
        os.path.dirname(os.path.abspath(__file__)),
        ".harness-scratch",
        "diff_demo.log.jsonl",
    )
    os.makedirs(os.path.dirname(log_file), exist_ok=True)
    if os.path.exists(log_file):
        os.remove(log_file)

    record_diff_result(
        patch_id="demo-001",
        target_files=["self/demo.py"],
        diff_text="--- a/self/demo.py\n+++ b/self/demo.py\n@@ -1 +1 @@\n-old\n+new\n",
        status="success",
        log_file=log_file,
    )
    record_diff_result(
        patch_id="demo-002",
        target_files=["self/demo2.py"],
        diff_text="",
        status="failure",
        reason="conflict: patch does not apply",
        attempts=3,
        log_file=log_file,
    )

    entries = read_log(log_file)
    stats = summarize_log(entries)
    print(f"demo log written: {len(entries)} entries")
    print(f"summary: success={stats['success']} failure={stats['failure']}")
    for r, n in stats["failure_reasons"].items():
        print(f"failure reason '{r}': {n}")
    print("diff log demo OK")


def main():
    # 実行時に現在のログファイルの状況を出力する（記録は record_diff_result から）。
    ensure_log_dir()
    entries = read_log()
    stats = summarize_log(entries)
    print(f"diff logger ready: log file = {LOG_FILE}")
    print(
        "log summary: "
        f"total={stats['total']} success={stats['success']} failure={stats['failure']}"
    )
    if stats["failure_reasons"]:
        print("log failure reasons: " + ", ".join(
            f"{r}={n}" for r, n in sorted(stats["failure_reasons"].items())
        ))
    else:
        print("log failure reasons: none recorded yet")


if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "--demo":
        _demo()
    else:
        main()
