# パッチ適用シミュレータ: 実ファイルを壊さず一時ディレクトリで unified diff を適用し結果を検証する。
import os
import re
import shutil
import tempfile

HUNK_RE = re.compile(r"^@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@")


class PatchError(Exception):
    """パッチの解析・適用に失敗した場合に送出する。"""


def parse_patch(patch_text):
    """unified diff 形式のテキストを hunk リストにパースする。"""
    lines = patch_text.splitlines()
    hunks = []
    i = 0
    while i < len(lines):
        m = HUNK_RE.match(lines[i])
        if not m:
            i += 1
            continue
        old_start = int(m.group(1))
        new_start = int(m.group(3))
        body = []
        i += 1
        while i < len(lines):
            ln = lines[i]
            if ln.startswith("@@") or ln.startswith("diff ") or ln.startswith("--- "):
                break
            if ln.startswith("+") or ln.startswith("-") or ln.startswith(" ") or ln == "":
                body.append(ln)
                i += 1
            else:
                break
        hunks.append({"old_start": old_start, "new_start": new_start, "body": body})
    if not hunks:
        raise PatchError("no hunks found in patch")
    return hunks


def apply_hunks(source_lines, hunks):
    """各行リストに hunk を順に適用し、新しい行リストを返す。"""
    out = []
    pos = 0  # 0-based index into source_lines
    for hunk in hunks:
        start = hunk["old_start"] - 1
        if start < pos:
            raise PatchError("hunks out of order or overlapping")
        # 適用位置を文脈一致で少しだけ前後に探す（ズレ許容）
        found = None
        for delta in range(0, 5):
            for cand in (start + delta, start - delta):
                if cand < 0 or cand > len(source_lines):
                    continue
                if _context_matches(source_lines, cand, hunk["body"]):
                    found = cand
                    break
            if found is not None:
                break
        if found is None:
            raise PatchError("hunk context not found at line %d" % hunk["old_start"])
        # 旧行を消費しつつ、新規行を出力
        out.extend(source_lines[pos:found])
        consumed = 0
        for ln in hunk["body"]:
            if ln.startswith("-"):
                if found + consumed >= len(source_lines) or source_lines[found + consumed] != ln[1:]:
                    raise PatchError("deleted line mismatch at line %d" % (found + consumed + 1))
                consumed += 1
            elif ln.startswith("+"):
                out.append(ln[1:])
            else:  # context (" " or empty line)
                idx = found + consumed
                ctx = ln[1:] if ln.startswith(" ") else ""
                if idx >= len(source_lines) or source_lines[idx] != ctx:
                    raise PatchError("context line mismatch at line %d" % (idx + 1))
                out.append(source_lines[idx])
                consumed += 1
        pos = found + consumed
    out.extend(source_lines[pos:])
    return out


def _context_matches(source_lines, start, body):
    """source_lines[start] 付近で hunk の文脈行が一致するか判定する。"""
    consumed = 0
    for ln in body:
        if ln.startswith("+"):
            continue
        idx = start + consumed
        # "-" 行と " " 文脈行は先頭の記号を除いた内容で比較する
        if ln[:1] in (" ", "-"):
            ctx = ln[1:]
        else:  # 空行（パッチ上は先頭空白なし）
            ctx = ln
        if idx >= len(source_lines) or source_lines[idx] != ctx:
            return False
        consumed += 1
    return True


def simulate(target_path, patch_path):
    """target_path に patch_path を一時ディレクトリ上で適用し、検証結果の文字列を返す。

    成功時: 出力に "SUCCESS" を含む。失敗時: "FAILURE: ..." を返す（例外は投げない）。
    """
    if not os.path.isfile(target_path):
        return "FAILURE: target file not found: %s" % target_path
    if not os.path.isfile(patch_path):
        return "FAILURE: patch file not found: %s" % patch_path

    scratch = os.path.join(".harness-scratch")
    os.makedirs(scratch, exist_ok=True)
    tmpdir = tempfile.mkdtemp(prefix="patchsim_", dir=scratch)
    try:
        copied = os.path.join(tmpdir, os.path.basename(target_path))
        shutil.copyfile(target_path, copied)

        with open(copied, "r", encoding="utf-8") as f:
            source_lines = f.read().splitlines()
        with open(patch_path, "r", encoding="utf-8") as f:
            hunks = parse_patch(f.read())
        new_lines = apply_hunks(source_lines, hunks)

        result = "\n".join(new_lines) + "\n"
        with open(copied, "w", encoding="utf-8") as f:
            f.write(result)

        # 検証 1: 結果が有効な Python としてコンパイルできるか
        try:
            compile(result, copied, "exec")
        except SyntaxError as e:
            return "FAILURE: patched result is not valid Python: %s" % e

        # 検証 2: 元ファイルと differed かつ 全 hunk が消費されたか
        if new_lines == source_lines:
            return "FAILURE: patch changed nothing"

        return (
            "SUCCESS: patch simulated OK (%d hunks, %d -> %d lines); "
            "result verified at %s" % (len(hunks), len(source_lines), len(new_lines), copied)
        )
    except PatchError as e:
        return "FAILURE: %s" % e
    finally:
        shutil.rmtree(tmpdir, ignore_errors=True)


if __name__ == "__main__":
    import sys

    if len(sys.argv) == 3:
        print(simulate(sys.argv[1], sys.argv[2]))
    else:
        print("usage: python3 patch_simulator.py <target_file> <patch_file>")
