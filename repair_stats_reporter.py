# repair_stats_reporter.py: 修正履歴ログ (repair_attempts.jsonl) を読み込み、成功率と失敗パターンの頻度を要約表示する。
import json
import os
import sys
from collections import Counter

DEFAULT_LOG = "repair_attempts.jsonl"

# result 欄の値を success / failure / unknown に正規化する語彙
SUCCESS_WORDS = {"success", "ok", "pass", "passed", "fixed", "resolved", "done", "成功", "修正完了"}
FAILURE_WORDS = {"failure", "fail", "failed", "error", "失敗", "未解決"}


def load_entries(path):
    """JSONL を 1 行ずつ読み込む。壊れた行は数えてスキップする。

    Returns:
        (entries, skipped): entries は dict のリスト、skipped はパース失敗行数。
    """
    entries, skipped = [], 0
    with open(path, "r", encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            try:
                obj = json.loads(line)
            except (json.JSONDecodeError, ValueError):
                skipped += 1
                continue
            if isinstance(obj, dict):
                entries.append(obj)
            else:
                skipped += 1
    return entries, skipped


def classify_result(value):
    """result フィールドを 'success' / 'failure' / 'unknown' に分類する。"""
    if isinstance(value, bool):
        return "success" if value else "failure"
    if isinstance(value, str):
        v = value.strip().lower()
        if v in SUCCESS_WORDS:
            return "success"
        if v in FAILURE_WORDS:
            return "failure"
        return "unknown"
    return "unknown"


def normalize_pattern(msg):
    """error_message をパターンキーに正規化する（空白詰め・先頭 120 字）。"""
    if not isinstance(msg, str):
        msg = str(msg) if msg is not None else ""
    first = msg.strip().splitlines()[0] if msg.strip() else "(空)"
    return " ".join(first.split())[:120]


def summarize(entries):
    """エントリ一覧から統計 dict を組み立てる。"""
    counts = Counter()
    fail_patterns = Counter()
    target_counts = Counter()
    timestamps = []
    for e in entries:
        kind = classify_result(e.get("result"))
        counts[kind] += 1
        if kind == "failure":
            fail_patterns[normalize_pattern(e.get("error_message"))] += 1
            target_counts[normalize_pattern(e.get("message"))] += 1
        ts = e.get("timestamp")
        if ts is not None:
            timestamps.append(str(ts))
    timestamps.sort()
    total = len(entries)
    success = counts.get("success", 0)
    return {
        "total": total,
        "success": success,
        "failure": counts.get("failure", 0),
        "unknown": counts.get("unknown", 0),
        "success_rate": (success / total * 100.0) if total else 0.0,
        "first_ts": timestamps[0] if timestamps else None,
        "last_ts": timestamps[-1] if timestamps else None,
        "fail_patterns": fail_patterns.most_common(),
        "fail_targets": target_counts.most_common(),
    }


def format_report(stats, path, skipped, top=5):
    """統計 dict を人間が読める文章に整形する。"""
    lines = []
    lines.append("=== 修正サイクル統計 ===")
    lines.append(f"ファイル: {path}")
    note = f"（解析不能 {skipped} 行をスキップ）" if skipped else ""
    lines.append(f"総記録数: {stats['total']}{note}")
    lines.append(
        f"成功: {stats['success']} / 失敗: {stats['failure']} / 不明: {stats['unknown']}"
    )
    lines.append(f"成功率: {stats['success_rate']:.1f}%")
    if stats["first_ts"]:
        lines.append(f"期間: {stats['first_ts']} 〜 {stats['last_ts']}")
    lines.append("")
    if stats["fail_patterns"]:
        lines.append("失敗パターン頻度 (error_message):")
        for pat, n in stats["fail_patterns"][:top]:
            lines.append(f"  {n} x {pat}")
    else:
        lines.append("失敗パターン: なし")
    lines.append("")
    if stats["fail_targets"]:
        lines.append(f"失敗対象 Top {top} (message):")
        for tgt, n in stats["fail_targets"][:top]:
            lines.append(f"  {n} x {tgt}")
    else:
        lines.append("失敗対象: なし")
    return "\n".join(lines)


def self_test():
    """一時 JSONL で集計ロジックを検証する。成功時 SELFTEST_OK を出力して True。"""
    scratch = os.path.join(".harness-scratch")
    os.makedirs(scratch, exist_ok=True)
    path = os.path.join(scratch, "selftest_repair_stats.jsonl")
    rows = [
        {"timestamp": "2027-01-02T00:00:00", "message": "calc.py の修正", "result": "success"},
        {"timestamp": "2027-01-02T00:01:00", "message": "loader.py の修正", "result": False,
         "error_message": "ZeroDivisionError: division by zero"},
        {"timestamp": None, "message": "loader.py の修正", "result": "failure",
         "error_message": "ZeroDivisionError: division by zero\n  File line 42"},
        {"timestamp": "2027-01-02T00:03:00", "message": "other.py", "result": True},
        {"timestamp": "2027-01-02T00:04:00", "message": "unknown thing", "result": "retrying"},
        {"result": "failure", "error_message": None},
    ]
    with open(path, "w", encoding="utf-8") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")
        f.write("{壊れた行\n")  # パース失敗 1 行
    entries, skipped = load_entries(path)
    assert skipped == 1, f"skipped={skipped}"
    s = summarize(entries)
    assert s["total"] == 6, s
    assert s["success"] == 2, s
    assert s["failure"] == 3, s
    assert s["unknown"] == 1, s
    assert abs(s["success_rate"] - 200.0 / 6.0) < 1e-9, s
    assert s["fail_patterns"][0][0] == "ZeroDivisionError: division by zero"
    assert s["fail_patterns"][0][1] == 2, s
    assert s["fail_targets"][0][0] == "loader.py の修正", s
    assert s["first_ts"] == "2027-01-02T00:00:00", s
    assert s["last_ts"] == "2027-01-02T00:04:00", s
    report = format_report(s, path, skipped)
    assert "成功率" in report and "失敗パターン頻度" in report
    os.remove(path)
    print(report)
    print("SELFTEST_OK")
    return True


def main(argv):
    path = DEFAULT_LOG
    top = 5
    selftest = "--self-test" in argv
    args = [a for a in argv if a != "--self-test"]
    for a in args:
        if a.startswith("--top"):
            try:
                top = max(1, int(a.split("=", 1)[1] if "=" in a else args[args.index(a) + 1]))
            except (ValueError, IndexError):
                print(f"警告: --top の値が不正です: {a}", file=sys.stderr)
        elif not a.startswith("--"):
            path = a
    if selftest:
        return 0 if self_test() else 1
    if not os.path.isfile(path):
        print(f"エラー: ログファイルが見つかりません: {path}", file=sys.stderr)
        return 2
    entries, skipped = load_entries(path)
    if not entries:
        print(f"記録がありません: {path}（解析不能 {skipped} 行）")
        return 0
    stats = summarize(entries)
    print(format_report(stats, path, skipped, top=top))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
