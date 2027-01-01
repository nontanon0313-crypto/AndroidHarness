# 検証失敗ログから失敗コマンドとエラー内容をまとめ、同じ失敗の重複を集計して要約を出力するスクリプト
"""failure_summarizer.py

self/logs/verification_failures.jsonl / sample_failure_logs.jsonl /
failure_log.txt を読み込み、失敗レコードを「失敗シグネチャ」(正規化コマンド
+ エラー種別) でグループ化して要約する。

出力: 総件数、重複失敗パターン(回数・コマンド・エラー抜粋・初回/最終発生)、
原因分類の集計、対策ヒント。データが無くても 0 件として正常終了する。

使い方:
    cd self && python3 failure_summarizer.py
"""

import json
import os
import re
import sys
from collections import Counter, OrderedDict

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
ROOT_DIR = os.path.dirname(BASE_DIR)

# 読み込み対象 (存在しないものはスキップ)
DATA_CANDIDATES = (
    os.path.join(BASE_DIR, "logs", "verification_failures.jsonl"),
    os.path.join(ROOT_DIR, "sample_failure_logs.jsonl"),
    os.path.join(ROOT_DIR, "failure_log.txt"),
)

# エラーメッセージを正規化して重複判定の根拠にするキーワード
ERROR_CATEGORIES = (
    ("timeout", ("timeout", "timed out", "タイムアウト")),
    ("permission", ("permission denied", "許可されない", "access denied", "eacces")),
    ("not_found", ("not found", "no such file", "存在しませ", "enoent", "filenotfound")),
    ("rate_limit", ("429", "rate limit", "overloaded")),
    ("server_error", ("500", "502", "503", "internal server error", "upstream")),
    ("output_mismatch", ("expected", "mismatch", "不一致", "含まれませ", "does not match")),
    ("loop_abort", ("output_loop", "繰り返し", "打ち切り")),
    ("command_error", ("command failed", "command error", "exit code", "コマンドが失敗")),
)


def load_jsonl(path):
    """JSONL 形式の失敗レコードを読み込む。壊れた行は無視。"""
    records = []
    try:
        with open(path, "r", encoding="utf-8") as fh:
            for line in fh:
                line = line.strip()
                if not line:
                    continue
                try:
                    obj = json.loads(line)
                except ValueError:
                    continue
                if isinstance(obj, dict):
                    records.append(obj)
    except OSError:
        pass
    return records


def load_text_log(path):
    """'<timestamp> <TYPE> <message>' 形式のテキストログを読み込む。"""
    records = []
    try:
        with open(path, "r", encoding="utf-8") as fh:
            for line in fh:
                parts = line.strip().split(None, 2)
                if len(parts) < 2:
                    continue
                ts, err_type = parts[0], parts[1]
                message = parts[2] if len(parts) > 2 else ""
                records.append({
                    "timestamp": ts,
                    "error_type": err_type,
                    "message": message,
                    "details": {},
                })
    except OSError:
        pass
    return records


def collect_records():
    """全データ候補を読み込み、失敗レコードのリストを返す。"""
    records = []
    for path in DATA_CANDIDATES:
        if not os.path.isfile(path):
            continue
        if path.endswith(".jsonl"):
            records.extend(load_jsonl(path))
        else:
            records.extend(load_text_log(path))
    return records


def extract_command(record):
    """レコードから失敗コマンドを取り出す。無ければ message から抽出。"""
    details = record.get("details") or {}
    if isinstance(details, dict):
        cmd = details.get("command")
        if cmd:
            return str(cmd)
    message = str(record.get("message", ""))
    match = re.search(r"コマンド[「\"'](.+?)[」\"']", message)
    if match:
        return match.group(1)
    return "(不明)"


def normalize_command(command):
    """コマンドの重複判定用に正規化する (数字・空白・クォートを無視)。"""
    normalized = command.lower().strip()
    normalized = re.sub(r"['\"`]", "", normalized)
    normalized = re.sub(r"\d+", "N", normalized)
    normalized = re.sub(r"\s+", " ", normalized)
    return normalized


def classify_error(record):
    """エラー内容から原因カテゴリを推定する。"""
    text = str(record.get("message", "")).lower()
    text += " " + str(record.get("error_type", "")).lower()
    details = record.get("details") or {}
    if isinstance(details, dict):
        text += " " + " ".join(str(v).lower() for v in details.values() if v)
    for category, keywords in ERROR_CATEGORIES:
        if any(kw in text for kw in keywords):
            return category
    return "other"


def build_signature(record):
    """失敗シグネチャ (正規化コマンド + エラーカテゴリ) を返す。"""
    command = extract_command(record)
    return (normalize_command(command), classify_error(record))


def group_failures(records):
    """シグネチャごとにグループ化し、件数の多い順に返す。"""
    groups = OrderedDict()
    for record in records:
        signature = build_signature(record)
        group = groups.setdefault(signature, {
            "signature": signature,
            "count": 0,
            "commands": Counter(),
            "first_ts": None,
            "last_ts": None,
            "sample_message": "",
        })
        group["count"] += 1
        group["commands"][extract_command(record)] += 1
        ts = record.get("timestamp")
        if ts:
            if group["first_ts"] is None or ts < group["first_ts"]:
                group["first_ts"] = ts
            if group["last_ts"] is None or ts > group["last_ts"]:
                group["last_ts"] = ts
        if not group["sample_message"]:
            group["sample_message"] = str(record.get("message", ""))[:120]
    return sorted(groups.values(), key=lambda g: g["count"], reverse=True)


def render_summary(records, groups, max_patterns=5):
    """要約テキストを組み立てる。"""
    lines = []
    lines.append("=== 検証失敗 自動要約 ===")
    lines.append("総失敗件数: %d 件 / パターン数: %d" % (len(records), len(groups)))

    if not groups:
        lines.append("データなし: 失敗ログが見つからないか、0 件です。")
        lines.append("要約: 失敗記録なし (正常状態)")
        return "\n".join(lines)

    repeated = [g for g in groups if g["count"] >= 2]
    lines.append("繰り返し失敗 (同じ失敗 2 回以上): %d パターン" % len(repeated))

    lines.append("")
    lines.append("--- 上位失敗パターン ---")
    for rank, group in enumerate(groups[:max_patterns], 1):
        command, category = group["signature"]
        top_cmd = group["commands"].most_common(1)[0][0]
        lines.append("%d. [回数 %d] カテゴリ: %s" % (rank, group["count"], category))
        lines.append("   コマンド: %s" % top_cmd)
        lines.append("   エラー例: %s" % group["sample_message"])
        if group["first_ts"]:
            lines.append("   初回: %s / 最終: %s" % (group["first_ts"], group["last_ts"]))

    lines.append("")
    lines.append("--- カテゴリ別集計 ---")
    cat_totals = Counter()
    for group in groups:
        cat_totals[group["signature"][1]] += group["count"]
    for category, count in cat_totals.most_common():
        lines.append("- %s: %d 件" % (category, count))

    lines.append("")
    lines.append("--- 対策ヒント ---")
    hints = {
        "timeout": "タイムアウト失敗が多い: コマンドを分割・短くするか、待機時間を確認する。",
        "permission": "権限エラーが多い: 書き込み先・実行権限を先に確認し、権限付きの経路を選ぶ。",
        "not_found": "ファイル/パス不存在が多い: 実行前にパスの存在を確かめる (検証側の環境差異に注意)。",
        "rate_limit": "レート制限が多い: 再試行間隔を空け、バッチを減らす。",
        "server_error": "上流エラーが多い: 時間をおいて再試行し、結果をキャッシュする。",
        "output_mismatch": "出力不一致が多い: 検証メッセージと終了コード・出力を先に切り分け、原因を特定してから変更する。",
        "loop_abort": "出力ループ打ち切りが多い: 同じコマンドの再実行をやめ、条件を変えて進める。",
        "command_error": "コマンド実行エラーが多い: 失敗メッセージを一次確認し、環境依存か内容依存かを切り分ける。",
        "other": "不明カテゴリ: エラー原文を読み、新規カテゴリへの追加を検討する。",
    }
    for category, count in cat_totals.most_common(3):
        if category in hints:
            lines.append("- [%s x%d] %s" % (category, count, hints[category]))

    lines.append("")
    if repeated:
        lines.append("要約: 繰り返し失敗 %d パターン (最多: %s x%d) に注意。" % (
            len(repeated),
            repeated[0]["signature"][1],
            repeated[0]["count"],
        ))
    else:
        lines.append("要約: 繰り返し失敗なし。単発失敗 %d 件。" % len(records))
    return "\n".join(lines)


def main():
    try:
        records = collect_records()
        groups = group_failures(records)
        print(render_summary(records, groups))
    except Exception as exc:  # 想定外エラーでも要約形式で終了する
        print("=== 検証失敗 自動要約 ===")
        print("要約: 処理中にエラーが発生しました (%s: %s)" % (type(exc).__name__, exc))
    return 0


if __name__ == "__main__":
    sys.exit(main())
