#!/usr/bin/env python3
"""ハーネスが作ったもの（仮想世界・それ以外）の仕様サイトのページを、端末の書き戻し（results/latest.json）から作る。

12/29 利用者「作ったものはハーネス自身のものも含めて仕様をすべてまとめる。でなければ何をしているか分からない」。
・docs/wiki/pages/50-world.md：仮想世界（長期目標の将来像）に関わる中期目標・作業・ファイル
・docs/wiki/pages/51-products.md：それ以外に自分で作ったもの（自己診断・CI・状態の保存など）
毎時の定期点検で実行し、変わっていれば仕様サイトと同じ commit で入れる。
使い方：python3 scripts/build_products.py [latest.json のパス]（省略時は origin/harness-results から読む）
"""
import collections
import datetime
import json
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PAGES = os.path.join(ROOT, "docs/wiki/pages")
JST = datetime.timezone(datetime.timedelta(hours=9))
WORLD = re.compile(r"仮想|シミュ|住人|住民|感情|関係値|性格|記憶|ニーズ|報酬|イベントバス|内省|行動|生活|自発的思考|ワールド|世界|Emotion|EventBus|world|resident|agent", re.I)
WORLD_PATH = re.compile(r"(^|/)(sim|world|residents?|agents?)(/|$)|emotion|relation|personality|resident|memory|needs|reward|event_?bus|world", re.I)
PER_MID = 25


def load(path):
    if path:
        return json.load(open(path, encoding="utf-8"))
    raw = subprocess.run(["git", "-C", ROOT, "show", "origin/harness-results:results/latest.json"], capture_output=True, check=True).stdout
    return json.loads(raw)


def parse_goals(lines):
    """「種類 id 状態 親=… 点=… 題名」の行を辞書にする。"""
    out = []
    for s in lines:
        m = re.match(r"^(\S+) (\S+) (\S+) 親=(\S+) 点=(\S+) (.*)$", s)
        if m:
            out.append({"kind": m.group(1), "id": m.group(2), "state": m.group(3), "parent": m.group(4), "title": m.group(6)})
    return out


def day(ms):
    return datetime.datetime.fromtimestamp(ms / 1000, JST).strftime("%m/%d") if ms else "－"


def mid_table(mids):
    rows = ["| 中期目標 | 状態 | 作った日 | 完了/全体 | 失敗 | 却下 | 完了確認 |", "|---|---|---|---|---|---|---|"]
    for g in mids:
        rows.append(f"| {g['title']} | {g['state']} | {day(g.get('createdAt'))} | {g.get('done', 0)}/{g.get('total', 0)} | "
                    f"{g.get('failed', 0)} | {g.get('rejected', 0)} | {g.get('check', '－')} |")
    return "\n".join(rows)


def mid_details(mids, tasks):
    by_parent = collections.defaultdict(list)
    for t in tasks:
        by_parent[t["parent"]].append(t)
    out = []
    for g in mids:
        ts = by_parent.get(g["id"], [])
        done = [t for t in ts if t["state"] == "完了"]
        other = collections.Counter(t["state"] for t in ts if t["state"] != "完了")
        out.append(f"### {g['title']}（{g['state']}）")
        if not ts:
            out.append("- 子の作業の記録なし（作業に分ける前の古い中期目標、または記録の期間より前）")
        for t in done[:PER_MID]:
            out.append(f"- {t['title']}")
        if len(done) > PER_MID:
            out.append(f"- ほか 完了 {len(done) - PER_MID} 件")
        if other:
            out.append("- 完了以外：" + "・".join(f"{k} {v} 件" for k, v in other.most_common()))
        out.append("")
    return "\n".join(out)


def files_section(files):
    if not files:
        return "端末の次の書き戻しから出ます（12/29 の版で、作業場所のファイルの一覧を書き戻すようにしました）。\n"
    by_dir = collections.defaultdict(list)
    for f in files:
        by_dir[f["p"].rsplit("/", 1)[0] if "/" in f["p"] else "（最上位）"].append(f)
    out = []
    for d in sorted(by_dir):
        out.append(f"#### {d}")
        out.append("| ファイル | 行数 | 説明（ファイルの先頭から） | 作ったタスク |")
        out.append("|---|---|---|---|")
        for f in by_dir[d]:
            name = f["p"].rsplit("/", 1)[-1]
            out.append(f"| {name} | {f.get('lines', '－')} | {f.get('desc', '－').replace('|', '／')} | {f.get('title', '－').replace('|', '／')} |")
        out.append("")
    return "\n".join(out)


def page(meta, body):
    head = "\n".join(["---"] + [f"{k}: {v}" for k, v in meta.items()] + ["features:", "---", ""])
    return head + body


def main():
    l = load(sys.argv[1] if len(sys.argv) > 1 else None)
    at = l.get("generatedAt", "")[:16].replace("T", " ")
    mids = sorted(l.get("goalLedger", []), key=lambda g: g.get("createdAt", 0), reverse=True)
    tasks = parse_goals(l.get("goals", []))
    world_ids = {g["id"] for g in mids if WORLD.search(g["title"])}
    world_mids = [g for g in mids if g["id"] in world_ids]
    other_mids = [g for g in mids if g["id"] not in world_ids]
    prod = l.get("products") or {}
    files = [dict(f, root=w["root"]) for w in prod.get("workspaces", []) for f in w.get("files", [])]
    wfiles = [f for f in files if f.get("parent") in world_ids or WORLD_PATH.search(f["p"])]
    ofiles = [f for f in files if f not in wfiles]
    direct = [t for t in tasks if t["parent"] == "goal-rsi"]
    note = (f"このページは端末の書き戻し（{at} 時点）から scripts/build_products.py で作っています。手で直さないでください。"
            "毎時の定期点検で作り直します。\n\n")

    w_body = (
        "# 仮想世界（長期目標の将来像）\n\n" + note +
        "## 何を作っているか\n\n"
        "長期目標「人間のように自発的に考え、最終的に再帰的自己改善を実現する」（12/17 利用者の決定）の将来像として、"
        "「自分で仮想世界を作り、そこで生活し、すべての行動を自分で考えて動くシミュレーションを行う AI」があります。"
        "ハーネスはこれに向けて、住人・記憶・感情・性格・関係値・ニーズと報酬・出来事の伝達（イベントバス）などの部品を、"
        "自分で中期目標を立てて作っています。中身の設計は利用者が決めたものではなく、ハーネスが作業の中で決めたものです。\n\n"
        f"## 中期目標（{len(world_mids)} 件・新しい順）\n\n" + mid_table(world_mids) + "\n\n"
        f"## 部品（作業場所のファイル {len(wfiles)} 件）\n\n" + files_section(wfiles) + "\n"
        "## 中期目標ごとの作業\n\n" + mid_details(world_mids, tasks))
    o_body = (
        "# ハーネスが自分で作ったもの（仮想世界以外）\n\n" + note +
        "ハーネス本体（このリポジトリのアプリ）の仕様は他のページにあります。ここは、ハーネスが自分の作業場所に作ったものです"
        "（自己診断の集計・CI の手順・状態の保存など）。利用者から渡された作業の作業場所は、公開のリポジトリに書くため数だけ載せます"
        f"（{prod.get('otherWorkspaces', '－')} か所）。\n\n"
        f"## 中期目標（{len(other_mids)} 件・新しい順）\n\n" + mid_table(other_mids) + "\n\n"
        f"## 作ったファイル（{len(ofiles)} 件{'・上限で打ち切り' if prod.get('truncated') else ''}）\n\n" + files_section(ofiles) + "\n"
        f"## 長期目標の直下の作業（中期目標の下に無いもの・{len(direct)} 件）\n\n" +
        "\n".join(f"- {k}：完了 {sum(1 for t in direct if t['kind'] == k and t['state'] == '完了')} 件 / 全 {sum(1 for t in direct if t['kind'] == k)} 件"
                  for k in sorted({t['kind'] for t in direct})) + "\n\n"
        "## 中期目標ごとの作業\n\n" + mid_details(other_mids, tasks))
    common = {"category": "ハーネスが作ったもの", "files": "[]", "docs": "[]"}
    outs = {
        "50-world.md": page({"id": "world", "title": "仮想世界（住人・記憶・感情・関係値など）", **common, "order": 50, "related": "[goal, tasks]"}, w_body),
        "51-products.md": page({"id": "products", "title": "ハーネスが自分で作ったもの（仮想世界以外）", **common, "order": 51, "related": "[goal, improvement]"}, o_body),
    }
    for name, text in outs.items():
        p = os.path.join(PAGES, name)
        old = open(p, encoding="utf-8").read() if os.path.exists(p) else ""
        # 時点の行だけの違いでは書き換えない
        strip = lambda s: re.sub(r"（[0-9-]+ [0-9:]+ 時点）", "", s)
        if strip(old) != strip(text):
            open(p, "w", encoding="utf-8").write(text)
            print("更新", name)


if __name__ == "__main__":
    main()
