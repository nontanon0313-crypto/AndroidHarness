#!/usr/bin/env python3
# 役割: ハンドブックの必須セクション見出し（目的・手順・関連ドキュメント）の存在を自動検証する単体テスト
"""Handbook structure validation tests.

Reads the handbook template (templates/handbook_template.md) and every
generated handbook file, and asserts that the three required section
headings are present:

    ## 目的
    ## 手順
    ## 関連ドキュメント

If any section is missing, the test fails with a descriptive message that
names the file and the missing heading(s), so broken handbooks are caught
before merge.
"""

from __future__ import annotations

import os
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

# The three section headings every handbook must contain.
REQUIRED_SECTIONS = ("## 目的", "## 手順", "## 関連ドキュメント")

# Canonical template used to generate handbooks (generate_handbook.py).
TEMPLATE_PATH = ROOT / "templates" / "handbook_template.md"

# Default directory of generated handbooks; override with HANDBOOK_DIR.
DEFAULT_HANDBOOK_DIR = ROOT / "handbooks"


def handbook_search_dirs() -> list[Path]:
    """Directories to scan for generated handbook files.

    The HANDBOOK_DIR environment variable (os.pathsep-separated) takes
    precedence; otherwise the default 'handbooks' directory next to the
    workspace root is used when it exists.
    """
    env_value = os.environ.get("HANDBOOK_DIR", "")
    dirs = [
        Path(p) for p in env_value.split(os.pathsep) if p.strip()
    ] if env_value.strip() else []
    if not dirs and DEFAULT_HANDBOOK_DIR.is_dir():
        dirs.append(DEFAULT_HANDBOOK_DIR)
    return dirs


def find_missing_sections(text: str) -> list[str]:
    """Return the required section headings absent from the handbook text.

    A heading counts as present when it appears as its own line (Markdown
    heading), so incidental mentions inside body text do not hide a missing
    section.
    """
    lines = {line.strip() for line in text.splitlines()}
    return [heading for heading in REQUIRED_SECTIONS if heading not in lines]


def assert_sections_present(test: unittest.TestCase, path: Path, text: str) -> None:
    """Fail with a descriptive message listing any missing section headings."""
    missing = find_missing_sections(text)
    test.assertEqual(
        missing,
        [],
        (
            f"{path} does not satisfy the handbook structure requirement: "
            f"missing required section heading(s) {missing}. "
            f"Every handbook must contain the sections {list(REQUIRED_SECTIONS)}."
        ),
    )


class TestHandbookTemplateStructure(unittest.TestCase):
    """The template itself must define all three section headings."""

    def test_template_file_exists(self) -> None:
        self.assertTrue(
            TEMPLATE_PATH.is_file(),
            f"handbook template not found at {TEMPLATE_PATH}; "
            "generate_handbook.py falls back to its built-in skeleton, "
            "but the repository template must exist for validation.",
        )

    def test_template_has_required_sections(self) -> None:
        text = TEMPLATE_PATH.read_text(encoding="utf-8")
        assert_sections_present(self, TEMPLATE_PATH, text)


class TestGeneratedHandbooksStructure(unittest.TestCase):
    """Every generated handbook file must contain the three sections."""

    def _handbook_files(self) -> list[Path]:
        files: list[Path] = []
        for directory in handbook_search_dirs():
            if directory.is_dir():
                files.extend(sorted(directory.glob("*.md")))
        return files

    def test_handbook_dir_resolves(self) -> None:
        dirs = handbook_search_dirs()
        if not os.environ.get("HANDBOOK_DIR", "").strip():
            # Without HANDBOOK_DIR a missing default directory is acceptable
            # (no handbooks generated yet); with it set, the path must exist.
            return
        for directory in dirs:
            self.assertTrue(
                directory.is_dir(),
                f"HANDBOOK_DIR points to '{directory}' which is not a directory",
            )

    def test_each_handbook_has_required_sections(self) -> None:
        files = self._handbook_files()
        for path in files:
            with self.subTest(handbook=str(path)):
                text = path.read_text(encoding="utf-8")
                assert_sections_present(self, path, text)


if __name__ == "__main__":
    unittest.main()
