# 最近の検証失敗記録を読み込み、失敗タイプごとに分類して self/reports/failure_patterns.json を出力する
"""classify_failure_patterns.py

データソース:
  - sample_failure_logs.jsonl      : 失敗記録 1 行 1 JSON
  - self/reports/self_diagnosis.json : samples の VERIFICATION_FAILED 他 JSON 文字列

各レコードを failure_type と sub_category（細分）に分類し、
self/reports/failure_patterns.json に集計結果と分類済みレコードを書き出す。
"""

import json
import os
import re
import sys

BASE_DIR = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC_JSONL = os.path.join(BASE_DIR, "sample_failure_logs.jsonl")
SRC_DIAGNOSIS = os.path.join(BASE_DIR, "self", "reports", "self_diagnosis.json")
OUT_PATH = os.path.join(BASE_DIR, "self", "reports", "failure_patterns.json")

# VERIFICATION_FAILED の細分ルール（failure_template.json のカテゴリに準拠）
VERIF_SUB_RULES = [
    ("timeout", [r"タイムアウト", r"timeout"]),
    ("file_exists", [r"ファイル.*存在しません", r"file_exists", r"FileNotFoundError"]),
    ("file_contains", [r"内容.*不一致", r"file_contains"]),
    ("command_output", [r"出力に.*含まれません", r"command_output", r"expected"]),
    ("command_failed", [r"exit_code", r"コマンド.*失敗"]),
]

EXCEPTION_SUB_RULES = [
    ("zero_division", [r"ZeroDivisionError"]),
    ("file_not_found", [r"FileNotFoundError"]),
    ("key_error", [r"KeyError"]),
]

API_SUB_RULES = [
    ("rate_limit", [r"429", r"rate limit"]),
    ("server_error", [r"5\d\d", r"internal server error"]),
    ("connection_error", [r"connection reset", r"Connection reset"]),
]

TASK_SUB_RULES = [
    ("no_verification_spec", [r"検証仕様なし"]),
    ("output_loop", [r"output_loop_aborted", r"繰り返し"]),
    ("condition_unmet", [r"完了条件を満たせません"]),
]

SUB_RULES = {
    "VERIFICATION_FAILED": VERIF_SUB_RULES,
    "EXCEPTION": EXCEPTION_SUB_RULES,
    "API_ERROR": API_SUB_RULES,
    "TASK_FAILED": TASK_SUB_RULES,
}


def classify(record):
    """1 レコードを (failure_type, sub_category, message) に分類する。"""
    ftype = record.get("error_type") or record.get("failure_type") or "UNKNOWN"
    message = record.get("message", "")
    details = record.get("details") or {}
    blob = message + " " + json.dumps(details, ensure_ascii=False)

    sub = "other"
    for name, patterns in SUB_RULES.get(ftype, []):
        if any(re.search(p, blob, re.IGNORECASE) for p in patterns):
            sub = name
            break

    # 細分ルールが hit しても ftype 自体が不明なら UNKNOWN のまま
    if ftype not in SUB_RULES:
        sub = None
    return ftype, sub, message


def load_records():
    records = []
    # JSONL
    if os.path.exists(SRC_JSONL):
        with open(SRC_JSONL, encoding="utf-8") as f:
            for line in f:
                line = line.strip()
                if not line:
                    continue
                try:
                    records.append(json.loads(line))
                except json.JSONDecodeError:
                    continue
    # self_diagnosis.json の samples（JSON 文字列またはプレーン行）
    if os.path.exists(SRC_DIAGNOSIS):
        try:
            with open(SRC_DIAGNOSIS, encoding="utf-8") as f:
                diag = json.load(f)
            for ftype, sample in (diag.get("samples") or {}).items():
                rec = None
                if isinstance(sample, str):
                    sample = sample.strip()
                    if sample.startswith("{"):
                        # 途中切り出しでも前方一致できる分だけ試す
                        try:
                            rec = json.loads(sample)
                        except json.JSONDecodeError:
                            m = re.search(r'"error_type"\s*:\s*"([^"]+)"', sample)
                            t = re.search(r'"timestamp"\s*:\s*"([^"]+)"', sample)
                            msg = re.search(r'"message"\s*:\s*"([^"]*)"', sample)
                            rec = {
                                "error_type": m.group(1) if m else ftype,
                                "timestamp": t.group(1) if t else None,
                                "message": msg.group(1) if msg else sample,
                                "details": {},
                            }
                    else:
                        # "2027-01-01T... TIMEOUT connection reset after 30s" 形式
                        m = re.match(r"^(\d{4}-\d\d-\d\dT\S+)\s+(\S+)(?:\s+(.*))?$", sample)
                        if m:
                            ts, etype, rest = m.group(1), m.group(2), m.group(3) or ""
                            rec = {"timestamp": ts, "error_type": etype, "message": rest, "details": {}}
                        else:
                            # timestamp 付きのプレーン行でなければ samples キーを型にする
                            rec = {"error_type": ftype, "message": sample, "details": {}}
                elif isinstance(sample, dict):
                    rec = sample
                if rec:
                    rec["_source"] = "self_diagnosis.samples"
                    records.append(rec)
        except (json.JSONDecodeError, OSError):
            pass
    return records


def main():
    records = load_records()

    classified = []
    by_type = {}
    by_sub = {}
    for rec in records:
        ftype, sub, message = classify(rec)
        entry = {
            "task_id": rec.get("task_id"),
            "timestamp": rec.get("timestamp"),
            "failure_type": ftype,
            "sub_category": sub,
            "message": message,
            "source": rec.get("_source", "sample_failure_logs.jsonl"),
        }
        classified.append(entry)
        by_type[ftype] = by_type.get(ftype, 0) + 1
        if sub:
            key = f"{ftype}/{sub}"
            by_sub[key] = by_sub.get(key, 0) + 1

    result = {
        "generated_at": "2027-01-02",
        "total_records": len(classified),
        "counts_by_failure_type": by_type,
        "counts_by_sub_category": by_sub,
        "records": classified,
    }

    os.makedirs(os.path.dirname(OUT_PATH), exist_ok=True)
    with open(OUT_PATH, "w", encoding="utf-8") as f:
        json.dump(result, f, ensure_ascii=False, indent=2)
        f.write("\n")

    print(f"Classified {len(classified)} records -> {OUT_PATH}")
    for t, c in sorted(by_type.items(), key=lambda kv: -kv[1]):
        print(f"  {t}: {c}")


if __name__ == "__main__":
    main()
