# scan_typehint_candidates.py: self/ 配下の .py を正規表現で走査し、型注釈の無い関数引数を数えて cross_candidates.json を作る
"""型ヒント候補ファイルの優先度横断レポート生成器。

完了済みの『型ヒント候補の優先順位付け』（self/patch/candidate_rank.py,
out/candidates.json）の出力を self/ 全体に横断適用し、ファイル単位の
一覧レポート候補リスト（cross_candidates.json）を作る。

各 .py から「型注釈の無い関数引数」を正規表現で数え、
ファイル名・未注釈引数数・先頭の関数名を記録し、未注釈数の多い順に並べる。
JSON には全件（candidates）と、後続の差分生成に渡す上位5件（top5）を入れる。

使い方:
    python3 scan_typehint_candidates.py [self_dir]
"""

import json
import os
import re
import sys

TOP_N = 5
SKIP_DIRS = {"__pycache__", ".git", "logs", ".harness-scratch", "node_modules"}
DEF_RE = re.compile(r"\bdef\s+([A-Za-z_]\w*)\s*\(")
OPEN_RE = re.compile(r"[([{]")
CLOSE_RE = re.compile(r"[)\]}]")


def extract_args(text, open_idx):
    """'(' の位置から対応する ')' までを括弧内本文として切り出す。"""
    depth = 0
    i = open_idx
    n = len(text)
    quote = None
    while i < n:
        c = text[i]
        if quote:
            if c == "\\":
                i += 2
                continue
            if c == quote:
                quote = None
        elif c in "'\"":
            # 三重クォートは简单に扱う: 2文字ずつ見る
            quote = c
        elif OPEN_RE.match(c):
            depth += 1
        elif CLOSE_RE.match(c):
            depth -= 1
            if depth == 0 and c == ")":
                return text[open_idx + 1 : i]
        i += 1
    return text[open_idx + 1 :]


def split_params(argtext):
    """引数本文を最上位のカンマで分割する。"""
    parts = []
    depth = 0
    quote = None
    start = 0
    i = 0
    n = len(argtext)
    while i < n:
        c = argtext[i]
        if quote:
            if c == "\\":
                i += 2
                continue
            if c == quote:
                quote = None
        elif c in "'\"":
            quote = c
        elif c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
        elif c == "," and depth == 0:
            parts.append(argtext[start:i])
            start = i + 1
        i += 1
    tail = argtext[start:]
    if tail.strip():
        parts.append(tail)
    return parts


def is_unannotated(part):
    """引数1件が型注釈を持つかを判定する（無いなら True）。"""
    p = part.strip()
    if not p or p == "/" or p == "*":
        return False
    # *args / **kwargs は注釈付きの場合もあるが、正規表現走査では対象外
    if p.startswith("*"):
        return False
    # 最上位の ':' を探す。'=' が先ならラムダ等のデフォルト値内の ':'
    depth = 0
    quote = None
    i = 0
    n = len(p)
    while i < n:
        c = p[i]
        if quote:
            if c == "\\":
                i += 2
                continue
            if c == quote:
                quote = None
        elif c in "'\"":
            quote = c
        elif c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
        elif depth == 0:
            if c == "=" and (i + 1 < n and p[i + 1] not in "=="):
                return True  # デフォルト値が ':' より先 → 注釈なし
            if c == ":":
                return False  # 注釈あり
        i += 1
    return True  # コロンもイコールも無い


def scan_file(path):
    """1ファイルから (未注釈引数数, 先頭関数名) を返す。"""
    try:
        with open(path, "r", encoding="utf-8", errors="replace") as f:
            text = f.read()
    except OSError:
        return 0, None
    # 関数定義ごとに引数ブロックを数える
    count = 0
    first_func = None
    for m in DEF_RE.finditer(text):
        name = m.group(1)
        if first_func is None:
            first_func = name
        # '(' の直後から対応する ')' まで
        open_idx = text.index("(", m.end() - 1)
        argtext = extract_args(text, open_idx)
        for part in split_params(argtext):
            if is_unannotated(part):
                count += 1
    return count, first_func


def iter_py_files(root):
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        for fn in sorted(filenames):
            if fn.endswith(".py"):
                yield os.path.join(dirpath, fn)


def build_report(root):
    entries = []
    for path in iter_py_files(root):
        count, first_func = scan_file(path)
        if count <= 0:
            continue
        rel = os.path.relpath(path, os.path.dirname(root) or ".")
        entries.append(
            {
                "file": rel.replace(os.sep, "/"),
                "unannotated": count,
                "first_function": first_func,
            }
        )
    # 未注釈数の多い順、同数はファイル名順
    entries.sort(key=lambda e: (-e["unannotated"], e["file"]))
    return entries


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "self"
    if not os.path.isdir(root):
        print("ERROR: not a directory: %s" % root)
        return 1
    entries = build_report(root)
    top = entries[:TOP_N]
    report = {
        "count": len(entries),
        "top_n": TOP_N,
        "candidates": entries,
        "top5_for_diff": [
            {
                "file": e["file"],
                "unannotated": e["unannotated"],
                "first_function": e["first_function"],
            }
            for e in top
        ],
    }
    out_path = "cross_candidates.json"
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print("candidates: %d files, top %d:" % (len(entries), min(TOP_N, len(entries))))
    for e in top:
        print(
            "  %s  unannotated=%d  first=%s"
            % (e["file"], e["unannotated"], e["first_function"])
        )
    print("written: %s" % out_path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
