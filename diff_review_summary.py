#!/usr/bin/env python3
# 役割: 統一差分テキストを読み、changed 関数名・追加/削除行数・影響ファイル数を PR 向け箇条書きにまとめる
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
DEFAULT_DIFF = ROOT / "tests" / "sample.patch"
DEFAULT_OUT = ROOT / "out" / "summary.md"

_FUNC_RE = re.compile(r"^\s*(?:async\s+)?def\s+(\w+)\s*\(")
_CLASS_RE = re.compile(r"^\s*class\s+(\w+)")


def parse_diff(diff_text):
    """統一差分テキストをファイル単位の辞書のリストへ変換する。

    各辞書のキー:
      path:      変更されたファイルパス（b/ プレフィックスを除去）
      added:     追加行の本文リスト（'+' を除く）
      removed:   削除行の本文リスト（'-' を除く）
      functions: 変更箇所の前後のコンテキストや差分行から検出した関数名リスト
    """
    files = []
    current = None
    for raw in diff_text.splitlines():
        if raw.startswith("+++ "):
            path = raw[4:].strip()
            if path.startswith("b/"):
                path = path[2:]
            if path == "/dev/null":
                path = "(new file)"
            current = {"path": path, "added": [], "removed": [], "functions": []}
            files.append(current)
            continue
        if current is None:
            continue
        if raw.startswith("+") and not raw.startswith("+++"):
            current["added"].append(raw[1:])
        elif raw.startswith("-") and not raw.startswith("---"):
            current["removed"].append(raw[1:])
        # コンテキスト行・ヘッダ行から関数名を検出する
        body = raw[1:] if raw.startswith((" ", "+", "-")) else raw
        m = _FUNC_RE.match(body)
        if m and m.group(1) not in current["functions"]:
            current["functions"].append(m.group(1))
        c = _CLASS_RE.match(body)
        if c:
            cls = c.group(1)
            if "class " + cls not in current["functions"]:
                current["functions"].append("class " + cls)
    return files


def summarize(diff_text):
    """差分テキストを PR 本文向けの箇条書き（文字列のリスト）にまとめる。"""
    files = parse_diff(diff_text)
    total_added = sum(len(f["added"]) for f in files)
    total_removed = sum(len(f["removed"]) for f in files)
    functions = []
    for f in files:
        for fn in f["functions"]:
            if fn not in functions:
                functions.append(fn)

    bullets = [
        "- 影響したファイル数: %d" % len(files),
        "- 追加行: %d 行 / 削除行: %d 行" % (total_added, total_removed),
        "- changed な関数: %s" % (", ".join(functions) if functions else "(検出されず)"),
    ]
    for f in files:
        bullets.append(
            "- %s: +%d / -%d" % (f["path"], len(f["added"]), len(f["removed"]))
        )
    return bullets


def render(bullets):
    """箇条書きリストを Markdown 本文の文字列へ変換する。"""
    return "# 差分レビューサマリ\n\n" + "\n".join(bullets) + "\n"


def write_summary(bullets, out_path):
    """箇条書きを out_path へ書き出し、パスを返す。"""
    out_path = Path(out_path)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(render(bullets), encoding="utf-8")
    return out_path


def main(argv=None):
    """diff ファイルを読み out/ 配下へサマリを書き出す実行口。"""
    argv = list(sys.argv[1:] if argv is None else argv)
    diff_path = Path(argv[0]) if argv else DEFAULT_DIFF
    out_path = DEFAULT_OUT
    if "--out" in argv:
        i = argv.index("--out")
        out_path = Path(argv[i + 1])
    diff_text = diff_path.read_text(encoding="utf-8")
    bullets = summarize(diff_text)
    written = write_summary(bullets, out_path)
    print(render(bullets))
    print("written: %s" % written)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
