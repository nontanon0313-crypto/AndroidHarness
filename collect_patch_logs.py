#!/usr/bin/env python3
# 役割: 自己パッチ提案の記録ログ（patch 系 json/jsonl）を走査し、件数・成功/失敗内訳・失敗理由の上位を summary_patch_logs.json に集計する。

from __future__ import annotations

import json
import os
import sys
from collections import Counter

WORKSPACE_ROOT = os.path.dirname(os.path.abspath(__file__))
OUTPUT_PATH = os.path.join(WORKSPACE_ROOT, "summary_patch_logs.json")

# 走査対象のディレクトリ（この下の .json/.jsonl をすべて候補にする）。
SCAN_DIRS = ["self/logs", "self/patch", "logs"]
# ファイル名にこれを含む候補も対象にする。
NAME_HINTS = ["patch"]
# 候補から除外するディレクトリ（巨大な外部リポジトリのコピーなど）。
EXCLUDE_DIRS = {".git", ".harness-scratch", ".harness-probe", "node_modules"}
# 失敗理由として見るキー（優先順）。
ERROR_KEYS = ["detail", "error", "message", "stderr", "stdout"]
TOP_ERRORS_LIMIT = 10

SUCCESS_WORDS = {"success", "succeeded", "ok", "passed", "pass", "done", "completed"}
FAILED_WORDS = {"failed", "failure", "error", "rejected", "aborted"}


def find_candidate_files():
    """パッチ系のログ候補ファイルのパスを列挙する。"""
    candidates = set()
    for scan_dir in SCAN_DIRS:
        base = os.path.join(WORKSPACE_ROOT, scan_dir)
        if not os.path.isdir(base):
            continue
        for dirpath, dirnames, filenames in os.walk(base):
            dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
            for fn in filenames:
                if fn.endswith((".json", ".jsonl")):
                    candidates.add(os.path.join(dirpath, fn))
    # ワークスペース直下で patch を名前に含む json/jsonl も拾う（自分の出力は除外）。
    for fn in os.listdir(WORKSPACE_ROOT):
        if fn.endswith((".json", ".jsonl")) and any(h in fn.lower() for h in NAME_HINTS):
            path = os.path.join(WORKSPACE_ROOT, fn)
            if os.path.abspath(path) != OUTPUT_PATH:
                candidates.add(path)
    return sorted(candidates)


def load_records(path):
    """1ファイルからレコード辞書のリストを取り出す。読めなければ例外を投げる。"""
    with open(path, "r", encoding="utf-8", errors="replace") as fh:
        text = fh.read().strip()
    if not text:
        return []
    if path.endswith(".jsonl"):
        records = []
        for line in text.splitlines():
            line = line.strip()
            if not line:
                continue
            obj = json.loads(line)  # 壊れた行はここで例外 → 呼び出し側でスキップ
            if isinstance(obj, dict):
                records.append(obj)
        return records
    obj = json.loads(text)
    if isinstance(obj, list):
        return [r for r in obj if isinstance(r, dict)]
    if isinstance(obj, dict):
        # {"calls": [...]} のような入れ物や、1レコードのみの場合。
        for key in ("calls", "records", "entries", "logs"):
            if isinstance(obj.get(key), list):
                return [r for r in obj[key] if isinstance(r, dict)]
        return [obj]
    raise ValueError("unsupported json structure")


def normalize_status(rec):
    """1レコードを success / failed / started / unknown に正規化する。"""
    status = rec.get("status")
    if isinstance(status, str):
        low = status.strip().lower()
        if low in SUCCESS_WORDS:
            return "success"
        if low in FAILED_WORDS:
            return "failed"
        if low.startswith("start") or low == "running":
            return "started"
        return low
    if isinstance(rec.get("ok"), bool):
        return "success" if rec["ok"] else "failed"
    if "exit_code" in rec:
        try:
            return "success" if int(rec["exit_code"]) == 0 else "failed"
        except (TypeError, ValueError):
            pass
    # 提案が実際に作られた（PR 番号付き・dry-run 成功）場合は成功とみなす。
    if rec.get("pr_number") is not None or rec.get("pr_present") is True:
        return "success"
    return "unknown"


def extract_error(rec):
    """失敗レコードの理由になる文字列を取り出す。無ければ None。"""
    for key in ERROR_KEYS:
        val = rec.get(key)
        if isinstance(val, str) and val.strip():
            return val.strip()[:200]
    return None


def main():
    files = find_candidate_files()
    by_status = Counter()
    top_errors = Counter()
    per_file = {}
    files_read = 0
    skipped = []

    for path in files:
        rel = os.path.relpath(path, WORKSPACE_ROOT)
        try:
            records = load_records(path)
        except Exception as exc:  # 壊れた/未知の形式はスキップして続行する。
            skipped.append({"file": rel, "reason": f"{type(exc).__name__}: {exc}"})
            per_file[rel] = {"records": 0, "skipped": True, "reason": str(exc)}
            continue
        files_read += 1
        counted = 0
        for rec in records:
            status = normalize_status(rec)
            by_status[status] += 1
            counted += 1
            if status == "failed":
                err = extract_error(rec)
                if err:
                    top_errors[err] += 1
        per_file[rel] = {"records": counted, "skipped": False}

    total = sum(by_status.values())
    summary = {
        "generated_by": os.path.basename(__file__),
        "workspace": WORKSPACE_ROOT,
        "files_scanned": len(files),
        "files_read": files_read,
        "files_skipped": len(skipped),
        "skipped": skipped,
        "total": total,
        "by_status": dict(by_status),
        "top_errors": [
            {"error": err, "count": n} for err, n in top_errors.most_common(TOP_ERRORS_LIMIT)
        ],
        "per_file": per_file,
    }

    with open(OUTPUT_PATH, "w", encoding="utf-8") as fh:
        json.dump(summary, fh, ensure_ascii=False, indent=2, sort_keys=False)
        fh.write("\n")

    print(
        f"total={total} files_read={files_read} files_skipped={len(skipped)} "
        f"by_status={dict(by_status)} -> {os.path.relpath(OUTPUT_PATH, WORKSPACE_ROOT)}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
