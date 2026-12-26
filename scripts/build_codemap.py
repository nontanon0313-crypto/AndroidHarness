#!/usr/bin/env python3
"""12/27 利用者「人間ではなくエージェントにとって見やすい構成に」：ソースの地図（docs/CODEMAP.md）を作る。
ファイルごとに 行数・先頭の説明（KDoc の最初の 1 文）・トップレベルの宣言（class/object/fun）を並べ、
エージェントが grep や全文読みの前に、どこを見ればよいかを 1 回で引けるようにする。大きすぎるファイル（800 行超）に印を付ける。"""
import os, re, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = [os.path.join(ROOT, "app/src/main/java"), os.path.join(ROOT, "executor/src/main/java")]
LIMIT = 800
decl = re.compile(r"^(?:(?:private|internal|public|data|sealed|abstract|open|enum|inline|value|suspend)\s+)*(class|object|interface|fun)\s+([A-Za-z_][A-Za-z0-9_.<>, ]*)")
rows = []
for base in SRC:
    for dp, _, fs in os.walk(base):
        for f in sorted(fs):
            if not f.endswith(".kt"):
                continue
            p = os.path.join(dp, f); rel = os.path.relpath(p, ROOT)
            lines = open(p, encoding="utf-8", errors="replace").read().split("\n")
            doc = ""
            for i, l in enumerate(lines[:80]):
                s = l.strip()
                if s.startswith("/**") or (s.startswith("*") and not s.startswith("*/")):
                    t = s.lstrip("/*").strip()
                    if t and not t.startswith("@"):
                        doc = t[:120]; break
            tops = []
            for l in lines:
                if l.startswith((" ", "\t", "//", "*", "/*")):
                    continue
                m = decl.match(l)
                if m:
                    tops.append(m.group(1) + " " + m.group(2).split("(")[0].split("<")[0].strip())
            rows.append((rel, len(lines), doc, tops))
rows.sort()
out = ["# ソースの地図（自動生成：scripts/build_codemap.py。手で直さない）", "",
       "エージェント向けの索引。探すときは、まずこの表でファイルを決めてから読む。行数が 800 を超えるファイルには ⚠（分ける対象）。", "",
       f"ファイル {len(rows)} 個・計 {sum(r[1] for r in rows)} 行・800 行超 {sum(1 for r in rows if r[1] > LIMIT)} 個", "",
       "| ファイル | 行 | 役割（先頭の説明） | 主な宣言 |", "|---|---|---|---|"]
for rel, n, doc, tops in rows:
    mark = " ⚠" if n > LIMIT else ""
    out.append(f"| {rel} | {n}{mark} | {doc.replace('|', '／')} | {', '.join(tops[:6]).replace('|', '／')}{' …' if len(tops) > 6 else ''} |")
open(os.path.join(ROOT, "docs/CODEMAP.md"), "w", encoding="utf-8").write("\n".join(out) + "\n")
print(len(rows), "files")
