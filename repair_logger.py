# repair_logger.py: 修正コマンドを実行し、stdout/stderr と終了コードを日次タイムスタンプ付きで logs/ に記録するラッパースクリプト
"""repair_logger.py — Autonomous edit-attempt logger.

Runs a given repair command, captures stdout/stderr and the return code,
and rotates logs into a logs/ directory with daily timestamps, keeping a
history of all autonomous edit attempts.

Log layout (under --log-dir, default "logs"):
  repair_YYYY-MM-DD.log   one human-readable log file per day (daily rotation
                          happens naturally: a new file starts each day)
  history.jsonl           append-only machine-readable index of every attempt
  repair-YYYY-MM-DD.log.gz  compressed archive of rotated-out old logs

Usage:
  python3 repair_logger.py [--log-dir logs] [--max-days 30] [--label NAME]
                           [--command "cmd args..."]
  python3 repair_logger.py -- self-test      # built-in self test

Exit code of this wrapper is the exit code of the wrapped command, so it can
be used directly in automation pipelines.
"""

import argparse
import datetime as _dt
import gzip
import json
import os
import shlex
import shutil
import subprocess
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent
DEFAULT_LOG_DIR = HERE / "logs"


def now_stamp() -> str:
    """Return the current local timestamp in a sortable form."""
    return _dt.datetime.now().strftime("%Y-%m-%d %H:%M:%S")


def today_str() -> str:
    return _dt.datetime.now().strftime("%Y-%m-%d")


def rotate_old_logs(log_dir: Path, max_days: int) -> list:
    """Rotate out daily logs older than max_days into .gz archives.

    A daily log whose date part is older than (today - max_days) is
    compressed to repair-<date>.log.gz and removed from the active set.
    Returns a list of archived file names (for reporting).
    """
    if max_days <= 0:
        return []
    cutoff = _dt.date.today() - _dt.timedelta(days=max_days)
    archived = []
    prefix = "repair_"
    for p in sorted(log_dir.glob(prefix + "*.log")):
        date_part = p.stem[len(prefix):]  # repair_2027-01-02.log -> 2027-01-02
        try:
            d = _dt.datetime.strptime(date_part, "%Y-%m-%d").date()
        except ValueError:
            continue  # not a dated daily log; leave untouched
        if d < cutoff:
            gz_path = log_dir / (p.stem + ".gz")
            with open(p, "rb") as fin, gzip.open(gz_path, "wb") as fout:
                shutil.copyfileobj(fin, fout)
            p.unlink()
            archived.append(gz_path.name)
    return archived


def write_daily_log(log_dir: Path, entry: dict) -> Path:
    """Append a formatted entry to today's repair_YYYY-MM-DD.log."""
    log_dir.mkdir(parents=True, exist_ok=True)
    path = log_dir / ("repair_" + entry["date"] + ".log")
    lines = [
        "=" * 72,
        "[{ts}] attempt={attempt} label={label} rc={rc}".format(
            ts=entry["started"],
            attempt=entry["attempt"],
            label=entry["label"],
            rc=entry["rc"],
        ),
        "[{ts}] command: {cmd}".format(ts=entry["started"], cmd=entry["command"]),
        "--- stdout ---",
        entry["stdout"] if entry["stdout"] else "(empty)",
        "--- stderr ---",
        entry["stderr"] if entry["stderr"] else "(empty)",
        "[{ts}] finished rc={rc} duration={dur:.2f}s".format(
            ts=entry["finished"], rc=entry["rc"], dur=entry["duration"]
        ),
        "",
    ]
    with open(path, "a", encoding="utf-8") as f:
        f.write("\n".join(lines))
    return path


def append_history(log_dir: Path, entry: dict) -> Path:
    """Append the machine-readable record to logs/history.jsonl."""
    path = log_dir / "history.jsonl"
    with open(path, "a", encoding="utf-8") as f:
        f.write(json.dumps(entry, ensure_ascii=False) + "\n")
    return path


def next_attempt_id(log_dir: Path) -> int:
    """Count previous attempts in history.jsonl to number this one."""
    path = log_dir / "history.jsonl"
    n = 0
    if path.exists():
        with open(path, "r", encoding="utf-8") as f:
            for line in f:
                if line.strip():
                    n += 1
    return n + 1


def run_repair(command, log_dir: Path, label: str) -> int:
    """Execute the repair command, capture output, log and rotate.

    Returns the wrapped command's exit code (127 if it cannot be started).
    """
    start = time.time()
    entry = {
        "date": today_str(),
        "started": now_stamp(),
        "label": label,
        "command": command if isinstance(command, str) else " ".join(shlex.quote(c) for c in command),
        "attempt": next_attempt_id(log_dir),
    }
    try:
        proc = subprocess.run(
            command,
            shell=isinstance(command, str),
            capture_output=True,
            text=True,
            timeout=3600,
            cwd=str(HERE),
        )
        entry["rc"] = proc.returncode
        entry["stdout"] = proc.stdout
        entry["stderr"] = proc.stderr
    except FileNotFoundError as e:
        entry["rc"] = 127
        entry["stdout"] = ""
        entry["stderr"] = "command not found: %s" % e
    except subprocess.TimeoutExpired as e:
        entry["rc"] = 124
        entry["stdout"] = e.stdout or ""
        entry["stderr"] = "timed out after 3600s"
    entry["finished"] = now_stamp()
    entry["duration"] = round(time.time() - start, 3)

    daily_path = write_daily_log(log_dir, entry)
    hist_path = append_history(log_dir, entry)
    archived = rotate_old_logs(log_dir, 30)

    print("[repair_logger] attempt #%d (%s)" % (entry["attempt"], label))
    print("[repair_logger] rc=%d duration=%.2fs" % (entry["rc"], entry["duration"]))
    print("[repair_logger] daily log: %s" % daily_path)
    print("[repair_logger] history:   %s" % hist_path)
    if archived:
        print("[repair_logger] rotated: %s" % ", ".join(archived))
    return entry["rc"]


def self_test(log_dir: Path) -> int:
    """Built-in test: run a trivial command and verify the log files exist."""
    rc = run_repair("echo repair-logger-selftest-ok", log_dir, "self-test")
    ok = (
        rc == 0
        and (log_dir / ("repair_" + today_str() + ".log")).exists()
        and (log_dir / "history.jsonl").exists()
    )
    print("[repair_logger] self-test:", "PASS" if ok else "FAIL")
    return 0 if ok else 1


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(
        prog="repair_logger.py",
        description="Run a repair command, capture output/rc, rotate logs daily.",
    )
    ap.add_argument("--log-dir", default=str(DEFAULT_LOG_DIR), help="log directory (default: logs/)")
    ap.add_argument("--label", default="edit-attempt", help="short label for this attempt")
    ap.add_argument("--command", help="the repair command to execute (may contain shell syntax)")
    ap.add_argument("--self-test", action="store_true", help="run the built-in self test")
    ap.add_argument("rest", nargs=argparse.REMAINDER, help="command after --")
    args = ap.parse_args(argv)

    log_dir = Path(args.log_dir)
    if not log_dir.is_absolute():
        log_dir = HERE / log_dir

    if args.self_test:
        return self_test(log_dir)

    if args.command:
        command = args.command
    elif args.rest:
        rest = list(args.rest)
        if rest and rest[0] == "--":
            rest = rest[1:]
        # A single argument is treated as a shell string (allows shell
        # syntax like pipes or redirects); multiple arguments run as argv.
        command = rest[0] if len(rest) == 1 else rest
    else:
        ap.error("no command given; use --command or put the command after --")

    return run_repair(command, log_dir, args.label)


if __name__ == "__main__":
    sys.exit(main())
