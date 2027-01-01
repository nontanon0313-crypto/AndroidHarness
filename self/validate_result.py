# 検証結果JSON（単一実行フォーマット/run_results 複数件フォーマット）がスキーマに従っているかを確認するバリデーションスクリプト
"""検証結果JSONの構造・型・列挙値・整合性を検査する。

使い方:
  python3 self/validate_result.py            # 最新の result.json を検査（無ければサンプルを検査）
  python3 self/validate_result.py <path>     # 指定ファイルを検査
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LOGS_DIR = ROOT / "self" / "verification_logs" / "runs"
SAMPLE = ROOT / "verification_format_sample.json"
SAMPLE_TEST_RESULT = ROOT / "test_result_schema.json"

ISO_RE = re.compile(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d+)?(Z|[+-]\d{2}:?\d{2})$")

# ---- ユーティリティ ----
class Validator:
    def __init__(self):
        self.errors = []

    def err(self, msg):
        self.errors.append(msg)

    def is_num(self, v):
        return isinstance(v, (int, float)) and not isinstance(v, bool)

    def is_int(self, v):
        return isinstance(v, int) and not isinstance(v, bool)

    def is_iso(self, s):
        return isinstance(s, str) and bool(ISO_RE.match(s))

    def req(self, obj, keys, path):
        if not isinstance(obj, dict):
            self.err(f"{path}: オブジェクトである必要があります")
            return False
        for k in keys:
            if k not in obj:
                self.err(f"{path}: 必須キー '{k}' がありません")
        return True

    def no_extra(self, obj, allowed, path):
        if isinstance(obj, dict):
            for k in obj:
                if k not in allowed:
                    self.err(f"{path}: 許可されないキー '{k}' があります")

# ---- 単一実行フォーマット（test_result_schema.json） ----
def load_single_schema_allowed():
    """test_result_schema.json から許可キーと必須キーを読み取る。無ければ既定値。"""
    fallback = ({"schema_version", "run_id", "tool", "status", "exit_code",
                 "started_at", "finished_at", "duration_ms", "command", "cwd",
                 "summary", "tests", "error"},
                ["schema_version", "run_id", "tool", "status", "started_at",
                 "finished_at", "duration_ms", "summary"])
    if not SAMPLE_TEST_RESULT.exists():
        return fallback
    try:
        schema = json.loads(SAMPLE_TEST_RESULT.read_text(encoding="utf-8"))
    except (json.JSONDecodeError, OSError):
        return fallback
    props = set(schema.get("properties", {}).keys())
    required = schema.get("required") or fallback[1]
    if not props:
        return fallback
    return props, required


def validate_single(v, data, path="result"):
    if not isinstance(data, dict):
        v.err("ルートがオブジェクトである必要があります")
        return
    allowed, required = load_single_schema_allowed()
    v.no_extra(data, allowed, path)
    v.req(data, required, path)

    sv = data.get("schema_version")
    if not isinstance(sv, str) or not re.match(r"^\d+\.\d+(\.\d+)?$", sv or ""):
        v.err(f"{path}.schema_version: 不正な形式です ({sv!r})")
    for k in ("run_id", "tool"):
        val = data.get(k)
        if not isinstance(val, str) or not val.strip():
            v.err(f"{path}.{k}: 空でない文字列である必要があります")
    if data.get("status") not in {"passed", "failed", "error", "timeout", "skipped"}:
        v.err(f"{path}.status: 不正な値です ({data.get('status')!r})")
    ec = data.get("exit_code")
    if ec is not None and not v.is_int(ec):
        v.err(f"{path}.exit_code: 整数または null である必要があります")
    if not v.is_iso(data.get("started_at")):
        v.err(f"{path}.started_at: ISO 8601 形式である必要があります")
    fa = data.get("finished_at")
    if fa is not None and not v.is_iso(fa):
        v.err(f"{path}.finished_at: ISO 8601 形式である必要があります")
    dm = data.get("duration_ms")
    if dm is not None and (not v.is_num(dm) or dm < 0):
        v.err(f"{path}.duration_ms: 0 以上の数値または null である必要があります")
    for k in ("command", "cwd", "stdout_tail", "stderr_tail"):
        val = data.get(k)
        if val is not None and not isinstance(val, str):
            v.err(f"{path}.{k}: 文字列または null である必要があります")

    summary = data.get("summary")
    if not isinstance(summary, dict):
        v.err(f"{path}.summary: オブジェクトである必要があります")
    else:
        v.req(summary, ["total", "passed", "failed", "errors", "skipped"], f"{path}.summary")
        v.no_extra(summary, {"total", "passed", "failed", "errors", "skipped"}, f"{path}.summary")
        for k in ("total", "passed", "failed", "errors", "skipped"):
            val = summary.get(k)
            if not v.is_int(val) or val < 0:
                v.err(f"{path}.summary.{k}: 0 以上の整数である必要があります")

    tests = data.get("tests")
    if tests is not None:
        if not isinstance(tests, list):
            v.err(f"{path}.tests: 配列である必要があります")
        else:
            for i, t in enumerate(tests):
                tp = f"{path}.tests[{i}]"
                if not isinstance(t, dict):
                    v.err(f"{tp}: オブジェクトである必要があります")
                    continue
                v.req(t, ["name", "status"], tp)
                v.no_extra(t, {"name", "status", "duration_ms", "message", "traceback"}, tp)
                if not isinstance(t.get("name"), str) or not (t.get("name") or "").strip():
                    v.err(f"{tp}.name: 空でない文字列である必要があります")
                if t.get("status") not in {"passed", "failed", "error", "skipped"}:
                    v.err(f"{tp}.status: 不正な値です ({t.get('status')!r})")
                td = t.get("duration_ms")
                if td is not None and (not v.is_num(td) or td < 0):
                    v.err(f"{tp}.duration_ms: 0 以上の数値または null である必要があります")
                for k in ("message", "traceback"):
                    if t.get(k) is not None and not isinstance(t.get(k), str):
                        v.err(f"{tp}.{k}: 文字列または null である必要があります")

    err = data.get("error")
    if err is not None:
        if not isinstance(err, dict):
            v.err(f"{path}.error: オブジェクトまたは null である必要があります")
        else:
            v.req(err, ["type", "message"], f"{path}.error")
            v.no_extra(err, {"type", "message", "exception_class", "raw_snippet"}, f"{path}.error")
            if not isinstance(err.get("type"), str) or not (err.get("type") or "").strip():
                v.err(f"{path}.error.type: 空でない文字列である必要があります")
            if not isinstance(err.get("message"), str) or not (err.get("message") or "").strip():
                v.err(f"{path}.error.message: 空でない文字列である必要があります")
            for k in ("exception_class", "raw_snippet"):
                if err.get(k) is not None and not isinstance(err.get(k), str):
                    v.err(f"{path}.error.{k}: 文字列または null である必要があります")

# ---- 複数件フォーマット（verification_format_sample.json） ----
def validate_multi(v, data, path="result"):
    if not isinstance(data, dict):
        v.err("ルートがオブジェクトである必要があります")
        return
    v.req(data, ["schema_version", "run_results", "summary"], path)
    sv = data.get("schema_version")
    if not isinstance(sv, str) or not re.match(r"^\d+\.\d+(\.\d+)?$", sv or ""):
        v.err(f"{path}.schema_version: 不正な形式です ({sv!r})")

    runs = data.get("run_results")
    if not isinstance(runs, list):
        v.err(f"{path}.run_results: 配列である必要があります")
        runs = []

    for i, run in enumerate(runs):
        rp = f"{path}.run_results[{i}]"
        if not isinstance(run, dict):
            v.err(f"{rp}: オブジェクトである必要があります")
            continue
        v.req(run, ["run_id", "task_id", "task_title", "timestamp", "duration_seconds",
                    "status", "checks", "error", "logs", "log_truncated", "artifacts"], rp)
        if not isinstance(run.get("run_id"), str) or not (run.get("run_id") or "").strip():
            v.err(f"{rp}.run_id: 空でない文字列である必要があります")
        if not isinstance(run.get("task_id"), str) or not (run.get("task_id") or "").strip():
            v.err(f"{rp}.task_id: 空でない文字列である必要があります")
        if not isinstance(run.get("task_title"), str):
            v.err(f"{rp}.task_title: 文字列である必要があります")
        if not v.is_iso(run.get("timestamp")):
            v.err(f"{rp}.timestamp: ISO 8601 形式である必要があります")
        ds = run.get("duration_seconds")
        if not v.is_num(ds) or ds < 0:
            v.err(f"{rp}.duration_seconds: 0 以上の数値である必要があります")
        if run.get("status") not in {"PASSED", "FAILED", "ERROR", "TIMEOUT", "SKIPPED"}:
            v.err(f"{rp}.status: 不正な値です ({run.get('status')!r})")

        checks = run.get("checks")
        if not isinstance(checks, list):
            v.err(f"{rp}.checks: 配列である必要があります")
        else:
            for j, c in enumerate(checks):
                cp = f"{rp}.checks[{j}]"
                if not isinstance(c, dict):
                    v.err(f"{cp}: オブジェクトである必要があります")
                    continue
                v.req(c, ["check_type", "target", "expected", "actual", "passed"], cp)
                if c.get("check_type") not in {"file_exists", "file_contains",
                                                "file_line_equals",
                                                "command_output_contains",
                                                "command_exit_code"}:
                    v.err(f"{cp}.check_type: 不正な値です ({c.get('check_type')!r})")
                if not isinstance(c.get("target"), str) or not (c.get("target") or "").strip():
                    v.err(f"{cp}.target: 空でない文字列である必要があります")
                for k in ("expected", "actual"):
                    if c.get(k) is not None and not isinstance(c.get(k), str):
                        v.err(f"{cp}.{k}: 文字列または null である必要があります")
                if not isinstance(c.get("passed"), bool):
                    v.err(f"{cp}.passed: 真偽値である必要があります")

        err = run.get("error")
        status = run.get("status")
        if err is None:
            if status in {"FAILED", "ERROR", "TIMEOUT"}:
                v.err(f"{rp}.error: {status} のときは error オブジェクトが必要です")
        elif not isinstance(err, dict):
            v.err(f"{rp}.error: オブジェクトまたは null である必要があります")
        else:
            v.req(err, ["error_type", "message", "failed_checks"], f"{rp}.error")
            if err.get("error_type") not in {"VERIFICATION_FAILED", "EXCEPTION",
                                              "TIMEOUT", "API_ERROR", "ENV_ERROR"}:
                v.err(f"{rp}.error.error_type: 不正な値です ({err.get('error_type')!r})")
            if not isinstance(err.get("message"), str) or not (err.get("message") or "").strip():
                v.err(f"{rp}.error.message: 空でない文字列である必要があります")
            for k in ("exception_class", "traceback_file"):
                if err.get(k) is not None and not isinstance(err.get(k), str):
                    v.err(f"{rp}.error.{k}: 文字列または null である必要があります")
            tl = err.get("traceback_line")
            if tl is not None and not v.is_int(tl):
                v.err(f"{rp}.error.traceback_line: 整数または null である必要があります")
            fc = err.get("failed_checks")
            if not isinstance(fc, list) or not all(isinstance(x, str) for x in fc):
                v.err(f"{rp}.error.failed_checks: 文字列の配列である必要があります")
        if status in {"PASSED", "SKIPPED"} and err is not None:
            v.err(f"{rp}.error: {status} のときは null であるべきです")

        if not isinstance(run.get("logs"), str):
            v.err(f"{rp}.logs: 文字列である必要があります")
        if not isinstance(run.get("log_truncated"), bool):
            v.err(f"{rp}.log_truncated: 真偽値である必要があります")
        arts = run.get("artifacts")
        if not isinstance(arts, list) or not all(isinstance(x, str) for x in arts):
            v.err(f"{rp}.artifacts: 文字列の配列である必要があります")

    summary = data.get("summary")
    if not isinstance(summary, dict):
        v.err(f"{path}.summary: オブジェクトである必要があります")
        return
    v.req(summary, ["total_runs", "passed", "failed", "errored", "timeout",
                    "skipped", "pass_rate", "by_error_type"], f"{path}.summary")
    status_counts = {"PASSED": 0, "FAILED": 0, "ERROR": 0, "TIMEOUT": 0, "SKIPPED": 0}
    err_counts = {}
    for run in runs:
        if isinstance(run, dict):
            st = run.get("status")
            if st in status_counts:
                status_counts[st] += 1
            e = run.get("error")
            if isinstance(e, dict):
                et = e.get("error_type")
                if isinstance(et, str):
                    err_counts[et] = err_counts.get(et, 0) + 1
    total = len(runs)
    if v.is_int(summary.get("total_runs")) and summary["total_runs"] != total:
        v.err(f"{path}.summary.total_runs: 実際の件数 ({total}) と不一致です")
    for key, st in [("passed", "PASSED"), ("failed", "FAILED"), ("errored", "ERROR"),
                    ("timeout", "TIMEOUT"), ("skipped", "SKIPPED")]:
        val = summary.get(key)
        if not v.is_int(val):
            v.err(f"{path}.summary.{key}: 整数である必要があります")
        elif val != status_counts[st]:
            v.err(f"{path}.summary.{key}: 実際の件数 ({status_counts[st]}) と不一致です")
    pr = summary.get("pass_rate")
    denominator = total - status_counts["SKIPPED"]
    expected_rate = (status_counts["PASSED"] / denominator) if denominator > 0 else 0.0
    if not v.is_num(pr):
        v.err(f"{path}.summary.pass_rate: 数値である必要があります")
    elif abs(pr - expected_rate) > 0.01:
        v.err(f"{path}.summary.pass_rate: 期待値 (~{expected_rate:.4f}) と不一致です ({pr})")
    bet = summary.get("by_error_type")
    if not isinstance(bet, dict):
        v.err(f"{path}.summary.by_error_type: オブジェクトである必要があります")
    else:
        for et, cnt in bet.items():
            if not v.is_int(cnt):
                v.err(f"{path}.summary.by_error_type[{et}]: 整数である必要があります")
            elif cnt != err_counts.get(et, 0):
                v.err(f"{path}.summary.by_error_type[{et}]: 実際の件数 ({err_counts.get(et, 0)}) と不一致です")
        for et, cnt in err_counts.items():
            if et not in bet:
                v.err(f"{path}.summary.by_error_type: キー '{et}' がありません")

# ---- メイン ----
def detect_format(data):
    if isinstance(data, dict) and "run_results" in data and "summary" in data:
        if isinstance(data.get("run_results"), list):
            return "multi"
    if isinstance(data, dict) and "schema_version" in data and "status" in data:
        return "single"
    return "unknown"

def find_default_target():
    if LOGS_DIR.is_dir():
        candidates = sorted(LOGS_DIR.glob("*/result.json"), key=lambda p: p.stat().st_mtime)
        if candidates:
            return candidates[-1], "verification_logs"
    return SAMPLE, "sample"

def main():
    target_arg = sys.argv[1] if len(sys.argv) > 1 else None
    if target_arg:
        target = Path(target_arg)
        source = "argument"
    else:
        target, source = find_default_target()

    print(f"検証対象: {target} (source={source})")
    if not target.exists():
        print(f"ERROR: 対象ファイルが見つかりません: {target}")
        sys.exit(1)
    try:
        data = json.loads(target.read_text(encoding="utf-8"))
    except json.JSONDecodeError as e:
        print(f"ERROR: JSON の解析に失敗しました: {e}")
        sys.exit(1)

    fmt = detect_format(data)
    if fmt == "unknown":
        print("ERROR: サポートされない形式です（単一実行フォーマット/run_results 複数件フォーマットではありません）")
        sys.exit(1)
    print(f"検出フォーマット: {fmt}")

    v = Validator()
    if fmt == "multi":
        validate_multi(v, data)
    else:
        validate_single(v, data)

    if v.errors:
        print("バリデーション失敗")
        for e in v.errors:
            print(f"  - {e}")
        sys.exit(1)

    print("バリデーション成功")
    print(f"  対象: {target.name} / フォーマット: {fmt}")
    return 0

if __name__ == "__main__":
    main()
