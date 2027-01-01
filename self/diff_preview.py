# 役割: 差分プレビュー出力関数と差分適用プレビュー機能をまとめたモジュール（読み取り専用）。
"""差分プレビュー: unified diff の解析・統計・適用可否チェック・表示を 1 ファイルにまとめる。

このモジュールは何もファイルを変更しない（読み取り専用のプレビュー専用）。
実際の修正適用は別途、検証済みのフローで行うこと。

主な関数:
- parse_hunks(diff_text): unified diff を hunk ごとに分解する
- check_hunk_applies(source_lines, hunk): 文脈行が元ファイルに一致するか判定
- preview(diff_text, source_lines=None): 統計つきテキストプレビューを返す
- format_diff_preview(path, diff_text): 「修正前/修正後」ブロックつきプレビュー
- print_diff_preview(path, diff_text): format_diff_preview の stdout 版
- diff_two_files(old_path, new_path): 2 ファイルの差分パッチを生成
"""
from __future__ import annotations

import difflib
import os
import re

__all__ = [
    "DEMO_DIFF",
    "parse_hunks",
    "check_hunk_applies",
    "preview",
    "format_diff_preview",
    "print_diff_preview",
    "diff_two_files",
]

_HUNK_HEADER = re.compile(r"^@@ -(\d+)(?:,\d+)? \+(\d+)(?:,\d+)? @@")

# デモ用の差分（parse_hunks / preview の動作確認に使う）
DEMO_DIFF = """--- a/example.py
+++ b/example.py
@@ -1,6 +1,7 @@
 def add(a, b):
-    return a - b
+    return a + b


 def main():
-    print(add(1, 2))
+    print(add(1, 2))  # fixed sign
"""


def parse_hunks(diff_text: str) -> list[dict]:
    """unified diff 文字列を hunk リストに分解する。

    各 hunk: {"header": str, "old_start": int, "new_start": int, "body": [str]}
    diff 相当の行がない場合は空リストを返す。
    """
    if not isinstance(diff_text, str):
        raise TypeError("diff_text は文字列である必要があります")
    hunks: list[dict] = []
    current: dict | None = None
    for line in diff_text.splitlines():
        m = _HUNK_HEADER.match(line)
        if m:
            current = {
                "header": line,
                "old_start": int(m.group(1)),
                "new_start": int(m.group(2)),
                "body": [],
            }
            hunks.append(current)
        elif line.startswith("--- ") or line.startswith("+++ "):
            continue
        elif current is not None:
            current["body"].append(line)
    return hunks


def _hunk_old_lines(hunk: dict) -> list[str]:
    """hunk の削除行＋文脈行（old 側の並び）。"""
    out = []
    for ln in hunk["body"]:
        if ln.startswith("+"):
            continue
        out.append(ln[1:] if ln.startswith(("-", " ")) else ln)
    return out


def _hunk_new_lines(hunk: dict) -> list[str]:
    """hunk の追加行＋文脈行（new 側の並び）。"""
    out = []
    for ln in hunk["body"]:
        if ln.startswith("-"):
            continue
        out.append(ln[1:] if ln.startswith(("+", " ")) else ln)
    return out


def count_changes(hunks: list[dict]) -> tuple[int, int]:
    """hunk 群の（追加行数, 削除行数）を数える。"""
    adds = sum(1 for h in hunks for ln in h["body"] if ln.startswith("+"))
    dels = sum(1 for h in hunks for ln in h["body"] if ln.startswith("-"))
    return adds, dels


def check_hunk_applies(source_lines: list[str], hunk: dict) -> bool:
    """hunk の old 側（削除＋文脈）が元ファイルの該当箇所に一致するか。

    削除行を含まない hunk（純粋な追加）は常に適用可能とみなす。
    """
    old_seq = _hunk_old_lines(hunk)
    if not old_seq:
        return True
    start = hunk["old_start"] - 1
    if start < 0 or start + len(old_seq) > len(source_lines):
        return False
    return all(source_lines[start + i] == old_seq[i] for i in range(len(old_seq)))


def preview(diff_text: str, source_lines: list[str] | None = None) -> str:
    """差分の統計・hunk 一覧・適用可否をテキストで返す（読み取り専用）。"""
    hunks = parse_hunks(diff_text)
    if not hunks:
        return "差分プレビュー: diff が検出されませんでした（hunk=0, +0, -0）\n"
    adds, dels = count_changes(hunks)
    lines = [
        "差分プレビュー（読み取り専用・この操作ではファイルを変更しません）",
        f"統計: hunk={len(hunks)} +{adds} -{dels}",
    ]
    for i, h in enumerate(hunks, 1):
        lines.append(
            f"hunk {i}: 旧 {h['old_start']} 行目付近 -> 新 {h['new_start']} 行目付近"
        )
    if source_lines is not None:
        if all(check_hunk_applies(source_lines, h) for h in hunks):
            lines.append("判定: 適用可能（文脈行がすべて一致）")
        else:
            lines.append("警告: 文脈不一致に注意（適用できない hunk があります）")
    lines.append("注意: これはプレビューです。実際の修正は別途適用してください。")
    return "\n".join(lines) + "\n"


def format_diff_preview(path: str, diff_text: str) -> str:
    """「差分プレビュー: <path>」見出しと修正前/修正後ブロックを作る。"""
    if not isinstance(diff_text, str):
        raise TypeError("diff_text は文字列である必要があります")
    out = [f"差分プレビュー: {path}"]
    if diff_text.strip() == "":
        out.append("差分は空です（プレビュー終了）")
        return "\n".join(out) + "\n"
    hunks = parse_hunks(diff_text)
    if not hunks:
        out.append("警告: diff として解釈できる hunk が見つかりません。プレビュー終了。")
        return "\n".join(out) + "\n"
    adds, dels = count_changes(hunks)
    out.append(f"統計: +{adds} / -{dels} 、{len(hunks)} 個の hunk")
    old_block: list[str] = []
    new_block: list[str] = []
    for h in hunks:
        old_block.extend(_hunk_old_lines(h))
        new_block.extend(_hunk_new_lines(h))
    out.append("【修正前（Old）】")
    out.extend(old_block)
    out.append("【修正後（New）】")
    out.extend(new_block)
    return "\n".join(out) + "\n"


def print_diff_preview(path: str, diff_text: str) -> None:
    """format_diff_preview の結果を標準出力へ表示する。"""
    print(format_diff_preview(path, diff_text), end="")


def diff_two_files(old_path: str, new_path: str) -> str:
    """2 つのファイルの unified diff パッチを生成する（a/ b/ 接頭辞つき）。"""
    with open(old_path, "r", encoding="utf-8") as f:
        old_lines = f.read().splitlines()
    with open(new_path, "r", encoding="utf-8") as f:
        new_lines = f.read().splitlines()
    patch = difflib.unified_diff(
        old_lines,
        new_lines,
        fromfile=f"a/{os.path.basename(old_path)}",
        tofile=f"b/{os.path.basename(new_path)}",
    )
    return "\n".join(patch) + "\n" if patch else ""


if __name__ == "__main__":
    # 動作デモ: 統計・プレビュー表示（ファイルには一切書き込まない）
    demo_source = DEMO_DIFF  # 差分そのものをデモ出力に使う
    print("== preview() デモ ==")
    print(preview(DEMO_DIFF))
    print("== format_diff_preview() デモ ==")
    print_diff_preview("example.py", DEMO_DIFF)
