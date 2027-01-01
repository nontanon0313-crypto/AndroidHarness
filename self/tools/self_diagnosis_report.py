# 役割: 失敗ログをエラー種別ごとに集計し、回数と傾向を self/reports/self_diagnosis.json へ出力するスクリプト
"""自己診断統計レポート出力。

失敗統計の元ログ（存在するものだけを読む）:
  - sample_failure_logs.jsonl         明示 error_type フィールド付き失敗ログ
  - failure_log.txt                   「タイムスタンプ 種別 詳細」形式＋キーワード行
  - self/failure_records.json         分類済み失敗辞書 {種別: [記録,...]}（あれば）
  - self/logs/verification_failures.jsonl  検証失敗（あれば）
  - self/logs/interrupt_reasons.jsonl      中断理由（あれば）
  - self/logs/self_repair_log.jsonl        status=failed の自己修復失敗（あれば）

出力: self/reports/self_diagnosis.json
  - エラー種別ごとの回数（エラー種別 / counts_by_error_type）
  - 傾向（直近24時間 vs 前24時間、日次推移、増減ラベル）
"""

import json
import re
from collections import Counter, defaultdict
from datetime import datetime, timedelta, timezone
from pathlib import Path

JST = timezone(timedelta(hours=9))
SELF_DIR = Path(__file__).resolve().parent.parent   # self/
ROOT_DIR = SELF_DIR.parent                          # workspace root
OUT_PATH = SELF_DIR / "reports" / "self_diagnosis.json"

TS_RE = re.compile(r"(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})")

# エラー種別ごとのキーワード（OR 条件・大文字小文字無視）。明示フィールドが無い行の分類に使う。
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


def _parse_ts(text):
    """ISO 風タイムスタンプから datetime(JST) を返す。できなければ None。"""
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
    """自由記述テキストをエラー種別ラベルに分類する（OR キーワード部分一致）。"""
    low = str(text).lower()
    for category, keywords in CATEGORY_KEYWORDS:
        if any(word.lower() in low for word in keywords):
            return category
    return "UNKNOWN"


def load_records():
    """全ログソースから {category, epoch, text} のレコードリストを作る。"""
    records = []

    def add(category, epoch, text):
        records.append({"category": category, "epoch": epoch, "text": str(text)[:200]})

    def epoch_of(rec):
        dt = _parse_ts(rec.get("timestamp"))
        if dt:
            return dt.timestamp()
        return rec.get("epoch")

    # 1) sample_failure_logs.jsonl: 明示 error_type を優先
    path = ROOT_DIR / "sample_failure_logs.jsonl"
    if path.is_file():
        for line in path.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if not line:
                continue
            try:
                rec = json.loads(line)
            except ValueError:
                add("UNKNOWN", None, line)
                continue
            label = rec.get("error_type") or classify(rec.get("message", ""))
            add(str(label).upper(), epoch_of(rec),
                json.dumps(rec, ensure_ascii=False))

    # 2) failure_log.txt: タイムスタンプ直後の大文字種別トークンを優先、無ければキーワード分類
    path = ROOT_DIR / "failure_log.txt"
    if path.is_file():
        for line in path.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if not line:
                continue
            dt = _parse_ts(line[:40])
            parts = line.split(None, 2)
            label = None
            if dt is not None and len(parts) >= 2 and re.match(r"^[A-Z_]{3,}$", parts[1]):
                label = parts[1]
            elif dt is None and len(parts) >= 2 and re.match(r"^[A-Z_]{3,}$", parts[0]):
                label = parts[0]
            if label is None:
                label = classify(line)
            add(label.upper(), dt.timestamp() if dt else None, line)

    # 3) self/failure_records.json: {種別: [記録...]}
    path = SELF_DIR / "failure_records.json"
    if path.is_file():
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
            if isinstance(data, dict):
                for category, entries in data.items():
                    for rec in entries if isinstance(entries, list) else []:
                        text = json.dumps(rec, ensure_ascii=False) if isinstance(rec, dict) else str(rec)
                        add(category, epoch_of(rec) if isinstance(rec, dict) else None, text)
        except (OSError, ValueError):
            pass

    # 4) self/logs/*.jsonl: 明示キー(failure_category/reason/status)を優先
    for name in ("verification_failures.jsonl", "interrupt_reasons.jsonl"):
        path = SELF_DIR / "logs" / name
        if not path.is_file():
            continue
        for line in path.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if not line:
                continue
            try:
                rec = json.loads(line)
            except ValueError:
                add("UNKNOWN", None, line)
                continue
            label = rec.get("failure_category") or rec.get("reason") or rec.get("status")
            if not label or label in ("failed", "started", "success"):
                label = classify(" ".join(str(rec.get(k) or "") for k in
                                          ("detail", "reason", "status", "command")))
            add(str(label).upper(), epoch_of(rec), json.dumps(rec, ensure_ascii=False))

    # 5) self/logs/self_repair_log.jsonl: status=failed のみ失敗として数える
    path = SELF_DIR / "logs" / "self_repair_log.jsonl"
    if path.is_file():
        for line in path.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if not line:
                continue
            try:
                rec = json.loads(line)
            except ValueError:
                continue
            if rec.get("status") == "failed":
                add("SELF_REPAIR_FAILED", epoch_of(rec), json.dumps(rec, ensure_ascii=False))
    return records


def build_trend(records, now):
    """エラー種別ごとの傾向: 直近24h件数、前24h件数、増減ラベル、日次推移。"""
    window = 24 * 3600
    recent = Counter()
    previous = Counter()
    daily = defaultdict(Counter)
    today = now.replace(hour=0, minute=0, second=0, microsecond=0)
    for rec in records:
        epoch = rec.get("epoch")
        category = rec["category"]
        if epoch is None:
            recent[category] += 1  # 時刻不明は直近に含める
            daily[today][category] += 1
            continue
        age = now.timestamp() - epoch
        if age < 0:
            recent[category] += 1
        elif age <= window:
            recent[category] += 1
        elif age <= 2 * window:
            previous[category] += 1
        day = datetime.fromtimestamp(epoch, tz=JST).replace(hour=0, minute=0, second=0, microsecond=0)
        daily[day][category] += 1

    def trend_label(r, p):
        if p == 0 and r == 0:
            return "stable"
        if p == 0:
            return "increasing"   # 過去窓に無く今回増えた
        if r > p * 1.5:
            return "increasing"
        if r < p * 0.5:
            return "decreasing"
        return "stable"

    categories = sorted({rec["category"] for rec in records} | set(recent) | set(previous))
    per_category = {}
    for category in categories:
        r, p = recent[category], previous[category]
        per_category[category] = {"last_24h": r, "previous_24h": p, "trend": trend_label(r, p)}
    daily_series = []
    for day in sorted(daily):
        entry = {"date": day.strftime("%Y-%m-%d")}
        entry.update(dict(daily[day]))
        daily_series.append(entry)
    return per_category, daily_series


def main():
    now = datetime.now(tz=JST)
    records = load_records()
    counts = Counter(rec["category"] for rec in records)
    per_category_trend, daily_series = build_trend(records, now)
    samples = {}
    for rec in records:
        samples.setdefault(rec["category"], rec["text"])

    report = {
        "generated_at": now.isoformat(),
        "total": sum(counts.values()),
        "エラー種別": dict(sorted(counts.items())),          # 完了条件の日本語キー
        "counts_by_error_type": dict(sorted(counts.items())),
        "counts": dict(sorted(counts.items())),
        "trend_by_error_type": per_category_trend,
        "daily_counts": daily_series,
        "samples": samples,
        "sources": sorted({str(p.relative_to(ROOT_DIR)) for p in [
            ROOT_DIR / "sample_failure_logs.jsonl",
            ROOT_DIR / "failure_log.txt",
            SELF_DIR / "failure_records.json",
            SELF_DIR / "logs" / "verification_failures.jsonl",
            SELF_DIR / "logs" / "interrupt_reasons.jsonl",
            SELF_DIR / "logs" / "self_repair_log.jsonl"] if p.is_file()}),
    }
    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUT_PATH.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n",
                        encoding="utf-8")
    print("出力完了:", OUT_PATH)
    print("total =", report["total"], "種別数 =", len(counts))
    for category, count in sorted(counts.items(), key=lambda kv: -kv[1]):
        t = per_category_trend[category]["trend"]
        print(f"  {category}: {count} ({t})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
