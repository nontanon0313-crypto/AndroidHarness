# 停止理由の記録の見本を段階（読む・直す・出す）に分けて件数を数え、表ファイルを残す集計スクリプト
"""failure_stage_stats: 自分の停止理由の記録の見本をプログラムの中（SAMPLE_RECORDS）に持ち、
「読む・直す・出す」の固定3段階ごとに何回詰まったか数える。
実行すると result/failure_stage_stats_report.txt に件数つきの表が残る。
画面には STAGE_READ / STAGE_FIX / STAGE_OUTPUT の合図を出す。"""

from __future__ import annotations

import sys
from pathlib import Path

# 結果ファイル（表）の置き場
RESULT_PATH = Path("result/failure_stage_stats_report.txt")

# 段階の分け方は3つに固定。増やさない・変えない。
STAGE_READ = "STAGE_READ"    # 読む：現状把握・入力を探す段階で詰まる
STAGE_FIX = "STAGE_FIX"      # 直す：修正・検証・確かめの段階で詰まる
STAGE_OUTPUT = "STAGE_OUTPUT"  # 出す：仕上げ・提出・出力の段階で詰まる
STAGES = (STAGE_READ, STAGE_FIX, STAGE_OUTPUT)

# 停止理由の記録の見本。実際の失敗記録（FAILURE_CAUSES.md・過去の検証失敗）から抜き出した形。
# 各レコードは理由の文だけを持つ。どの段階に当たるかは classify_reason が決める。
SAMPLE_RECORDS = [
    # --- 読む（STAGE_READ）：探す・読みに行く段階で詰まる ---
    {"id": "R1", "reason": "作るはずのファイルが見つからない（別の場所・別の名前に作った）"},
    {"id": "R2", "reason": "読み込むモジュールが無い（No module named）"},
    {"id": "R3", "reason": "現状が読めない：確認のファイルが存在しない"},
    {"id": "R4", "reason": "設定ファイルの在り処が分からず先へ進めない"},
    # --- 直す（STAGE_FIX）：直して確かめる段階で詰まる ---
    {"id": "F1", "reason": "検証失敗：コマンドの出力に期待の文字列がない"},
    {"id": "F2", "reason": "試験の中身が合わない"},
    {"id": "F3", "reason": "プログラムの書き間違い（文法エラー）"},
    {"id": "F4", "reason": "同じ不合格が2〜3回続いて打ち切り"},
    {"id": "F5", "reason": "検証失敗：期待した出力が出ない"},
    # --- 出す（STAGE_OUTPUT）：仕上げ・提出の段階で詰まる ---
    {"id": "O1", "reason": "同じ出力の繰り返しで打ち切り（output_loop_aborted）"},
    {"id": "O2", "reason": "同じ道具の呼び出しの繰り返しで打ち切り"},
    {"id": "O3", "reason": "トークンの上限（Token limit reached）に達した"},
    {"id": "O4", "reason": "同じ返事の繰り返しで打ち切り（repeated_status_answer）"},
    {"id": "O5", "reason": "期待した出力が作業の道具の結果に一度も出ていない"},
]

# 段階の分け方の規則（上から順に先に当たった規則を使う。固定・変更禁止）。
# 各規則は (段階, 見分け語のリスト)。理由の文に見分け語が1つでも含まれればその段階。
STAGE_RULES = [
    # 直す：確かめ・修正での詰まり。「検証失敗」「不合格」の文は「出力」「打ち切り」
    # の語を含むことがあるので、確かめの語を先に確かめる。
    (STAGE_FIX, ["検証失敗", "検証", "試験", "間違え", "文法", "不合格", "確かめ"]),
    # 出す：繰り返し・上限・出力の出し方での詰まり
    (STAGE_OUTPUT, ["繰り返し", "打ち切り", "上限", "token limit", "出力"]),
    # 読む：探す・読みに行くでの詰まり
    (STAGE_READ, ["見つからない", "モジュール", "存在しない", "在り処", "読め", "找不到"]),
]


def classify_reason(text: str) -> str | None:
    """理由の文を固定の規則で3段階のどれかに分ける。どれにも当たらなければ None。"""
    lowered = text.lower()
    for stage, markers in STAGE_RULES:
        if any(m.lower() in lowered for m in markers):
            return stage
    return None


def count_by_stage(records: list[dict]) -> tuple[dict[str, int], list[tuple[dict, str]]]:
    """記録を段階別に数える。戻り値は (段階別件数, (記録, 段階) の対応表)。
    どの規則にも当たらなかった記録は UNKNOWN として数える。"""
    counts = {stage: 0 for stage in STAGES}
    counts["UNKNOWN"] = 0
    classified: list[tuple[dict, str]] = []
    for rec in records:
        stage = classify_reason(rec["reason"])
        if stage is None:
            stage = "UNKNOWN"
        counts[stage] += 1
        classified.append((rec, stage))
    return counts, classified


def write_report(counts: dict[str, int], classified: list[tuple[dict, str]],
                 out: Path) -> None:
    """段階別の件数と記録ごとの内訳の表を結果ファイルへ書き出す。"""
    out.parent.mkdir(parents=True, exist_ok=True)
    total = len(classified)
    lines = [
        "# failure_stage_stats 集計結果（停止理由の段階別件数）",
        "段階の分け方: 3つに固定（STAGE_READ=読む / STAGE_FIX=直す / STAGE_OUTPUT=出す）",
        f"記録の見本: {total}件",
        "",
        "## 段階別の件数",
        "",
        "stage,count,割合",
    ]
    for stage in STAGES:
        n = counts[stage]
        pct = f"{n / total * 100:.0f}%" if total else "0%"
        lines.append(f"{stage},{n},{pct}")
    if counts.get("UNKNOWN"):
        lines.append(f"UNKNOWN,{counts['UNKNOWN']},{counts['UNKNOWN'] / total * 100:.0f}%")
    lines += [
        "",
        "## 記録ごとの内訳",
        "",
        "id,stage,reason",
    ]
    for rec, stage in classified:
        reason = rec["reason"].replace(",", "、")
        lines.append(f"{rec['id']},{stage},{reason}")
    out.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> int:
    counts, classified = count_by_stage(SAMPLE_RECORDS)
    write_report(counts, classified, RESULT_PATH)
    summary = " ".join(f"{stage}={counts[stage]}" for stage in STAGES)
    print(f"STAGE_READ={counts[STAGE_READ]} STAGE_FIX={counts[STAGE_FIX]} "
          f"STAGE_OUTPUT={counts[STAGE_OUTPUT]} TOTAL={len(classified)} "
          f"report={RESULT_PATH}")
    print(f"内訳: {summary}")
    unknown = counts.get("UNKNOWN", 0)
    if unknown:
        # 未知の理由は弱点が見えないので黙って捨てない。失敗として知らせる。
        print(f"ERROR: 段階に当てはまらない記録が {unknown} 件あります"
              "（STAGE_RULES の見分け語か記録の文を直してください）", file=sys.stderr)
        return 1
    print("弱点は件数の多い段階。表の割合を見て、多い段階の記録から原因を調べる。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
