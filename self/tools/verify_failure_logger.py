# 役割: 検証失敗を JSON 形式で logs/verification_failures.json に記録・収集するツール
"""Verification failure logger.

自動検証が失敗した際、どのファイルの何行目でどのようなエラー
（標準出力/標準エラー）が出たのかを、後続の修正プロセスが読み取りやすい
JSON 形式で保存する。

Usage:
  python3 self/tools/verify_failure_logger.py record -- "<command>"
      指定コマンドを実行し、終了コード 0 でなかったら失敗エントリを追記する。
  python3 self/tools/verify_failure_logger.py record --file F --line N \
      --stdout S --stderr S --message M [--exit-code N]
      手動で失敗エントリを追記する。
  python3 self/tools/verify_failure_logger.py list
  python3 self/tools/verify_failure_logger.py self-test
"""
import argparse
import json
import os
import re
import subprocess
import sys
import time
from datetime import datetime, timezone

LOG_PATH = "logs/verification_failures.json"
MAX_LOG_CHARS = 8192
SCHEMA_VERSION = "1.0"

FILE_LINE_RE = re.compile(r'File "([^"]+)", line (\d+)')


def now_iso():
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S%z")


def ensure_log():
    os.makedirs(os.path.dirname(LOG_PATH), exist_ok=True)
    if not os.path.exists(LOG_PATH):
        with open(LOG_PATH, "w", encoding="utf-8") as f:
            json.dump({
                "version": SCHEMA_VERSION,
                "schema": "verification-failure-log/v1",
                "description": "検証失敗の記録。各エントリは file/line/stdout/stderr を含む。",
                "entries": [],
            }, f, ensure_ascii=False, indent=2)
    with open(LOG_PATH, "r", encoding="utf-8") as f:
        return json.load(f)


def truncate(text, limit=MAX_LOG_CHARS):
    if text is None:
        return None, False
    if len(text) > limit:
        return text[:limit], True
    return text, False


def parse_traceback(stderr, stdout):
    """例外時のトレースバックから (file, line, message) を抽出する。"""
    text = (stderr or "") + "\n" + (stdout or "")
    matches = FILE_LINE_RE.findall(text)
    file_path = None
    line = None
    if matches:
        file_path, line = matches[-1]
        try:
            line = int(line)
        except ValueError:
            line = None
    try:
        cwd = os.path.realpath(".")
        if file_path and os.path.isabs(file_path):
            real = os.path.realpath(file_path)
            if real.startswith(cwd):
                file_path = os.path.relpath(real, cwd)
    except Exception:
        pass
    msg_match = re.search(r'([A-Za-z_][A-Za-z0-9_.]*(?:Error|Exception|Failure|Timeout))[:\s](.*)', text)
    message = None
    exception_class = None
    if msg_match:
        exception_class = msg_match.group(1)
        message = msg_match.group(2).strip().splitlines()[0] if msg_match.group(2).strip() else exception_class
    elif matches:
        message = f"{matches[-1][0]}:{matches[-1][1]}"
    return file_path, line, exception_class, message


def make_entry(command=None, exit_code=None, stdout=None, stderr=None,
               file_path=None, line=None, message=None, duration=None):
    stdout_t, stdout_trunc = truncate(stdout)
    stderr_t, stderr_trunc = truncate(stderr)
    bt_file, bt_line, exception_class, bt_message = parse_traceback(stderr, stdout)
    file_path = file_path or bt_file
    line = line if line is not None else bt_line
    if message is None:
        message = bt_message
    entry = {
        "id": "VF-%d" % (int(time.time() * 1000) % 1000000),
        "timestamp": now_iso(),
        "command": command,
        "exit_code": exit_code,
        "status": "FAILED" if (exit_code is None or exit_code != 0) else "PASSED",
        "file": file_path,
        "line": line,
        "exception_class": exception_class,
        "message": message,
        "stdout": stdout_t,
        "stderr": stderr_t,
        "stdout_truncated": stdout_trunc,
        "stderr_truncated": stderr_trunc,
        "duration_seconds": round(duration, 3) if duration is not None else None,
    }
    return entry


def append_entry(entry):
    data = ensure_log()
    data["entries"].append(entry)
    data["total_failures"] = len([e for e in data["entries"] if e.get("status") == "FAILED"])
    data["last_updated"] = now_iso()
    with open(LOG_PATH, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
    return entry


def cmd_record_command(argv, timeout=120):
    cmd = " ".join(argv)
    start = time.time()
    try:
        proc = subprocess.run(
            cmd, shell=True, capture_output=True, text=True,
            timeout=timeout, cwd=".",
        )
        exit_code = proc.returncode
        stdout, stderr = proc.stdout or "", proc.stderr or ""
        exception_note = None
    except subprocess.TimeoutExpired as e:
        exit_code = None
        stdout = (e.stdout or b"").decode() if isinstance(e.stdout, bytes) else (e.stdout or "")
        stderr = (e.stderr or b"").decode() if isinstance(e.stderr, bytes) else (e.stderr or "")
        stderr = (stderr or "") + f"\nERROR: タイムアウト ({timeout}秒)"
        exception_note = "TIMEOUT"
    duration = time.time() - start
    entry = make_entry(command=cmd, exit_code=exit_code, stdout=stdout, stderr=stderr, duration=duration)
    if exception_note:
        entry["exception_class"] = "TIMEOUT"
        entry["message"] = exception_note
        entry["status"] = "FAILED"
    if exit_code == 0 and not exception_note:
        print("[INFO] コマンドは成功しました。失敗エントリは記録していません: " + cmd)
        return 0
    append_entry(entry)
    print(f"[RECORDED] {entry['id']} file={entry['file']} line={entry['line']} exit={entry['exit_code']}")
    return 1


def cmd_record_manual(args):
    body = make_entry(
        command=args.command,
        exit_code=args.exit_code,
        stdout=args.stdout,
        stderr=args.stderr,
        file_path=args.file,
        line=args.line,
        message=args.message,
    )
    body["status"] = "FAILED"
    append_entry(body)
    print(f"[RECORDED] {body['id']} file={body['file']} line={body['line']}")
    return 0


def cmd_list():
    data = ensure_log()
    for e in data["entries"]:
        print(f"{e['id']} [{e['status']}] file={e.get('file')} line={e.get('line')} "
              f"exit={e.get('exit_code')} msg={(e.get('message') or '')[:80]}")
    print(f"total entries: {len(data['entries'])}")
    return 0


def cmd_self_test():
    data = ensure_log()
    assert isinstance(data, dict) and "entries" in data
    for e in data["entries"]:
        for key in ("id", "timestamp", "status", "message"):
            assert key in e, f"entry missing key: {key}"
    print("SELF_TEST_OK")
    return 0


def main():
    parser = argparse.ArgumentParser(description="Verification failure JSON logger")
    sub = parser.add_subparsers(dest="action", required=True)
    p_rec = sub.add_parser("record", help="Record a failing verification")
    p_rec.add_argument("cmd", nargs=argparse.REMAINDER, help="Command to run (exit != 0 => record)")
    p_rec.add_argument("--file", dest="file", help="File path (manual mode)")
    p_rec.add_argument("--line", dest="line", type=int, help="Line number (manual mode)")
    p_rec.add_argument("--message", dest="message", help="Error message (manual mode)")
    p_rec.add_argument("--stdout", dest="stdout", default=None, help="Stdout (manual mode)")
    p_rec.add_argument("--stderr", dest="stderr", default=None, help="Stderr (manual mode)")
    p_rec.add_argument("--command", dest="command", default=None, help="Command string (manual mode)")
    p_rec.add_argument("--exit-code", dest="exit_code", type=int, default=None, help="Exit code (manual mode)")
    p_rec.add_argument("--timeout", dest="timeout", type=int, default=120)
    sub.add_parser("list", help="List recorded failures")
    sub.add_parser("self-test", help="Validate the log file")
    args = parser.parse_args()

    if args.action == "record":
        cmd = list(args.cmd or [])
        if cmd and cmd[0] == "--":
            cmd = cmd[1:]
        if cmd:
            return cmd_record_command(cmd, timeout=args.timeout)
        if not (args.file or args.message or args.stderr or args.stdout):
            parser.error("record requires either a -- \"command\" or --file/--message/--stderr")
        return cmd_record_manual(args)
    if args.action == "list":
        return cmd_list()
    if args.action == "self-test":
        return cmd_self_test()
    return 1


if __name__ == "__main__":
    sys.exit(main())
