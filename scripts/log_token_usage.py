# log_token_usage.py: harness run 終了時にトークン使用量を token_usage.csv に1行追記するスクリプト。
"""Log token usage per harness run.

Reads token usage from (in priority order):
  1. Environment variables: HARNESS_TOKENS_USED / HARNESS_TOKENS_REMAINING
     (fallback names: TOKEN_USED / TOKEN_REMAINING)
  2. A runtime API endpoint: if HARNESS_RUNTIME_API is set, GETs JSON with
     keys "used" and "remaining" (stdlib urllib only, short timeout).
  3. A local runtime state file: HARNESS_RUNTIME_STATE (JSON) or
     <repo>/logs/token_usage.json with the same keys.
If nothing is available, used=0 / remaining=0 is logged so the run is
still recorded.

Appends a timestamped row to <repo>/token_usage.csv with columns:
    timestamp,used,remaining
The CSV header is written automatically when the file is created.

Usage:
    python3 scripts/log_token_usage.py            # sample invocation
    HARNESS_TOKENS_USED=1234 HARNESS_TOKENS_REMAINING=5678 \
        python3 scripts/log_token_usage.py
"""

from __future__ import annotations

import csv
import json
import os
import sys
from datetime import datetime
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[1]
CSV_PATH = REPO_ROOT / "token_usage.csv"
HEADER = ["timestamp", "used", "remaining"]
TIMEOUT_SECONDS = 5


def _read_env_usage():
    """Priority 1: environment variables. Returns (used, remaining) or None."""
    used = os.environ.get("HARNESS_TOKENS_USED") or os.environ.get("TOKEN_USED")
    remaining = os.environ.get("HARNESS_TOKENS_REMAINING") or os.environ.get("TOKEN_REMAINING")
    if used is None or remaining is None:
        return None
    try:
        return int(used), int(remaining)
    except ValueError:
        return None


def _read_runtime_api():
    """Priority 2: HTTP runtime API. Returns (used, remaining) or None."""
    url = os.environ.get("HARNESS_RUNTIME_API")
    if not url:
        return None
    try:
        import urllib.request

        with urllib.request.urlopen(url, timeout=TIMEOUT_SECONDS) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        return int(data["used"]), int(data["remaining"])
    except Exception as exc:  # noqa: BLE001 - any failure falls through
        print(f"[log_token_usage] runtime API {url!r} failed: {exc}", file=sys.stderr)
        return None


def _read_runtime_state():
    """Priority 3: local JSON state file. Returns (used, remaining) or None."""
    candidates = []
    if os.environ.get("HARNESS_RUNTIME_STATE"):
        candidates.append(Path(os.environ["HARNESS_RUNTIME_STATE"]))
    candidates.append(REPO_ROOT / "logs" / "token_usage.json")
    for path in candidates:
        try:
            with path.open("r", encoding="utf-8") as fh:
                data = json.load(fh)
            return int(data["used"]), int(data["remaining"])
        except FileNotFoundError:
            continue
        except Exception as exc:  # noqa: BLE001
            print(f"[log_token_usage] state file {path} unusable: {exc}", file=sys.stderr)
            continue
    return None


def read_usage():
    """Return (used, remaining, source) for this run."""
    for reader in (_read_env_usage, _read_runtime_api, _read_runtime_state):
        result = reader()
        if result is not None:
            return result[0], result[1], reader.__name__
    return 0, 0, "default"


def append_csv(path: Path, timestamp: str, used: int, remaining: int) -> None:
    """Append one row; create the file with a header row when missing."""
    is_new = not path.exists() or path.stat().st_size == 0
    with path.open("a", encoding="utf-8", newline="") as fh:
        writer = csv.writer(fh)
        if is_new:
            writer.writerow(HEADER)
        writer.writerow([timestamp, used, remaining])


def main() -> int:
    used, remaining, source = read_usage()
    timestamp = datetime.now().astimezone().isoformat(timespec="seconds")
    append_csv(CSV_PATH, timestamp, used, remaining)
    print(f"timestamp={timestamp} used={used} remaining={remaining} source={source} -> {CSV_PATH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
