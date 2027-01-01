#!/usr/bin/env python3
"""push の前に、仕様サイトのページ（docs/wiki/pages/*.md）の files に書いた実装が
ページより新しく変わっていないかを確かめ、あれば止める（違和感 wiki_stale の再発防止）。"""
import os, re, subprocess, sys
ROOT = subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True).stdout.strip()
def page_ct(path):
    out = subprocess.run(["git", "-C", ROOT, "log", "-1", "--format=%ct", "--", path], capture_output=True, text=True).stdout.strip()
    return int(out or 0)
def ct(path):
    for line in subprocess.run(["git", "-C", ROOT, "log", "-20", "--format=%ct %s", "--", path], capture_output=True, text=True).stdout.splitlines():
        c, _, subj = line.partition(" ")
        if "記録だけ" not in subj:
            return int(c)
    return 0
bad = []
d = os.path.join(ROOT, "docs/wiki/pages")
for f in sorted(os.listdir(d)):
    if not f.endswith(".md"):
        continue
    m = re.search(r"^files:\s*\[(.*?)\]", open(os.path.join(d, f), encoding="utf-8").read(), re.M)
    if not m:
        continue
    pt = page_ct(f"docs/wiki/pages/{f}")
    newer = [x.strip() for x in m[1].split(",") if x.strip() and ct(x.strip()) > pt]
    if newer:
        bad.append(f"{f}: {', '.join(newer)}")
if bad:
    print("仕様サイトのページを直していません（同じコミットで直してください）：\n  " + "\n  ".join(bad))
    sys.exit(1)
