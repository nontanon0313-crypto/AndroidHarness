#!/usr/bin/env python3
"""役割: 自動テストに合格した修正の成功ログ（JSONL/JSON）を集計し、ファイル別・難易度（トークン量）別の統計を出力する。"""
import argparse
import csv
import io
import json
import re
import sys
from collections import defaultdict
from pathlib import Path

# 成功扱いにするトークン。'success' だけでなく 'pass'/'ok' などの揺れに対応する。
SUCCESS_TOKENS = {"success", "successful", "pass", "passed", "ok", "true"}
# 失敗扱いのトークン（明示的に失敗と分かるものだけ除外に使う）
FAILURE_TOKENS = {"fail", "failed", "failure", "error", "false", "timeout"}

# diff ヘッダ行（+++ b/path など）から変更ファイル名を抽出する
DIFF_FILE_RE = re.compile(r"^\+\+\+ [ab]?/?(.+)$", re.MULTILINE)

# トークン数の候補フィールド名（順に探索）
TOKEN_FIELDS = ("tokens", "token_count", "token_usage", "tokens_used", "prompt_tokens")
# 難易度（変更行数）の候補フィールド名
DIFF_SIZE_FIELDS = ("diff_lines", "changed_lines", "lines_changed", "diff_size")
# 対象ファイルの候補フィールド名
FILE_FIELDS = ("files", "changed_files", "files_changed", "file")
# 成功可否の候補フィールド名
STATUS_FIELDS = ("status", "result", "outcome", "success", "ok", "verdict")
# ファイルパスの候補フィールド名
PATH_FIELDS = ("file", "path", "file_path", "target")


def _as_bool_success(value):
    """値が成功扱いになるかを SUCCESS_TOKENS/数値/真偽値から判定する。"""
    if value is None:
        return None
    if isinstance(value, bool):
        return value
    if isinstance(value, (int, float)):
        return value > 0
    if isinstance(value, str):
        token = value.strip().lower()
        if token in SUCCESS_TOKENS:
            return True
        if token in FAILURE_TOKENS:
            return False
        # "success: 2", "pass (retry 1)" のような揺れにも対応
        for tok in token.replace(":", " ").replace("(", " ").split():
            if tok in SUCCESS_TOKENS:
                return True
    return None


def record_is_success(record):
    """1 レコードが成功した修正を示すか判定する。判定できなければ False。"""
    for key in STATUS_FIELDS:
        if key in record:
            verdict = _as_bool_success(record[key])
            if verdict is not None:
                return verdict
    # ステータス系フィールドが無ければ、成功フィールドの存在のみで判定
    for key in ("success", "passed", "ok"):
        if key in record:
            verdict = _as_bool_success(record[key])
            if verdict is True:
                return True
    return False


def extract_files(record):
    """レコードから対象ファイル名のリストを取り出す。"""
    files = []
    for key in FILE_FIELDS:
        if key in record:
            value = record[key]
            if isinstance(value, str):
                files.append(value)
            elif isinstance(value, list):
                files.extend(str(v) for v in value)
    if not files:
        # diff 本文から +++ b/path 形式で拾う
        for body_key in ("diff", "patch", "diff_text", "unified_diff"):
            body = record.get(body_key)
            if isinstance(body, str):
                files.extend(m.strip() for m in DIFF_FILE_RE.findall(body))
    # 空要素・重複除去
    seen = set()
    result = []
    for f in files:
        f = f.strip()
        if f and f not in seen:
            seen.add(f)
            result.append(f)
    return result


def extract_tokens(record):
    """レコードからトークン量を取り出す。無ければ None。"""
    for key in TOKEN_FIELDS:
        if key in record:
            try:
                return int(record[key])
            except (TypeError, ValueError):
                pass
    usage = record.get("usage")
    if isinstance(usage, dict):
        for key in ("total_tokens", "prompt_tokens"):
            if key in usage:
                try:
                    return int(usage[key])
                except (TypeError, ValueError):
                    pass
    return None


def estimate_tokens(record, tokens):
    """トークン数が無ければ diff 本文から 4文字≒1トークン で概算する。"""
    if tokens is not None:
        return tokens
    for body_key in ("diff", "patch", "diff_text", "unified_diff"):
        body = record.get(body_key)
        if isinstance(body, str):
            return max(1, len(body) // 4)
    return 0


def extract_diff_size(record):
    """難易度の代替指標としての差分行数を取り出す。"""
    for key in DIFF_SIZE_FIELDS:
        if key in record:
            try:
                return int(record[key])
            except (TypeError, ValueError):
                pass
    for body_key in ("diff", "patch", "diff_text", "unified_diff"):
        body = record.get(body_key)
        if isinstance(body, str):
            return sum(1 for line in body.splitlines()
                       if line.startswith(("+", "-")) and not line.startswith(("+++", "---")))
    return 0


def load_records(paths):
    """JSONL / JSON（オブジェクトまたは配列）ファイルからレコード列を読み込む。"""
    records = []
    for path in paths:
        p = Path(path)
        try:
            text = p.read_text(encoding="utf-8")
        except OSError as exc:
            print(f"warn: {path} を読めません: {exc}", file=sys.stderr)
            continue
        stripped = text.strip()
        if not stripped:
            continue
        # まず JSONL として試す
        lines = [ln for ln in stripped.splitlines() if ln.strip()]
        try:
            parsed = [json.loads(ln) for ln in lines]
            records.extend(r for r in parsed if isinstance(r, dict))
            continue
        except json.JSONDecodeError:
            pass
        # JSON ドキュメントとして試す
        try:
            data = json.loads(stripped)
        except json.JSONDecodeError as exc:
            print(f"warn: {path} をパースできません: {exc}", file=sys.stderr)
            continue
        if isinstance(data, list):
            records.extend(r for r in data if isinstance(r, dict))
        elif isinstance(data, dict):
            # {"results": [...]} / {"records": [...]} のような入れ物にも対応
            for container in ("results", "records", "entries", "logs", "items"):
                if isinstance(data.get(container), list):
                    records.extend(r for r in data[container] if isinstance(r, dict))
                    break
            else:
                records.append(data)
    return records


def aggregate(records):
    """成功レコードをファイル別に集計する。"""
    per_file = defaultdict(lambda: {
        "success_count": 0,
        "tokens_total": 0,
        "diff_lines_total": 0,
    })
    total_records = 0
    success_records = 0
    for record in records:
        total_records += 1
        if not record_is_success(record):
            continue
        success_records += 1
        tokens = estimate_tokens(record, extract_tokens(record))
        diff_lines = extract_diff_size(record)
        files = extract_files(record)
        if not files:
            files = ["<unknown>"]
        for f in files:
            entry = per_file[f]
            entry["success_count"] += 1
            entry["tokens_total"] += tokens
            entry["diff_lines_total"] += diff_lines
    stats = {
        "total_records": total_records,
        "success_records": success_records,
        "files": {},
    }
    for f, entry in sorted(per_file.items()):
        count = entry["success_count"]
        stats["files"][f] = {
            "success_count": count,
            "tokens_total": entry["tokens_total"],
            "tokens_avg": round(entry["tokens_total"] / count, 1) if count else 0,
            "diff_lines_total": entry["diff_lines_total"],
        }
    return stats


def render_csv(stats):
    """集計結果を CSV 文字列にする。"""
    buf = io.StringIO()
    writer = csv.writer(buf)
    writer.writerow(["file", "success_count", "tokens_total", "tokens_avg", "diff_lines_total"])
    for f, entry in stats["files"].items():
        writer.writerow([f, entry["success_count"], entry["tokens_total"],
                         entry["tokens_avg"], entry["diff_lines_total"]])
    return buf.getvalue()


def render_text(stats):
    """集計結果を人間が読むためのテキストにする。"""
    lines = [
        "success_log_aggregator: 修正成功ログ集計",
        f"  全レコード数: {stats['total_records']}",
        f"  成功レコード数: {stats['success_records']}",
        f"  対象ファイル数: {len(stats['files'])}",
        "",
        f"{'file':<40} {'件数':>4} {'トークン合計':>10} {'平均':>8} {'差分行数':>8}",
    ]
    for f, entry in stats["files"].items():
        lines.append(f"{f:<40} {entry['success_count']:>4} "
                     f"{entry['tokens_total']:>10} {entry['tokens_avg']:>8} "
                     f"{entry['diff_lines_total']:>8}")
    return "\n".join(lines)


def selftest():
    """内蔵の自己テスト。成功判定・抽出・集計の最低限を確認する。"""
    records = [
        {"status": "pass", "files": ["src/a.py"], "tokens": 1200},
        {"result": "ok", "file": "src/b.py", "diff": "+++ b/src/b.py\n+line1\n+line2\n-line3\n"},
        {"status": "failed", "files": ["src/c.py"], "tokens": 999},
        {"success": True, "changed_files": ["src/a.py", "src/d.py"], "token_count": 500},
        {"verdict": "OK", "patch": "+++ b/src/e.py\n+x\n", "usage": {"total_tokens": 80}},
    ]
    stats = aggregate(records)
    assert stats["total_records"] == 5
    assert stats["success_records"] == 4, stats
    files = stats["files"]
    assert files["src/a.py"]["success_count"] == 2
    assert files["src/a.py"]["tokens_total"] == 1700
    assert files["src/b.py"]["tokens_total"] == len("+++ b/src/b.py\n+line1\n+line2\n-line3\n") // 4
    assert files["src/b.py"]["diff_lines_total"] == 3
    assert files["src/e.py"]["tokens_total"] == 80
    assert "src/c.py" not in files
    # JSONL / JSON のパースも確認
    jsonl = Path(".harness-scratch/_sla_selftest.jsonl")
    jsonl.parent.mkdir(parents=True, exist_ok=True)
    jsonl.write_text(json.dumps(records[0]) + "\n" + json.dumps(records[2]) + "\n", encoding="utf-8")
    loaded = load_records([jsonl])
    assert len(loaded) == 2 and record_is_success(loaded[0]) and not record_is_success(loaded[1])
    jsonl.unlink()
    print("success_log_aggregator selftest: OK")
    return 0


def main(argv=None):
    parser = argparse.ArgumentParser(
        prog="success_log_aggregator.py",
        description="自動テストに合格した修正の成功ログを集計し、ファイル別の件数とトークン量（難易度）を集計する lightweight スクリプト。",
    )
    parser.add_argument("logs", nargs="*", help="集計対象のログファイル（JSONL または JSON）。省略時は既定パスを検索する。")
    parser.add_argument("--format", choices=["text", "json", "csv"], default="text", help="出力形式（既定: text）")
    parser.add_argument("--output", "-o", help="出力先ファイル（省略時は stdout）")
    parser.add_argument("--top", type=int, default=0, help="トークン合計上位 N ファイルのみ表示（0 で全件）")
    parser.add_argument("--selftest", action="store_true", help="内蔵自己テストを実行して終了する")
    args = parser.parse_args(argv)

    if args.selftest:
        return selftest()

    paths = args.logs
    if not paths:
        # 既定の検索場所（作業中のログ置き場）をなめる
        for candidate in (Path("logs"), Path("results"), Path("self")):
            if candidate.is_dir():
                paths.extend(sorted(str(p) for p in candidate.glob("*success*.jsonl")))
    if not paths:
        print("error: 集計対象のログを指定してください（--help で使い方を表示）", file=sys.stderr)
        return 2

    records = load_records(paths)
    stats = aggregate(records)

    if args.format == "json":
        payload = json.dumps(stats, ensure_ascii=False, indent=2)
    elif args.format == "csv":
        payload = render_csv(stats)
    else:
        if args.top > 0:
            top = sorted(stats["files"].items(), key=lambda kv: kv[1]["tokens_total"], reverse=True)[: args.top]
            stats = dict(stats)
            stats["files"] = dict(top)
        payload = render_text(stats)

    if args.output:
        Path(args.output).write_text(payload + "\n", encoding="utf-8")
        print(f"wrote {args.output}")
    else:
        print(payload)
    return 0


if __name__ == "__main__":
    sys.exit(main())
