# 役割: Python標準ライブラリ(re, collections.Counter)でテキストログからパターンを抽出・集計する学習用スクリプト
"""エラーログからの統計抽出の学習スクリプト。

使い方:
    python3 learning/log_stats_extract.py [logfile ...]
    引数なしなら learning/sample_error.log を使う。

抽出する統計:
  1. ログレベル別の行数 (INFO / WARN / ERROR / DEBUG)
  2. エラーコード別 ([E1001] など) の発生回数
  3. エラーメッセージの「シグネチャ」(数値・URL等の可変部を正規化) 別の発生回数
  4. ERROR 行に現れる URL 別カウント
  5. キー=値 形式のフィールド出現回数の上位
"""
import re
import sys
from collections import Counter
from pathlib import Path

# --- 正規表現パターン -------------------------------------------------
# 行頭: "YYYY-mm-dd HH:MM:SS LEVEL ..." の形式を 1 つの正規表現で取る。
LINE_RE = re.compile(
    r"^(?P<date>\d{4}-\d{2}-\d{2})\s+"
    r"(?P<time>\d{2}:\d{2}:\d{2})\s+"
    r"(?P<level>[A-Z]+)\s+"
    r"(?P<message>.*)$"
)
# エラーコード: [E1001] のような角括弧付きコード
ERROR_CODE_RE = re.compile(r"\[(E\d+)\]")
# URL
URL_RE = re.compile(r"https?://[^\s]+")
# key=value ペア (値は空白まで)
FIELD_RE = re.compile(r"(\w+)=(\S+)")
# メッセージの正規化: 数値・URL・uuid らしい hex を置換してシグネチャを作る
NUM_RE = re.compile(r"\b\d+(\.\d+)?\b")
HEX_RE = re.compile(r"\b[0-9a-f]{8,}\b", re.IGNORECASE)


def normalize(message: str) -> str:
    """メッセージから可変部(数値/URL/hex)を取り除き、集計用シグネチャにする。"""
    s = URL_RE.sub("<URL>", message)
    s = HEX_RE.sub("<HEX>", s)
    s = NUM_RE.sub("<N>", s)
    return s.strip()


def extract_stats(lines):
    """行イテレータを受け取り、各種 Counter を集めて辞書で返す。"""
    level_counts = Counter()
    code_counts = Counter()
    signature_counts = Counter()
    url_counts = Counter()
    field_counts = Counter()
    error_lines = 0

    for line in lines:
        line = line.rstrip("\n")
        if not line.strip():
            continue
        m = LINE_RE.match(line)
        if not m:
            continue  # 形式違いの行(スタックトレースの続きなど)は無視
        level = m.group("level")
        message = m.group("message")
        level_counts[level] += 1

        if level == "ERROR":
            error_lines += 1
            cm = ERROR_CODE_RE.search(message)
            code = cm.group(1) if cm else "(no-code)"
            code_counts[code] += 1
            signature_counts[f"{code}: {normalize(message)}"] += 1
            for url in URL_RE.findall(message):
                url_counts[url] += 1
        # 全レベルで key=value フィールドも数える
        for key, _value in FIELD_RE.findall(message):
            field_counts[key] += 1

    return {
        "level_counts": level_counts,
        "code_counts": code_counts,
        "signature_counts": signature_counts,
        "url_counts": url_counts,
        "field_counts": field_counts,
        "error_lines": error_lines,
    }


def print_report(stats, top_n=5):
    """集計結果を読みやすい形出力する。"""
    print("=== ログレベル別行数 ===")
    for level, count in stats["level_counts"].most_common():
        print(f"  {level:<6} {count}")

    print(f"\n=== ERROR 行数: {stats['error_lines']} ===")

    print("\n=== エラーコード別 ===")
    for code, count in stats["code_counts"].most_common():
        print(f"  {code:<10} {count}")

    print("\n=== エラーメッセージ シグネチャ別 (正規化後) ===")
    for sig, count in stats["signature_counts"].most_common(top_n):
        print(f"  {count:>3}x  {sig}")

    print("\n=== ERROR 行の URL 別カウント ===")
    for url, count in stats["url_counts"].most_common():
        print(f"  {count:>3}x  {url}")

    print("\n=== key=value フィールド出現_top ===")
    for key, count in stats["field_counts"].most_common(top_n):
        print(f"  {key:<14} {count}")


def selftest():
    """内蔵サンプルで各正規表現と集計の妥当性を確認する。"""
    sample = (
        "2027-01-01 10:00:05 ERROR [E1001] network timeout "
        "url=https://api.example.com/users retry=1\n"
    )
    m = LINE_RE.match(sample.strip())
    assert m and m.group("level") == "ERROR"
    assert ERROR_CODE_RE.search(sample).group(1) == "E1001"
    assert URL_RE.findall(sample) == ["https://api.example.com/users"]
    assert FIELD_RE.findall(sample) == [("url", "https://api.example.com/users"), ("retry", "1")]
    assert normalize("took 12 ms id=deadbeefcafe1234") == "took <N> ms id=<HEX>"
    stats = extract_stats([sample])
    assert stats["error_lines"] == 1
    assert stats["code_counts"]["E1001"] == 1
    print("selftest OK")


def main(argv):
    selftest()
    files = argv[1:]
    if not files:
        default = Path(__file__).resolve().parent / "sample_error.log"
        files = [str(default)]
    lines = []
    for f in files:
        with open(f, "r", encoding="utf-8", errors="replace") as fh:
            lines.extend(fh)
    print(f"# input: {', '.join(files)}  lines={len(lines)}")
    stats = extract_stats(lines)
    print_report(stats)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
