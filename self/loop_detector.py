#!/usr/bin/env python3
# 役割: 出力/ログ内の同一内容の繰り返しを検出し、loop または no_loop を出力する。

import os
import sys

# 同一行が何回連続するとループとみなすか
REPEAT_THRESHOLD = 3
# ブロック繰り返し検査で見るブロック長の範囲
BLOCK_MIN, BLOCK_MAX = 2, 5
# ブロックが何回連続で現れるとループとみなすか
BLOCK_REPEAT = 2

# デフォルトの検査対象(引数なしで実行したときのデモ入力。繰り返しを含まない)
SAMPLE_TEXT = """[info] task started
[info] reading workspace index
[info] planning next step
[info] running verification check
[info] all checks passed
[info] task finished
"""


def normalize_line(line: str) -> str:
    """行の正規化: 前後空白を除去し、小文字化する。"""
    return line.strip().lower()


def detect_line_runs(lines) -> bool:
    """同一内容の行が連続して THRESHOLD 回以上並んでいれば True。"""
    run = 1
    prev = None
    for line in lines:
        norm = normalize_line(line)
        if not norm:
            continue
        if norm == prev:
            run += 1
            if run >= REPEAT_THRESHOLD:
                return True
        else:
            run = 1
            prev = norm
    return False


def detect_block_repeats(lines) -> bool:
    """長さ 2..BLOCK_MAX のブロックが BLOCK_REPEAT 回以上連続すれば True。"""
    n = len(lines)
    norm = [normalize_line(l) for l in lines]
    norm = [x for x in norm if x]
    for size in range(BLOCK_MIN, BLOCK_MAX + 1):
        if n < size * BLOCK_REPEAT:
            continue
        for start in range(0, n - size * BLOCK_REPEAT + 1):
            block = tuple(norm[start:start + size])
            repeated = True
            for r in range(1, BLOCK_REPEAT):
                offset = start + size * r
                if tuple(norm[offset:offset + size]) != block:
                    repeated = False
                    break
            if repeated:
                return True
    return False


def detect_loop(text: str) -> str:
    """テキストを評価し 'loop' または 'no_loop' を返す。"""
    lines = text.splitlines()
    if detect_line_runs(lines) or detect_block_repeats(lines):
        return "loop"
    return "no_loop"


def read_input(argv) -> str:
    """引数で指定されたファイルを読む。なければ組み込みデモ入力を使う。"""
    if len(argv) > 1 and os.path.isfile(argv[1]):
        with open(argv[1], "r", encoding="utf-8", errors="replace") as f:
            return f.read()
    return SAMPLE_TEXT


def main(argv=None) -> int:
    argv = list(sys.argv if argv is None else argv)
    result = detect_loop(read_input(argv))
    print(result)
    return 0


if __name__ == "__main__":
    sys.exit(main())
