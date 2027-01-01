# 検証失敗(VERIFICATION_FAILED)を 実行エラー/出力不一致/不明 に分類する分析スクリプト
"""analyze_verif_failures.py

self/logs/verification_failures.jsonl (代替: sample_failure_logs.jsonl) を
ロードし、各検証失敗レコードを次の3種に分類する:

  - execution_error : コマンドの実行エラー (exit code 非0, exception,
                      command error 等のフィールド/文字列がある)
  - output_mismatch : 期待した出力の不一致 (expected / mismatch / 不一致 /
                      出力 などのフィールド・文字列がある)
  - unknown         : いずれでもない

出力: 分類サマリー(件数・内訳・最大5件のサンプル)を標準出力に表示し、
最終行に必ず "Analysis complete" を出す。データファイルが無くても空でも
例外にせず(0件として処理)、予期しないエラー時も exit code 0 で終了する。
"""

import json
import os
import sys

CATEGORIES = ("execution_error", "output_mismatch", "unknown")

CATEGORY_LABELS = {
    "execution_error": "コマンドの実行エラー",
    "output_mismatch": "期待した出力の不一致",
    "unknown": "不明 (いずれでもない)",
}

BASE_DIR = os.path.dirname(os.path.abspath(__file__))

# データ候補 (先頭 seeing file を使う。どちらも無ければ0件処理)
DATA_CANDIDATES = (
    os.path.join(BASE_DIR, "self", "logs", "verification_failures.jsonl"),
    os.path.join(BASE_DIR, "sample_failure_logs.jsonl"),
)

# 分類ヒントとなるキーワード (小文字で比較)
EXEC_ERROR_KEYWORDS = (
    "exception", "traceback", "timeout", "timed out", "command error",
    "command_error", "execution_error", "exec_error", "command_failure",
    "failed to execute", "command failed", "exit code", "error:",
    "実行エラー", "コマンドの実行", "タイムアウト",
)
MISMATCH_KEYWORDS = (
    "expected", "mismatch", "does not match", "not match",
    "unexpected output", "output", "期待", "不一致", "出力",
)

# 実行エラーを示す可能性のあるフィールド
ERROR_FIELDS = (
    "stderr", "error", "exception", "traceback", "error_message",
    "command_error", "execution_error",
)


def _has_nonzero_exit_code(obj):
    """レコード(ネスト含む)に非0の exit_code があるかを再帰探索する。"""
    if isinstance(obj, dict):
        ec = obj.get("exit_code")
        if isinstance(ec, (int, float)) and not isinstance(ec, bool) and ec != 0:
            return True
        return any(_has_nonzero_exit_code(v) for v in obj.values())
    if isinstance(obj, (list, tuple)):
        return any(_has_nonzero_exit_code(v) for v in obj)
    return False


def _text_of(value):
    """任意のJSON値を検索用テキストに平坦化する。"""
    if value is None:
        return ""
    if isinstance(value, str):
        return value
    if isinstance(value, (list, tuple)):
        return " ".join(_text_of(v) for v in value)
    if isinstance(value, dict):
        return " ".join(_text_of(v) for v in value.values())
    return str(value)


def classify(record):
    """1レコードを execution_error / output_mismatch / unknown に分類する。"""
    if not isinstance(record, dict):
        return "unknown"

    # 1) 明示的な failure_category があればそちらを優先
    cat = str(record.get("failure_category") or "").strip().lower()
    if cat:
        if any(k in cat for k in ("command", "execution", "exec", "crash",
                                   "timeout", "error")):
            return "execution_error"
        if any(k in cat for k in ("mismatch", "output", "assert")):
            return "output_mismatch"

    # 2) 非0の exit code (トップレベル/ネスト details 含む) => 実行エラー
    if _has_nonzero_exit_code(record):
        return "execution_error"

    # 3) エラー系フィールド(stderr/exception/error message等)に内容がある
    for field in ERROR_FIELDS:
        if _text_of(record.get(field)).strip():
            return "execution_error"

    # 4) 実行エラー相关の文字列 (exception/timeout/command error 等)
    haystack = _text_of(record).lower()
    if any(k in haystack for k in EXEC_ERROR_KEYWORDS):
        return "execution_error"

    # 5) 期待出力の不一致相关のフィールド/文字列がある
    if "expected_in_output" in record or "expected_output" in record:
        return "output_mismatch"
    if any(k in haystack for k in MISMATCH_KEYWORDS):
        return "output_mismatch"

    # 6) いずれでもない
    return "unknown"


def load_records():
    """候補データファイルからレコードを読み込む。

    Returns:
        (records, source_path or None, parse_error_count)
    ファイルが無い・空でも例外は出さず ([], None/パス, 0) を返す。
    """
    first_existing = None
    first_existing_errors = 0
    for path in DATA_CANDIDATES:
        if not os.path.isfile(path):
            continue
        if first_existing is None:
            first_existing = path
        records = []
        parse_errors = 0
        try:
            with open(path, "r", encoding="utf-8", errors="replace") as fh:
                for line in fh:
                    line = line.strip()
                    if not line:
                        continue
                    try:
                        obj = json.loads(line)
                    except json.JSONDecodeError:
                        parse_errors += 1
                        continue
                    if isinstance(obj, dict):
                        records.append(obj)
                    else:
                        records.append({"value": obj})
        except OSError:
            return [], path, 0
        if records:
            return records, path, parse_errors
        if parse_errors > first_existing_errors:
            first_existing_errors = parse_errors
    if first_existing is not None:
        return [], first_existing, first_existing_errors
    return [], None, 0


def _format_sample(record):
    """1レコードを1行のサンプル表示用に短縮する。"""
    try:
        text = json.dumps(record, ensure_ascii=False)
    except (TypeError, ValueError):
        text = str(record)
    if len(text) > 220:
        text = text[:217] + "..."
    return text


def print_summary(records, results, source, parse_errors):
    """分類結果のサマリー(件数・内訳・サンプル)を出力する。"""
    counts = {c: 0 for c in CATEGORIES}
    samples = {c: [] for c in CATEGORIES}
    for record, category in zip(records, results):
        counts[category] += 1
        if len(samples[category]) < 5:
            samples[category].append(record)

    print("=" * 64)
    print("検証失敗の分類分析 (analyze_verif_failures.py)")
    print("=" * 64)
    print(f"データソース: {source if source else '(データファイルなし - 0件として処理)'}")
    if parse_errors:
        print(f"解析不能行了: {parse_errors} 行 (スキップ)")
    print()

    print("--- 分類サマリー ---")
    print(f"合計レコード数: {len(records)}")
    for category in CATEGORIES:
        label = CATEGORY_LABELS[category]
        print(f"  {category:<16} ({label}): {counts[category]} 件")
    print()

    print("--- 内訳 (exit code / failure_category) ---")
    exit_codes = {}
    categories = {}
    for record in records:
        if isinstance(record, dict):
            ec = record.get("exit_code", "n/a")
            fc = record.get("failure_category", "n/a")
            exit_codes[str(ec)] = exit_codes.get(str(ec), 0) + 1
            categories[str(fc)] = categories.get(str(fc), 0) + 1
    if exit_codes:
        print("  exit_code 別: " + ", ".join(f"{k}x{v}" for k, v in sorted(exit_codes.items())))
    if categories:
        print("  failure_category 別: " + ", ".join(f"{k}x{v}" for k, v in sorted(categories.items())))
    print()

    print("--- サンプル (分類毎 最大5件) ---")
    for category in CATEGORIES:
        if not samples[category]:
            continue
        print(f"[{category}] {CATEGORY_LABELS[category]}")
        for i, sample in enumerate(samples[category], 1):
            print(f"  {i}. {_format_sample(sample)}")
    print()


def main():
    records, source, parse_errors = load_records()
    results = [classify(record) for record in records]
    print_summary(records, results, source, parse_errors)


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:  # 予期しないエラーでも完了マーカーを出す
        print(f"[analyze_verif_failures] unexpected error: {exc!r}")
    finally:
        print("Analysis complete")
    sys.exit(0)
