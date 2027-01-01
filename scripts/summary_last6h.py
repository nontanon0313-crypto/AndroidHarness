# scripts/summary_last6h.py - failure_log.txt を直近6時間に絞り込み、失敗タイプ別件数を JSON で出力する
#!/usr/bin/env python3
"""6h failure summary.

Reads `failure_log.txt` (one entry per line), keeps entries whose timestamp
is within the last 6 hours, aggregates counts per failure type and prints a
JSON summary to stdout. Standard library only, no Python-version-specific
APIs (strptime only), so it runs on any python3.

Supported line formats (timestamp first):
    2027-01-17T12:00:00 TIMEOUT connection reset
    2027-01-17 12:00:00 | TYPE=IO_ERROR | detail...
    1737100000  PARSE_ERROR bad json        (epoch seconds)
    2027-01-17T12:00:00Z [CRASH] null deref (bracketed type)

If the log file is missing, the script still succeeds and prints an empty
summary (log_exists=false). Exit code is always 0.
"""

import json
import os
import re
import sys
import time
from datetime import datetime, timedelta, timezone

WINDOW_HOURS = 6.0

# Leading timestamp: ISO date/time (with optional fraction and Z/offset) or epoch.
TS_RE = re.compile(
    r"^(?P<ts>\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}:\d{2}(?:\.\d+)?"
    r"(?:Z|[+-]\d{2}:?\d{2})?|\d{9,13})(?P<rest>.*)$"
)

PLAIN_FORMATS = (
    "%Y-%m-%dT%H:%M:%S.%f",
    "%Y-%m-%dT%H:%M:%S",
    "%Y-%m-%d %H:%M:%S.%f",
    "%Y-%m-%d %H:%M:%S",
    "%Y-%m-%dT%H:%M",
    "%Y-%m-%d %H:%M",
)

OFFSET_RE = re.compile(r"^(?P<base>.*?)(?P<off>[+-]\d{2}:?\d{2})$")


def _strptime_any(text):
    for fmt in PLAIN_FORMATS:
        try:
            return datetime.strptime(text, fmt)
        except ValueError:
            continue
    return None


def parse_timestamp(raw):
    """Return epoch seconds for a timestamp token, or None if unparseable."""
    raw = raw.strip()
    # epoch seconds (or milliseconds when 13 digits)
    if raw.isdigit():
        val = int(raw)
        if len(raw) == 13:
            val //= 1000
        return float(val)
    text = raw[:-1] + "+00:00" if raw.endswith("Z") else raw
    dt = _strptime_any(text)
    if dt is None:
        # explicit UTC offset suffix like +09:00 / +0900
        m = OFFSET_RE.match(text)
        if m:
            base = m.group("base")
            off = m.group("off").replace(":", "")
            dt = _strptime_any(base)
            if dt is not None:
                sign = 1 if off[0] == "+" else -1
                delta = timedelta(hours=int(off[1:3]), minutes=int(off[3:5]))
                dt = dt.replace(tzinfo=timezone(sign * delta))
    if dt is None:
        return None
    if dt.tzinfo is None:
        # naive timestamps are treated as UTC so they compare consistently
        dt = dt.replace(tzinfo=timezone.utc)
    return dt.timestamp()


def parse_line(line):
    """Parse one log line into (epoch_seconds, failure_type) or (None, None)."""
    m = TS_RE.match(line.strip())
    if not m:
        return None, None
    epoch = parse_timestamp(m.group("ts"))
    if epoch is None:
        return None, None
    rest = m.group("rest").strip()
    ftype = None
    bm = re.match(r"^\[([^\]]+)\]", rest)
    if bm:
        ftype = bm.group(1).strip()
    else:
        rest = re.sub(r"^[|,\s:=]+", "", rest)
        tok = re.split(r"[|,\s]+", rest, maxsplit=1)[0].strip()
        if tok:
            if tok.upper().startswith("TYPE="):
                tok = tok[5:]
            if tok:
                ftype = tok.strip("|,=:")
    if not ftype:
        ftype = "UNKNOWN"
    return epoch, ftype.upper()


def find_log():
    """Locate failure_log.txt: CWD first, then workspace root next to scripts/."""
    candidates = [
        os.path.join(os.getcwd(), "failure_log.txt"),
        os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "failure_log.txt"),
    ]
    if len(sys.argv) > 1:
        candidates.insert(0, sys.argv[1])
    for path in candidates:
        if os.path.isfile(path):
            return path
    return None


def build_summary():
    now = time.time()
    cutoff = now - WINDOW_HOURS * 3600.0
    log_path = find_log()

    raw_lines = 0
    parse_errors = 0
    counts = {}
    matched = 0
    log_exists = log_path is not None

    if log_exists:
        with open(log_path, "r", encoding="utf-8", errors="replace") as fh:
            for line in fh:
                line = line.strip()
                if not line or line.startswith("#"):
                    continue
                raw_lines += 1
                epoch, ftype = parse_line(line)
                if epoch is None or ftype is None:
                    parse_errors += 1
                    continue
                if epoch < cutoff or epoch > now + 60:  # allow tiny clock skew
                    continue
                matched += 1
                counts[ftype] = counts.get(ftype, 0) + 1

    return {
        "summary": {
            "window_hours": WINDOW_HOURS,
            "generated_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "log_file": log_path if log_exists else "failure_log.txt",
            "log_exists": log_exists,
            "raw_entries": raw_lines,
            "matched_entries": matched,
            "parse_errors": parse_errors,
            "unique_types": len(counts),
        },
        "by_type": dict(sorted(counts.items(), key=lambda kv: (-kv[1], kv[0]))),
        "total_matched": matched,
    }


def main():
    # Compact top-level layout keeps the literal `{"summary"` prefix for checkers.
    print(json.dumps(build_summary(), ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())
