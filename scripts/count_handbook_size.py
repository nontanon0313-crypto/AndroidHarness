# 手順書（self/docs/autonomy 配下の .md）の行数・文字数を集計して一覧表示するスクリプト
import os
import sys

HANDBOOK_DIR = os.path.join("self", "docs", "autonomy")


def main():
    if not os.path.isdir(HANDBOOK_DIR):
        print(f"Error: {HANDBOOK_DIR} が見つかりません")
        sys.exit(1)

    files = sorted(
        f for f in os.listdir(HANDBOOK_DIR) if f.endswith(".md")
    )

    total_lines = 0
    total_chars = 0

    print(f"手順書分量一覧: {HANDBOOK_DIR}")
    print("-" * 50)
    print(f"{'ファイル名':<40} {'行数':>6} {'文字数':>8}")
    print("-" * 50)

    for name in files:
        path = os.path.join(HANDBOOK_DIR, name)
        try:
            with open(path, "r", encoding="utf-8", errors="replace") as fh:
                text = fh.read()
        except OSError as exc:
            print(f"{name:<40} 読取エラー: {exc}")
            continue
        lines = text.count("\n") + (1 if text and not text.endswith("\n") else 0)
        chars = len(text)
        total_lines += lines
        total_chars += chars
        print(f"{name:<40} {lines:>6} {chars:>8}")

    print("-" * 50)
    print(f"ファイル数: {len(files)}")
    print(f"Total lines: {total_lines}")
    print(f"Total chars: {total_chars}")


if __name__ == "__main__":
    main()
