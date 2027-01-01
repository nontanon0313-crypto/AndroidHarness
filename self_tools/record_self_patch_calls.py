#!/usr/bin/env python3
# 役割: propose_self_patch を呼び出し、その結果（PR 番号の有無を含む）を self/logs/self_patch_calls.json に JSON 配列として追記記録する。
"""propose_self_patch 呼び出し記録スクリプト。

- self_tools/propose_self_patch.py をサブプロセスとして実行する（既定は --dry-run）。
- 標準出力から PR 番号（`PR #<number>`）を抽出し、終了コード・stdout・stderr とともに記録する。
- 記録先は self/logs/self_patch_calls.json（JSON 配列。既存分は読み込み、末尾へ追記する）。
- 完了後、記録したエントリと PR 番号の有無を標準出力へ表示する。
"""

from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PROPOSE_SCRIPT = ROOT / "self_tools" / "propose_self_patch.py"
LOG_PATH = ROOT / "self" / "logs" / "self_patch_calls.json"

PR_PATTERN = re.compile(r"PR #(\d+)")


def now_iso() -> str:
    return datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds")


def load_log(path: Path) -> list:
    """既存ログをリストとして読み込む。壊れている・未存在なら空リスト。"""
    if not path.exists():
        return []
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (json.JSONDecodeError, UnicodeDecodeError):
        return []
    if isinstance(data, list):
        return data
    if isinstance(data, dict):  # 単一オブジェクトで保存されていた場合も救済
        return [data]
    return []


def save_log(path: Path, entries: list) -> None:
    """ログを原子的に書き出す（一時ファイルへ書いてから置換）。"""
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_text(json.dumps(entries, ensure_ascii=False, indent=2) + "\n",
                   encoding="utf-8")
    os.replace(tmp, path)


def run_propose(extra_args: list[str]) -> dict:
    """propose_self_patch.py を実行し、呼び出し結果の辞書を返す。"""
    argv = [sys.executable, str(PROPOSE_SCRIPT)] + extra_args
    started = now_iso()
    proc = subprocess.run(argv, capture_output=True, text=True)
    m = PR_PATTERN.search(proc.stdout)
    pr_number = int(m.group(1)) if m else None
    return {
        "timestamp": started,
        "recorded_at": now_iso(),
        "command": argv,
        "dry_run": "--dry-run" in extra_args,
        "exit_code": proc.returncode,
        "stdout": proc.stdout,
        "stderr": proc.stderr,
        "pr_number": pr_number,
        "pr_present": pr_number is not None,
        "ok": proc.returncode == 0,
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="propose_self_patch を呼び出し、結果を self/logs/self_patch_calls.json に記録する")
    parser.add_argument("args", nargs="*",
                        help="propose_self_patch.py へ渡す引数（未指定なら --dry-run）")
    ns = parser.parse_args(argv)
    extra = ns.args if ns.args else ["--dry-run"]

    if not PROPOSE_SCRIPT.is_file():
        print(f"propose_self_patch が見つかりません: {PROPOSE_SCRIPT}", file=sys.stderr)
        return 2

    record = run_propose(extra)
    entries = load_log(LOG_PATH)
    entries.append(record)
    save_log(LOG_PATH, entries)

    print(f"記録先: {LOG_PATH} (全 {len(entries)} 件)")
    print(f"exit_code={record['exit_code']} pr_number={record['pr_number']} "
          f"pr_present={record['pr_present']}")
    return 0 if record["ok"] else 1


if __name__ == "__main__":
    sys.exit(main())
