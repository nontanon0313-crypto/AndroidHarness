# 役割: 作業が止まった理由（中断理由）を自動で分類し、結果を self/中断理由分類結果.json に出力する試作スクリプト。
"""中断理由の自動分類（試作）。

中断理由のテキストをキーワード照合で分類する。
日志ファイル（停止条件カウンタ記録.json / anomaly_history.json など）が
存在すればそれを読み込み、無ければ組み込みサンプルで動作する。

使い方:
    python3 self/中断理由分類.py

出力:
    - 標準出力: 分類結果の概要（「分類」の文字を含む）
    - self/中断理由分類結果.json: 1件ごとの分類と集計
"""

import json
import os
import re
from collections import Counter
from datetime import datetime, timezone

# ---------------------------------------------------------------------------
# 分類カテゴリ（InterruptionClassifier.kt のカテゴリを踏襲）
# ---------------------------------------------------------------------------

# (カテゴリ名, マッチパターン) を優先順に列挙する。
# 先に匹配したものが勝つ（例: "rate limit" は CONTEXT_LIMIT より前に USER_PAUSED 等）。
RULES = [
    ("ユーザー停止", re.compile(r"(user.{0,4}paus|ユーザー.{0,4}停止|hand.?off|タスク.{0,4}再開|steering|割り込)", re.IGNORECASE)),
    ("タイムアウト", re.compile(r"(timeout|timed?\s?out|時間切れ|deadline|stall|ハング|無応答)", re.IGNORECASE)),
    ("トークン上限", re.compile(r"(token\s?limit|token.{0,10}(reached|exceed|上限)|context\s?(limit|window|overflow)|コンテキスト上限|使用量.{0,4}上限|quota|消費量上限)", re.IGNORECASE)),
    ("出力ループ", re.compile(r"(output.?loop|loop.?abort|loop.?detect|同じ出力|同一出力|出力の繰り返し|char_count\s?ratio|繰り返しで打ち切り)", re.IGNORECASE)),
    ("検証失敗中断", re.compile(r"(検証失敗|verification.?fail|検証.{0,4}不合格|check.?fail|テスト失敗|test.?fail|不合格)", re.IGNORECASE)),
    ("ビルド失敗", re.compile(r"(build.?fail|gradle|コンパイル失敗|compile.?error|apk|署名失敗)", re.IGNORECASE)),
    ("ネットワークエラー", re.compile(r"(network|dns|ssl|connection\s?(reset|refused|closed)|stream\s?reset|app.?busy|回線|通信)", re.IGNORECASE)),
    ("モデルプロバイダエラー", re.compile(r"(provider|api\s?error|4\d{2}\s|5\d{2}\s|rate.?limit|empty.?output|空の出力|モデル.{0,4}エラー|routing)", re.IGNORECASE)),
    ("プロセス死", re.compile(r"(process.?died|プロセス死|crash|SIGKILL|kill|OOM|強制終了)", re.IGNORECASE)),
]

FALLBACK_CATEGORY = "未分類"


def classify(text: str) -> str:
    """中断理由テキストを1つのカテゴリに分類する。"""
    if not text or not text.strip():
        return FALLBACK_CATEGORY
    for name, pattern in RULES:
        if pattern.search(text):
            return name
    return FALLBACK_CATEGORY


# ---------------------------------------------------------------------------
# 入力: ログソースから中断理由のレコードを取り出す
# ---------------------------------------------------------------------------

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SELF_DIR = os.path.join(ROOT, "self")


def _read_json(path: str):
    try:
        with open(path, "r", encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return None


def load_records() -> list:
    """中断理由レコードのリスト {"text": str, "source": str} を返す。

    既知のログがあれば読み込み、なければ組み込みサンプルを返す。
    """
    records = []

    candidates = [
        (os.path.join(SELF_DIR, "停止条件カウンタ記録.json"), "停止条件カウンタ記録"),
        (os.path.join(ROOT, "analysis", "logs", "verification_failures.json"), "verification_failures"),
        (os.path.join(SELF_DIR, "scripts", "anomaly_history.json"), "anomaly_history"),
        # 自動生成された中断理由分類結果から中断情報を抽出
        (os.path.join(SELF_DIR, "中断理由分類結果.json"), "中断理由分類結果"),
    ]
    for path, source in candidates:
        data = _read_json(path)
        if data is None:
            continue
        items = data if isinstance(data, list) else data.get("records", data.get("events", []))
        if isinstance(data, dict) and "records" in data:
            items = data["records"]
        if not isinstance(items, list):
            continue
        for item in items:
            if isinstance(item, dict):
                text = item.get("reason") or item.get("text") or item.get("message") or item.get("cause") or ""
            else:
                text = str(item)
            if text:
                records.append({"text": str(text), "source": source})

    if not records:
        records = builtin_samples()
    return records


def builtin_samples() -> list:
    """ログが無い場合のフォールバックとなる代表的な中断理由サンプル。"""
    return [
        {"text": "Token limit reached (output_loop_aborted)", "source": "builtin-sample"},
        {"text": "検証失敗: 不合格: self/中断理由分類.py のテスト", "source": "builtin-sample"},
        {"text": "返答の繰り返しで打ち切り: output_loop_aborted", "source": "builtin-sample"},
        {"text": "gradle build failed: compile error in AgentEngine.kt", "source": "builtin-sample"},
        {"text": "stream reset / app busy by peer", "source": "builtin-sample"},
        {"text": "command timeout after 120 seconds", "source": "builtin-sample"},
        {"text": "ユーザーが割り込んだため停止", "source": "builtin-sample"},
        {"text": "process died with SIGKILL", "source": "builtin-sample"},
        {"text": "理由不明の停止", "source": "builtin-sample"},
    ]


# ---------------------------------------------------------------------------
# メイン
# ---------------------------------------------------------------------------

def main() -> int:
    records = load_records()

    classified = []
    counts = Counter()
    for rec in records:
        cat = classify(rec["text"])
        counts[cat] += 1
        classified.append({
            "text": rec["text"],
            "source": rec["source"],
            "category": cat,
        })

    summary = {
        "generated_at": datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds"),
        "total": len(classified),
        "counts": dict(counts),
        "records": classified,
    }

    out_path = os.path.join(SELF_DIR, "中断理由分類結果.json")
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(summary, f, ensure_ascii=False, indent=2)
        f.write("\n")

    print("中断理由 分類結果（試作）")
    print(f"対象レコード数: {summary['total']}")
    print("分類内訳:")
    for cat, n in counts.most_common():
        print(f"  {cat}: {n}件")
    print(f"分類結果ファイル: {os.path.relpath(out_path, ROOT)} に出力しました")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
