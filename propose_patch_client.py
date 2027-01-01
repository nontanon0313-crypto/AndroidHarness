# 提案処理の呼び出し口: 差分ファイルと説明から PR 番号を返す (通信なし・差し替え可能な裏側・失敗時3回まで再試行)
"""提案呼び出しクライアント。

差分ファイルと説明を受け取り、PR 番号を返す提案処理の呼び出し口。
- 通信はせず、差し替えできる裏側 (backend) を経由する。
- 成功時は PR 番号 (int)、失敗時は理由を添えて None を返す。
- 失敗時は最大 3 回まで再試行する。
"""

from __future__ import annotations

import hashlib
import os
import tempfile
from typing import Callable, Optional

# 裏側: 差分パスと説明を受け取り PR 番号 (int) を返す。失敗時は例外を送出する。
Backend = Callable[[str, str], int]

MAX_ATTEMPTS = 3


class ProposeError(Exception):
    """提案処理の失敗理由を運ぶ例外。"""


class Result:
    """提案呼び出しの結果。成功時は pr_number、失敗時は reason を持つ。"""

    def __init__(self, pr_number: Optional[int], reason: Optional[str], attempts: int):
        self.pr_number = pr_number
        self.reason = reason
        self.attempts = attempts

    @property
    def ok(self) -> bool:
        return self.pr_number is not None


def default_backend(diff_path: str, description: str) -> int:
    """既定の裏側: 通信はせず、差分パスと説明から決定論的な PR 番号を返す。"""
    if not os.path.isfile(diff_path):
        raise ProposeError(f"差分ファイルが存在しない: {diff_path}")
    if not description.strip():
        raise ProposeError("説明が空です")
    seed = f"{os.path.basename(diff_path)}::{description}".encode("utf-8")
    digest = hashlib.sha256(seed).hexdigest()
    return int(digest[:8], 16) % 100000 or 1


def propose_patch(
    diff_path: str,
    description: str,
    backend: Optional[Backend] = None,
) -> Result:
    """差分ファイルと説明から PR 番号を得る。

    失敗時は最大 MAX_ATTEMPTS 回まで再試行し、それでも失敗なら
    reason を添えた Result(pr_number=None) を返す。通信は行わない。
    """
    if backend is None:
        backend = default_backend
    last_reason = "不明な理由"
    for attempt in range(1, MAX_ATTEMPTS + 1):
        try:
            pr = backend(diff_path, description)
            if not isinstance(pr, int) or pr <= 0:
                raise ProposeError(f"不正な PR 番号: {pr!r}")
            return Result(pr, None, attempt)
        except Exception as exc:
            last_reason = f"{type(exc).__name__}: {exc}"
    return Result(None, f"{MAX_ATTEMPTS} 回試行したが失敗: {last_reason}", MAX_ATTEMPTS)


def make_temp_diff_file(content: str = "dummy diff") -> str:
    """確認やテスト用の一時差分ファイルを作る。"""
    fd, path = tempfile.mkstemp(prefix="propose_patch_", suffix=".diff")
    with os.fdopen(fd, "w", encoding="utf-8") as fh:
        fh.write(content)
    return path


def main(argv: Optional[list] = None) -> int:
    """CLI: python3 propose_patch_client.py <diff_path> <description>"""
    import sys

    argv = argv if argv is not None else sys.argv[1:]
    if len(argv) != 2:
        print("使い方: python3 propose_patch_client.py <diff_path> <description>")
        return 2
    result = propose_patch(argv[0], argv[1])
    if result.ok:
        print(f"PR番号: {result.pr_number} (試行 {result.attempts} 回)")
        return 0
    print(f"失敗: {result.reason}")
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
