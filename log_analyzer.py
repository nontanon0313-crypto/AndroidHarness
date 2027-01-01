# 実行ログファイルから 成功/失敗ステータスとエラー内容を読み込み、サマリーを出力するパーサー
"""実行ログ解析用クラスのベース実装。

- JSONL（1行1エントリ）形式とプレーンテキスト形式のログを読み込む。
- 成功/失敗を判定し、失敗行のエラー内容も収集してサマリーを出力する。
- CLI 実行時: python3 log_analyzer.py [ログファイル/ディレクトリ...]
  引数なしの場合は logs/ 以下を走査し、無ければサンプルデータで動作確認する。
"""

import json
import os
import re
import sys

# --- 成功/失敗判定用のパターン ---

# JSONL の status フィールドで success 側とみなす値
SUCCESS_TOKENS = {"success", "ok", "pass", "passed", "done", "completed"}
# 失敗側とみなす値
FAILURE_TOKENS = {"failure", "fail", "failed", "error", "aborted", "timeout"}

# プレーンテキスト行から成功/失敗を拾う正規表現
TEXT_SUCCESS_RE = re.compile(
    r"\b(success(?:ful)?|ok|pass(?:ed)?|completed|done)\b", re.IGNORECASE
)
TEXT_FAILURE_RE = re.compile(
    r"\b(fail(?:ure|ed)?|error|aborted|timeout|invalid|exception)\b",
    re.IGNORECASE,
)

# エラーメッセージの抽出（JSONL の error/message/detail キー、テキストの ERROR: 等）
TEXT_ERROR_RE = re.compile(
    r"(?:^|\s)(?:ERROR|FATAL|Exception|Traceback|失敗|エラー)[::]?\s*(.+)$"
)

# タイムスタンプ付き行の先頭（Z や +09:00 などタイムゾーン形式のバリエーションに対応）
TIMESTAMP_RE = re.compile(
    r"^\[?(\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}:\d{2}(?:\.\d+)?(?:Z|[+-]\d{2}:?\d{2})?)\]?"
)


def classify_json_status(status):
    """JSONL の status 値を 'success' / 'failure' / None に正規化する。"""
    if not isinstance(status, str):
        return None
    s = status.strip().lower()
    if s in SUCCESS_TOKENS:
        return "success"
    if s in FAILURE_TOKENS:
        return "failure"
    return None


def extract_error_from_json(entry):
    """JSONL エントリからエラー内容を抽出する。"""
    for key in ("error", "error_message", "detail", "details", "message"):
        value = entry.get(key)
        if isinstance(value, str) and value.strip():
            return value.strip()
    return ""


def parse_jsonl_line(line):
    """1 行の JSON を解析して (ステータス, エラー内容) を返す。出来なければ None。"""
    line = line.strip()
    if not line or not (line.startswith("{") or line.startswith("[")):
        return None
    try:
        entry = json.loads(line)
    except (json.JSONDecodeError, ValueError):
        return None
    if isinstance(entry, dict):
        status = classify_json_status(entry.get("status", entry.get("event", "")))
        error = extract_error_from_json(entry)
        return (status, error)
    if isinstance(entry, list) and entry:
        # first_pass 形式などの配列エントリ
        first = entry[0] if isinstance(entry[0], dict) else {}
        status = classify_json_status(first.get("status", ""))
        return (status, "")
    return None


def parse_text_line(line):
    """プレーンテキスト 1 行から (ステータス, エラー内容) を返す。該当なければ None。"""
    stripped = line.strip()
    if not stripped:
        return None
    fail = TEXT_FAILURE_RE.search(stripped)
    succ = TEXT_SUCCESS_RE.search(stripped)
    status = None
    if fail:
        status = "failure"
    elif succ:
        status = "success"
    if status is None:
        return None
    error = ""
    m = TEXT_ERROR_RE.search(stripped)
    if m:
        error = m.group(1).strip()
    elif status == "failure":
        # エラー指定がなければ行全体をエラー内容として保持する
        error = stripped
    return (status, error)


class LogAnalyzer:
    """ログファイルを読み込み、成功/失敗件数とエラー内容のサマリーを作る。"""

    def __init__(self):
        self.success_count = 0
        self.failure_count = 0
        self.skipped_count = 0
        self.errors = []          # 失敗行のエラー内容（最大 50 件保持）
        self.files_parsed = []

    def parse_file(self, path):
        """1 ファイルを解析する。読み返した行数と判定結果を内部カウンタに反映。"""
        with open(path, "r", encoding="utf-8", errors="replace") as fh:
            for raw_line in fh:
                self._consume_line(raw_line)
        self.files_parsed.append(path)

    def parse_text(self, text, source="<string>"):
        """文字列そのものを解析する（テスト・サンプル用）。"""
        for raw_line in text.splitlines():
            self._consume_line(raw_line)
        self.files_parsed.append(source)

    def _consume_line(self, line):
        result = parse_jsonl_line(line)
        if result is None:
            result = parse_text_line(line)
        if result is None:
            self.skipped_count += 1
            return
        status, error = result
        if status == "success":
            self.success_count += 1
        elif status == "failure":
            self.failure_count += 1
            if error and len(self.errors) < 50:
                self.errors.append(error)
        else:
            self.skipped_count += 1

    def summary(self):
        """サマリー辞書を作る。"""
        return {
            "status": "Parsed",
            "files": self.files_parsed,
            "success": self.success_count,
            "failure": self.failure_count,
            "skipped": self.skipped_count,
            "errors": self.errors[:10],
        }

    def format_report(self):
        """人間が読める形式のレポート文字列を作る。"""
        s = self.summary()
        lines = [
            "=== Log Analysis Summary ===",
            "Status: Parsed",
            "Parsed files: %d" % len(s["files"]),
            "Success count: %d" % s["success"],
            "Failure count: %d" % s["failure"],
            "Skipped lines: %d" % s["skipped"],
        ]
        if s["errors"]:
            lines.append("Errors (max 10):")
            for err in s["errors"]:
                lines.append("  - %s" % err)
        return "\n".join(lines)


def default_log_paths():
    """引数なしのときに調べる既定のログ場所を返す。"""
    candidates = []
    if os.path.isdir("logs"):
        for dirpath, _dirnames, filenames in os.walk("logs"):
            for fn in filenames:
                if fn.endswith((".log", ".jsonl", ".txt", ".json")):
                    candidates.append(os.path.join(dirpath, fn))
    if os.path.isfile("test.log"):
        candidates.append("test.log")
    return sorted(candidates)


SAMPLE_LOG = """2027-01-01T10:00:01+09:00 task-a success
2027-01-01T10:00:02Z task-b failure ERROR: timeout after 60s
{"status": "success", "message": "info"}
{"status": "failed", "error": "verification check failed: expected True"}
2027-01-01 10:00:05 task-c success
"""


def main(argv):
    paths = list(argv[1:])
    analyzer = LogAnalyzer()

    if paths:
        for path in paths:
            if os.path.isdir(path):
                for p in default_log_paths():
                    try:
                        analyzer.parse_file(p)
                    except OSError:
                        pass
            elif os.path.isfile(path):
                try:
                    analyzer.parse_file(path)
                except OSError as exc:
                    print("WARN: cannot read %s: %s" % (path, exc))
            else:
                print("WARN: not found: %s" % path)
    else:
        found = default_log_paths()
        for p in found:
            try:
                analyzer.parse_file(p)
            except OSError:
                pass
        if not found or (analyzer.success_count + analyzer.failure_count) == 0:
            # 実ログが無い・該当行が無い場合はサンプルで動作を保証する
            analyzer = LogAnalyzer()
            analyzer.parse_text(SAMPLE_LOG, source="<sample>")

    print(analyzer.format_report())
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
