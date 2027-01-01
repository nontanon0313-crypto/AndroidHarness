# 役割: self.diff_preview の互換エイリアス（tests/test_diff_preview.py からの import 用）。
from self.diff_preview import (  # noqa: F401
    DEMO_DIFF,
    check_hunk_applies,
    parse_hunks,
    preview,
    diff_two_files,
)
