# hint_scanner.py: 型ヒント候補ファイルのスキャナ。存在する・中身が空でない・ヒント不足の .py のみ候補として返す
"""型ヒント候補ファイルのスキャナ。

scan_candidates(paths) は、与えたパスのうち
- ファイルが存在し、
- 中身が空（空白のみ）でもなく、
- Python として解析でき、
- 既に型ヒントが十分にある（不足が 0 の）文件でもなく、
- 関数を 1 つ以上持つ
ものだけを候補リストとして返す。

これにより、存在確認だけで無駄な差分提案対象にしていたファイルを
除外し、提案する対象を絞る。
"""
from __future__ import annotations

import ast
import os

# 候補から外す条件の理由码
REASON_NOT_A_FILE = "not-a-file"
REASON_EMPTY = "empty"
REASON_SYNTAX_ERROR = "syntax-error"
REASON_NO_FUNCTIONS = "no-functions"
REASON_ALREADY_ANNOTATED = "already-annotated"


def read_text(path: str) -> str | None:
    """ファイルを読み込む。存在しない/読み取り不能なら None。"""
    try:
        with open(path, "r", encoding="utf-8", errors="replace") as f:
            return f.read()
    except OSError:
        return None


def is_effectively_empty(text: str) -> bool:
    """中身が空、または空白・改行のみかを判定する。"""
    return not text.strip()


def count_hint_gaps(text: str) -> int | None:
    """型ヒントの不足数を数える。解析不能なら None。

    不足 1 件 = 注釈の無い引数 1 個、または注釈の無い戻り値 1 個。
    self / cls は対象外。
    """
    try:
        tree = ast.parse(text)
    except SyntaxError:
        return None
    gaps = 0
    for node in ast.walk(tree):
        if not isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            continue
        args = node.args
        all_args = (
            list(args.args)
            + list(args.posonlyargs)
            + list(args.kwonlyargs)
        )
        for a in all_args:
            if a.arg in ("self", "cls"):
                continue
            if a.annotation is None:
                gaps += 1
        if args.vararg is not None and args.vararg.annotation is None:
            gaps += 1
        if args.kwarg is not None and args.kwarg.annotation is None:
            gaps += 1
        if node.returns is None:
            gaps += 1
    return gaps


def count_functions(text: str) -> int:
    """関数定義の数（解析不能なら 0）。"""
    try:
        tree = ast.parse(text)
    except SyntaxError:
        return 0
    return sum(
        1
        for node in ast.walk(tree)
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef))
    )


def check_candidate(path: str) -> tuple[bool, str]:
    """1 ファイルが候補になるかを確認する。(候補か, 却下理由码)"""
    if not os.path.isfile(path):
        return False, REASON_NOT_A_FILE
    text = read_text(path)
    if text is None:
        return False, REASON_NOT_A_FILE
    if is_effectively_empty(text):
        return False, REASON_EMPTY
    gaps = count_hint_gaps(text)
    if gaps is None:
        return False, REASON_SYNTAX_ERROR
    if count_functions(text) == 0:
        return False, REASON_NO_FUNCTIONS
    if gaps <= 0:
        # 関数はあるが、引数も戻り値もすべて注釈済み → ヒント不足なし
        return False, REASON_ALREADY_ANNOTATED
    return True, "ok"


def scan_candidates(paths) -> list:
    """候補ファイルパスのリストだけを返す（却下理由は scan_with_reasons 参照）。"""
    return [p for p, reason in scan_with_reasons(paths) if reason == "ok"]


def scan_with_reasons(paths) -> list:
    """(パス, 理由码) のリスト。候補は ok、それ以外は却下理由。"""
    results = []
    for path in paths:
        ok, reason = check_candidate(path)
        results.append((path, reason if not ok else "ok"))
    return results


def main() -> int:
    import sys

    paths = sys.argv[1:] or ["hint_scanner.py"]
    results = scan_with_reasons(paths)
    accepted = [p for p, r in results if r == "ok"]
    for path, reason in results:
        mark = "CANDIDATE" if reason == "ok" else "skip:%s" % reason
        print("%-10s %s" % (mark, path))
    print("candidates: %d / %d" % (len(accepted), len(results)))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
