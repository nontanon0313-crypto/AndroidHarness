# file_selector_base.py — self/ 配下の Python ファイルから「パターン合致ファイル」を抽出する選定ロジックの基礎部分。

"""修正候補ファイル選定ロジックの基底モジュール。

役割:
  self/ 配下の .py ファイルを走査し、指定パターン（docstring 欠落・型ヒント不足など）
  に合致するファイルを抽出して一覧化する。後続の差分生成・自己修正タスクが
  「候補リスト」を取得する際の共通基盤とする。

使い方:
  python3 file_selector_base.py                 # デフォルト: self/ を全パターンで走査
  python3 file_selector_base.py <root>          # 任意のルートを走査
  python3 file_selector_base.py --pattern no_docstring
  python3 file_selector_base.py --pattern missing_type_hints,no_docstring --limit 20
  python3 file_selector_base.py --self-check    # 内蔵テストのみ実行

出力:
  合致ファイルごとに "MATCH <root-relative-path>  [reasons...]" を行出力し、
  末尾にサマリと "OK" を含む完了行を出力する。常時 exit 0（走査不能でも OK）。
"""

from __future__ import annotations

import argparse
import ast
import json
import os
import sys
from dataclasses import dataclass, field
from typing import Iterator, List, Optional

# ---------------------------------------------------------------------------
# 定数
# ---------------------------------------------------------------------------

DEFAULT_ROOT = "self"

# 走査から除外するディレクトリ名（任意の深さでマッチ）
SKIP_DIRS = {
    ".git",
    "__pycache__",
    ".harness-scratch",
    ".harness-probe",
    ".sandbox-work",
    "node_modules",
    ".venv",
}

# 使用可能なパターン名とその説明
PATTERNS = {
    "no_docstring": "モジュール-level の docstring が無いファイル",
    "missing_type_hints": "引数または戻り値の型ヒントが 1 つ以上欠落した関数を持つファイル",
    "missing_return_hints": "戻り値アノテーションを欠落した関数を持つファイル",
    "missing_arg_hints": "引数アノテーションを欠落した関数を持つファイル",
    "no_functions": "def を 1 つも持たないファイル",
}

ALL_PATTERN_NAMES = tuple(PATTERNS.keys())


# ---------------------------------------------------------------------------
# ファイル走査
# ---------------------------------------------------------------------------

def iter_py_files(root: str) -> Iterator[str]:
    """root 以下を再帰的に走査し、.py ファイルのパスを返す（除外ディレクトリ除く）。"""
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        for name in sorted(filenames):
            if name.endswith(".py"):
                yield os.path.join(dirpath, name)


def normalize_rel(path: str, root: str) -> str:
    """root からの相対パス表記に正規化する（表示・比較用）。"""
    try:
        return os.path.relpath(path, root)
    except ValueError:
        return path


# ---------------------------------------------------------------------------
# 個々のパターン検査（AST ベース）
# ---------------------------------------------------------------------------

@dataclass
class FileInspection:
    """1 ファイルの検査結果。reasons に合致パターン名が積まれる。"""

    path: str
    rel: str
    reasons: List[str] = field(default_factory=list)
    n_functions: int = 0
    n_missing_arg_hints: int = 0
    n_missing_return_hints: int = 0
    has_module_docstring: bool = False
    error: Optional[str] = None

    @property
    def matched(self) -> bool:
        return bool(self.reasons)


def _hint_missing(func: ast.AST) -> tuple[bool, bool]:
    """(引数ヒント欠落あり, 戻り値ヒント欠落あり) を返す。"""
    args = getattr(func, "args", None)
    missing_arg = False
    if args is not None:
        all_args = list(getattr(args, "posonlyargs", []) or []) + \
            list(args.args or []) + list(args.kwonlyargs or [])
        if args.vararg is not None:
            all_args.append(args.vararg)
        if args.kwarg is not None:
            all_args.append(args.kwarg)
        for a in all_args:
            if a.arg in ("self", "cls"):
                continue
            if a.annotation is None:
                missing_arg = True
                break
    missing_return = getattr(func, "returns", None) is None
    return missing_arg, missing_return


def inspect_file(path: str, root: str, patterns: List[str]) -> FileInspection:
    """1 ファイルをパースし、指定パターンに合致するか検査する。

    パースに失敗した場合は error を立て、reasons は空のまま返す（候補にしない）。
    """
    rel = normalize_rel(path, root)
    insp = FileInspection(path=path, rel=rel)
    try:
        with open(path, "r", encoding="utf-8", errors="replace") as fh:
            source = fh.read()
        tree = ast.parse(source, filename=path)
    except (OSError, SyntaxError, ValueError) as exc:
        insp.error = f"{type(exc).__name__}: {exc}"
        return insp

    insp.has_module_docstring = ast.get_docstring(tree) is not None

    # 関数（def）を再帰収集
    functions: List[ast.AST] = []
    for node in ast.walk(tree):
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            functions.append(node)
    insp.n_functions = len(functions)

    for func in functions:
        miss_arg, miss_ret = _hint_missing(func)
        if miss_arg:
            insp.n_missing_arg_hints += 1
        if miss_ret:
            insp.n_missing_return_hints += 1

    # パターン判定
    if "no_docstring" in patterns and not insp.has_module_docstring:
        insp.reasons.append("no_docstring")
    if "missing_type_hints" in patterns and \
            (insp.n_missing_arg_hints > 0 or insp.n_missing_return_hints > 0):
        insp.reasons.append("missing_type_hints")
    if "missing_return_hints" in patterns and insp.n_missing_return_hints > 0:
        insp.reasons.append("missing_return_hints")
    if "missing_arg_hints" in patterns and insp.n_missing_arg_hints > 0:
        insp.reasons.append("missing_arg_hints")
    if "no_functions" in patterns and insp.n_functions == 0:
        insp.reasons.append("no_functions")

    return insp


# ---------------------------------------------------------------------------
# 選定本体
# ---------------------------------------------------------------------------

def select_files(
    root: str,
    patterns: Optional[List[str]] = None,
    limit: Optional[int] = None,
) -> List[FileInspection]:
    """root 以下の .py ファイルを走査し、パターン合致ファイルの検査結果リストを返す。

    patterns は PATTERNS のキーのみ受け付ける。不明なパターン名は黙って無視する。
    limit は合致ファイル数の上限（None で無制限）。
    """
    patterns = [p for p in (patterns or list(ALL_PATTERN_NAMES)) if p in PATTERNS]
    if not patterns:
        patterns = list(ALL_PATTERN_NAMES)

    results: List[FileInspection] = []
    for path in iter_py_files(root):
        if limit is not None and len(results) >= limit:
            break
        insp = inspect_file(path, root, patterns)
        if insp.matched:
            results.append(insp)
    # 合致理由が多い順、同数ならパス辞書順で安定ソート
    results.sort(key=lambda r: (-len(r.reasons), r.rel))
    return results


# ---------------------------------------------------------------------------
# 内蔵セルフチェック（fixture を作って選定結果を検証する）
# ---------------------------------------------------------------------------

_FIXTURE_CLEAN = '''\
"""Clean module with full hints."""


def add(a: int, b: int) -> int:
    """Return the sum."""
    return a + b
'''

_FIXTURE_DIRTY = '''\
def mul(a, b):
    x = a * b
    return x


class K:
    def go(self):
        pass
'''


def run_self_check() -> bool:
    """fixture 2 本に対し期待どおり選定できるか検証する。成功で True。"""
    scratch = os.path.join(".harness-scratch", "file_selector_fixtures")
    root = os.path.join(scratch, "root")
    os.makedirs(root, exist_ok=True)

    clean = os.path.join(root, "clean.py")
    dirty = os.path.join(root, "dirty.py")
    with open(clean, "w", encoding="utf-8") as fh:
        fh.write(_FIXTURE_CLEAN)
    with open(dirty, "w", encoding="utf-8") as fh:
        fh.write(_FIXTURE_DIRTY)

    # 除外ディレクトリ内のファイルは走査対象外になること
    skip_dir = os.path.join(root, "__pycache__")
    os.makedirs(skip_dir, exist_ok=True)
    with open(os.path.join(skip_dir, "junk.py"), "w", encoding="utf-8") as fh:
        fh.write("no docstring\n")

    # 全ファイルが列挙されること
    all_files = sorted(normalize_rel(p, root) for p in iter_py_files(root))
    assert all_files == ["clean.py", "dirty.py"], f"iter_py_files: {all_files}"

    # dirty のみ合致、clean は合致しないこと
    matched = {r.rel for r in select_files(root)}
    assert matched == {"dirty.py"}, f"select_files default: {matched}"

    # 個別パターン
    only_doc = {r.rel for r in select_files(root, patterns=["no_docstring"])}
    assert only_doc == {"dirty.py"}, f"no_docstring: {only_doc}"
    only_hint = {r.rel for r in select_files(root, patterns=["missing_type_hints"])}
    assert only_hint == {"dirty.py"}, f"missing_type_hints: {only_hint}"
    none_match = {r.rel for r in select_files(root, patterns=["no_functions"])}
    assert none_match == set(), f"no_functions: {none_match}"

    # dirty の内訳: arg 欠落 1 関数 (mul のみ。go の self は除外)/ return 欠落 2 関数
    dirty_row = next(r for r in select_files(root) if r.rel == "dirty.py")
    assert dirty_row.n_missing_arg_hints == 1, dirty_row
    assert dirty_row.n_missing_return_hints == 2, dirty_row
    assert "missing_arg_hints" in dirty_row.reasons

    # limit の honored 確認
    assert len(select_files(root, limit=0)) == 0

    # パース不能ファイルは候補にならないこと
    broken = os.path.join(root, "broken.py")
    with open(broken, "w", encoding="utf-8") as fh:
        fh.write("def (:\n")
    matched2 = {r.rel for r in select_files(root)}
    assert "broken.py" not in matched2, "broken file must be skipped"
    os.remove(broken)

    # 掃除
    import shutil
    shutil.rmtree(scratch, ignore_errors=True)
    return True


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------

def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(
        description="self/ 配下からパターン合致ファイルを選定する基底ロジック")
    parser.add_argument("root", nargs="?", default=DEFAULT_ROOT,
                        help=f"走査ルート（デフォルト: {DEFAULT_ROOT}）")
    parser.add_argument("--pattern", default=None,
                        help="カンマ区切りのパターン名（既定: すべて）")
    parser.add_argument("--limit", type=int, default=None,
                        help="合致ファイル数の上限")
    parser.add_argument("--json", action="store_true",
                        help="結果を JSON で 1 行出力する")
    parser.add_argument("--self-check", action="store_true",
                        help="内蔵 fixture テストのみ実行する")
    args = parser.parse_args(argv)

    if args.self_check:
        ok = run_self_check()
        print("self-check", "OK" if ok else "FAIL")
        return 0 if ok else 1

    patterns: Optional[List[str]] = None
    if args.pattern:
        patterns = [p.strip() for p in args.pattern.split(",") if p.strip()]
        unknown = [p for p in patterns if p not in PATTERNS]
        if unknown:
            print(f"unknown patterns ignored: {', '.join(unknown)}")

    if os.path.isdir(args.root):
        results = select_files(args.root, patterns=patterns, limit=args.limit)
        scanned = sum(1 for _ in iter_py_files(args.root))
    else:
        results = []
        scanned = 0
        print(f"note: root '{args.root}' not found; nothing scanned")

    if args.json:
        payload = [{
            "path": r.rel,
            "reasons": r.reasons,
            "functions": r.n_functions,
            "missing_arg_hints": r.n_missing_arg_hints,
            "missing_return_hints": r.n_missing_return_hints,
        } for r in results]
        print(json.dumps(payload, ensure_ascii=False))
    else:
        for r in results:
            detail = (f"funcs={r.n_functions} "
                      f"miss_arg={r.n_missing_arg_hints} "
                      f"miss_ret={r.n_missing_return_hints} "
                      f"doc={r.has_module_docstring}")
            print(f"MATCH {r.rel}  [{', '.join(r.reasons)}]  ({detail})")
        print(f"scanned={scanned} selected={len(results)}")
        for name in (patterns or list(ALL_PATTERN_NAMES)):
            print(f"  pattern {name}: {PATTERNS[name]}")

    print("OK")
    return 0


if __name__ == "__main__":
    sys.exit(main())
