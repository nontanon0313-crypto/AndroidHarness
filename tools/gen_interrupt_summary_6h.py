#!/usr/bin/env python3
# 役割: 直近6時間の中断理由をログから集計し summary_6h_20270117.txt（中断 6h サマリー）へ書き出す。

from __future__ import annotations

import argparse
import json
import os
import re
import sys
from collections import Counter
from datetime import datetime, timedelta, timezone

JST = timezone(timedelta(hours=9))
DEFAULT_OUTPUT = "summary_6h_20270117.txt"
HOURS = 6.0

# 中断理由の正規化名（別名 → 正規名）
REASON_ALIASES = {
    "output_loop_aborted": "出力ループ中断",
    "output_loop": "出力ループ中断",
    "loop_aborted": "出力ループ中断",
    "loop": "出力ループ中断",
    "token_limit": "トークン制限中断",
    "token_limit_reached": "トークン制限中断",
    "token": "トークン制限中断",
    "verification_failed": "検証失敗中断",
    "verify_failed": "検証失敗中断",
    "check_failed": "検証失敗中断",
    "user_cancel": "ユーザー中止",
    "cancelled": "ユーザー中止",
    "crash": "クラッシュ中断",
    "exception": "例外中断",
    "timeout": "タイムアウト中断",
    "interrupted": "システム中断",
}

# 中断とみなすステータス
FAIL_STATUSES = {"failed", "failure", "error", "aborted", "interrupted",
                 "cancelled", "canceled", "timeout", "crashed", "killed"}

REASON_KEY_HINTS = ("reason", "cause", "error", "category", "detail")


def normalize_reason(raw: str) -> str:
    """中断理由の文字列を正規化名に寄せる。"""
    key = raw.strip().lower()
    if key in REASON_ALIASES:
        return REASON_ALIASES[key]
    for alias, name in REASON_ALIASES.items():
        if alias in key:
            return name
    if "loop" in key:
        return "出力ループ中断"
    if "token" in key:
        return "トークン制限中断"
    if "check" in key or "verify" in key or "parse" in key or "style" in key:
        return "検証失敗中断"
    return "その他中断"


def parse_time(entry: dict) -> float | None:
    """エントリから epoch 秒を取り出す。"""
    if "epoch" in entry:
        try:
            return float(entry["epoch"])
        except (TypeError, ValueError):
            pass
    ts = entry.get("timestamp") or entry.get("time") or ""
    if ts:
        try:
            return datetime.fromisoformat(str(ts)).timestamp()
        except ValueError:
            pass
    return None


def extract_interrupt(entry: dict) -> str | None:
    """中断エントリなら正規化した理由を返す。さもなくば None。"""
    status = str(entry.get("status", "")).lower()
    reason_raw = None
    for key in REASON_KEY_HINTS:
        val = entry.get(key)
        if val:
            reason_raw = str(val)
            break
    if status in FAIL_STATUSES:
        return normalize_reason(reason_raw or status)
    if reason_raw:
        low = reason_raw.lower()
        if re.search(r"中断|abort|interrupt|cancel|loop|token", low):
            return normalize_reason(reason_raw)
    return None


def iter_json_files(root: str):
    """ワークスペース内の JSONL / JSON ログを再帰探索する。"""
    skip = {".git", ".harness-scratch", "__pycache__", "node_modules"}
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in skip]
        for name in filenames:
            if name.endswith((".jsonl", ".json")):
                yield os.path.join(dirpath, name)


def collect_interrupts(root: str, cutoff: float) -> list[tuple[float, str, str]]:
    """cutoff 以降の中断記録を (epoch, 理由, ソース) の一覧で返す。"""
    records: list[tuple[float, str, str]] = []
    for path in iter_json_files(root):
        try:
            with open(path, "r", encoding="utf-8", errors="replace") as fh:
                text = fh.read()
        except OSError:
            continue
        candidates = []
        if path.endswith(".jsonl"):
            for line in text.splitlines():
                line = line.strip()
                if not line:
                    continue
                try:
                    obj = json.loads(line)
                except json.JSONDecodeError:
                    continue
                if isinstance(obj, dict):
                    candidates.append(obj)
        else:
            try:
                obj = json.loads(text)
            except json.JSONDecodeError:
                continue
            if isinstance(obj, list):
                candidates = [x for x in obj if isinstance(x, dict)]
            elif isinstance(obj, dict):
                events = obj.get("events") or obj.get("causes") or []
                if isinstance(events, list):
                    candidates = [x for x in events if isinstance(x, dict)]
                else:
                    candidates = [obj]
        for entry in candidates:
            epoch = parse_time(entry)
            if epoch is None or epoch < cutoff:
                continue
            reason = extract_interrupt(entry)
            if reason:
                records.append((epoch, reason, path))
    records.sort(key=lambda r: r[0])
    return records


def render(counts: Counter, records: list, hours: float, now: datetime) -> str:
    """サマリー本文を組み立てる（「中断 6h」の文言を含める）。"""
    lines = []
    lines.append("# 中断理由サマリー（直近 %g 時間 / 中断 6h）" % hours)
    lines.append("")
    lines.append("生成時刻: %s" % now.strftime("%Y-%m-%d %H:%M:%S %Z"))
    lines.append("対象: 過去 %g 時間の中断記録（中断 6h 集計）" % hours)
    lines.append("")
    if not counts:
        lines.append("対象期間（中断 6h）に中断記録はありませんでした。")
        lines.append("（ログが空でも運用上の欠陥ではないため、この行で区別する）")
    else:
        total = sum(counts.values())
        lines.append("中断件数: %d 件（理由 %d 種類）" % (total, len(counts)))
        lines.append("")
        lines.append("理由別件数:")
        for reason, count in counts.most_common():
            lines.append("  - %s: %d 件" % (reason, count))
        lines.append("")
        lines.append("時系列:")
        for epoch, reason, src in records:
            when = datetime.fromtimestamp(epoch, JST).strftime("%m-%d %H:%M")
            lines.append("  - %s %s（%s）" % (when, reason, os.path.basename(src)))
        lines.append("")
        lines.append("改善の推奨:")
        top, top_count = counts.most_common(1)[0]
        lines.append("  → 最多理由「%s」（%d 件）の再発防止策を先に検討する。" % (top, top_count))
    lines.append("")
    return "\n".join(lines)


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(
        description="直近6時間の中断理由サマリーを %s へ書き出す" % DEFAULT_OUTPUT)
    parser.add_argument("--hours", type=float, default=HOURS,
                        help="集計対象期間（時間）。デフォルト %g" % HOURS)
    parser.add_argument("--root", default=None,
                        help="走査対象のワークスペースルート。デフォルトはスクリプトの親の親")
    parser.add_argument("--output", default=None,
                        help="出力ファイル。デフォルトはワークスペース直下の %s" % DEFAULT_OUTPUT)
    args = parser.parse_args(argv)

    root = args.root or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    out_path = args.output or os.path.join(root, DEFAULT_OUTPUT)

    now = datetime.now(JST)
    cutoff = now.timestamp() - args.hours * 3600

    records = collect_interrupts(root, cutoff)
    counts = Counter(reason for _, reason, _ in records)
    text = render(counts, records, args.hours, now)

    with open(out_path, "w", encoding="utf-8") as fh:
        fh.write(text)
    print(text)
    print("書き出し: %s" % out_path, file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
