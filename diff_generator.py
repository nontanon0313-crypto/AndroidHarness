# 役割: 修正前・修正後の文字列から標準 Unified Diff 形式の差分文字列を生成するプロトタイプ
"""Unified diff generator (no external libraries).

Public API:
    generate_unified_diff(old: str, new: str,
                          old_name: str = "original",
                          new_name: str = "new",
                          context: int = 3) -> str

出力形式:
    --- original
    +++ new
    @@ -old_start,old_len +new_start,new_len @@
     unchanged line
    -removed line
    +added line

 Counts of 1 are omitted (git style), e.g. ``@@ -1 +1 @@``.
 Identical inputs produce an empty string (no differences).
"""

from difflib import SequenceMatcher


def _split_lines(text: str) -> list[str]:
    """Split text into lines keeping line endings as part of each line.

    A trailing newline does not create an extra empty element.
    """
    if text == "":
        return []
    lines = text.splitlines(keepends=True)
    # Normalize: every emitted line ends with "\n" so diff body lines
    # never glue together (handles missing trailing newline in input).
    return [ln if ln.endswith("\n") else ln + "\n" for ln in lines]


def _count_str(n: int, start: int) -> str:
    """Return ',n' suffix for hunk header; omit when n == 1 (git style)."""
    if n == 1:
        return ""
    return f",{n}"


def _make_hunk_header(old_start: int, old_len: int,
                      new_start: int, new_len: int) -> str:
    o = old_start if old_len > 0 else 0
    n = new_start if new_len > 0 else 0
    return (f"@@ -{o}{_count_str(old_len, o)} "
            f"+{n}{_count_str(new_len, n)} @@")


def generate_unified_diff(old: str, new: str,
                          old_name: str = "original",
                          new_name: str = "new",
                          context: int = 3) -> str:
    """Generate a unified diff string between old and new text.

    Args:
        old: original text.
        new: modified text.
        old_name: label for the '---' header line.
        new_name: label for the '+++' header line.
        context: number of unchanged context lines around each change.

    Returns:
        Unified diff string, or "" when the inputs are identical.
    """
    old_lines = _split_lines(old)
    new_lines = _split_lines(new)

    matcher = SequenceMatcher(None, old_lines, new_lines, autojunk=False)
    opcodes = matcher.get_opcodes()

    # Collect change regions; merge ones whose gap is <= 2*context.
    changes = []
    for tag, i1, i2, j1, j2 in opcodes:
        if tag == "equal":
            continue
        changes.append((tag, i1, i2, j1, j2))
    if not changes:
        return ""

    regions = []
    for change in changes:
        tag, i1, i2, j1, j2 = change
        if regions:
            prev = regions[-1]
            # gap in old lines between previous region end and this start
            gap = i1 - prev[2]
            if gap <= 2 * context:
                regions[-1] = (prev[0], prev[1], i2, prev[3], j2)
                continue
        regions.append(list(change))

    out: list[str] = [f"--- {old_name}\n", f"+++ {new_name}\n"]
    for region in regions:
        tag, i1, i2, j1, j2 = region
        hunk_old = old_lines[max(0, i1 - context):i2 + context]
        hunk_new = new_lines[max(0, j1 - context):j2 + context]
        old_start = max(0, i1 - context) + 1
        new_start = max(0, j1 - context) + 1

        out.append(_make_hunk_header(old_start, len(hunk_old),
                                     new_start, len(hunk_new)) + "\n")

        # Walk the opcodes that intersect this region to emit context lines.
        pos_i = max(0, i1 - context)
        pos_j = max(0, j1 - context)
        region_end_i = i2 + context
        region_end_j = j2 + context
        for ot, oi1, oi2, oj1, oj2 in opcodes:
            if oi2 <= pos_i and oj2 <= pos_j:
                continue
            # emit equal part before the change (if within region)
            if ot == "equal":
                emit_end_i = min(oi2, region_end_i)
                for k in range(max(pos_i, oi1), emit_end_i):
                    out.append(" " + old_lines[k])
                pos_i = emit_end_i
                pos_j = max(pos_j, oj1)
                if pos_i >= region_end_i and pos_j >= region_end_j:
                    break
                continue
            # a change inside the region
            if oi1 >= region_end_i:
                break
            for k in range(max(pos_i, oi1), min(oi2, region_end_i)):
                out.append("-" + old_lines[k])
            for k in range(max(pos_j, oj1), min(oj2, region_end_j)):
                out.append("+" + new_lines[k])
            pos_i = max(pos_i, oi2)
            pos_j = max(pos_j, oj2)
            if pos_i >= region_end_i and pos_j >= region_end_j:
                break
    return "".join(out)


if __name__ == "__main__":
    demo_old = "line1\nline2\nline3\n"
    demo_new = "line1\nline2 modified\nline3\nline4\n"
    print(generate_unified_diff(demo_old, demo_new))
