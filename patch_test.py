#!/usr/bin/env python3
"""差分パッチの適用シミュレーション検証：diff パッチを patch コマンドと Python スクリプトの両方で単一ファイルに適用し、結果が期待値と一致するか検証する。"""
import difflib
import os
import re
import shutil
import subprocess
import sys
import tempfile

WORKDIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".harness-scratch", "patch_test")


def make_source() -> str:
    return (
        "def add(a, b):\n"
        "    return a + b\n"
        "\n"
        "\n"
        "def sub(a, b):\n"
        "    return a - b\n"
    )


def make_modified() -> str:
    return (
        "def add(a, b):\n"
        "    return a + b\n"
        "\n"
        "\n"
        "def sub(a, b):\n"
        "    return a - b\n"
        "\n"
        "\n"
        "def mul(a, b):\n"
        "    return a * b\n"
        "\n"
    )


def build_unified_diff(original: str, modified: str, filename: str) -> str:
    return "".join(
        difflib.unified_diff(
            original.splitlines(keepends=True),
            modified.splitlines(keepends=True),
            fromfile=f"a/{filename}",
            tofile=f"b/{filename}",
        )
    )


def validate_patch_text(patch_text: str) -> bool:
    # diff テキストが変更を表す行（+ / - で始まる行）を含まない場合は無効（--dry-run は成功する罠）
    if not any(
        line.startswith("+") and not line.startswith("+++")
        or line.startswith("-") and not line.startswith("---")
        for line in patch_text.splitlines()
    ):
        return False
    return "+++" in patch_text and "@@" in patch_text


def apply_with_patch_cmd(cwd: str, target: str, patch_text: str) -> bool:
    patch_file = os.path.join(cwd, "apply.patch")
    with open(patch_file, "w") as f:
        f.write(patch_text)
    r = subprocess.run(
        ["patch", "--dry-run", "-p1", "-i", patch_file, target],
        cwd=cwd, capture_output=True, text=True,
    )
    if r.returncode != 0:
        print(f"  [patch cmd] dry-run failed: {r.stdout}{r.stderr}")
        return False
    r = subprocess.run(
        ["patch", "-p1", "-i", patch_file, target],
        cwd=cwd, capture_output=True, text=True,
    )
    if r.returncode != 0:
        print(f"  [patch cmd] apply failed: {r.stdout}{r.stderr}")
        return False
    print("  [patch cmd] Applied successfully")
    return True


def apply_with_python(target_abs: str, patch_text: str) -> bool:
    """行単位の置換：unified diff の各 hunk を位置指定で適用する。"""
    if not validate_patch_text(patch_text):
        print("  [python] invalid/empty diff (no +/- lines) -> reject")
        return False
    with open(target_abs) as f:
        old_lines = f.readlines()

    # hunk 列を取得
    hunks = []
    for line in patch_text.splitlines():
        m = re.match(r"@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@(.*)", line)
        if m:
            start = int(m.group(1))
            hunks.append({"body": [], "old_start": start})
        elif hunks and (line.startswith(" ") or line.startswith("+") or line.startswith("-")):
            # hunk body
            hunks[-1]["body"].append(line)

    new_lines = list(old_lines)
    for h in reversed(hunks):
        old_start = h["old_start"] - 1
        old_count = 0
        new_content = []
        for l in h["body"]:
            if l.startswith("-"):
                old_count += 1
            elif l.startswith("+"):
                new_content.append(l[1:] + "\n")
            elif l.startswith(" "):
                new_content.append(l[1:] + "\n")
                old_count += 1
        # 適用
        new_lines[old_start:old_start + old_count] = new_content

    with open(target_abs, "w") as f:
        f.writelines(new_lines)
    print("  [python] Applied successfully")
    return True


def main() -> int:
    if os.path.exists(WORKDIR):
        shutil.rmtree(WORKDIR)
    os.makedirs(WORKDIR)

    target = "sample.py"
    original, modified = make_source(), make_modified()
    patch_text = build_unified_diff(original, modified, target)
    print("Patch text:")
    print(patch_text)

    ok = True
    # 方式 1: patch コマンド
    target1 = os.path.join(WORKDIR, target)
    with open(target1, "w") as f:
        f.write(original)
    r1 = apply_with_patch_cmd(WORKDIR, target, patch_text)
    with open(target1) as f:
        result1 = f.read()
    if result1 == modified:
        print("  [patch cmd] content matches expected")
    else:
        print(f"  [patch cmd] content MISMATCH:\n{result1}")
        ok = False
    ok = ok and r1

    # 方式 2: Python スクリプト（行単位置換）
    target2 = os.path.join(WORKDIR, "sample2.py")
    with open(target2, "w") as f:
        f.write(original)
    r2 = apply_with_python(target2, patch_text)
    with open(target2) as f:
        result2 = f.read()
    if result2 == modified:
        print("  [python] content matches expected")
    else:
        print(f"  [python] content MISMATCH:\n{result2}")
        ok = False
    ok = ok and r2

    # 方式 3: 単純な上書きとの比較（参考）
    target3 = os.path.join(WORKDIR, "sample3.py")
    with open(target3, "w") as f:
        f.write(modified)
    print("  [overwrite] simple overwrite works by definition")

    if ok:
        print("All patch application methods verified. Applied")
        shutil.rmtree(WORKDIR)
        return 0
    else:
        print("Verification FAILED")
        return 1


if __name__ == "__main__":
    sys.exit(main())
