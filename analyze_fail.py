#!/usr/bin/env python3
# 役割: 検証コマンドの失敗結果（stdout/stderr）を保存し、エラー原因を分類して傾向を表示する。
"""
analyze_fail.py — 検証失敗のエラー解析（門番の基盤・試作）

使い方:
  1) コマンドを実行して解析:
       python3 analyze_fail.py run -- python3 some_verify.py
  2) 既存ログを解析:
       python3 analyze_fail.py analyze logs/verification_failures.json
       python3 analyze_fail.py analyze logs/history.jsonl
  3) テキストを直接解析:
       cat fail.txt | python3 analyze_fail.py text

分類カテゴリ:
  SYNTAX_ERROR / FILE_NOT_FOUND / MODULE_NOT_FOUND / COMMAND_NOT_FOUND /
  PERMISSION_DENIED / TIMEOUT / ASSERTION_FAILURE / TEST_FAILURE /
  GIT_ERROR / NETWORK_ERROR / EMPTY_OUTPUT / UNKNOWN_EXIT_CODE

出力:
  - 標準出力に原因分類と傾向（カテゴリ別件数）を表示
  - logs/analysis_fail_<時分秒>.json に詳細（コマンド・stdout・stderr・分類）を保存
"""
import json
import re
import subprocess
import sys
import time
from collections import Counter
from datetime import datetime
from pathlib import Path

LOG_DIR = Path(__file__).resolve().parent / "logs"

# (カテゴリ, 検出パターン) を優先順に列挙
PATTERNS = [
    ("TIMEOUT", re.compile(r"timed? ?out|TimeoutError|timeout after", re.IGNORECASE)),
    ("SYNTAX_ERROR", re.compile(
        r"SyntaxError|IndentationError|TabError|invalid syntax|unexpected indent", re.IGNORECASE)),
    ("FILE_NOT_FOUND", re.compile(
        r"No such file or directory|FileNotFoundError|cannot find .*(file|path)|"
        r"ENOENT|fatal: .*no such file", re.IGNORECASE)),
    ("MODULE_NOT_FOUND", re.compile(
        r"ModuleNotFoundError|ImportError|No module named|cannot find module|undefined symbol", re.IGNORECASE)),
    ("COMMAND_NOT_FOUND", re.compile(
        r"command not found|is not recognized as|executable file not found", re.IGNORECASE)),
    ("PERMISSION_DENIED", re.compile(
        r"Permission denied|EACCES|Operation not permitted|access is denied", re.IGNORECASE)),
    ("ASSERTION_FAILURE", re.compile(r"AssertionError|assert(ion)? (failed|error)", re.IGNORECASE)),
    ("TEST_FAILURE", re.compile(
        r"\bFAILED\b \(|failures=\d|tests? failed|unittest|pytest.*(failed|error)|"
        r"Ran \d+ tests?, .*failures", re.IGNORECASE)),
    ("GIT_ERROR", re.compile(r"^fatal: .*|^error: .*|CONFLICT|merge conflict|not a git repository", re.IGNORECASE | re.MULTILINE)),
    ("NETWORK_ERROR", re.compile(r"Connection (refused|reset)|Network is unreachable|DNS|name resolution|HTTP \d{3}", re.IGNORECASE)),
]


def classify(text, exit_code):
    """テキスト（stdout+stderr）からエラー原因のカテゴリを 1 つ返す。"""
    for name, pat in PATTERNS:
        if pat.search(text):
            return name
    if not text.strip():
        return "EMPTY_OUTPUT"
    if exit_code not in (None, 0):
        return "UNKNOWN_EXIT_CODE"
    return "UNKNOWN"


def first_error_lines(text, n=5):
    """stderr から意味のある行を最大 n 行取り出す。"""
    lines = [ln for ln in text.splitlines() if ln.strip()]
    # Traceback / File "..." / Error: で始まる行を優先
    prio = [ln for ln in lines
            if re.match(r"\s*(Traceback|File \"|\w*Error\b|fatal:|error:)", ln)]
    picked = prio if prio else lines
    return picked[-n:]


def analyze_one(record):
    """1 件の失敗レコード（dict）を解析して分類結果 dict を返す。"""
    stdout = record.get("stdout", "") or ""
    stderr = record.get("stderr", "") or ""
    command = record.get("command", "")
    exit_code = record.get("exit_code", record.get("rc"))
    combined = stderr + "\n" + stdout
    category = classify(combined, exit_code)
    return {
        "id": record.get("id", ""),
        "timestamp": record.get("timestamp", record.get("finished", "")),
        "command": command,
        "exit_code": exit_code,
        "category": category,
        "evidence": first_error_lines(stderr or stdout),
        "stdout_len": len(stdout),
        "stderr_len": len(stderr),
    }


def load_records(path):
    """JSON / JSONL のログファイルから失敗エントリのリストを作る。"""
    text = Path(path).read_text(encoding="utf-8", errors="replace")
    records = []
    try:
        data = json.loads(text)
        if isinstance(data, dict) and "entries" in data:
            records = data["entries"]
        elif isinstance(data, list):
            records = data
    except json.JSONDecodeError:
        # JSONL として試す
        for line in text.splitlines():
            line = line.strip()
            if not line:
                continue
            try:
                records.append(json.loads(line))
            except json.JSONDecodeError:
                continue
    # 失敗のみ（exit_code が 0 でない / status が FAILED）
    return [r for r in records
            if (r.get("exit_code", r.get("rc")) not in (0, None, "0"))
            or str(r.get("status", "")).upper() == "FAILED"]


def print_report(results, source):
    """分類結果と傾向を表示する。"""
    counts = Counter(r["category"] for r in results)
    print(f"=== 検証失敗の解析結果 ({source}) ===")
    print(f"解析した失敗エントリ数: {len(results)}")
    print("\n-- エラーの傾向（カテゴリ別） --")
    for cat, n in counts.most_common():
        print(f"  {cat:20s} {n} 件")
    print("\n-- 詳細 --")
    for r in results:
        print(f"[{r['category']}] {r['command']!r} (exit={r['exit_code']})")
        for ln in r["evidence"]:
            print(f"    | {ln}")
    print()


def save_report(results, source):
    """詳細を logs/analysis_fail_<時分秒>.json に保存してパスを返す。"""
    LOG_DIR.mkdir(parents=True, exist_ok=True)
    stamp = datetime.now().strftime("%Y%m%d_%H%M%S")
    out = LOG_DIR / f"analysis_fail_{stamp}.json"
    payload = {
        "analyzed_at": datetime.now().isoformat(timespec="seconds"),
        "source": source,
        "total_failures": len(results),
        "category_counts": dict(Counter(r["category"] for r in results)),
        "results": results,
    }
    out.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"詳細ログを保存: {out}")
    return out


def run_command(cmd):
    """コマンドを実行し、失敗なら解析対象のレコードにして返す。"""
    start = time.time()
    try:
        proc = subprocess.run(cmd, capture_output=True, text=True, timeout=300)
    except FileNotFoundError as e:
        return {"id": f"RUN-{int(start)}",
                "timestamp": datetime.now().isoformat(timespec="seconds"),
                "command": " ".join(cmd), "exit_code": 127,
                "stdout": "", "stderr": f"command not found: {e}"}
    except subprocess.TimeoutExpired:
        return {"id": f"RUN-{int(start)}", "command": " ".join(cmd),
                "exit_code": 124, "stdout": "", "stderr": "TIMEOUT: 300s exceeded"}
    record = {
        "id": f"RUN-{int(start)}",
        "timestamp": datetime.now().isoformat(timespec="seconds"),
        "command": " ".join(cmd),
        "exit_code": proc.returncode,
        "stdout": proc.stdout,
        "stderr": proc.stderr,
        "duration_seconds": round(time.time() - start, 3),
    }
    return record


def main(argv):
    if len(argv) < 2 or argv[1] in ("-h", "--help"):
        print(__doc__)
        return 0
    mode = argv[1]
    results = []
    if mode == "run":
        cmd = argv[2:]
        if cmd and cmd[0] == "--":
            cmd = cmd[1:]
        if not cmd:
            print("错误: 'run' のあとに実行するコマンドを指定してください", file=sys.stderr)
            return 2
        record = run_command(cmd)
        if record["exit_code"] == 0:
            print("コマンドは成功しました（解析対象外）。")
            return 0
        results = [analyze_one(record)]
        source = "command: " + record["command"]
    elif mode == "analyze":
        if len(argv) < 3:
            print("错误: 解析するログファイルを指定してください", file=sys.stderr)
            return 2
        path = Path(argv[2])
        if not path.exists():
            print(f"错误: ファイルが存在しません: {path}", file=sys.stderr)
            return 2
        records = load_records(path)
        results = [analyze_one(r) for r in records]
        source = str(path)
    elif mode == "text":
        text = sys.stdin.read()
        results = [analyze_one({"id": "STDIN", "command": "<stdin>",
                                "exit_code": 1, "stdout": "", "stderr": text})]
        source = "stdin text"
    else:
        print(f"错误: 不明なモード: {mode} (run/analyze/text のいずれか)", file=sys.stderr)
        return 2

    if not results:
        print("失敗エントリが見つかりませんでした。")
        return 0
    print_report(results, source)
    save_report(results, source)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
