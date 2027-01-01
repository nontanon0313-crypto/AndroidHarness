# 役割: self/ 内のログから中断理由を読み取り、output_loop / トークン制限などの種類別に分類する試作関数。
"""中断理由の自動分類ツール（試作）。

中断理由を表す文字列（ログ1行、または辞書レコード）を受け取り、
カテゴリ名を1つ返す classify_interrupt() を提供する。
self/ 内の既知ログ（停止条件カウンタ記録.json など）から中断理由候補を
読み込んで種類別に数える summarize_interrupts() も含む。

使い方:
    python3 self/tools/classify_interrupt.py
"""

import json
import os
import re
from collections import Counter

# ---------------------------------------------------------------------------
# 分類ルール: (カテゴリ, 正規表現) を優先順に列挙する。先に匹配したものが勝つ。
# ---------------------------------------------------------------------------

RULES = [
    # output_loop: 出力ループ検知による打ち切り
    ("output_loop", re.compile(
        r"(output.?loop|loop.?abort|loop.?detect|同じ出力|同一出力|出力の繰り返し|繰り返しで打ち切り)",
        re.IGNORECASE)),
    # token_limit: トークン/コンテキスト上限
    ("token_limit", re.compile(
        r"(token.?limit|token.{0,10}(reached|exceed|上限)|context.?(limit|window|overflow)|コンテキスト上限)",
        re.IGNORECASE)),
    ("timeout", re.compile(
        r"(timeout|timed?\s?out|時間切れ|deadline|stall|無応答)", re.IGNORECASE)),
    ("verification_failure", re.compile(
        r"(検証失敗|verification.?fail|検証.{0,4}不合格|不合格|check.?fail|test.?fail)", re.IGNORECASE)),
    ("build_failure", re.compile(
        r"(build.?fail|compile.?error|コンパイル失敗|gradle)", re.IGNORECASE)),
    ("network_error", re.compile(
        r"(network|dns|ssl|connection\s?(reset|refused)|stream\s?reset|app.?busy|回線|通信)", re.IGNORECASE)),
    ("process_death", re.compile(
        r"(process.?died|crash|SIGKILL|OOM|強制終了|プロセス死)", re.IGNORECASE)),
]

FALLBACK_CATEGORY = "unknown"


def classify_interrupt(reason: str) -> str:
    """中断理由テキストを1つのカテゴリに分類して返す。

    空文字列やマッチなしは "unknown" を返す。
    """
    if not reason or not str(reason).strip():
        return FALLBACK_CATEGORY
    text = str(reason)
    for category, pattern in RULES:
        if pattern.search(text):
            return category
    return FALLBACK_CATEGORY


# ---------------------------------------------------------------------------
# self/ 内のログから中断理由レコードを読み込む
# ---------------------------------------------------------------------------

_HERE = os.path.dirname(os.path.abspath(__file__))
_SELF_DIR = os.path.dirname(_HERE)


def _read_json(path: str):
    try:
        with open(path, "r", encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return None


def load_interrupt_texts() -> list:
    """self/ 内の既知ログから中断理由テキストのリストを返す。

    どのログも無い場合は組み込みサンプルを返す（試作として動作確認するため）。
    """
    texts = []
    candidates = [
        os.path.join(_SELF_DIR, "停止条件カウンタ記録.json"),
        os.path.join(_SELF_DIR, "中断理由分類結果.json"),
    ]
    for path in candidates:
        data = _read_json(path)
        if data is None:
            continue
        if isinstance(data, dict):
            items = data.get("records", data.get("events", []))
        elif isinstance(data, list):
            items = data
        else:
            items = []
        for item in items:
            if isinstance(item, dict):
                text = item.get("reason") or item.get("text") or item.get("message") or ""
            else:
                text = str(item)
            if text:
                texts.append(str(text))

    if not texts:
        # フォールバックのサンプル（ログが無い環境での動作確認用）
        texts = [
            "返答の繰り返しで打ち切り: output_loop_aborted",
            "Token limit reached",
            "検証失敗: 不合格",
            "command timeout after 120 seconds",
        ]
    return texts


def summarize_interrupts() -> Counter:
    """self/ 内ログの中断理由を分類して、カテゴリ別件数（Counter）を返す。"""
    counts: Counter = Counter()
    for text in load_interrupt_texts():
        counts[classify_interrupt(text)] += 1
    return counts


def main() -> int:
    counts = summarize_interrupts()
    print("中断理由 分類（output_loop 等のカテゴリ別）")
    for category, n in counts.most_common():
        print(f"  {category}: {n}件")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
