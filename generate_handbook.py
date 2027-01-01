# generate_handbook.py: 名前と手順の説明からハンドブックをテンプレートから生成する CLI スクリプト
"""Handbook skeleton generator.

takes a name and a step description, copies the template file, replaces
placeholders with the provided values, and writes the new handbook to the
designated output directory.

Usage:
    python3 generate_handbook.py --name "Deploy Guide" --steps "1. ... 2. ..."
    python3 generate_handbook.py -n "Deploy" -s "step text" -o handbooks -t templates/handbook_template.md

If the template file does not exist, a built-in skeleton template is used.
"""

from __future__ import annotations

import argparse
import datetime
import re
import sys
from pathlib import Path

DEFAULT_TEMPLATE = Path("templates/handbook_template.md")
DEFAULT_OUTPUT_DIR = Path("handbooks")

# Placeholders replaced in the template.
PLACEHOLDER_NAME = "{{NAME}}"
PLACEHOLDER_STEPS = "{{STEPS}}"
PLACEHOLDER_DATE = "{{DATE}}"

# Built-in skeleton used when no template file is found. Keeps the script
# self-contained so it works in a fresh checkout.
BUILTIN_TEMPLATE = """\
# Handbook: {{NAME}}

作成日: {{DATE}}

## 目的

{{NAME}} の手順を一元管理し、一貫した運用を行うためのハンドブック。

## 手順

{{STEPS}}

## 関連ドキュメント

- （追記してください）
""".rstrip() + "\n"


def build_parser() -> argparse.ArgumentParser:
    """Return the command-line argument parser."""
    parser = argparse.ArgumentParser(
        prog="generate_handbook.py",
        description=(
            "Generate a handbook from a template by replacing {{NAME}} and "
            "{{STEPS}} placeholders."
        ),
    )
    parser.add_argument(
        "-n", "--name",
        required=True,
        help="Handbook name (replaces {{NAME}} in the template).",
    )
    parser.add_argument(
        "-s", "--steps",
        required=True,
        help="Step description text (replaces {{STEPS}} in the template).",
    )
    parser.add_argument(
        "-t", "--template",
        type=Path,
        default=DEFAULT_TEMPLATE,
        help=(
            "Path to the template file "
            f"(default: {DEFAULT_TEMPLATE}). Falls back to a built-in "
            "skeleton if the file does not exist."
        ),
    )
    parser.add_argument(
        "-o", "--output-dir",
        type=Path,
        default=DEFAULT_OUTPUT_DIR,
        help=(
            "Directory the generated handbook is written to "
            f"(default: {DEFAULT_OUTPUT_DIR}). Created if missing."
        ),
    )
    parser.add_argument(
        "--force",
        action="store_true",
        help="Overwrite the output file if it already exists.",
    )
    return parser


def slugify(name: str) -> str:
    """Turn a handbook name into a safe filename stem.

    Keeps alphanumerics, dashes and underscores; spaces become underscores;
    everything else is dropped. An empty result falls back to "handbook".
    """
    slug = re.sub(r"[^0-9A-Za-z\-_]+", "_", name.strip()).strip("_")
    return slug or "handbook"


def render_template(template_text: str, name: str, steps: str, date: str) -> str:
    """Replace placeholders in template_text and return the result.

    Unknown placeholders of the form {{...}} are left untouched so custom
    templates keep working.
    """
    return (
        template_text
        .replace(PLACEHOLDER_NAME, name)
        .replace(PLACEHOLDER_STEPS, steps)
        .replace(PLACEHOLDER_DATE, date)
    )


def load_template(template_path: Path) -> tuple[str, bool]:
    """Read the template file; fall back to the built-in skeleton.

    Returns (template_text, used_builtin).
    """
    if template_path.is_file():
        return template_path.read_text(encoding="utf-8"), False
    print(
        f"warning: template '{template_path}' not found; "
        "using built-in skeleton template",
        file=sys.stderr,
    )
    return BUILTIN_TEMPLATE, True


def write_handbook(
    output_dir: Path,
    name: str,
    steps: str,
    template_path: Path,
    force: bool = False,
) -> Path:
    """Render the handbook and write it to output_dir. Returns the path."""
    template_text, _used_builtin = load_template(template_path)
    today = datetime.date.today().isoformat()
    content = render_template(template_text, name, steps, today)

    output_dir.mkdir(parents=True, exist_ok=True)
    out_path = output_dir / f"{slugify(name)}_handbook.md"
    if out_path.exists() and not force:
        raise FileExistsError(
            f"{out_path} already exists (use --force to overwrite)"
        )
    out_path.write_text(content, encoding="utf-8")
    return out_path


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    if not args.name.strip():
        print("error: --name must not be empty", file=sys.stderr)
        return 2
    if not args.steps.strip():
        print("error: --steps must not be empty", file=sys.stderr)
        return 2
    try:
        out_path = write_handbook(
            args.output_dir, args.name, args.steps, args.template, args.force
        )
    except FileExistsError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    except OSError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    print(f"handbook written: {out_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
