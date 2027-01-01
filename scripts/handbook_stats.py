# 手順書（Markdownファイル）の分量を集計し、行数・見出し数・節の空き状況を結果ファイルへ書き出すスクリプト
"""handbook_stats: 手順書の分量集計。各ファイルについて行数・見出し数・節が空か埋まっているかを集計し、
result/handbook_stats_report.txt に書き出し、画面に HANDBOOK_STATS の合図を出す。"""

from __future__ import annotations

import sys
from pathlib import Path

# 集計対象の手順書置き場（既定）。実行時に引数で別のディレクトリを指定できる。
DEFAULT_DIR = Path("self/docs/autonomy")
# 自前の結果ファイル
RESULT_PATH = Path("result/handbook_stats_report.txt")


def count_headings(lines: list[str]) -> int:
    """Markdown の見出し（# で始まる行）の数を数える。"""
    return sum(1 for ln in lines if ln.lstrip().startswith("#"))


def count_sections(lines: list[str]) -> tuple[int, int]:
    """節ごとの空き状況を数える。戻り値は (埋まっている節, 空の節)。"""
    filled = 0
    empty = 0
    in_section = False
    has_content = False
    for ln in lines:
        if ln.lstrip().startswith("#"):
            if in_section:
                filled += 1 if has_content else 0
                empty += 0 if has_content else 1
            in_section = True
            has_content = False
        elif in_section and ln.strip():
            has_content = True
    if in_section:
        filled += 1 if has_content else 0
        empty += 0 if has_content else 1
    return filled, empty


def collect_stats(root: Path) -> list[dict]:
    """root 配下の .md ファイルを順に集計し、辞書のリストを返す。"""
    stats = []
    if not root.is_dir():
        return stats
    for path in sorted(root.glob("*.md")):
        try:
            lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
        except OSError:
            continue
        filled, empty = count_sections(lines)
        stats.append({
            "file": path.name,
            "lines": len(lines),
            "headings": count_headings(lines),
            "filled": filled,
            "empty": empty,
        })
    return stats


def write_report(stats: list[dict], root: Path, out: Path) -> None:
    """集計結果を結果ファイルへ書き出す。"""
    out.parent.mkdir(parents=True, exist_ok=True)
    total_lines = sum(s["lines"] for s in stats)
    total_headings = sum(s["headings"] for s in stats)
    total_filled = sum(s["filled"] for s in stats)
    total_empty = sum(s["empty"] for s in stats)
    rows = [
        "# handbook_stats 集計結果",
        f"対象ディレクトリ: {root}",
        f"ファイル数: {len(stats)}",
        f"総行数: {total_lines}",
        f"総見出し数: {total_headings}",
        f"埋まっている節: {total_filled} / 空の節: {total_empty}",
        "",
        "file,lines,headings,filled_sections,empty_sections",
    ]
    for s in stats:
        rows.append(
            f"{s['file']},{s['lines']},{s['headings']},{s['filled']},{s['empty']}"
        )
    out.write_text("\n".join(rows) + "\n", encoding="utf-8")


def main() -> int:
    root = Path(sys.argv[1]) if len(sys.argv) > 1 else DEFAULT_DIR
    stats = collect_stats(root)
    write_report(stats, root, RESULT_PATH)
    total_lines = sum(s["lines"] for s in stats)
    total_headings = sum(s["headings"] for s in stats)
    total_empty = sum(s["empty"] for s in stats)
    print(f"HANDBOOK_STATS files={len(stats)} lines={total_lines} "
          f"headings={total_headings} empty_sections={total_empty} "
          f"report={RESULT_PATH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
