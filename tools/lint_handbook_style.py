#!/usr/bin/env python3
# 役割: 手順書 Markdown の書き方（手順文の「こと」 endings・見出しの深さ・段落の長さ）を検査する道具
"""Lint handbook Markdown style.

Three style rules are checked (line numbers are 1-based):

* ``END_KOTO``: numbered step items (``1. ...``) must end with こと
  (a trailing 。 is allowed).  Continuation lines of a step are joined
  before the check.
* ``HEADING_DEPTH``: Markdown headings must not be deeper than
  ``--max-heading-depth`` (default 3; ``####`` and beyond are flagged).
* ``LONG_PARAGRAPH``: a paragraph longer than ``--max-paragraph-chars``
  (default 200, counted after removing whitespace) is flagged.

Fenced code blocks are ignored by every rule.  Volume counting (line/word
totals) is intentionally NOT part of this tool; that is a separate job.

Usage:
    python3 tools/lint_handbook_style.py FILE [FILE ...]

Exit status is 1 when any issue is found, 0 otherwise.
"""

from __future__ import annotations

import argparse
import re
import sys
from collections import namedtuple
from pathlib import Path

# Rule codes reported for each issue.
RULE_END_KOTO = "END_KOTO"
RULE_HEADING_DEPTH = "HEADING_DEPTH"
RULE_LONG_PARAGRAPH = "LONG_PARAGRAPH"

DEFAULT_MAX_HEADING_DEPTH = 3
DEFAULT_MAX_PARAGRAPH_CHARS = 200

_FENCE_RE = re.compile(r"^\s*(```|~~~)")
_HEADING_RE = re.compile(r"^(#{1,6})(?:\s+\S.*)?$")
_ORDERED_ITEM_RE = re.compile(r"^\s*\d+[.)]\s+(.*)$")
_BULLET_ITEM_RE = re.compile(r"^\s*[-*+]\s+")
_BLOCKQUOTE_RE = re.compile(r"^\s*>")
_WHITESPACE_RE = re.compile(r"\s+")

# A single reported problem: 1-based line, rule code, human-readable message.
Issue = namedtuple("Issue", "line rule message")


def lint_text(text, name="<text>", max_heading_depth=DEFAULT_MAX_HEADING_DEPTH,
              max_paragraph_chars=DEFAULT_MAX_PARAGRAPH_CHARS):
    """Check Markdown text and return a list of Issue (sorted by line)."""
    issues = []
    lines = text.splitlines()

    in_fence = False
    # Paragraph accumulation state.
    para_start = 0   # 1-based line where the current paragraph starts (0 = none)
    para_chars = 0   # whitespace-free character count of the paragraph
    # Numbered step accumulation state.
    step_start = 0   # 1-based line where the current step item starts (0 = none)
    step_parts = []  # text fragments of the current step item

    def flush_paragraph():
        nonlocal para_start, para_chars
        if para_start:
            if para_chars > max_paragraph_chars:
                issues.append(Issue(
                    para_start, RULE_LONG_PARAGRAPH,
                    f"段落が長すぎます（{para_chars}字 > 上限{max_paragraph_chars}字）"))
            para_start = 0
            para_chars = 0

    def flush_step():
        nonlocal step_start, step_parts
        if step_start:
            joined = "".join(step_parts)
            stripped = joined.rstrip().rstrip("。")
            if not stripped.endswith("こと"):
                preview = joined.strip().replace("\n", " ")[:40]
                issues.append(Issue(
                    step_start, RULE_END_KOTO,
                    f"手順文は「こと」で終わるべきです: {preview}"))
            step_start = 0
            step_parts = []

    for lineno, raw in enumerate(lines, start=1):
        if _FENCE_RE.match(raw):
            flush_paragraph()
            flush_step()
            in_fence = not in_fence
            continue
        if in_fence:
            continue

        heading = _HEADING_RE.match(raw)
        if heading:
            flush_paragraph()
            flush_step()
            depth = len(heading.group(1))
            if depth > max_heading_depth:
                issues.append(Issue(
                    lineno, RULE_HEADING_DEPTH,
                    f"見出しが深すぎます（level {depth} > 上限{max_heading_depth}）"))
            continue

        item = _ORDERED_ITEM_RE.match(raw)
        if item:
            flush_paragraph()
            flush_step()
            step_start = lineno
            step_parts = [item.group(1)]
            continue

        if _BULLET_ITEM_RE.match(raw) or _BLOCKQUOTE_RE.match(raw):
            flush_paragraph()
            flush_step()
            continue

        if not raw.strip():
            flush_paragraph()
            flush_step()
            continue

        if step_start:
            # Plain line right after a step item: continuation of that step.
            step_parts.append(raw.strip())
            continue

        # Plain paragraph text.
        if not para_start:
            para_start = lineno
        para_chars += len(_WHITESPACE_RE.sub("", raw))

    flush_paragraph()
    flush_step()
    issues.sort(key=lambda issue: issue.line)
    return issues


def lint_file(path, max_heading_depth=DEFAULT_MAX_HEADING_DEPTH,
              max_paragraph_chars=DEFAULT_MAX_PARAGRAPH_CHARS):
    """Read a file and lint it; returns a list of Issue."""
    text = Path(path).read_text(encoding="utf-8")
    return lint_text(text, name=str(path),
                     max_heading_depth=max_heading_depth,
                     max_paragraph_chars=max_paragraph_chars)


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="手順書の書き方（こと endings・見出しの深さ・段落長）を検査する")
    parser.add_argument("paths", nargs="+", help="検査する Markdown ファイル")
    parser.add_argument("--max-heading-depth", type=int,
                        default=DEFAULT_MAX_HEADING_DEPTH,
                        help="許可する見出しの最大深さ（既定: 3）")
    parser.add_argument("--max-paragraph-chars", type=int,
                        default=DEFAULT_MAX_PARAGRAPH_CHARS,
                        help="許可する段落の最大文字数（既定: 200）")
    args = parser.parse_args(argv)

    total = 0
    for path in args.paths:
        try:
            issues = lint_file(path,
                               max_heading_depth=args.max_heading_depth,
                               max_paragraph_chars=args.max_paragraph_chars)
        except OSError as exc:
            print(f"{path}: ERROR: {exc}", file=sys.stderr)
            total += 1
            continue
        for issue in issues:
            print(f"{path}:{issue.line}: {issue.rule}: {issue.message}")
        total += len(issues)

    if total:
        print(f"{total} style issue(s) found.")
        return 1
    print("OK: no style issues found.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
