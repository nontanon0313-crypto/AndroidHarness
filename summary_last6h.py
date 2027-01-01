#!/usr/bin/env python3
# 役割: failure_log.txt の直近6時間の失敗件数を集計し JSON で標準出力するスクリプト。
"""failure_log.txt（JSONL）の直近 6 時間の失敗件数を集計する。

ログ形式（JSONL、1 行 1 エントリ）:
  {"timestamp": "2027-01-17T10:00:00+09:00", "reason": "output_loop_aborted"}

- timestamp: ISO 形式文字列 / ISO 形式の time / epoch 秒のいずれも許容
- reason: 省略時は status から推定。失敗扱いステータス以外はスキップ
- JSON 出力:
    {"within_6h": {"total": N, "by_reason": {"<理由名>": 件数, ...}}}
"""

from __future__ import annotations

import argparse
import json
import os
import sys
from collections import Counter
from datetime import datetime, timedelta, timezone

JST = timezone(timedelta(hours=9))
HOURS = 6.0
DEFAULT_LOG = "failure_log.txt"

# 中断/失敗理由の正規化名（別名 → 正規名）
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
    "cancelled_alias": "ユーザー中止",
    "crash": "クラッシュ中断",
    "exception": "例外中断",
}

# 失敗扱いのステータス
FAIL_STATUSES = {"failed", "failure", "error", "aborted", "interrupted",
                 "cancelled", "canceled", "timeout", "crashed", "killed"}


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


def extract_failure(entry: dict) -> str | None:
    """失敗エントリなら正規化した理由を返す。さもなくば None。"""
    status = str(entry.get("status", "")).lower()
    reason_raw = entry.get("reason") or entry.get("cause") or entry.get("error") \
        or entry.get("category") or entry.get("detail")
    if isinstance(reason_raw, str) and reason_raw.strip():
        low = reason_raw.lower()
        if re_search_failure(low) or status in FAIL_STATUSES:
            return normalize_reason(reason_raw)
    if status in FAIL_STATUSES:
        return normalize_reason(status)
    return None


def re_search_failure(low: str) -> bool:
    """理由文字列が失敗関連かを見る（正規表現を避けて単純一致で判断）。"""
    for token in ("中断", "abort", "interrupt", "cancel", "loop", "token",
                  "fail", "error", "crash", "exception", "timeout"):
        if token in low:
            return True
    return False


def load_entries(log_path: str) -> list[dict]:
    """JSONL ログを読み込む。壊れた行は無視する。"""
    entries: list[dict] = []
    if not os.path.isfile(log_path):
        return entries
    with open(log_path, "r", encoding="utf-8", errors="replace") as fh:
        for line in fh:
            line = line.strip()
            if not line:
                continue
            try:
                obj = json.loads(line)
            except json.JSONDecodeError:
                continue
            if isinstance(obj, dict):
                entries.append(obj)
    return entries


def summarize(entries: list[dict], cutoff_epoch: float) -> dict:
    """cutoff_epoch 以降（直近 6 時間分）の失敗件数を集計する。"""
    counts: Counter = Counter()
    for entry in entries:
        epoch = parse_time(entry)
        if epoch is None or epoch < cutoff_epoch:
            continue
        reason = extract_failure(entry)
        if reason:
            counts[reason] += 1
    return {
        "within_6h": {
            "total": sum(counts.values()),
            "by_reason": dict(counts),
        }
    }


def run(log_path: str, now: datetime) -> dict:
    """ログを読み込み JSON サマリーを作る（テスト用エントリポイント）。"""
    cutoff = now.timestamp() - HOURS * 3600
    return summarize(load_entries(log_path), cutoff)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="failure_log.txt の直近 6 時間の失敗件数を JSON で出力する")
    parser.add_argument("--log", default=DEFAULT_LOG,
                       help="対象ログ（JSONL）。既定: %s" % DEFAULT_LOG)
    parser.add_argument("--now", default=None,
                       help="集計基準時刻（ISO 形式）。既定は現在")
    args = parser.parse_args(argv)

    if args.now:
        now = datetime.fromisoformat(args.now)
        if now.tzinfo is None:
            now = now.replace(tzinfo=JST)
    else:
        now = datetime.now(JST)

    print(json.dumps(run(args.log, now), ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
