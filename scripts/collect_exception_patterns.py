#!/usr/bin/env python3
# 役割: self/logs/ 直近 7 日間の例外ログを走査し、再開失敗パターン（モデル無応答・出力ループ・トークン超過）を分類して self/docs/exception_restart_summary.md を生成する。

"""EXCEPTION 再開失敗パターン収集スクリプト。

走査対象:
  1. self/logs/（第一候補。存在しない場合は 2 以降のフォールバックを使用）
  2. logs/（ワークスペース直下のログ一式）
  3. ai_data/（例外記録 exceptions.log など）

分類カテゴリ（3 種）:
  - モデル無応答: model_down / no response / resume wait timeout など
  - 出力ループ:   output_loop / loop detected / same command など
  - トークン超過: token limit / max_tokens / context overflow など

7 日間の判定: エントリのタイムスタンプ（ISO 8601 / [YYYY-MM-DD ...] 形式）から求める。
タイムスタンプがないファイルはファイルの更新日時（mtime）用于期間判定に使う。

出力: self/docs/exception_restart_summary.md
  種別名・件数・割合・代表メッセージ（1 行）を表形式で記述する。
"""

import json
import os
import re
import sys
from collections import Counter
from datetime import datetime, timedelta
from pathlib import Path

# --- 設定 ---------------------------------------------------------------

WORKSPACE = Path(__file__).resolve().parent.parent.parent  # ワークスペースルート
PRIMARY_LOG_DIR = WORKSPACE / "self" / "logs"
FALLBACK_LOG_DIRS = [WORKSPACE / "logs", WORKSPACE / "ai_data"]
OUTPUT_PATH = WORKSPACE / "self" / "docs" / "exception_restart_summary.md"
WINDOW_DAYS = 7

# 分類カテゴリとキーワード（小文字で照合）。順序は問わない。
CATEGORY_KEYWORDS = {
    "モデル無応答": [
        "model_down", "model down", "model failure", "no response",
        "resume_wait_timeout", "resume wait timeout", "unresponsive",
        "モデル無応答", "無応答",
    ],
    "出力ループ": [
        "output_loop", "output loop", "loop detected", "loop detected",
        "same command", "repeated identical", "recursive call",
        "出力ループ", "ループ検知",
    ],
    "トークン超過": [
        "token_limit", "token limit", "max_tokens", "maximum tokens",
        "context overflow", "token limit reached", "truncation at",
        "トークン超過", "トークン上限",
    ],
}

# タイムスタンプ抽出パターン
TS_PATTERNS = [
    re.compile(r"\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}:\d{2}"),
]


# --- ユーティリティ -------------------------------------------------------

def parse_timestamp(text):
    """行から最初のタイムスタンプを取り出し datetime に変換する。失敗時は None。"""
    for pat in TS_PATTERNS:
        m = pat.search(text)
        if m:
            raw = m.group(0).replace("T", " ")
            for fmt in ("%Y-%m-%d %H:%M:%S",):
                try:
                    return datetime.strptime(raw, fmt)
                except ValueError:
                    continue
    return None


def within_window(ts, cutoff):
    """タイムスタンプが cutoff（7 日前）以降か。ts が None ならTrue（日付不明は含める）。"""
    return ts is None or ts >= cutoff


def classify_line(line):
    """1 行のテキストを 3 種カテゴリに分類する。該当しなければ None。"""
    low = line.lower()
    for category, keywords in CATEGORY_KEYWORDS.items():
        for kw in keywords:
            if kw.lower() in low:
                return category
    return None


# --- エントリ抽出 ----------------------------------------------------------

def extract_entries(path):
    """ファイルからテキスト行（または JSON 文字列値）のリストを取り出す。"""
    entries = []
    suffix = path.suffix.lower()
    try:
        if suffix == ".json":
            data = json.loads(path.read_text(encoding="utf-8", errors="replace"))
            if isinstance(data, list):
                entries = [str(x) for x in data]
            elif isinstance(data, dict):
                entries = [json.dumps(data, ensure_ascii=False)]
        elif suffix == ".jsonl":
            for raw in path.read_text(encoding="utf-8", errors="replace").splitlines():
                raw = raw.strip()
                if not raw:
                    continue
                try:
                    obj = json.loads(raw)
                    entries.append(json.dumps(obj, ensure_ascii=False))
                except json.JSONDecodeError:
                    entries.append(raw)
        else:  # .log などプレーンテキスト
            entries = path.read_text(
                encoding="utf-8", errors="replace").splitlines()
    except OSError:
        pass
    return entries


def collect(path, cutoff, file_mtime):
    """1 ファイルを走査し、期間内かつ分類済みのエントリを (カテゴリ, 行) で返す。"""
    results = []
    for line in extract_entries(path):
        line = line.strip()
        if not line:
            continue
        category = classify_line(line)
        if category is None:
            continue
        ts = parse_timestamp(line) or file_mtime
        if within_window(ts, cutoff):
            results.append((category, line))
    return results


# --- メイン処理 ------------------------------------------------------------

def gather():
    """対象ディレクトリを決定し、全エントリを収集する。"""
    cutoff = datetime.now() - timedelta(days=WINDOW_DAYS)
    scanned = []

    if PRIMARY_LOG_DIR.is_dir():
        dirs = [PRIMARY_LOG_DIR]
        source_note = "self/logs/"
    else:
        dirs = [d for d in FALLBACK_LOG_DIRS if d.is_dir()]
        source_note = "self/logs/ が存在しないためフォールバック: " + ", ".join(
            str(d.relative_to(WORKSPACE)) for d in dirs)

    counts = Counter()
    representatives = {}
    for directory in dirs:
        for path in sorted(directory.rglob("*")):
            if not path.is_file():
                continue
            if path.suffix.lower() not in (".log", ".jsonl", ".json", ".txt"):
                continue
            try:
                file_mtime = datetime.fromtimestamp(path.stat().st_mtime)
            except OSError:
                file_mtime = None
            scanned.append(str(path.relative_to(WORKSPACE)))
            for category, line in collect(path, cutoff, file_mtime):
                counts[category] += 1
                if category not in representatives:
                    representatives[category] = line
    return counts, representatives, source_note, scanned, cutoff


def write_summary(counts, representatives, source_note, scanned, cutoff):
    """集計結果を Markdown に書き出す。"""
    total = sum(counts.values())
    lines = [
        "# EXCEPTION 再開失敗パターン集計",
        "",
        f"- 生成日時: {datetime.now().strftime('%Y-%m-%d %H:%M')}",
        f"- 対象期間: 直近 {WINDOW_DAYS} 日間（{cutoff.strftime('%Y-%m-%d %H:%M')} 以降）",
        f"- 走査元: {source_note}",
        f"- 走査ファイル数: {len(scanned)}",
        f"- 分類済み再開失敗エントリ数: {total}",
        "",
        "| 種別名 | 件数 | 割合 | 代表メッセージ（1 行） |",
        "|---|---|---|---|",
    ]
    for category in CATEGORY_KEYWORDS:
        n = counts.get(category, 0)
        pct = f"{(n / total * 100):.1f}%" if total else "0.0%"
        rep = representatives.get(category, "（該当なし）")
        rep = rep.replace("|", "\\|")
        if len(rep) > 120:
            rep = rep[:117] + "..."
        lines.append(f"| {category} | {n} | {pct} | {rep} |")
    lines += [
        "",
        "## 注記",
        "",
        "- タイムスタンプのないエントリはファイルの更新日時で期間判定した。",
        "- 「モデル無応答」「出力ループ」「トークン超過」以外の中断理由（レート制限・接続など）は集計対象外。",
        "",
    ]
    OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT_PATH.write_text("\n".join(lines), encoding="utf-8")
    return total


def main():
    counts, representatives, source_note, scanned, cutoff = gather()
    total = write_summary(counts, representatives, source_note, scanned, cutoff)
    print(f"走査ファイル数: {len(scanned)}")
    print(f"分類済みエントリ数: {total}")
    for category in CATEGORY_KEYWORDS:
        print(f"  {category}: {counts.get(category, 0)}")
    print(f"出力: {OUTPUT_PATH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
