# 差分ファイルの構文妥当性検証スクリプト: self/docs/self_patch_20270117.diff を読み、パッチ後のコードが ast で構文正しいか検証する
import ast
import re
import sys
from pathlib import Path

DIFF_PATH = Path("self/docs/self_patch_20270117.diff")


def extract_new_code(diff_text: str, original_path_hint: str) -> str:
    """
    unified diff から、+ 行（追加行）と context 行を組み合わせて
    パッチ適用後のファイル全体を再構成する。
    単純化のため: 各 @@ hunk ごとに context 行と + 行を順に組み立て、
    最初の hunk だけを使って対象ファイル全文を再構成する。
    """
    lines = diff_text.splitlines()
    in_minus = False
    new_lines: list[str] = []
    for line in lines:
        if line.startswith("+++") or line.startswith("---") or line.startswith("@@"):
            if line.startswith("@@"):
                in_minus = False
            continue
        if line.startswith("-"):
            in_minus = True
            continue
        if in_minus and line.startswith(" "):
            # context line after minus: keep it
            in_minus = False
            new_lines.append(line[1:])
        elif line.startswith("+"):
            in_minus = False
            new_lines.append(line[1:])
        elif line.startswith(" "):
            new_lines.append(line[1:])
        elif line.startswith("---"):
            continue
    return "\n".join(new_lines) + "\n"


def main() -> None:
    if not DIFF_PATH.exists():
        print(f"ERROR: diff not found: {DIFF_PATH}")
        sys.exit(1)

    diff_text = DIFF_PATH.read_text()
    new_code = extract_new_code(diff_text, DIFF_PATH.name)

    try:
        ast.parse(new_code)
        print("valid")
        sys.exit(0)
    except SyntaxError as e:
        print(f"invalid: SyntaxError at line {e.lineno}: {e.msg}")
        print(new_code)
        sys.exit(1)


if __name__ == "__main__":
    main()
