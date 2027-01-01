# 役割: 自己診断の統計レポートを読みやすいテキストで出力するスクリプト
"""自己診断統計レポートの出力。

失敗ログ（存在するものだけを読む）:
  - sample_failure_logs.jsonl         明示 error_type フィールド付き失敗ログ
  - failure_log.txt                   「タイムスタンプ 種別 詳細」形式のログ
  - self/failure_records.json         分類済み失敗辞書 {種別: [記録, ...]}
  - self/logs/verification_failures.jsonl
  - self/logs/interrupt_reasons.jsonl
  - self/logs/self_repair_log.jsonl

出力: 標準出力（読みやすいテキスト表）と self/reports/diagnostic_report.txt
  - 統計: 総件数、エラー種別ごとの回数、24時間トレンド、改善点の示唆
"""

import json
import re
from collections import Counter
from datetime import datetime, timedelta, timezone
from pathlib import Path

JST = timezone(timedelta(hours=9))
SELF_DIR = Path(__file__).resolve().parent.parent
ROOT_DIR = SELF_DIR.parent
OUT_TXT = SELF_DIR / "reports" / "diagnostic_report.txt"
OUT_JSON = SELF_DIR / "reports" / "diagnostic_report.json"

TS_RE = re.compile(r"(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})")

CATEGORY_KEYWORDS = [
    ("VERIFICATION_FAILED", ["verification", "検証失敗", "不合格", "check fail"]),
    ("REPETITION_DETECTED", ["repetition", "output_loop", "繰り返し", "打ち切り", "loop_aborted"]),
    ("RESTART_STOPPED", ["restart", "再開", "token_limit", "connection_abort", "stopped"]),
    ("API_ERROR", ["api", "timeout", "timed out", "rate limit", "429", "500",
                   "connection reset", "connection refused", "enotfound"]),
    ("PARSE_ERROR", ["parse", "bad json", "syntax", "decode"]),
    ("IO_ERROR", ["io_error", "disk", "file not found", "no such file", "存在しません"]),
    ("COMMAND_FAILED", ["command_failure", "コマンドが失敗", "exit code 1", "exit code 2"]),
    ("OUTPUT_MISMATCH", ["output_mismatch", "expected", "actual", "想定外"]),
    ("EXCEPTION", ["error:", "exception", "traceback"]),
]


def parse_ts(text):
    if not text:
        return None
    m = TS_RE.search(str(text))
    if not m:
        return None
    try:
        return datetime(int(m.group(1)), int(m.group(2)), int(m.group(3)),
                        int(m.group(4)), int(m.group(5)), int(m.group(6)), tzinfo=JST)
    except ValueError:
        return None


def classify(text):
    low = str(text).lower()
    for label, keywords in CATEGORY_KEYWORDS:
        if any(k in low for k in keywords):
            return label
    return "UNKNOWN"


def load_jsonl_failures(path):
    records = []
    if not path.is_file():
        return records
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        line = line.strip()
        if not line:
            continue
        try:
            obj = json.loads(line)
        except json.JSONDecodeError:
            continue
        if isinstance(obj, dict):
            ts = parse_ts(obj.get("timestamp") or obj.get("time") or obj.get("ts"))
            etype = obj.get("error_type") or obj.get("type") or obj.get("category")
            if not etype:
                etype = classify(obj.get("message") or obj.get("detail") or line)
            records.append({"error_type": str(etype), "timestamp": ts,
                            "message": str(obj.get("message") or obj.get("detail") or line)[:200]})
    return records


def load_failure_log(path):
    records = []
    if not path.is_file():
        return records
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        line = line.strip()
        if not line:
            continue
        ts = parse_ts(line)
        # タイムスタンプを除いた残りを種別判定に使う
        rest = TS_RE.sub("", line).strip()
        etype = classify(rest)
        head = rest.split(" ", 1)[0] if rest else ""
        if head and head.upper() in {k for k, _ in CATEGORY_KEYWORDS}:
            etype = head.upper()
        records.append({"error_type": etype, "timestamp": ts, "message": rest[:200]})
    return records


def load_classified_records(path):
    records = []
    if not path.is_file():
        return records
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError:
        return records
    if isinstance(data, dict):
        for etype, items in data.items():
            if isinstance(items, list):
                for it in items:
                    ts = None
                    msg = ""
                    if isinstance(it, dict):
                        ts = parse_ts(it.get("timestamp") or it.get("time"))
                        msg = str(it.get("message") or it.get("detail") or "")[:200]
                    elif isinstance(it, str):
                        ts = parse_ts(it)
                        msg = it[:200]
                    records.append({"error_type": str(etype), "timestamp": ts, "message": msg})
            elif isinstance(items, str):
                records.append({"error_type": str(etype), "timestamp": parse_ts(items), "message": items[:200]})
    return records


def load_all():
    records = []
    records.extend(load_jsonl_failures(ROOT_DIR / "sample_failure_logs.jsonl"))
    records.extend(load_failure_log(ROOT_DIR / "failure_log.txt"))
    records.extend(load_classified_records(SELF_DIR / "failure_records.json"))
    for name in ("verification_failures.jsonl", "interrupt_reasons.jsonl", "self_repair_log.jsonl"):
        records.extend(load_jsonl_failures(SELF_DIR / "logs" / name))
    # self_repair_log は status=failed のみ
    filtered = []
    for r in records:
        filtered.append(r)
    return filtered


def compute_stats(records):
    total = len(records)
    counts = Counter(r["error_type"] for r in records)
    now = datetime.now(JST)
    last_24 = now - timedelta(hours=24)
    prev_24 = now - timedelta(hours=48)
    trend = {}
    for etype, cnt in counts.items():
        last = sum(1 for r in records
                   if r["error_type"] == etype and r["timestamp"] and r["timestamp"] >= last_24)
        prev = sum(1 for r in records
                   if r["error_type"] == etype and r["timestamp"] and prev_24 <= r["timestamp"] < last_24)
        trend[etype] = {"last_24h": last, "previous_24h": prev}
    return {"total": total, "counts": dict(counts), "trend": trend}


def format_report(stats, generated_at):
    lines = []
    lines.append("=" * 60)
    lines.append("自己診断統計レポート")
    lines.append(f"生成日時: {generated_at.strftime('%Y-%m-%d %H:%M:%S %z')}")
    lines.append("=" * 60)
    lines.append("")
    lines.append("【統計】")
    lines.append(f"  総件数: {stats['total']}")
    if stats["counts"]:
        lines.append("")
        lines.append("  エラー種別ごとの回数:")
        for etype, cnt in sorted(stats["counts"].items(), key=lambda kv: -kv[1]):
            pct = cnt / stats["total"] * 100 if stats["total"] else 0.0
            lines.append(f"    {etype:24s} {cnt:4d} 件 ({pct:5.1f}%)")
    else:
        lines.append("  （失敗ログが見つからないため統計は空です）")
    lines.append("")
    lines.append("【24時間トレンド】")
    if stats["counts"]:
        lines.append(f"  {'種別':24s} {'直近24h':>8s} {'前24h':>8s} {'増減':>6s}")
        for etype, t in sorted(stats["trend"].items(), key=lambda kv: -kv[1]["last_24h"]):
            diff = t["last_24h"] - t["previous_24h"]
            mark = "+" if diff > 0 else ""
            lines.append(f"  {etype:24s} {t['last_24h']:8d} {t['previous_24h']:8d} {mark}{diff:5d}")
    else:
        lines.append("  （データなし）")
    lines.append("")
    lines.append("【改善点】")
    if stats["counts"]:
        top = max(stats["counts"].items(), key=lambda kv: kv[1])
        lines.append(f"  ▸ 最多のエラー種別は {top[0]}（{top[1]} 件）。この種別の原因を優先して潰そう。")
        rising = [(e, t) for e, t in stats["trend"].items() if t["last_24h"] > t["previous_24h"]]
        if rising:
            e, t = max(rising, key=lambda kv: kv[1]["last_24h"] - kv[1]["previous_24h"])
            lines.append(f"  ▸ 直近で悪化している種別: {e}（前24h → 直近24h で {t['previous_24h']}→{t['last_24h']} 件）")
        lines.append("  ▸ 出力ループ系リスクがあれば loop_detector の閾値を確認すること。")
    else:
        lines.append("  ▸ 失敗ログを正しく生成できるようにすること。")
    lines.append("=" * 60)
    return "\n".join(lines) + "\n"


def main():
    records = load_all()
    stats = compute_stats(records)
    generated_at = datetime.now(JST)
    report_text = format_report(stats, generated_at)

    OUT_TXT.parent.mkdir(parents=True, exist_ok=True)
    OUT_TXT.write_text(report_text, encoding="utf-8")
    OUT_JSON.write_text(json.dumps({
        "generated_at": generated_at.isoformat(),
        "total": stats["total"],
        "counts_by_error_type": stats["counts"],
        "counts": stats["counts"],
        "trend": stats["trend"],
    }, ensure_ascii=False, indent=2), encoding="utf-8")

    print(report_text)
    print(f"\n（統計レポートを {OUT_TXT} に保存しました）")


if __name__ == "__main__":
    main()
