# Handbook consistency checker: verifies required headings in a handbook file before merge.
"""check_handbook_consistency.py

役割: ハンドブックファイルの整合性チェック（必須見出しの存在とタイトル形式を検証）。

Usage:
    python3 check_handbook_consistency.py <handbook_file> [--strict]

Exit codes:
    0 = PASS（必須見出しがすべて存在し、H1 タイトルも正しい）
    1 = FAIL（欠落・タイトル不正）
    2 = usage error
"""

import argparse
import re
import sys

# templates/handbook_template.md に準拠した必須見出し（H2）
REQUIRED_HEADINGS = ["目的", "手順", "関連ドキュメント"]

# H1 タイトルは "# Handbook: <NAME>" 形式が期待される
TITLE_PATTERN = re.compile(r"^#\s+Handbook\s*:\s*\S")

HEADING_PATTERN = re.compile(r"^(#{1,6})\s+(.*?)\s*$")


def extract_headings(text):
    """テキストから (level, title) のリストを返す。"""
    headings = []
    in_code_block = False
    for line in text.splitlines():
        stripped = line.strip()
        if stripped.startswith("```"):
            in_code_block = not in_code_block
            continue
        if in_code_block:
            continue
        m = HEADING_PATTERN.match(line)
        if m:
            level = len(m.group(1))
            title = m.group(2).strip()
            headings.append((level, title))
    return headings


def check_handbook(path, strict=False):
    """ハンドブックを検証し (ok, missing, problems) を返す。"""
    problems = []
    with open(path, "r", encoding="utf-8") as f:
        text = f.read()

    headings = extract_headings(text)

    # H1 タイトルチェック
    h1 = [t for (lv, t) in headings if lv == 1]
    if not h1:
        problems.append("H1 タイトル（# Handbook: <NAME>）がありません")
    elif not TITLE_PATTERN.match("# " + h1[0]):
        problems.append('H1 タイトルが形式 "{...}" ではありません: "# Handbook: %s"' % h1[0])
    elif strict and ("{{" in h1[0] or "}}" in h1[0]):
        problems.append("H1 タイトルに未解決のテンプレート変数が残っています: %s" % h1[0])

    # 必須見出しチェック（level 2、タイトル一致）
    found_h2 = [t for (lv, t) in headings if lv == 2]
    missing = []
    for req in REQUIRED_HEADINGS:
        if not any(t == req or t.startswith(req + " ") for t in found_h2):
            missing.append(req)

    ok = not missing and not problems
    return ok, missing, problems


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="ハンドブックの必須見出し（目的・手順・関連ドキュメント）を検証する"
    )
    parser.add_argument("handbook", help="検証するハンドブックファイルのパス")
    parser.add_argument(
        "--strict",
        action="store_true",
        help="未解決のテンプレート変数（{{...}}）もエラーにする",
    )
    args = parser.parse_args(argv)

    try:
        ok, missing, problems = check_handbook(args.handbook, strict=args.strict)
    except FileNotFoundError:
        print("FAIL: ファイルが見つかりません: %s" % args.handbook)
        return 1
    except OSError as e:
        print("ERROR: ファイルを読み込めません: %s (%s)" % (args.handbook, e))
        return 2

    if ok:
        print("PASS: %s は必須見出しをすべて含んでいます（%s）"
              % (args.handbook, ", ".join("## " + h for h in REQUIRED_HEADINGS)))
        return 0

    print("FAIL: %s" % args.handbook)
    for p in problems:
        print("  - タイトル問題: %s" % p)
    if missing:
        print("  不足している見出し:")
        for h in missing:
            print("    - ## %s" % h)
    return 1


if __name__ == "__main__":
    sys.exit(main())
