#!/usr/bin/env python3
"""差分(diff)が対象ファイルに正しく適用できるかを、実ファイルを書き換えずに仮想的に確認する試作スクリプト。"""

import hashlib
import os
import re
import tempfile
import unicodedata


def read_text(path):
    with open(path, "r", encoding="utf-8") as f:
        return f.read()


def write_text(path, text):
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)


def sha256(text):
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def parse_unified_diff(diff_text):
    """Unified diff を (old_path, new_path, hunk_list) に分解する。
    各行の hunk は (start_old, count_old, start_new, count_new, lines) のタプル。
    """
    hunks = []
    old_path = new_path = None
    cur_hunk = None
    header_re = re.compile(r"^diff --git a/(.*) b/(.*)$")
    file_re = re.compile(r"^--- (.+)$")
    plus_re = re.compile(r"^\+\+\+ (.+)$")
    hunk_re = re.compile(r"^@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@")

    for line in diff_text.splitlines():
        if m := header_re.match(line):
            old_path, new_path = m.group(1), m.group(2)
            continue
        if m := file_re.match(line):
            if old_path is None:
                old_path = m.group(1).lstrip("a ") or "/dev/null"
            continue
        if m := plus_re.match(line):
            if new_path is None:
                new_path = m.group(1).lstrip("b ") or "/dev/null"
            continue
        if m := hunk_re.match(line):
            start_old = int(m.group(1))
            count_old = int(m.group(2)) if m.group(2) else 1
            start_new = int(m.group(3))
            count_new = int(m.group(4)) if m.group(4) else 1
            cur_hunk = [start_old, count_old, start_new, count_new, []]
            hunks.append(cur_hunk)
            continue
        if cur_hunk is not None:
            if line.startswith("+") or line.startswith("-") or line.startswith(" "):
                cur_hunk[4].append(line)
            elif line.startswith("\\"):
                pass  # "\ No newline at end of file" は無視
            else:
                raise ValueError(f"期待しない行に到達: {line!r}")
    return old_path, new_path, hunks


def apply_hunks(original_lines, hunks):
    """hunks を original_lines に順次適用して新しい行リストを返す。
    各 hunk は start_old(1-indexed) に位置し、- 行を削除し、+ 行を追加する。
    """
    lines = list(original_lines)
    for hunk in hunks:
        start_old, count_old, _start_new, _count_new, hunk_lines = hunk
        idx = start_old - 1
        # 期待される古い行数と実際の行数を検証
        expect_old = sum(1 for l in hunk_lines if l.startswith("-") or l.startswith(" "))
        actual_slice = lines[idx:idx + count_old]
        if len(actual_slice) < count_old:
            raise ValueError(
                f"hunk 適用失敗: {start_old} 行目から {count_old} 行必要だが"
                f" {len(actual_slice)} 行しか存在しない"
            )
        # 古い行の一致を検証（hunk_lines の -/スペース行が lines の連続スライスと一致するか）
        old_expected = [hl[1:] for hl in hunk_lines if hl.startswith("-") or hl.startswith(" ")]
        if len(old_expected) != count_old:
            raise ValueError(
                f"hunk 適用失敗: 古い行数が一致しない"
                f"（diff 宣言 {count_old} 行、実際 {len(old_expected)} 行）"
            )
        for i, expected in enumerate(old_expected):
            pos = idx + i
            if pos >= len(lines) or lines[pos] != expected:
                raise ValueError(
                    f"hunk 適用失敗: {pos + 1} 行目が一致しない"
                    f"\n  期待: {expected!r}\n  実際: {lines[pos] if pos < len(lines) else '(end)'!r}"
                )
        # 適用: 古いブロックを新セグメントで置き換え
        new_segment = [hl[1:] for hl in hunk_lines if not hl.startswith("-")]
        lines[idx:idx + count_old] = new_segment
    return lines


def simulate_apply_diff(file_path, diff_text):
    """ファイルに diff を仮想的に適用し、成功すると結果ハッシュを返す。"""
    original = read_text(file_path)
    original_lines = original.splitlines()
    _old_path, _new_path, hunks = parse_unified_diff(diff_text)

    # 一時ディレクトリにコピーして実際に適用（実ファイルは壊さない）
    result_lines = apply_hunks(original_lines, hunks)
    result_text = "\n".join(result_lines)
    if original.endswith("\n"):
        result_text += "\n"

    # 一時ファイルに書き出して構文確認（Python の場合）
    if file_path.endswith(".py"):
        import ast
        try:
            ast.parse(result_text)
        except SyntaxError as e:
            raise ValueError(f"適用後 Python 構文エラー: {e}")

    return sha256(result_text)


def main():
    import sys

    if len(sys.argv) < 3:
        print("usage: apply_diff_test.py <file> <diff_file> [--show]")
        sys.exit(1)

    target = sys.argv[1]
    diff_file = sys.argv[2]
    show = "--show" in sys.argv

    diff_text = read_text(diff_file)
    print(f"対象ファイル: {target}")
    print(f"diff ファイル: {diff_file}")

    try:
        result_hash = simulate_apply_diff(target, diff_text)
        print(f"✓ 差分の適用は成功（仮想確認）。結果ハッシュ: {result_hash}")
        if show:
            print("--- 適用後コンテンツ（先頭20行）---")
            original = read_text(target)
            _o, _n, hunks = parse_unified_diff(diff_text)
            lines = apply_hunks(original.splitlines(), hunks)
            for l in lines[:20]:
                print(l)
        sys.exit(0)
    except Exception as e:
        print(f"× 差分の適用が失敗: {e}")
        sys.exit(1)


if __name__ == "__main__":
    main()
