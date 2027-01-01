#!/usr/bin/env python3
# 役割: 手順書 Markdown に書かれたファイル名とコマンド名を抜き出し、作業場所での実在を確かめて無いものを list 表示する
"""Check handbook file/command references.

Extracts references from Markdown text and verifies that they exist:

* File references: tokens that look like relative paths with a known
  extension (``docs/NOTE.md``, ``tools/tool.py`` ...).  Checked against
  the working directory (``--base``, default: current directory).
* Command references: fenced/inline code spans whose first word is a
  known shell command (``python3 ...``, ``git ...`` ...).  Checked with
  ``shutil.which`` against PATH.

Missing references are printed as a list (``MISSING FILE ...`` /
``MISSING COMMAND ...``).  Exit status is 1 when anything is missing,
0 otherwise ("OK").

Usage:
    python3 tools/check_handbook_refs.py FILE [FILE ...] [--base DIR]
"""

from __future__ import annotations

import argparse
import re
import shutil
import sys
from collections import namedtuple
from pathlib import Path

# A single extracted reference: kind ("file" or "command") and the name.
Ref = namedtuple("Ref", "kind name")

# Known shell commands that may appear as the first word of a code span.
KNOWN_COMMANDS = {
    "python", "python3", "pip", "pip3", "bash", "sh", "dash", "git",
    "ls", "cat", "grep", "rg", "sed", "awk", "gawk", "make", "pytest",
    "diff", "find", "node", "npm", "java", "curl", "tar", "gzip", "unzip",
    "cp", "mv", "rm", "mkdir", "touch", "chmod", "echo", "sort", "uniq",
    "wc", "head", "tail", "jq",
}

# Known file extensions used to spot path-like tokens.
_FILE_EXTS = (
    "md", "py", "sh", "txt", "json", "yaml", "yml", "toml", "cfg", "ini",
    "csv", "tsv", "log", "patch", "diff", "lock", "html", "xml",
)

_CODE_SPAN_RE = re.compile(r"`([^`\n]+)`")
_FENCE_RE = re.compile(r"^\s*(```|~~~)")
_PATH_RE = re.compile(
    r"(?<![\w./:-])((?:[\w.-]+/)*[\w.-]+\.(?:" + "|".join(_FILE_EXTS) + r"))(?![\w-])"
)
_URL_RE = re.compile(r"[a-zA-Z][a-zA-Z0-9+.-]*://")


def extract_refs(text):
    """Return a sorted, deduplicated list of Ref found in Markdown text."""
    refs = set()

    # Command references: code spans that look like a command line.
    for span in _CODE_SPAN_RE.findall(text):
        tokens = span.strip().split()
        if not tokens:
            continue
        first_word = re.sub(r"^[\./~]+", "", tokens[0])
        if not re.fullmatch(r"[A-Za-z][A-Za-z0-9_-]*", first_word):
            continue
        looks_like_path = Path(first_word).suffix.lstrip(".") in _FILE_EXTS
        if looks_like_path:
            continue
        known = first_word in KNOWN_COMMANDS
        command_line = len(tokens) > 1
        if known or command_line:
            # Unknown single words alone are skipped; anything that looks
            # like a "command [arguments]" line is checked as a command.
            refs.add(Ref("command", first_word))

    # File references: path-like tokens with a known extension.
    for match in _PATH_RE.finditer(text):
        name = match.group(1)
        if _URL_RE.search(text[max(0, match.start() - 8):match.start() + 1]):
            continue  # part of a URL
        if name.startswith(("http://", "https://", "ftp://")):
            continue
        refs.add(Ref("file", name))

    return sorted(refs, key=lambda ref: (ref.kind, ref.name))


def check_ref(ref, base_dir="."):
    """Return True when the reference exists in the working place."""
    if ref.kind == "command":
        return shutil.which(ref.name) is not None
    return (Path(base_dir) / ref.name).exists()


def find_missing(text, base_dir="."):
    """Return the list of refs in text that do not exist (sorted)."""
    return [ref for ref in extract_refs(text) if not check_ref(ref, base_dir)]


def check_file(path, base_dir="."):
    """Read a Markdown file and return its list of missing refs."""
    text = Path(path).read_text(encoding="utf-8")
    return find_missing(text, base_dir=base_dir)


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="手順書に書かれたファイル名・コマンド名の実在を確認する")
    parser.add_argument("paths", nargs="+", help="検査する Markdown ファイル")
    parser.add_argument("--base", default=".",
                        help="ファイル参照の実在を確認する作業場所（既定: カレント）")
    args = parser.parse_args(argv)

    missing = []
    for path in args.paths:
        try:
            for ref in check_file(path, base_dir=args.base):
                missing.append((path, ref))
        except OSError as exc:
            print(f"{path}: ERROR: {exc}", file=sys.stderr)
            missing.append((path, Ref("file", "< unreadable file >")))

    if missing:
        print(f"不足している参照: {len(missing)} 件")
        for path, ref in missing:
            label = "MISSING COMMAND" if ref.kind == "command" else "MISSING FILE"
            print(f"{label} {ref.name} (参照元: {path})")
        return 1

    print("OK: all references found.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
