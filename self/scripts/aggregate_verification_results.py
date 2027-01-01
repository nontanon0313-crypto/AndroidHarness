#!/usr/bin/env python3
"""役割: self/verification_logs/runs/<run_id>/result.json を集約し、成功率・失敗理由分布を self/reports/verification_aggregation.json に出力する。"""
import argparse
import json
import os
import sys
from datetime import datetime, timezone
from pathlib import Path

APP_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_RUNS_DIR = APP_ROOT / "self" / "verification_logs" / "runs"
DEFAULT_REPORT = APP_ROOT / "self" / "reports" / "verification_aggregation.json"

KNOWN_STATUSES = {"PASSED", "FAILED", "ERROR", "TIMEOUT", "SKIPPED"}
VALID_STATUSES = {"PASSED", "FAILED", "ERROR", "TIMEOUT", "SKIPPED"}


def now_iso():
    return datetime.now(timezone.utc).isoformat()


def load_json_file(path):
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def extract_runs(payload):
    """JSON から検証実行 1 件のリストを取り出す。

    対応形式:
      1. {"run_results": [...]}      複数実行の集約ファイル（verification_format_sample.json 互換）
      2. {"run_id": ...}             単一実行ファイル
      3. {"status": ...} を持つ辞書そのもの
    それ以外は ValueError を投げる。
    """
    if isinstance(payload, dict):
        if "run_results" in payload and isinstance(payload["run_results"], list):
            return payload["run_results"]
        if "run_id" in payload or "status" in payload:
            return [payload]
    raise ValueError("unsupported format: expected run_results list or a run dict")


def normalize_run(run):
    """検証実行 1 件を正規化する。status が不正なら 'UNKNOWN' 扱いで保持。"""
    if not isinstance(run, dict):
        return None
    status = str(run.get("status", "UNKNOWN")).upper()
    if status not in VALID_STATUSES:
        status = "UNKNOWN" if status not in KNOWN_STATUSES else status
    error = run.get("error")
    error_type = None
    if isinstance(error, dict):
        error_type = error.get("error_type")
    elif isinstance(run.get("error_type"), str):
        error_type = run.get("error_type")
    if not error_type and status != "PASSED":
        error_type = "UNKNOWN"
    return {
        "run_id": run.get("run_id") or run.get("id") or "unknown",
        "task_id": run.get("task_id"),
        "task_title": run.get("task_title"),
        "timestamp": run.get("timestamp") or run.get("time"),
        "duration_seconds": run.get("duration_seconds"),
        "status": status,
        "error_type": error_type,
        "error_message": (error.get("message") if isinstance(error, dict) else None),
        "failed_checks": (error.get("failed_checks") if isinstance(error, dict) else None) or [],
    }


def iter_input_files(paths):
    """paths を走査して、検証結果 JSON/JSONL を列挙する。"""
    for p in paths:
        path = Path(p)
        if path.is_file():
            yield path
        elif path.is_dir():
            # runs/<run_id>/result.json 形式を優先
            for f in sorted(path.rglob("result.json")):
                yield f
            # 直接結果ファイルがある場合も拾う（result.json 以外の JSON）
            for f in sorted(path.rglob("*.json")):
                if f.name != "result.json":
                    yield f
            # JSONL 形式（1 行 1 件）も拾う
            for f in sorted(path.rglob("*.jsonl")):
                yield f
        else:
            print(f"[warn] skip missing path: {path}", file=sys.stderr)


def load_runs_from_file(path):
    """1 ファイルから検証実行リストを読み込む。失敗時は例外。"""
    if path.suffix == ".jsonl":
        runs = []
        with open(path, "r", encoding="utf-8") as f:
            for i, line in enumerate(f, 1):
                line = line.strip()
                if not line:
                    continue
                try:
                    item = json.loads(line)
                except json.JSONDecodeError as e:
                    raise ValueError(f"{path.name}:{i}: JSON 解釈不能: {e}")
                # JSONL の失敗ログ形式（{timestamp, task_id, error_type, message}）を
                # 単一実行として正規化して扱う
                if "error_type" in item and "status" not in item:
                    item = {
                        "run_id": item.get("run_id") or f"{item.get('task_id', 'unknown')}-{i}",
                        "task_id": item.get("task_id"),
                        "timestamp": item.get("timestamp"),
                        "status": "FAILED",
                        "error": {
                            "error_type": item.get("error_type"),
                            "message": item.get("message"),
                        },
                        "error_type": item.get("error_type"),
                    }
                runs.append(item)
        return runs
    payload = load_json_file(path)
    runs = extract_runs(payload)
    out = []
    for r in runs:
        # 単一実行もそのまま走査
        if isinstance(r, dict) and "run_results" in r:
            out.extend(r["run_results"])
        else:
            out.append(r)
    return out


def main():
    parser = argparse.ArgumentParser(
        description="分散して生成される検証結果 JSON を集約し、成功率と失敗理由の分布を計算する。")
    parser.add_argument("--input", action="append", default=None,
                        help="検証結果ディレクトリ/JSON/JSONL のパス（複数指定可）。省略時は self/verification_logs/runs")
    parser.add_argument("--output", default=None,
                        help="集計結果 JSON の出力パス（省略時 self/reports/verification_aggregation.json）")
    parser.add_argument("--include-runs", action="store_true",
                        help="run 明細を reports に含める（大きい場合は使わない）")
    args = parser.parse_args()

    inputs = args.input if args.input else [str(DEFAULT_RUNS_DIR)]
    report_path = Path(args.output) if args.output else DEFAULT_REPORT

    runs = []
    errors = []
    scanned_files = []

    for path in set(iter_input_files(inputs)):
        scanned_files.append(str(path))
        try:
            runs.extend(load_runs_from_file(Path(path)))
        except Exception as e:
            errors.append({"file": str(path), "error": str(e)})

    normalized = []
    for r in runs:
        norm = normalize_run(r)
        if norm:
            normalized.append(norm)
        else:
            errors.append({"file": "(内部)", "error": f"不正な run オブジェクト: {type(r).__name__}"})

    total = len(normalized)
    by_status = {}
    by_error_type = {}
    by_task = {}
    durations = []
    for r in normalized:
        by_status[r["status"]] = by_status.get(r["status"], 0) + 1
        if r["error_type"]:
            by_error_type[r["error_type"]] = by_error_type.get(r["error_type"], 0) + 1
        tid = r.get("task_id") or "(unknown)"
        d = by_task.setdefault(tid, {"total": 0, "passed": 0, "failed": 0})
        d["total"] += 1
        if r["status"] == "PASSED":
            d["passed"] += 1
        else:
            d["failed"] += 1
        if isinstance(r.get("duration_seconds"), (int, float)):
            durations.append(r["duration_seconds"])

    passed = by_status.get("PASSED", 0)
    skipped = by_status.get("SKIPPED", 0)
    failed = by_status.get("FAILED", 0)
    errored = by_status.get("ERROR", 0)
    timeout = by_status.get("TIMEOUT", 0)
    denom = total - skipped
    pass_rate = (passed / denom) if denom > 0 else 0.0

    avg_duration = (sum(durations) / len(durations)) if durations else None
    max_duration = max(durations) if durations else None
    min_duration = min(durations) if durations else None

    report = {
        "generated_at": now_iso(),
        "inputs": inputs,
        "files_scanned": scanned_files,
        "files_failed": errors,
        "total_runs": total,
        "total_files_scanned": len(scanned_files),
        "passed": passed,
        "failed": failed,
        "errored": errored,
        "timeout": timeout,
        "skipped": skipped,
        "other": total - passed - failed - errored - timeout - skipped,
        "pass_rate": round(pass_rate, 4),
        "pass_rate_exclude_skipped": round(pass_rate, 4),
        "by_status": by_status,
        "by_error_type": by_error_type,
        "by_task": by_task,
        "duration": {
            "avg_seconds": round(avg_duration, 3) if avg_duration is not None else None,
            "max_seconds": max_duration,
            "min_seconds": min_duration,
            "count": len(durations),
        },
    }
    if args.include_runs:
        report["runs"] = normalized

    report_path.parent.mkdir(parents=True, exist_ok=True)
    with open(report_path, "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)

    # 標準出力に要約を出す
    print(f"scanned files : {len(scanned_files)}")
    print(f"total runs    : {total}")
    print(f"  passed       : {passed}")
    print(f"  failed       : {failed}")
    print(f"  errored      : {errored}")
    print(f"  timeout      : {timeout}")
    print(f"  skipped      : {skipped}")
    print(f"  other        : {report['other']}")
    print(f"pass rate      : {pass_rate * 100:.1f}%")
    if by_error_type:
        print("by error type  :")
        for et, cnt in sorted(by_error_type.items(), key=lambda kv: -kv[1]):
            print(f"  {et:<24} {cnt}")
    if errors:
        print(f"errors         : {len(errors)} file(s) failed to load:")
        for e in errors:
            print(f"  {e['file']}: {e['error']}")
    print(f"report written : {report_path}")


if __name__ == "__main__":
    main()
