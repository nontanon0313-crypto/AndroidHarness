# safe_rename.py: self/ 内ファイルをテキスト置換で安全に関数名リネームする（バックアップ作成付き）
"""Minimal safe function-rename stub.

Usage: python3 safe_rename.py OLD_NAME NEW_NAME FILE_PATH

FILE_PATH must point inside the self/ directory. The script makes a backup
FILE_PATH.bak before writing the modified file, and replaces only whole-word
occurrences of OLD_NAME with NEW_NAME (word-boundary match so that e.g.
"get" does not corrupt "getter").
"""

import re
import shutil
import sys
from pathlib import Path

SELF_DIR = Path("self")


def backup_path_for(file_path: Path) -> Path:
    """Return the backup path (FILE_PATH.bak) for the given file."""
    return file_path.with_name(file_path.name + ".bak")


def validate_target(file_path: Path) -> None:
    """Ensure the target file exists and lives inside self/."""
    if not file_path.exists() or not file_path.is_file():
        sys.exit(f"error: target file not found: {file_path}")
    try:
        file_path.resolve().relative_to(SELF_DIR.resolve())
    except ValueError:
        sys.exit(f"error: refusing to rename outside self/: {file_path}")


def replace_word(text: str, old_name: str, new_name: str) -> tuple[str, int]:
    """Replace whole-word occurrences of old_name; return (text, count)."""
    pattern = re.compile(r"\b" + re.escape(old_name) + r"\b")
    new_text, count = pattern.subn(new_name, text)
    return new_text, count


def safe_rename(old_name: str, new_name: str, file_path: Path) -> int:
    """Rename occurrences of old_name -> new_name in file_path, with backup.

    Returns the number of replaced occurrences.
    """
    validate_target(file_path)

    original = file_path.read_text(encoding="utf-8")
    new_text, count = replace_word(original, old_name, new_name)

    # Backup before writing anything.
    shutil.copy2(file_path, backup_path_for(file_path))

    if count > 0:
        file_path.write_text(new_text, encoding="utf-8")

    return count


def main(argv: list[str]) -> int:
    if len(argv) != 4:
        print(__doc__)
        return 2

    old_name, new_name, raw_path = argv[1], argv[2], argv[3]
    if not re.fullmatch(r"[A-Za-z_][A-Za-z0-9_]*", old_name) or not re.fullmatch(
        r"[A-Za-z_][A-Za-z0-9_]*", new_name
    ):
        sys.exit("error: old_name and new_name must be valid Python identifiers")

    count = safe_rename(old_name, new_name, Path(raw_path))
    print(f"renamed {old_name} -> {new_name}: {count} occurrence(s) in {raw_path}")
    print(f"backup written to {backup_path_for(Path(raw_path))}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
