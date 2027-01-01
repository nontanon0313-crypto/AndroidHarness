# 役割: self/ 内のログファイルを読み、失敗の種類ごとの件数を数えて markdown に書き出す
"""失敗の種類ごとの件数カウント。

self/ 配下のログらしいファイル（*.json / *.log / *.jsonl / *.txt）を読み、
失敗の種類（VERIFICATION_FAILED / TASK_FAILED / EXCEPTION など）ごとの件数を
数え、self/reports/fail_kinds_count.md に書き出す。実行すると要約を標準出力にも出す。
"""

from __future__ import annotations

import json
import re
import sys
from collections import Counter
from datetime import datetime
from pathlib import Path

# 数える対象の失敗種類のトークン（この順に出力量が多い順に並べる）
FAIL_KINDS = [
    "VERIFICATION_FAILED",
    "TASK_FAILED",
    "OUTPUT_LOOP",
    "API_ERROR",
    "EXCEPTION",
    "TIMEOUT",
    "IO_ERROR",
    "PARSE_ERROR",
    "MIDRUN_CHECK_FAIL",
    "UNKNOWN",
]
TOKEN_SET = set(FAIL_KINDS)

# JSON の中から件数表（种类 -> 件数）を探すキー
COUNT_KEYS = {"counts", "counts_by_error_type", "エラー種別", "error_counts", "fail_kinds"}

# 走査から外すディレクトリ（アプリ本体・バックアップ・作業用）
SKIP_DIRS = {".git", ".harness-scratch", "__pycache__", "app", "backups", "sim", "proto"}
# 読み上げる拡張子
LOG_EXTS = {".json", ".jsonl", ".log", ".txt"}

ROOT = Path(__file__).resolve().parents[1]  # self/
OUT_PATH = ROOT / "reports" / "fail_kinds_count.md"


def iter_log_files(root: Path):
    """self/ 内のログらしいファイルを再帰的に列挙する。"""
    for path in sorted(root.rglob("*")):
        if not path.is_file() or path.suffix not in LOG_EXTS:
            continue
        if SKIP_DIRS & set(path.relative_to(root).parts[:-1]):
            continue
        yield path


def counts_from_json(path: Path) -> Counter:
    """JSON ファイルから 種類ごとの件数 表を取り出して数える。見つからなければ空。"""
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (json.JSONDecodeError, UnicodeDecodeError, OSError):
        return Counter()

    found = Counter()

    def walk(obj):
        if isinstance(obj, dict):
            for key, value in obj.items():
                if key in COUNT_KEYS and isinstance(value, dict):
                    for kind, num in value.items():
                        if kind in TOKEN_SET and isinstance(num, int) and num >= 0:
                            found[kind] += num
                else:
                    walk(value)
        elif isinstance(obj, list):
            for item in obj:
                walk(item)

    walk(data)
    return found


def counts_from_text(path: Path) -> Counter:
    """テキストファイルから失敗種類のトークンを数える（1行に1種類まで数える）。"""
    found = Counter()
    try:
        text = path.read_text(encoding="utf-8", errors="replace")
    except OSError:
        return found
    for line in text.splitlines():
        seen_in_line = set()
        for kind in FAIL_KINDS:
            if kind in line and kind not in seen_in_line:
                found[kind] += 1
                seen_in_line.add(kind)
    return found


def main() -> int:
    total = Counter()
    per_file: dict[str, Counter] = {}
    scanned = 0

    for path in iter_log_files(ROOT):
        if path == OUT_PATH:
            continue  # 自分自身の出力は数えない
        rel = path.relative_to(ROOT).as_posix()
        if path.suffix == ".json":
            counts = counts_from_json(path)
            if not counts:
                counts = counts_from_text(path)  # JSON 内に件数表が無ければテキスト扱い
        else:
            counts = counts_from_text(path)
        if counts:
            scanned += 1
            per_file[rel] = counts
            total.update(counts)

    now = datetime.now().astimezone().isoformat(timespec="seconds")
    lines = [
        "# 失敗の種類ごとの件数",
        "",
        f"- 生成日時: {now}",
        f"- 対象: {ROOT} 内のログファイル（{scanned} ファイルに失敗記録あり）",
        "",
        "## 種類ごとの合計",
        "",
        "| 失敗の種類 | 件数 |",
        "| --- | ---: |",
    ]
    for kind in FAIL_KINDS:
        lines.append(f"| {kind} | {total.get(kind, 0)} |")
    lines += [
        "",
        "## ファイル別の内訳",
        "",
        "| ファイル | " + " | ".join(FAIL_KINDS) + " |",
        "| --- |" + " ---: |" * len(FAIL_KINDS),
    ]
    for rel in sorted(per_file):
        counts = per_file[rel]
        row = " | ".join(str(counts.get(kind, 0)) for kind in FAIL_KINDS)
        lines.append(f"| {rel} | {row} |")
    lines += [
        "",
        "> 注: JSON の件数表（counts など）を優先して読み、無ければテキスト中のトークンを数える。",
        "> 1行に同じ種類が複数あっても 1 件として数える。",
        "",
    ]

    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUT_PATH.write_text("\n".join(lines), encoding="utf-8")

    # 標準出力にも要約を出す（VERIFICATION_FAILED など種類名が必ず現れる）
    print("失敗の種類ごとの件数（self/ 内ログファイル）")
    for kind in FAIL_KINDS:
        print(f"  {kind}: {total.get(kind, 0)}")
    print(f"合計: {sum(total.values())} 件 / {scanned} ファイル")
    print(f"出力: {OUT_PATH.relative_to(ROOT.parent)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
