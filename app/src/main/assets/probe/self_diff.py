#!/usr/bin/env python3
"""自分の直しの差分を作る（段階 2-1b-2。実行用アプリの中で動かす。ネットは使わない）。
使い方: python3 self_diff.py [base.zip] [self_dir]   （既定は .harness-probe/self-base.zip と self）
・元の版の zip（self_unpack.py が残した self-base.zip）と self/ を比べ、git diff と同じ形（diff --git a/x b/x）で標準出力に出す。
・判定側（SelfPatchProposer）はこの出力を決まり（SelfPatchRules）に当ててから提案を出す。
・.harness-self.json・.git・build などは比べない。文字で読めないファイルは「Binary files differ」とだけ書く。
"""
import difflib, os, sys, zipfile

SKIP_DIRS = {".git", "build", ".gradle", "node_modules", "__pycache__"}
SKIP_FILES = {".harness-self.json"}
# self_unpack.py と同じ値にすること（写しに置いた場所だけを比べる。置いていないファイルを消したと見なさない）。
INCLUDE = (
    "app/src/main/java/com/androidharness/app/agent/",
    "app/src/main/java/com/androidharness/app/automation/",
    "app/src/main/java/com/androidharness/app/tools/",
    "app/src/main/assets/product/",
    "app/src/main/assets/probe/",
    "scripts/",
    "docs/autonomy/",
    "docs/wiki/pages/",
    "docs/CODEMAP.md",
)


def included(rel):
    return any(rel == p or (p.endswith("/") and rel.startswith(p)) for p in INCLUDE)


def base_files(zp):
    out = {}
    with zipfile.ZipFile(zp) as z:
        for info in z.infolist():
            parts = info.filename.split("/", 1)
            if len(parts) < 2 or not parts[1] or info.is_dir():
                continue
            out[parts[1]] = z.read(info)
    return out


def work_files(root):
    out = {}
    for d, dirs, files in os.walk(root):
        dirs[:] = [x for x in dirs if x not in SKIP_DIRS]
        for f in files:
            rel = os.path.relpath(os.path.join(d, f), root).replace(os.sep, "/")
            if rel in SKIP_FILES:
                continue
            with open(os.path.join(d, f), "rb") as h:
                out[rel] = h.read()
    return out


def text(b):
    try:
        return b.decode("utf-8").splitlines(keepends=True)
    except UnicodeDecodeError:
        return None


def main():
    zp = sys.argv[1] if len(sys.argv) > 1 else ".harness-probe/self-base.zip"
    root = sys.argv[2] if len(sys.argv) > 2 else "self"
    a, b = base_files(zp), work_files(root)
    a = {k: v for k, v in a.items() if not (set(k.split("/")[:-1]) & SKIP_DIRS) and included(k)}
    b = {k: v for k, v in b.items() if included(k)}
    changed = 0
    for path in sorted(set(a) | set(b)):
        old, new = a.get(path), b.get(path)
        if old == new:
            continue
        changed += 1
        sys.stdout.write(f"diff --git a/{path} b/{path}\n")
        ot, nt = text(old or b""), text(new or b"")
        if ot is None or nt is None:
            sys.stdout.write(f"Binary files a/{path} and b/{path} differ\n")
            continue
        fa = f"a/{path}" if old is not None else "/dev/null"
        fb = f"b/{path}" if new is not None else "/dev/null"
        for line in difflib.unified_diff(ot, nt, fa, fb, n=3):
            sys.stdout.write(line if line.endswith("\n") else line + "\n\\ No newline at end of file\n")
    sys.stderr.write(f"changed {changed}\n")


if __name__ == "__main__":
    main()
