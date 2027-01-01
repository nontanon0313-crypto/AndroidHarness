#!/usr/bin/env python3
# 役割: 出力ループを検出し、繰り返し箇所の前後50トークンを context_buffer 付きで特定ログ出力する。

import os
import re
import sys
from collections import deque

# 同一行が何回連続するとループとみなすか
REPEAT_THRESHOLD = 3
# ループ判定時に前後に保存するトークン数（前後 50 トークン）
CONTEXT_WINDOW = 50
# トークナイザ: 空白・改行で分割し、英数字語と記号に分解する
TOKEN_RE = re.compile(r"[A-Za-z0-9_]+|[^\sA-Za-z0-9_]")


def tokenize(text: str):
    """テキストをトークン列に分解する（空白除き）。"""
    return TOKEN_RE.findall(text)


def normalize_line(line: str) -> str:
    """行の正規化: 前後空白を除去し、小文字化する。"""
    return line.strip().lower()


class ContextBuffer:
    """繰り返し検出時の前後コンテキストを保持するバッファ。

    トークン列を走査しながら直近のトークンを deque で保持し、
    ループ検出時に繰り返し開始位置からの前後 CONTEXT_WINDOW トークンを
    切り出して特定ログとして保存する。
    """

    def __init__(self, window: int = CONTEXT_WINDOW):
        self.window = window
        self.tokens = []          # 全トークン（位置特定用）
        self.recent = deque(maxlen=window)  # 直近 window トークン
        self.events = []          # 検出イベント [{kind, start, before, after}]

    def push(self, tokens):
        """トークン列をバッファに追加する。"""
        self.tokens.extend(tokens)
        self.recent.extend(tokens)

    def snapshot(self, repeat_start: int, kind: str):
        """repeat_start 位置の前後 CONTEXT_WINDOW トークンを保存し、
        特定ログ用 dict を返す。"""
        before = self.tokens[max(0, repeat_start - self.window):repeat_start]
        after = self.tokens[repeat_start:repeat_start + self.window]
        event = {
            "kind": kind,                # "line_run" or "block_repeat"
            "start_index": repeat_start,
            "context_before": before,
            "context_after": after,
        }
        self.events.append(event)
        return event

    def format_log(self, event) -> str:
        """イベントを 1 行の特定ログとして整形する。"""
        before_str = " ".join(event["context_before"]) or "(先頭)"
        after_str = " ".join(event["context_after"]) or "(末尾)"
        return (
            f"[loop_log] kind={event['kind']} start_index={event['start_index']} "
            f"window=±{CONTEXT_WINDOW} tokens "
            f"BEFORE<<{before_str}>> AFTER<<{after_str}>>"
        )


def detect_line_runs(buffer: ContextBuffer, lines) -> bool:
    """同一内容の行が連続して REPEAT_THRESHOLD 回以上並んでいれば True。
    検出時は該当トークン位置の前後コンテキストを保存する。"""
    run = 1
    prev = None
    char_pos = 0
    for line in lines:
        norm = normalize_line(line)
        if not norm:
            char_pos += len(line) + 1
            continue
        if norm == prev:
            run += 1
            if run >= REPEAT_THRESHOLD:
                start_tok = _nearest_token_index(buffer, char_pos)
                buffer.snapshot(start_tok, "line_run")
                return True
        else:
            run = 1
            prev = norm
        char_pos += len(line) + 1
    return False


def detect_block_repeats(buffer: ContextBuffer, lines) -> bool:
    """長さ 2..5 のブロックが 2 回以上連続すれば True（行ベース）。"""
    BLOCK_MIN, BLOCK_MAX, BLOCK_REPEAT = 2, 5, 2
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
                char_pos = sum(len(lines[i]) + 1 for i in range(start))
                start_tok = _nearest_token_index(buffer, char_pos)
                buffer.snapshot(start_tok, "block_repeat")
                return True
    return False


def _nearest_token_index(buffer: ContextBuffer, char_pos: int) -> int:
    """文字位置に最も近いトークン番号を返す（位置特定が失敗した場合 0 を返す）。"""
    best, best_dist = -1, None
    pos = 0
    for i, tok in enumerate(buffer.tokens):
        # トークンのおおよその開始位置を推定（空白1つ分を進める簡易計算）
        if best_dist is None or abs(pos - char_pos) < best_dist:
            best, best_dist = i, abs(pos - char_pos)
        pos += len(tok) + 1
        if pos > char_pos + CONTEXT_WINDOW * 8:
            break
    return best if best >= 0 else 0


def detect_loop_with_context(text: str, log_stream=None):
    """テキストを評価し 'loop'/'no_loop' を返す。
    loop の場合は context_buffer から前後 50 トークンの特定ログを出力する。"""
    buffer = ContextBuffer(window=CONTEXT_WINDOW)
    buffer.push(tokenize(text))
    lines = text.splitlines()
    log_stream = log_stream or sys.stderr

    kind = None
    if detect_line_runs(buffer, lines):
        kind = "line_run"
    elif detect_block_repeats(buffer, lines):
        kind = "block_repeat"

    if kind is None:
        return "no_loop"

    for event in buffer.events:
        print(buffer.format_log(event), file=log_stream)
    return "loop"


def detect_loop(text: str) -> str:
    """後方互換: 標準出力に流さず判定のみ返す。"""
    return detect_loop_with_context(text, log_stream=open(os.devnull, "w"))


def read_input(argv) -> str:
    """引数で指定されたファイルを読む。なければ組み込みデモ入力を使う。"""
    if len(argv) > 1 and os.path.isfile(argv[1]):
        with open(argv[1], "r", encoding="utf-8", errors="replace") as f:
            return f.read()
    return (
        "[info] task started\n"
        "[info] reading workspace index\n"
        "[info] planning next step\n"
        "[info] running verification check\n"
        "[info] all checks passed\n"
        "[info] task finished\n"
    )


def main(argv=None) -> int:
    argv = list(sys.argv if argv is None else argv)
    text = read_input(argv)
    result = detect_loop_with_context(text)
    print(result)
    return 0


if __name__ == "__main__":
    sys.exit(main())
