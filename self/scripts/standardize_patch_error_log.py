#!/usr/bin/env python3
# 役割: 差分適用(patch)失敗時のエラーを行・構造化ログとして標準形式で記録する。
"""standardize_patch_error_log.py

差分適用（patch / apply_patch / git apply）の失敗ログを読み取り、
「どの行で・どの種類のエラーが起きたか」を構造化（JSON）して記録する。
後続の再試行ロジックが error_type / file / line / hint を機械的に判断できる。

使い方:
    python3 standardize_patch_error_log.py sample_failure_logs.jsonl
    python3 standardize_patch_error_log.py --demo          # サンプル入出力で動作確認
    python3 standardize_patch_error_log.py log.txt --json  # JSON のみ出力
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from collections.abc import Sequence
from dataclasses import asdict, dataclass, field
from pathlib import Path
from typing import List

# ---------------------------------------------------------------- 定数

SCHEMA_VERSION = "1.0"

# エラー原因の分類と、再試行ロジック向けの対処ヒント
ERROR_KINDS = {
    "context_mismatch": {
        "label": "コンテキスト不一致（該当行が現在のファイルと違う）",
        "retry": "rebase_then_retry",
        "hint": "対象ファイルの現在内容を読み直し、差分のコンテキストを再生成する。",
    },
    "hunk_line_mismatch": {
        "label": "hunk の行数指定 mismatch",
        "retry": "regenerate_hunk",
        "hint": "hunk ヘッダの行数を正しい内容に合わせて生成し直す。",
    },
    "file_not_found": {
        "label": "対象ファイルが存在しない",
        "retry": "create_or_skip",
        "hint": "ファイルを新規作成するか、その hunk をスキップして残りを適用する。",
    },
    "whitespace_error": {
        "label": "空白・インデント不一致",
        "retry": "retry_with_whitespace_ignore",
        "hint": "--ignore-whitespace 相当の緩い照合で再試行する。",
    },
    "apply_conflict": {
        "label": "競合（既に一部適用済み・重複 hunk）",
        "retry": "skip_or_manual",
        "hint": "既に適用済みの可能性を確認し、自動再試行は行わない。",
    },
    "malformed_patch": {
        "label": "差分自体の構文エラー",
        "retry": "regenerate_patch",
        "hint": "差分の生成手順をやり直す（パッチの再作成）。",
    },
    "unknown": {
        "label": "分類不能",
        "retry": "manual_review",
        "hint": "人手または上位ロジックでの判断が必要。",
    },
}

# パターン表: (error_type, 正規表現, 行番号のグループ)
_PATTERNS = [
    ("file_not_found", re.compile(r"No such file or directory|file .* not found|cannot find file", re.I), None),
    ("whitespace_error", re.compile(r"whitespace error|trailing whitespace|space mismatch|indentation", re.I), None),
    ("hunk_line_mismatch", re.compile(r"hunk.*\[(\d+)(?:,\d+)?\]|line (\d+) is bad|mismatch at line (\d+)", re.I), 1),
    ("context_mismatch", re.compile(r"patch does not apply|context mismatch|Failed hunk|Hunk #(\d+) FAILED", re.I), 1),
    ("apply_conflict", re.compile(r"already applied|Reversed (or previously applied) patch|conflict", re.I), None),
    ("malformed_patch", re.compile(r"No file sections found|malformed|unrecognized input|corrupt patch|Invalid patch", re.I), None),
]

# harness apply_patch 形式の行
_HUNK_FAIL = re.compile(r"^Hunk #(\d+) failed\b.*(?:at line (\d+)|\((\d+)\))?", re.I)
_LINE_FALLBACK = re.compile(r"(?:at|line)\s+(\d+)", re.I)
_FILE_LINE = re.compile(r"---\s+a/(\S+)")


# ---------------------------------------------------------------- データ構造

@dataclass
class PatchError:
    """構造化された 1 件の patch エラー記録。"""
    error_type: str
    message: str
    file: str | None = None
    line: int | None = None
    hunk: int | None = None
    raw: str = ""
    label: str = ""
    retry_action: str = "manual_review"
    hint: str = ""

    def to_dict(self) -> dict:
        return asdict(self)


@dataclass
class StandardizedLog:
    """1 実行分の標準化ログ。JSON として保存・参照する。"""
    schema_version: str = SCHEMA_VERSION
    source: str = ""
    total_lines: int = 0
    error_count: int = 0
    errors: List[PatchError] = field(default_factory=list)
    summary_by_type: dict = field(default_factory=dict)

    def to_dict(self) -> dict:
        d = asdict(self)
        d["errors"] = [e.to_dict() for e in self.errors]
        return d

    def to_json(self, indent: int = 2) -> str:
        return json.dumps(self.to_dict(), ensure_ascii=False, indent=indent)


# ---------------------------------------------------------------- 解析

def classify(message: str) -> str:
    """エラーメッセージの文字列から error_type を判定する。"""
    for etype, pattern, _ in _PATTERNS:
        if pattern.search(message):
            return etype
    return "unknown"


def _first_int(groups: Sequence[str | None]) -> int | None:
    for g in groups:
        if g:
            try:
                return int(g)
            except (TypeError, ValueError):
                continue
    return None


def parse_line(line: str, current_file: str | None) -> PatchError | None:
    """1 行をパースし、patch エラーなら PatchError を返す。エラーでなければ None。"""
    text = line.rstrip("\n")
    if not text.strip():
        return None

    # 差分ヘッダから対象ファイルを把握する
    fm = _FILE_LINE.match(text)
    if fm:
        return None

    # harness apply_patch 形式: "Hunk #1 failed at line 12 (context mismatch)"
    hm = _HUNK_FAIL.search(text)
    if hm:
        hunk = int(hm.group(1))
        line_no = _first_int(hm.groups()[1:])
        if line_no is None:
            line_no = _first_int([m2.group(1) for m2 in _LINE_FALLBACK.finditer(text)])
        etype = classify(text)
        if etype == "unknown":
            etype = "context_mismatch"
        return _make_error(etype, text, current_file, line_no, hunk)

    for etype, pattern, group_idx in _PATTERNS:
        m = pattern.search(text)
        if m:
            line_no = None
            if group_idx:
                line_no = _first_int([m.group(group_idx)])
            if line_no is None:
                line_no = _first_int([m2.group(1) for m2 in _LINE_FALLBACK.finditer(text)])
            return _make_error(etype, text, current_file, line_no)
    return None


def _make_error(etype: str, raw: str, file_: str | None,
                line_no: int | None, hunk: int | None = None) -> PatchError:
    info = ERROR_KINDS.get(etype, ERROR_KINDS["unknown"])
    return PatchError(
        error_type=etype,
        message=raw.strip()[:400],
        file=file_,
        line=line_no,
        hunk=hunk,
        raw=raw.strip(),
        label=info["label"],
        retry_action=info["retry"],
        hint=info["hint"],
    )


def parse_log_text(text: str, source: str = "<text>") -> StandardizedLog:
    """ログ全体（複数行テキスト）を解析して StandardizedLog を作る。"""
    log = StandardizedLog(source=source)
    current_file: str | None = None
    for line in text.splitlines():
        fm = _FILE_LINE.match(line)
        if fm:
            current_file = fm.group(1)
            continue
        err = parse_line(line, current_file)
        if err is not None:
            log.errors.append(err)
    log.total_lines = len(text.splitlines())
    log.error_count = len(log.errors)
    for e in log.errors:
        log.summary_by_type[e.error_type] = log.summary_by_type.get(e.error_type, 0) + 1
    return log


# ---------------------------------------------------------------- 出力

def render_text(log: StandardizedLog) -> str:
    """人間が読める形式（1 行 = 1 エラー、列区切り）。"""
    lines = [
        f"# standardize_patch_error_log v{log.schema_version}",
        f"# source={log.source} lines={log.total_lines} errors={log.error_count}",
        f"{'TYPE':<20} {'FILE':<28} {'LINE':>5} {'HUNK':>4} RETRY",
    ]
    for e in log.errors:
        lines.append(
            f"{e.error_type:<20} {str(e.file or '-'):<28} "
            f"{str(e.line or '-'):>5} {str(e.hunk or '-'):>4} {e.retry_action}"
        )
    if log.summary_by_type:
        lines.append("# summary: " + ", ".join(f"{k}={v}" for k, v in sorted(log.summary_by_type.items())))
    return "\n".join(lines)


def analyze_lines(lines: List[str], source: str) -> StandardizedLog:
    return parse_log_text("\n".join(lines), source)


def _demo() -> StandardizedLog:
    demo = [
        "--- a/src/app/main.kt",
        "Hunk #1 failed at line 42 (context mismatch)",
        "--- a/src/app/util.kt",
        "error: patch does not apply at line 7",
        "sed: can't read src/missing.kt: No such file or directory",
        "error: whitespace error: space mismatch at line 12",
        "apply_patch: error: No file sections found in the patch",
    ]
    return analyze_lines(demo, "<demo>")


def main(argv: List[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="差分適用失敗ログの構造化・標準化")
    ap.add_argument("log_file", nargs="?", help="解析するログファイル（jsonl/txt）。省略時は --demo が必要")
    ap.add_argument("--json", action="store_true", help="JSON 形式で出力")
    ap.add_argument("--out", help="出力ファイル（省略時は標準出力）")
    ap.add_argument("--demo", action="store_true", help="内蔵サンプルで動作確認")
    args = ap.parse_args(argv)

    if args.demo:
        log = _demo()
    elif args.log_file:
        path = Path(args.log_file)
        if not path.exists():
            print(f"ログファイルが見つかりません: {path}", file=sys.stderr)
            return 2
        text = path.read_text(encoding="utf-8", errors="replace")
        if path.suffix == ".jsonl":
            # JSONL 形式: 各行が {"message": ...} または {"stderr": ...}
            lines = []
            for raw in text.splitlines():
                raw = raw.strip()
                if not raw:
                    continue
                try:
                    obj = json.loads(raw)
                    lines.append(obj.get("message") or obj.get("stderr") or raw)
                except json.JSONDecodeError:
                    lines.append(raw)
            log = analyze_lines(lines, str(path))
        else:
            log = parse_log_text(text, str(path))
    else:
        ap.error("ログファイルを指定するか --demo を使ってください")
        return 2

    output = log.to_json() if args.json else render_text(log)
    if args.out:
        Path(args.out).write_text(output + "\n", encoding="utf-8")
    else:
        print(output)
    return 0 if log.error_count >= 0 else 1


if __name__ == "__main__":
    sys.exit(main())
