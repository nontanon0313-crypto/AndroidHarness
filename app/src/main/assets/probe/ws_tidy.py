#!/usr/bin/env python3
"""共有の作業場所（goal-rsi）のファイル数を確認の写しの上限（2,000）より十分下に保つ（ROADMAP E-3c・[急ぎ]）。
使い方: python3 ws_tidy.py <上限の目安> <残す目安> <動かさない新しさ（時間）>
・確認の写しは .harness-scratch と __pycache__ を写さない（ExecutorVerifier.isDisposableDir）。それ以外のファイル数を数える。
・目安を超えていたら、古いファイルから順に .harness-scratch/archive/<日時>/ へ同じ道筋のまま移す（消さない・戻せる）。
  self/・.git/・.harness-probe/・.ai/ と、新しいファイル（作業中のもの）は動かさない。
・移した一覧を archive の中の moved.txt に書き、結果を 1 行の JSON で出す。
・01/01 利用者「1回限りの道具を作ったのなら、ずっと保存しているとゴミが貯まらないか？」：退避して 7 日たった archive の日付の束は消す。
・12/31 17:26：自分の写しを約 300 にした後も「作業場所が大きすぎます」が続いた。作業場所の直下に作業の残り物が数百ファイルあった。
"""
import json, os, shutil, sys, time

KEEP_PREFIX = ("self/", ".git/", ".harness-probe/", ".ai/")
ARCHIVE_DAYS = 7


def purge_archive(now):
    base = os.path.join(".harness-scratch", "archive")
    gone = 0
    if not os.path.isdir(base):
        return 0
    for d in os.listdir(base):
        p = os.path.join(base, d)
        try:
            if os.path.isdir(p) and now - os.path.getmtime(p) >= ARCHIVE_DAYS * 86400:
                shutil.rmtree(p)
                gone += 1
        except OSError:
            continue
    return gone


def disposable(rel_dir):
    return rel_dir == ".harness-scratch" or os.path.basename(rel_dir) == "__pycache__"


def files(root):
    out = []
    for d, dirs, names in os.walk(root):
        rel_d = os.path.relpath(d, root)
        dirs[:] = [x for x in dirs if not disposable(os.path.normpath(os.path.join(rel_d, x)) if rel_d != "." else x)]
        for n in names:
            p = os.path.join(d, n)
            rel = os.path.relpath(p, root)
            try:
                st = os.lstat(p)
            except OSError:
                continue
            out.append((rel, st.st_mtime))
    return out


def main():
    limit, keep, fresh_h = int(sys.argv[1]), int(sys.argv[2]), float(sys.argv[3])
    root = "."
    all_files = files(root)
    total = len(all_files)
    tops = {}
    for rel, _ in all_files:
        k = rel.split("/")[0] if "/" in rel else "(直下)"
        tops[k] = tops.get(k, 0) + 1
    top = sorted(tops.items(), key=lambda x: -x[1])[:6]
    moved = []
    if total > limit:
        now = time.time()
        cand = sorted((m, rel) for rel, m in all_files
                      if not rel.startswith(KEEP_PREFIX) and now - m >= fresh_h * 3600)
        dest = os.path.join(".harness-scratch", "archive", time.strftime("%Y%m%d-%H%M"))
        for m, rel in cand:
            if total - len(moved) <= keep:
                break
            to = os.path.join(dest, rel)
            try:
                os.makedirs(os.path.dirname(to), exist_ok=True)
                shutil.move(rel, to)
                moved.append(rel)
            except OSError:
                continue
        if moved:
            with open(os.path.join(dest, "moved.txt"), "w", encoding="utf-8") as f:
                f.write("\n".join(moved) + "\n")
    purged = purge_archive(time.time())
    print(json.dumps({"total": total, "after": total - len(moved), "moved": len(moved), "purged": purged, "top": top}, ensure_ascii=False))


if __name__ == "__main__":
    main()
