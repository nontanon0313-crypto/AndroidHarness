#!/usr/bin/env python3
# 役割: 差分生成ログの出力先 logs/diff_generation/ を作成し、Python からタイムスタンプ付きログファイルを
#       1 ファイルだけ書き込めることを疎通確認するスクリプト。
"""差分生成ログ出力先の作成と疎通確認。

挙動:
1. workspace 直下の logs/diff_generation/ を作成する（既にあれば再利用）。
2. 過去の疎通確認テストログ（diff_generation_connectivity_test_*.log）を削除する。
   これにより何度実行してもディレクトリ内のテストログは常に 1 ファイルになる。
3. タイムスタンプ付きのテストログファイルを 1 つ書き込み、内容を確認して出力する。
"""

from __future__ import annotations

import glob
import os
import sys
from datetime import datetime

# このスクリプトは tools/ 配下にあるため、親 1 段が workspace ルート。
_WORKSPACE_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LOG_DIR = os.path.join(_WORKSPACE_ROOT, "logs", "diff_generation")
_TEST_FILE_GLOB = "diff_generation_connectivity_test_*.log"


def ensure_log_dir(log_dir: str = LOG_DIR) -> str:
    """ログ出力ディレクトリを作成してパスを返す。"""
    os.makedirs(log_dir, exist_ok=True)
    return log_dir


def remove_old_test_logs(log_dir: str = LOG_DIR) -> int:
    """過去の疎通確認テストログを削除し、削除数を返す（テストログは常に 1 ファイルに保つため）。"""
    removed = 0
    for path in glob.glob(os.path.join(log_dir, _TEST_FILE_GLOB)):
        os.remove(path)
        removed += 1
    return removed


def write_test_log(log_dir: str = LOG_DIR) -> str:
    """タイムスタンプ付きのテストログファイルを 1 つ書き込み、そのパスを返す。"""
    timestamp = datetime.now().strftime("%Y%m%d_%H%M%S")
    path = os.path.join(log_dir, f"diff_generation_connectivity_test_{timestamp}.log")
    lines = [
        f"timestamp: {datetime.now().isoformat(timespec='seconds')}",
        "purpose: diff_generation log directory connectivity test",
        "status: OK",
    ]
    with open(path, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")
    return path


def main() -> int:
    log_dir = ensure_log_dir()
    removed = remove_old_test_logs(log_dir)
    path = write_test_log(log_dir)

    with open(path, "r", encoding="utf-8") as fh:
        content = fh.read()

    entries = sorted(os.listdir(log_dir))
    print(f"log dir ready: {log_dir}")
    print(f"old test logs removed: {removed}")
    print(f"wrote: {path}")
    print(f"dir entries ({len(entries)}): {entries}")
    print(f"file content:\n{content.strip()}")

    if len(entries) != 1:
        print(f"WARNING: expected exactly 1 entry in {log_dir}, found {len(entries)}",
              file=sys.stderr)
        return 1
    print("Connectivity check passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
