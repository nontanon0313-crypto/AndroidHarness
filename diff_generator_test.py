# Unified Diff 形式の出力テスト: 修正前/修正後テキストから標準 unified diff 文字列を生成し検証する
"""Generate standard unified diff strings and verify them with test cases."""

import sys
from difflib import SequenceMatcher


def generate_unified_diff(old_text, new_text,
                          fromfile="original", tofile="new",
                          context=3):
    """Return a standard unified diff string (---/+++/@@/-/+/space lines).

    Empty string means "no changes". Line counts follow git style:
    ",1" is omitted for a single line, and an empty range is shown as 0,0.
    """
    old_lines = old_text.splitlines()
    new_lines = new_text.splitlines()

    sm = SequenceMatcher(None, old_lines, new_lines)
    opcodes = [op for op in sm.get_opcodes() if op[0] != "equal"]
    if not opcodes:
        return ""

    # Group opcodes whose gaps are <= 2*context into hunks.
    groups = []
    cur = [opcodes[0]]
    for op in opcodes[1:]:
        prev = cur[-1]
        gap = op[1] - prev[2]  # equal lines between prev end and this start
        if gap <= 2 * context:
            cur.append(op)
        else:
            groups.append(cur)
            cur = [op]
    groups.append(cur)

    out = ["--- " + fromfile, "+++ " + tofile]

    for group in groups:
        first, last = group[0], group[-1]
        i_start = max(0, first[1] - context)
        i_end = min(len(old_lines), last[2] + context)
        j_start = max(0, first[3] - context)
        j_end = min(len(new_lines), last[4] + context)

        body = []
        old_count = 0
        new_count = 0
        oi, nj = i_start, j_start
        # opcodes intersecting this hunk range
        for tag, a1, a2, b1, b2 in sm.get_opcodes():
            if tag == "equal":
                # print equal lines overlapping [oi, ...) up to the range end
                take_old = min(a2, i_end)
                take_new = min(b2, j_end)
                for k in range(oi, take_old):
                    body.append(" " + old_lines[k])
                    old_count += 1
                    new_count += 1
                oi, nj = take_old, take_new
            else:
                # pure insert at/after the hunk end still belongs to the hunk
                # only when inside the j range; clip everything to the range
                a1c, a2c = max(a1, i_start), min(a2, i_end)
                b1c, b2c = max(b1, j_start), min(b2, j_end)
                if a2c > a1c:
                    for k in range(a1c, a2c):
                        body.append("-" + old_lines[k])
                        old_count += 1
                if b2c > b1c:
                    for k in range(b1c, b2c):
                        body.append("+" + new_lines[k])
                        new_count += 1
                # never move oi/nj backwards (opcodes after the hunk)
                oi, nj = max(oi, a2c), max(nj, b2c)
        # trailing equal tail inside the range (in case loop ended early)
        for k in range(oi, i_end):
            body.append(" " + old_lines[k])
            old_count += 1
            new_count += 1

        old_pos = i_start + 1 if old_count else 0
        new_pos = j_start + 1 if new_count else 0
        out.append("@@ -%s +%s @@" % (
            _range(old_pos, old_count), _range(new_pos, new_count)))
        out.extend(body)

    return "\n".join(out) + "\n"


def _range(pos, count):
    if count == 1:
        return str(pos)
    return "%d,%d" % (pos, count)


# ---------------------------------------------------------------- tests

def _check(name, got, expected):
    if got != expected:
        print("case %s: FAIL" % name)
        print("expected:\n%r" % expected)
        print("got:\n%r" % got)
        raise AssertionError("case %s failed" % name)
    print("case %s: PASS" % name)


def main():
    # 1) single line change
    _check("1-single-change",
           generate_unified_diff("a\nb\nc\n", "a\nB\nc\n"),
           "--- original\n+++ new\n@@ -1,3 +1,3 @@\n a\n-b\n+B\n c\n")

    # 2) line addition at end
    _check("2-addition",
           generate_unified_diff("x\n", "x\ny\n"),
           "--- original\n+++ new\n@@ -1 +1,2 @@\n x\n+y\n")

    # 3) line deletion at start
    _check("3-deletion",
           generate_unified_diff("x\ny\n", "y\n"),
           "--- original\n+++ new\n@@ -1,2 +1 @@\n-x\n y\n")

    # 4) no changes -> empty string
    _check("4-no-change",
           generate_unified_diff("same\nlines\n", "same\nlines\n"),
           "")

    # 5) two separated changes -> two hunks (gap > 2*context)
    old = "\n".join("l%d" % i for i in range(1, 11)) + "\n"
    new = old.replace("l1\n", "L1\n").replace("l10\n", "L10\n")
    diff = generate_unified_diff(old, new)
    expected = (
        "--- original\n+++ new\n"
        "@@ -1,4 +1,4 @@\n"
        "-l1\n+L1\n"
        " l2\n l3\n l4\n"
        "@@ -7,4 +7,4 @@\n"
        " l7\n l8\n l9\n"
        "-l10\n+L10\n"
    )
    _check("5-two-hunks", diff, expected)

    # 6) empty old file -> pure addition
    _check("6-empty-old",
           generate_unified_diff("", "hello\n"),
           "--- original\n+++ new\n@@ -0,0 +1 @@\n+hello\n")

    # 7) empty new file -> pure deletion
    _check("7-empty-new",
           generate_unified_diff("bye\n", ""),
           "--- original\n+++ new\n@@ -1 +0,0 @@\n-bye\n")

    # 8) structure check: every line starts with a valid prefix
    diff = generate_unified_diff("a\nb\n", "a\nc\n")
    lines = diff.splitlines()
    assert lines[0].startswith("--- ") and lines[1].startswith("+++ "), lines
    assert lines[2].startswith("@@ -") and lines[2].endswith(" @@"), lines
    assert all(l[0] in " +-" for l in lines[3:]), lines
    print("case 8-structure: PASS")

    # 9) custom file names
    _check("9-custom-names",
           generate_unified_diff("a\n", "b\n", fromfile="old.txt",
                                 tofile="new.txt"),
           "--- old.txt\n+++ new.txt\n@@ -1 +1 @@\n-a\n+b\n")

    print("OK")
    return 0


if __name__ == "__main__":
    sys.exit(main())
