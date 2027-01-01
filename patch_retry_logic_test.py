# 差分パッチ適用失敗時のリトライ判定ロジック試作（エラー種別分類と停止/再試行判断、自己テスト付き）
"""patch_retry_logic_test.py

差分パッチの適用に失敗したとき、エラー種別を分類し
「即座に停止（STOP）」か「再試行（RETRY）」か「正規化して再試行（RETRY_NORMALIZED）」かを
判定する最小限のロジックと、その自己テストを単一ファイルにまとめる。

使い方:
    python3 patch_retry_logic_test.py   # 成功時、出力に OK を含めて終了
"""

from __future__ import annotations

import re
import sys
from dataclasses import dataclass
from enum import Enum
from typing import Optional

MAX_RETRY = 3  # 同一失敗に対する最大再試行回数


class Action(Enum):
    STOP = "STOP"                    # 再試行しても意味がない、即停止
    RETRY = "RETRY"                  # そのまま再試行（一時的な失敗の可能性）
    RETRY_NORMALIZED = "RETRY_NORMALIZED"  # 差分を正規化してから再試行


class ErrorKind(Enum):
    CONFLICT = "CONFLICT"                    # コンテキストの衝突（ハング）
    SYNTAX_ERROR = "SYNTAX_ERROR"            # 適用後コードの構文エラー
    AST_PARSE_FAILURE = "AST_PARSE_FAILURE"  # AST 解析失敗
    EMPTY_DIFF = "EMPTY_DIFF"                # 空差分・空ハング
    TOO_LARGE = "TOO_LARGE"                  # ハング過大
    TRANSIENT_IO = "TRANSIENT_IO"            # I/O など一時的失敗
    UNKNOWN = "UNKNOWN"                      # 分類不能


@dataclass
class PatchFailure:
    """patch アプリケーション時の 1 回分の失敗記録。"""
    kind: ErrorKind
    message: str = ""
    attempt: int = 1


# ---------------------------------------------------------------------------
# エラー検知: stderr / メッセージから ErrorKind を推定する
# ---------------------------------------------------------------------------

_PATTERNS = [
    (ErrorKind.CONFLICT, re.compile(
        r"conflict|hunk failed|patch does not apply|rejected hunk", re.IGNORECASE)),
    (ErrorKind.SYNTAX_ERROR, re.compile(
        r"SyntaxError|invalid syntax|unexpected indent", re.IGNORECASE)),
    (ErrorKind.AST_PARSE_FAILURE, re.compile(
        r"ast parse|cannot parse|unparsable|IndentationError", re.IGNORECASE)),
    (ErrorKind.EMPTY_DIFF, re.compile(
        r"empty (diff|patch|hunk)|no changes|zero-length", re.IGNORECASE)),
    (ErrorKind.TOO_LARGE, re.compile(
        r"diff too large|patch too big|exceeds.*size", re.IGNORECASE)),
    (ErrorKind.TRANSIENT_IO, re.compile(
        r"timed? ?out|resource temporarily|EAGAIN|broken pipe|no space left", re.IGNORECASE)),
]


def classify_failure(text: str) -> ErrorKind:
    """失敗メッセージ（stderr など）からエラー種別を分類する。"""
    for kind, pat in _PATTERNS:
        if pat.search(text):
            return kind
    return ErrorKind.UNKNOWN


# ---------------------------------------------------------------------------
# 判定ロジック: 停止か再試行か
# ---------------------------------------------------------------------------

# 再試行が意味のある種別とその戦略
_RETRYABLE = {
    ErrorKind.TRANSIENT_IO: Action.RETRY,
    ErrorKind.CONFLICT: Action.RETRY_NORMALIZED,
    ErrorKind.UNKNOWN: Action.RETRY,  # 不明でも 1 回だけ再試行 then 停止
}


def decide(failure: PatchFailure) -> Action:
    """ PatchFailure 1 件に対するアクションを返す。

    ルール:
    - 構文エラー / AST 解析失敗 / 空差分 / 過大差分 → 即座に STOP
      （入力が壊れているため再試行しても同じ結果になる）
    - TRANSIENT_IO → RETRY（試行回数が MAX_RETRY 未満なら）
    - CONFLICT → RETRY_NORMALIZED（空白正規化などの後リトライ、1 回限り）
    - UNKNOWN → RETRY を 1 回だけ、以降は STOP
    - MAX_RETRY に達したら常に STOP
    """
    if failure.attempt > MAX_RETRY:
        return Action.STOP
    if failure.kind in (ErrorKind.SYNTAX_ERROR, ErrorKind.AST_PARSE_FAILURE,
                        ErrorKind.EMPTY_DIFF, ErrorKind.TOO_LARGE):
        return Action.STOP
    action = _RETRYABLE.get(failure.kind)
    if action is None:
        return Action.STOP
    if action is Action.RETRY_NORMALIZED and failure.attempt > 1:
        # 正規化リトライは 1 回だけ
        return Action.STOP
    if action is Action.RETRY and failure.kind is ErrorKind.UNKNOWN and failure.attempt > 1:
        return Action.STOP
    return action


def run_patch_loop(apply_fn, max_attempts: int = MAX_RETRY) -> dict:
    """疑似的なパッチ適用ループ。apply_fn(attempt) -> Optional[str]
    （None なら成功、str なら stderr メッセージ）を回し、結果レポートを返す。
    """
    history = []
    attempt = 1
    while attempt <= max_attempts:
        err = apply_fn(attempt)
        if err is None:
            return {"ok": True, "attempts": attempt, "history": history}
        failure = PatchFailure(kind=classify_failure(err), message=err, attempt=attempt)
        action = decide(failure)
        history.append({"attempt": attempt, "kind": failure.kind.value, "action": action.value})
        if action is Action.STOP:
            return {"ok": False, "attempts": attempt, "stopped": True, "history": history}
        attempt += 1
    return {"ok": False, "attempts": max_attempts, "stopped": True, "history": history}


# ---------------------------------------------------------------------------
# 自己テスト
# ---------------------------------------------------------------------------

def _check(cond: bool, label: str) -> None:
    if not cond:
        print(f"FAIL: {label}")
        sys.exit(1)


def test_classify() -> None:
    _check(classify_failure("error: patch does not apply") is ErrorKind.CONFLICT,
           "conflict classification")
    _check(classify_failure("SyntaxError: invalid syntax (line 3)") is ErrorKind.SYNTAX_ERROR,
           "syntax classification")
    _check(classify_failure("ast parse failure in target file") is ErrorKind.AST_PARSE_FAILURE,
           "ast classification")
    _check(classify_failure("empty diff provided") is ErrorKind.EMPTY_DIFF,
           "empty diff classification")
    _check(classify_failure("diff too large: 5.2MB") is ErrorKind.TOO_LARGE,
           "too large classification")
    _check(classify_failure("write timed out") is ErrorKind.TRANSIENT_IO,
           "transient classification")
    _check(classify_failure("something weird happened") is ErrorKind.UNKNOWN,
           "unknown fallback")


def test_decide() -> None:
    # 構文エラー・AST 失敗・空差分・過大差分は即停止
    for kind in (ErrorKind.SYNTAX_ERROR, ErrorKind.AST_PARSE_FAILURE,
                 ErrorKind.EMPTY_DIFF, ErrorKind.TOO_LARGE):
        _check(decide(PatchFailure(kind=kind)) is Action.STOP,
               f"stop on {kind.value}")
    # 一時的失敗は再試行
    _check(decide(PatchFailure(kind=ErrorKind.TRANSIENT_IO)) is Action.RETRY,
           "retry on transient")
    # コンFLICT は正規化リトライ
    _check(decide(PatchFailure(kind=ErrorKind.CONFLICT)) is Action.RETRY_NORMALIZED,
           "normalized retry on conflict")
    _check(decide(PatchFailure(kind=ErrorKind.CONFLICT, attempt=2)) is Action.STOP,
           "no double normalized retry")
    # UNKNOWN は 1 回だけリトライ
    _check(decide(PatchFailure(kind=ErrorKind.UNKNOWN)) is Action.RETRY,
           "single retry on unknown")
    _check(decide(PatchFailure(kind=ErrorKind.UNKNOWN, attempt=2)) is Action.STOP,
           "stop after unknown retry")
    # 上限到達で常に停止
    _check(decide(PatchFailure(kind=ErrorKind.TRANSIENT_IO, attempt=MAX_RETRY + 1)) is Action.STOP,
           "stop when attempt exceeds max")


def test_loop() -> None:
    # 3 回目の試行で成功するシナリオ
    calls = {"n": 0}

    def flaky(attempt: int) -> Optional[str]:
        calls["n"] = attempt
        if attempt < 3:
            return "Resource temporarily unavailable"
        return None

    res = run_patch_loop(flaky)
    _check(res["ok"] and res["attempts"] == 3, "loop retries transient then succeeds")

    # 構文エラーは 1 回目で停止
    res2 = run_patch_loop(lambda attempt: "SyntaxError: invalid syntax")
    _check(not res2["ok"] and res2.get("stopped") and res2["attempts"] == 1,
           "loop stops immediately on syntax error")

    # 分類不能は 1 回リトライ後に停止（計 2 回試行）
    res3 = run_patch_loop(lambda attempt: "mysterious failure")
    _check(not res3["ok"] and res3["attempts"] == 2,
           "loop retries unknown once then stops")


def main() -> int:
    test_classify()
    test_decide()
    test_loop()
    print("patch_retry_logic_test: all tests passed OK")
    return 0


if __name__ == "__main__":
    sys.exit(main())
