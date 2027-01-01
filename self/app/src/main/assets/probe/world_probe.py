#!/usr/bin/env python3
"""仮想世界の実装の調査（ハーネス本体が端末の中で動かす。標準ライブラリだけ・ネットは使わない）。

12/29 利用者「既存の実装を調査」「ファイルが存在するだけで、機能が実装済みと判断しない」「呼び出し元から処理結果の利用先まで追跡」。
作業場所の Python を読み（ast）、次を JSON で出す：
- 入口（if __name__ == "__main__"）と、入口から import でたどれる部品
- どこからも使われていない部品
- AI モデル・ネットの呼び出しの有無（会話が AI か決まった文か）
- 決まった値だけを返す関数（仮の部品の疑い）・乱数の使用
- 時間を進める処理・画面（描画）の有無
- 中身が同じファイル・同じ名前のクラス（作り直しの重複）
- 入口を写しの場所で実際に動かした結果（20 秒まで。元の作業場所は書き換えない）
使い方: python3 world_probe.py <出力の JSON>
"""
import ast
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import time

VERSION = 3
OUT_DIR = ".harness-probe"
SKIP = {".git", "__pycache__", OUT_DIR, "self", "self.new", "node_modules", ".harness-scratch", "data"}
WORLD = re.compile(r"world|sim|resident|agent|town|villag|emotion|relation|personal|memor|need|reward|event|schedul|"
                   r"conversation|dialog|talk|life|weather|season|clock|introspect|reflect|social|npc|住人|住民|世界|感情|関係|会話", re.I)
NET = re.compile(r"\b(openai|anthropic|requests|urllib|http\.client|httpx|aiohttp|socket|ollama|llama_cpp|transformers|google\.generativeai)\b")
LLM_HINT = re.compile(r"chat/completions|generateContent|/v1/messages|api_key|API_KEY|model\s*=\s*['\"]", re.I)
UI = re.compile(r"\b(tkinter|pygame|pyglet|curses|arcade|kivy|flask|http\.server|matplotlib|PIL|turtle|panda3d|ursina)\b")
TICK = re.compile(r"\b(tick|advance|step|update|run_day|run_turn|simulate|next_hour|time_step)\b", re.I)
MAX_RUN = 8
# 12/29 利用者の設計指示（VIRTUAL_WORLD_DESIGN.md の 14）：役割ごとに、それらしい部品の候補を挙げる（名前と中身の言葉で。判定は呼び出しのつながりと合わせて行う）。
ROLES = {
    "observer": r"observer|recorder|monitor|観測|監視",
    "administrator": r"admin|administrator|world_control|permission|管理者|権限",
    "log": r"\blog(ger|ging)?\b|jsonl|events?\.json|履歴|ログ",
    "knowledge": r"knowledge|share|propagat|知識|共有|伝播",
    "conversation": r"conversation|dialog|talk|speak|reply|respond|utter|会話|発言|返答",
    "decision": r"decide|decision|choose|select_action|plan|行動決定|意思決定",
    "memory": r"memory|episodic|recall|retriev|記憶",
    "relation": r"relation|affinity|friendship|関係",
    "saveLoad": r"save|load|snapshot|restore|保存|復元",
}
RUN_SEC = 20


def walk(root):
    for d, dirs, files in os.walk(root):
        dirs[:] = [x for x in dirs if x not in SKIP and not x.startswith(".")]
        for f in files:
            yield os.path.relpath(os.path.join(d, f), root)


def norm_hash(text):
    lines = [re.sub(r"\s+", " ", l.split("#")[0]).strip() for l in text.splitlines()]
    return hashlib.sha1("\n".join(l for l in lines if l).encode()).hexdigest()[:12]


def const_only(fn):
    rets = [n for n in ast.walk(fn) if isinstance(n, ast.Return)]
    if not rets:
        return False
    for r in rets:
        v = r.value
        if v is None:
            return False
        try:
            ast.literal_eval(v)
        except Exception:
            return False
    return True


def analyze(root):
    mods = {}
    for p in walk(root):
        if not p.endswith(".py"):
            continue
        try:
            text = open(os.path.join(root, p), encoding="utf-8", errors="replace").read()
        except Exception:
            continue
        info = {"p": p, "lines": text.count("\n") + 1, "world": bool(WORLD.search(p)), "hash": norm_hash(text),
                "net": sorted(set(NET.findall(text))), "llmHint": bool(LLM_HINT.search(text)), "ui": sorted(set(UI.findall(text))),
                "random": "random" in text, "tick": bool(TICK.search(text)), "imports": [], "classes": [], "funcs": [],
                "constFuncs": [], "main": "__name__" in text and "__main__" in text, "doc": "", "parse": True}
        try:
            tree = ast.parse(text)
            info["doc"] = (ast.get_docstring(tree) or "").strip().split("\n")[0][:100]
            for n in ast.walk(tree):
                if isinstance(n, ast.Import):
                    info["imports"] += [a.name.split(".")[-1] for a in n.names]
                elif isinstance(n, ast.ImportFrom) and n.module:
                    info["imports"].append(n.module.split(".")[-1])
                    info["imports"] += [a.name for a in n.names]
            for n in tree.body:
                if isinstance(n, ast.ClassDef):
                    info["classes"].append(n.name)
                    for m in n.body:
                        if isinstance(m, ast.FunctionDef) and const_only(m) and not m.name.startswith("__"):
                            info["constFuncs"].append(f"{n.name}.{m.name}")
                elif isinstance(n, ast.FunctionDef):
                    info["funcs"].append(n.name)
                    if const_only(n):
                        info["constFuncs"].append(n.name)
        except SyntaxError:
            info["parse"] = False
        info["roles"] = [k for k, pat in ROLES.items() if re.search(pat, p + " " + text[:4000], re.I)]
        if WORLD.search(info["doc"]):
            info["world"] = True
        mods[p] = info
    return mods


def graph(mods):
    by_name = {}
    for p in mods:
        by_name.setdefault(os.path.splitext(os.path.basename(p))[0], []).append(p)
    used_by = {p: set() for p in mods}
    deps = {p: set() for p in mods}
    for p, m in mods.items():
        for name in m["imports"]:
            for q in by_name.get(name, []):
                if q != p:
                    deps[p].add(q)
                    used_by[q].add(p)
    return deps, used_by


def reach(starts, deps):
    seen, stack = set(), list(starts)
    while stack:
        p = stack.pop()
        if p in seen:
            continue
        seen.add(p)
        stack += list(deps.get(p, ()))
    return seen


def run_entries(root, entries):
    work = os.path.join(root, OUT_DIR, "run")
    shutil.rmtree(work, ignore_errors=True)
    for p in walk(root):
        if p.endswith((".py", ".json", ".csv", ".txt", ".yaml", ".yml")):
            src = os.path.join(root, p)
            if os.path.getsize(src) > 2_000_000:
                continue
            dst = os.path.join(work, p)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            shutil.copy2(src, dst)
    out = []
    for p in entries[:MAX_RUN]:
        t = time.time()
        try:
            r = subprocess.run([sys.executable, p], cwd=work,
                               capture_output=True, text=True, timeout=RUN_SEC, stdin=subprocess.DEVNULL)
            out.append({"p": p, "rc": r.returncode, "timeout": False, "sec": round(time.time() - t, 1),
                        "out": r.stdout.strip().splitlines()[:8], "err": r.stderr.strip().splitlines()[-4:]})
        except subprocess.TimeoutExpired as e:
            so = (e.stdout or b"")
            so = so.decode(errors="replace") if isinstance(so, bytes) else so
            out.append({"p": p, "rc": None, "timeout": True, "sec": RUN_SEC, "out": so.strip().splitlines()[:8], "err": []})
    shutil.rmtree(work, ignore_errors=True)
    return out


def main():
    root = os.getcwd()
    dst = sys.argv[1] if len(sys.argv) > 1 else os.path.join(OUT_DIR, "world_report.json")
    mods = analyze(root)
    deps, used_by = graph(mods)
    world = {p: m for p, m in mods.items() if m["world"]}
    entries = sorted([p for p, m in world.items() if m["main"]], key=lambda p: (0 if re.search(r"(^|/)(main|world|run|sim)", p) else 1, p))
    reachable = reach(entries, deps)
    dup_hash = {}
    for p, m in world.items():
        dup_hash.setdefault(m["hash"], []).append(p)
    dup_class = {}
    for p, m in world.items():
        for c in m["classes"]:
            dup_class.setdefault(c, []).append(p)
    docs = [p for p in walk(root) if p.endswith(".md") and WORLD.search(p)]
    data = [p for p in walk(root) if p.endswith(".json") and WORLD.search(p)]
    report = {
        "version": VERSION, "at": int(time.time()),
        "counts": {"py": len(mods), "worldPy": len(world), "worldEntries": len(entries), "worldDocs": len(docs), "worldData": len(data),
                   "parseErrors": sum(1 for m in world.values() if not m["parse"])},
        "entries": [{"p": p, "doc": world[p]["doc"], "reach": sorted(reach([p], deps) - {p})[:40]} for p in entries],
        "runs": run_entries(root, entries),
        "unreferenced": sorted(p for p, m in world.items() if not used_by[p] and not m["main"]),
        "notReachedFromEntries": len([p for p in world if p not in reachable]),
        "net": [{"p": p, "net": m["net"], "llmHint": m["llmHint"]} for p, m in world.items() if m["net"] or m["llmHint"]],
        "ui": [{"p": p, "ui": m["ui"]} for p, m in world.items() if m["ui"]],
        "tick": sorted(p for p, m in world.items() if m["tick"]),
        "constFuncs": [{"p": p, "f": m["constFuncs"][:8]} for p, m in world.items() if m["constFuncs"]],
        "random": sorted(p for p, m in world.items() if m["random"]),
        "dupContent": [v for v in dup_hash.values() if len(v) > 1],
        "dupClasses": {k: v for k, v in dup_class.items() if len(v) > 1},
        "modules": [{"p": p, "lines": m["lines"], "doc": m["doc"], "usedBy": len(used_by[p]), "main": m["main"],
                     "reached": p in reachable, "classes": m["classes"][:6]} for p, m in sorted(world.items())],
        "docs": docs[:80], "data": data[:80],
        # 役割ごとの候補（入口からつながっているもの・いないもの）
        "roles": {k: {"reached": sorted(p for p, m in world.items() if k in m.get("roles", []) and p in reachable)[:30],
                      "notReached": sorted(p for p, m in world.items() if k in m.get("roles", []) and p not in reachable)[:30]}
                  for k in ROLES},
        # 一番上のフォルダごとの Python の数（フォルダの構造の確認）
        "dirs": sorted(((d, n) for d, n in __import__("collections").Counter((p.split("/")[0] if "/" in p else "（最上位）") for p in mods).items()), key=lambda x: -x[1])[:30],
    }
    os.makedirs(os.path.dirname(dst) or ".", exist_ok=True)
    with open(dst, "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False)
    print("OK", dst, report["counts"])


if __name__ == "__main__":
    main()
