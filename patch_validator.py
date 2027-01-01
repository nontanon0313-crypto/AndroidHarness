# 差分パッチの整合性チェック器: 統一 diff を対象 Python ファイルへ適用し、py_compile で構文検証する。
"""patch_validator.py — 差分生成エンジン向けの簡易パッチ検証ツール。

统一 diff（unified diff / git diff 形式）を読み込み、対象の Python ファイルに
文脈行を検証しながら適用する。適用後に ``python3 -m py_compile`` 相当のチェック
（compile()）を実行し、パッチが構文的に正しいかを報告する。

使い方:
    python3 patch_validator.py PATCH.diff            # diff 内のターゲットを自動解決
    python3 patch_validator.py PATCH.diff --target src/foo.py
    python3 patch_validator.py --diff-text "..." --target foo.py

終了コード: 0 = 検証成功（patch 適用 + py_compile 成功）、1 = 失敗、2 = 使い方の誤り。
"""
from __future__ import annotations

import argparse
import os
import re
import sys
import tempfile

HUNK_RE = re.compile(r"^@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@")
DIFF_GIT_RE = re.compile(r"^diff --git a/(.+?) b/(.+)$")


# ---------- diff パース ----------

class PatchError(Exception):
    """パッチの構文・適用に関するエラー。"""


class Hunk:
    def __init__(self, old_start: int, old_lines: list[str], new_lines: list[str]):
        self.old_start = old_start  # 1-based
        self.old_lines = old_lines  # ' ', '-', の行
        self.new_lines = new_lines  # ' ', '+', の行


class FilePatch:
    def __init__(self, old_path: str | None, new_path: str | None):
        self.old_path = old_path
        self.new_path = new_path
        self.hunks: list[Hunk] = []


def parse_diff(text: str) -> list[FilePatch]:
    """統一 diff 文本をパースして FilePatch リストを返す。"""
    lines = text.splitlines()
    patches: list[FilePatch] = []
    i = 0
    cur: FilePatch | None = None
    while i < len(lines):
        line = lines[i]
        m = DIFF_GIT_RE.match(line)
        if m:
            cur = FilePatch(m.group(1), m.group(2))
            patches.append(cur)
            i += 1
            continue
        if line.startswith("--- "):
            old = line[4:].strip()
            if old.startswith("a/"):
                old = old[2:]
            if old in ("/dev/null", ""):
                old = None
            if cur is None:
                cur = FilePatch(old, None)
                patches.append(cur)
            else:
                cur.old_path = old
            i += 1
            continue
        if line.startswith("+++ "):
            new = line[4:].strip()
            if new.startswith("b/"):
                new = new[2:]
            if new in ("/dev/null", ""):
                new = None
            if cur is None:
                cur = FilePatch(None, new)
                patches.append(cur)
            else:
                cur.new_path = new
            i += 1
            continue
        hm = HUNK_RE.match(line)
        if hm and cur is not None:
            old_start = int(hm.group(1))
            old_count = int(hm.group(2)) if hm.group(2) is not None else 1
            new_count = int(hm.group(4)) if hm.group(4) is not None else 1
            i += 1
            old_lines: list[str] = []
            new_lines: list[str] = []
            old_seen = new_seen = 0
            while i < len(lines) and (old_seen < old_count or new_seen < new_count):
                body = lines[i]
                if body.startswith(" "):
                    old_lines.append(body[1:])
                    new_lines.append(body[1:])
                    old_seen += 1
                    new_seen += 1
                elif body.startswith("-"):
                    old_lines.append(body[1:])
                    old_seen += 1
                elif body.startswith("+"):
                    new_lines.append(body[1:])
                    new_seen += 1
                elif body == "":
                    # diff 内で空のコンテキスト行（先頭空白が落ちている場合）
                    old_lines.append("")
                    new_lines.append("")
                    old_seen += 1
                    new_seen += 1
                else:
                    break
                i += 1
            if old_seen != old_count or new_seen != new_count:
                raise PatchError(
                    f"hunk @{old_start}: 行数がヘッダーと一致しません "
                    f"(old {old_seen}/{old_count}, new {new_seen}/{new_count})"
                )
            cur.hunks.append(Hunk(old_start, old_lines, new_lines))
            continue
        if line.startswith("diff ") and cur is not None and not cur.hunks:
            # diff 宣言のみで本文なし（空差分）
            i += 1
            continue
        i += 1
    if not patches:
        raise PatchError("diff 内にファイル変更が見つかりません")
    return patches


# ---------- パッチ適用 ----------

def apply_patch_to_source(source_lines: list[str], patch: FilePatch) -> list[str]:
    """単一 FilePatch を元ソースへ適用した結果の行リストを返す。失敗時 PatchError。"""
    out: list[str] = []
    pos = 0  # 0-based 現在の読み取り位置
    for h in patch.hunks:
        start = h.old_start - 1
        if start < 0:
            # 新規ファイル（@@ -0,0 +1,N @@）: 先頭に挿入
            if pos > 0 or out:
                raise PatchError("新規ファイル想定のに挿入位置が不正です")
            start = 0
        if start < pos:
            # hunk が前の hunk の適用範囲と重なる、または位置が逆行
            raise PatchError(
                f"hunk 位置が不正です (old_start={h.old_start}, 現在位置={pos + 1})"
            )
        out.extend(source_lines[pos:start])
        # 文脈検証つきで old_lines を消費
        idx = start
        for expected in h.old_lines:
            if idx >= len(source_lines):
                raise PatchError(
                    f"hunk @{h.old_start}: ソースが終端に達しました "
                    f"(期待行 '{expected}' がありません)"
                )
            actual = source_lines[idx]
            if actual.rstrip("\n").rstrip() != expected.rstrip() and actual != expected:
                raise PatchError(
                    f"hunk @{h.old_start}: 文脈不一致 "
                    f"{idx + 1} 行目: 期待 {expected!r} 実際 {actual!r}"
                )
            idx += 1
        out.extend(h.new_lines)
        pos = idx
    out.extend(source_lines[pos:])
    return out


# ---------- py_compile 検証 ----------

def py_compile_check(path: str, scratch_dir: str) -> tuple[bool, str]:
    """path の Python ソースを py_compile で検証し (ok, message) を返す。"""
    import py_compile

    cfile = os.path.join(scratch_dir, os.path.basename(path) + "c")
    try:
        py_compile.compile(path, cfile=cfile, doraise=True)
        return True, "py_compile OK"
    except py_compile.PyCompileError as e:
        return False, str(e).strip()


# ---------- ターゲット解決 ----------

def resolve_target(patches: list[FilePatch], explicit: str | None,
                   root: str) -> tuple[str, str]:
    """(target_path, read_path) を返す。read_path は実際に読むパス。

    explicit が指定されればそれを使う。さもなければ diff の new_path/old_path を
    root 基準で探す。新規ファイル作成（old_path=None）なら root 内に作成する。
    """
    if explicit:
        if os.path.exists(explicit):
            return explicit, explicit
        raise PatchError(f"ターゲットファイルが見つかりません: {explicit}")

    p = patches[0]
    cand = p.new_path or p.old_path
    if cand is None:
        raise PatchError("diff からターゲットファイルを解決できません。--target を指定してください")
    for base in (root, os.getcwd()):
        full = os.path.join(base, cand)
        if os.path.exists(full):
            return full, full
    # 存在しない（新規作成）場合: root 直下に作成する
    return os.path.join(root, cand), None


# ---------- メイン検証処理 ----------

def validate(diff_text: str, target: str | None, root: str,
             scratch_dir: str | None = None) -> tuple[bool, list[str]]:
    """パッチ検証のエントリポイント。(ok, messages) を返す。"""
    msgs: list[str] = []
    try:
        patches = parse_diff(diff_text)
    except PatchError as e:
        return False, [f"diff パース失敗: {e}"]

    # 対象は単一 Python ファイルの想定
    if len(patches) > 1:
        msgs.append(f"注意: diff 内に {len(patches)} 個の変更あり。最初のもののみ検証します")
    p = patches[0]
    name = p.new_path or p.old_path or "?"
    if not name.endswith(".py"):
        msgs.append(f"注意: ターゲット {name} は .py ではありません（py_compile はスキップしません）")

    try:
        read_path, _ = resolve_target(patches, target, root)
    except PatchError as e:
        return False, [str(e)]

    if os.path.exists(read_path):
        with open(read_path, "r", encoding="utf-8") as f:
            source = f.read()
    else:
        source = ""  # 新規ファイル

    try:
        patched = apply_patch_to_source(source.splitlines(), p)
    except PatchError as e:
        return False, [f"パッチ適用失敗: {e}"]

    if scratch_dir is None:
        scratch_dir = os.path.join(os.path.abspath(".harness-scratch"))
    os.makedirs(scratch_dir, exist_ok=True)
    tmpdir = tempfile.mkdtemp(prefix="pv_", dir=scratch_dir)
    tmp_path = os.path.join(tmpdir, os.path.basename(read_path) or "patched.py")
    with open(tmp_path, "w", encoding="utf-8") as f:
        f.write("\n".join(patched) + ("\n" if patched else ""))

    ok, msg = py_compile_check(tmp_path, tmpdir)
    msgs.append(f"patch 適用: OK ({len(p.hunks)} hunk)")
    msgs.append(msg)
    return ok, msgs


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(
        prog="patch_validator.py",
        description="統一 diff を対象 Python ファイルへ適用し、py_compile で構文検証する。",
    )
    ap.add_argument("patch", nargs="?", help="検証する差分ファイルのパス")
    ap.add_argument("--target", "-t", help="ターゲット Python ファイル（省略時は diff から解決）")
    ap.add_argument("--diff-text", help="ファイルの代わりに diff 文本を直接指定")
    ap.add_argument("--root", default=".", help="ターゲット解決の基準ディレクトリ（デフォルト: カレント）")
    args = ap.parse_args(argv)

    if args.diff_text:
        diff_text = args.diff_text
    elif args.patch:
        if not os.path.exists(args.patch):
            print(f"エラー: 差分ファイルが見つかりません: {args.patch}", file=sys.stderr)
            return 2
        with open(args.patch, "r", encoding="utf-8") as f:
            diff_text = f.read()
    else:
        ap.error("patch ファイルまたは --diff-text のどちらかを指定してください")

    ok, msgs = validate(diff_text, args.target, args.root)
    for m in msgs:
        print(("  " if ok else "  [NG] ") + m)
    if ok:
        print("OK: パッチは構文的に正しいです（py_compile 成功）")
        return 0
    print("FAIL: パッチ検証に失敗しました")
    return 1


if __name__ == "__main__":
    sys.exit(main())
