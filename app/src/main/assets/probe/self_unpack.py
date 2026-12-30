#!/usr/bin/env python3
"""自分のソースの zip を作業場所の self/ に展開する（段階 2-1a。ネットは使わない）。
使い方: python3 self_unpack.py <zip> <sha>
・zip の一番上のフォルダ（owner-repo-sha/）を外して self/ に置く。置き換えは self.new に展開してから入れ替える。
・self/.harness-self.json に元の版（sha）と時刻を書く。直しを出す道具（2-1b）はこの版との差を直しとして出す。
・元の版の zip は消さずに self-base.zip として残す（self_diff.py が差分を作るのに使う。ファイル 1 つなので写しの数を増やさない）。
"""
import json, os, shutil, sys, time, zipfile

zp, sha = sys.argv[1], sys.argv[2]
new = "self.new"
shutil.rmtree(new, ignore_errors=True)
n = 0
with zipfile.ZipFile(zp) as z:
    for info in z.infolist():
        parts = info.filename.split("/", 1)
        if len(parts) < 2 or not parts[1] or info.is_dir():
            continue
        rel = parts[1]
        if rel.startswith("/") or ".." in rel.split("/"):
            continue
        dst = os.path.join(new, rel)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        with z.open(info) as src, open(dst, "wb") as out:
            shutil.copyfileobj(src, out)
        n += 1
with open(os.path.join(new, ".harness-self.json"), "w", encoding="utf-8") as f:
    json.dump({"sha": sha, "at": int(time.time()), "files": n,
               "note": "ハーネス自身のソースの写し（main の版 sha）。読んで直してよい。直しは専用の道具で提案として出す（直接 main には入らない）。"}, f, ensure_ascii=False)
shutil.rmtree("self", ignore_errors=True)
os.rename(new, "self")
os.replace(zp, os.path.join(os.path.dirname(zp) or ".", "self-base.zip"))
print("OK", n, sha)
