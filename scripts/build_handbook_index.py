# 手順書置き場（self/docs/autonomy/）の各ファイルの役割を 1 行ずつ並べた索引 HANDBOOK_INDEX.md を自動生成するスクリプト
"""build_handbook_index: 手順書の索引を自動で作り直す道具。

手順書置き場 self/docs/autonomy/ 直下の .md ファイルを読み込み、
各ファイルの役割を 1 行で抜き出す。役割の抜き出し順位は
  1. 先頭の HTMLコメントの「役割:」
  2. 冒頭 12 行以内の「役割:」行
  3. 最初の行が見出しでなければ、その散文の導入文
  4. 最初の見出し（# で始まる行）
  5. 最初の空欄でない行
の順。出力先（self/docs/autonomy/HANDBOOK_INDEX.md）と並び順
（ファイル名のコードポイント順＝sorted）を固定し、生成時刻などを
載せないため、同じ入力なら常に同じ結果になる。索引自身は対象外。
"""

from __future__ import annotations

import sys
from pathlib import Path

# リポジトリのルート（このスクリプトの 2 つ上のディレクトリ）。
# カレントディレクトリに依存せず同じ場所を向くようにする。
ROOT = Path(__file__).resolve().parents[1]

# 手順書置き場と索引の出力先（固定）。
HANDBOOK_DIR = ROOT / "self" / "docs" / "autonomy"
INDEX_PATH = HANDBOOK_DIR / "HANDBOOK_INDEX.md"

# 出力の合図（完了条件の判定に使う文字列を含む）。
SIGNAL = "HANDBOOK_INDEX"

# 役割 1 行の最大文字数（長い行は切り詰めて索引を読みやすくする）。
MAX_ROLE_CHARS = 200

# 「役割:」を探す範囲（ファイル冒頭の行数）。
ROLE_SCAN_LINES = 12


def read_lines(path: Path) -> list[str]:
    """ファイルを行のリストで読む。読めなければ空リスト。"""
    try:
        return path.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError:
        return []


def clean(text: str) -> str:
    """前後の空白を落とし、表のセルを壊さないように改行と | を整える。"""
    text = text.strip()
    text = text.replace("|", "/").replace("\t", " ")
    if len(text) > MAX_ROLE_CHARS:
        text = text[:MAX_ROLE_CHARS - 1] + "…"
    return text


def html_comment_role(lines: list[str]) -> str:
    """先頭の空欄でない行が「<!-- 役割: ... -->」ならその中身を返す。"""
    for ln in lines:
        if not ln.strip():
            continue
        ln = ln.strip()
        if ln.startswith("<!--") and "役割:" in ln:
            body = ln
            body = body.replace("<!--", "").replace("-->", "")
            _, _, rest = body.partition("役割:")
            return rest.strip()
        break  # 先頭の行がコメントでなければ諦める
    return ""


def role_line(lines: list[str]) -> str:
    """冒頭 ROLE_SCAN_LINES 行以内の「役割:」行の中身を返す。"""
    for ln in lines[:ROLE_SCAN_LINES]:
        s = ln.strip()
        for prefix in ("役割:", "**役割**:", "役割："):
            if prefix in s:
                _, _, rest = s.partition(prefix)
                return rest.strip()
    return ""


def first_heading(lines: list[str]) -> str:
    """最初の Markdown 見出し（# から始まる行）の見出し文字を返す。"""
    for ln in lines:
        s = ln.strip()
        if s.startswith("#"):
            return s.lstrip("#").strip()
    return ""


def intro_line(lines: list[str]) -> str:
    """最初の空欄でない行が見出しでなければその行を返す（散文の導入文）。

    見出しで始まるファイルは空文字を返し、呼び出し側で見側に回る。
    """
    for ln in lines:
        s = ln.strip()
        if not s:
            continue
        return "" if s.startswith("#") else s
    return ""


def first_content_line(lines: list[str]) -> str:
    """最初の空欄でない行を返す（最後の手がかり）。"""
    for ln in lines:
        if ln.strip():
            return ln.strip()
    return ""


def extract_role(path: Path) -> str:
    """ファイル 1 つの役割を 1 行で抜き出す。空にはしない。"""
    lines = read_lines(path)
    for candidate in (
        html_comment_role(lines),
        role_line(lines),
        intro_line(lines),
        first_heading(lines),
        first_content_line(lines),
    ):
        text = clean(candidate)
        if text:
            return text
    return "（説明なし）"


def collect_entries() -> list[tuple[str, str]]:
    """手順書置き場直下の .md を名前の順に集め、(ファイル名, 役割) の列表を返す。

    索引自身（HANDBOOK_INDEX.md）は自己参照を避けるため対象外。
    """
    if not HANDBOOK_DIR.is_dir():
        return []
    entries: list[tuple[str, str]] = []
    for path in sorted(HANDBOOK_DIR.glob("*.md")):
        if path.name == INDEX_PATH.name:
            continue
        entries.append((path.name, extract_role(path)))
    return entries


def render_index(entries: list[tuple[str, str]]) -> str:
    """索引ファイルの中身 assembled。決定論的に（同じ入力で同じ文字列）。"""
    rows = [
        "# 手順書の索引（HANDBOOK_INDEX）",
        "",
        "<!-- このファイルは scripts/build_handbook_index.py が自動生成する。",
        "     手では直さず、内容を変えたいときは手順書かスクリプトを直して",
        "     python3 scripts/build_handbook_index.py を実行し直す。 -->",
        "",
        f"手順書置き場: self/docs/autonomy/（直下の .md のみ。索引自身は対象外）",
        f"並び順: ファイル名順（固定）。ファイル数: {len(entries)}",
        "",
        "| ファイル | 役割 |",
        "| --- | --- |",
    ]
    for name, role in entries:
        rows.append(f"| {name} | {role} |")
    return "\n".join(rows) + "\n"


def main() -> int:
    """索引を作り、出力先へ書き、合図を出して終わる。"""
    if not HANDBOOK_DIR.is_dir():
        print(f"{SIGNAL}: 手順書置き場がありません: {HANDBOOK_DIR}", file=sys.stderr)
        return 1
    entries = collect_entries()
    INDEX_PATH.parent.mkdir(parents=True, exist_ok=True)
    INDEX_PATH.write_text(render_index(entries), encoding="utf-8")
    print(
        f"{SIGNAL}: 索引を作り直しました files={len(entries)} "
        f"out={INDEX_PATH.relative_to(ROOT)}"
    )
    print(f"HANDBOOK_INDEX.md を更新: {INDEX_PATH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
