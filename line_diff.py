# line_diff.py: 2つのファイルの差分を標準ライブラリだけで読み込み、差分行を行番号付きで出力する
"""
使い方:
    python3 line_diff.py file_a file_b [--context N]

- 標準ライブラリ（difflib, argparse, sys）のみを使用。
- 差分がある行を "行番号: 種別 内容" の形式で出力する。
- 差分がない場合（同じファイル同士を含む）は何も出力せず、終了コード 0。
- 終了コード: 0=差分なし、1=差分あり、2=引数・ファイル読み込みエラー。
"""

import argparse
import difflib
import sys


def read_lines(path):
    """テキストファイルを行のリストとして読み込む。"""
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        return f.readlines()


def diff_lines(a_lines, b_lines, context=3):
    """
    2つの行リストを比較し、差分情報を返す。
    返り値: (差分エントリのリスト, 差分の有無)
    各エントリ: dict(kind=..., a_line=..., b_line=..., text=...)
      kind: "same" / "delete" / "insert" / "replace"
    """
    sm = difflib.SequenceMatcher(a=a_lines, b=b_lines)
    entries = []
    has_diff = False

    # 差分箇所の範囲を特定し、その前後だけ context 行を含める
    opcodes = [op for op in sm.get_opcodes() if op[0] != "equal"]
    ranges = []
    for tag, i1, i2, j1, j2 in opcodes:
        start = max(0, i1 - context)
        end = min(len(a_lines), i2 + context)
        ranges.append((start, end))

    # 重なる/隣接する範囲をマージ
    merged = []
    for start, end in ranges:
        if merged and start <= merged[-1][1]:
            merged[-1] = (merged[-1][0], max(merged[-1][1], end))
        else:
            merged.append((start, end))

    for start, end in merged:
        for tag, i1, i2, j1, j2 in sm.get_opcodes():
            # この opcode が表示範囲と重なるか、または範囲またぎで必要
            if tag == "equal":
                lo = max(i1, start)
                hi = min(i2, end)
                if lo < hi:
                    for k in range(lo, hi):
                        entries.append(
                            {"kind": "same", "a_line": k + 1, "b_line": k + 1,
                             "text": a_lines[k].rstrip("\n")}
                        )
            elif i1 < end and i2 > start or (i1 <= end and i2 >= start):
                if tag in ("replace", "delete"):
                    has_diff = True
                    for k in range(i1, i2):
                        entries.append(
                            {"kind": "delete", "a_line": k + 1, "b_line": None,
                             "text": a_lines[k].rstrip("\n")}
                        )
                if tag in ("replace", "insert"):
                    has_diff = True
                    for k in range(j1, j2):
                        entries.append(
                            {"kind": "insert", "a_line": None, "b_line": k + 1,
                             "text": b_lines[k].rstrip("\n")}
                        )

    return entries, has_diff


def format_entries(entries):
    """差分エントリを行番号付き文字列に整形する。"""
    marks = {"same": " ", "delete": "-", "insert": "+"}
    out = []
    for e in entries:
        mark = marks[e["kind"]]
        if e["kind"] == "same":
            out.append("%4d   |%s %s" % (e["a_line"], mark, e["text"]))
        elif e["kind"] == "delete":
            out.append("%4d   |%s %s" % (e["a_line"], mark, e["text"]))
        else:
            out.append("%4s   |%s %s" % (e["b_line"], mark, e["text"]))
    return out


def diff_files(path_a, path_b, context=3):
    """
    2ファイルの差分を表示用に返す。
    返り値: (出力行リスト, 差分の有無)
    """
    a_lines = read_lines(path_a)
    b_lines = read_lines(path_b)
    entries, has_diff = diff_lines(a_lines, b_lines, context=context)
    if not has_diff:
        return [], False
    return format_entries(entries), True


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="2つのファイルの差分を行番号付きで出力する（標準ライブラリのみ）"
    )
    parser.add_argument("file_a", help="比較元のファイル")
    parser.add_argument("file_b", help="比較先のファイル")
    parser.add_argument("--context", type=int, default=3,
                        help="差分の前後に表示する行数（デフォルト 3）")
    args = parser.parse_args(argv)

    try:
        lines, has_diff = diff_files(args.file_a, args.file_b, context=args.context)
    except OSError as e:
        print("エラー: %s" % e, file=sys.stderr)
        return 2

    if not has_diff:
        return 0

    print("=== 差分: %s -> %s ===" % (args.file_a, args.file_b))
    for line in lines:
        print(line)
    return 1


if __name__ == "__main__":
    sys.exit(main())
