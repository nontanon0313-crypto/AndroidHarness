#!/usr/bin/env python3
"""ハーネスが作ったもの（仮想世界・それ以外）の仕様サイトのページを、端末の書き戻し（results/latest.json）から作る。

12/29 利用者「作ったものはハーネス自身のものも含めて仕様をすべてまとめる。でなければ何をしているか分からない」。
・docs/wiki/pages/50-world.md：仮想世界（長期目標の将来像）の機能と部品の役割
・docs/wiki/pages/51-products.md：それ以外に自分で作ったもの（自己診断・CI・状態の保存など）の機能と部品の役割
12/29 利用者「wiki は機能や動きが分かれば良い。やったこと・作業内容は管理ページに」：完了の状態・件数・作業の一覧は載せない。
毎時の定期点検で実行し、変わっていれば仕様サイトと同じ commit で入れる。
使い方：python3 scripts/build_products.py [latest.json のパス]（省略時は origin/harness-results から読む）
"""
import collections
import json
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PAGES = os.path.join(ROOT, "docs/wiki/pages")
WORLD = re.compile(r"仮想|シミュ|住人|住民|感情|関係値|性格|記憶|ニーズ|報酬|イベントバス|内省|行動|生活|自発的思考|ワールド|世界|Emotion|EventBus|world|resident|agent", re.I)
WORLD_PATH = re.compile(r"(^|/)(sim|world|residents?|agents?)(/|$)|emotion|relation|personality|resident|memory|needs|reward|event_?bus|world", re.I)


def load(path):
    if path:
        return json.load(open(path, encoding="utf-8"))
    raw = subprocess.run(["git", "-C", ROOT, "show", "origin/harness-results:results/latest.json"], capture_output=True, check=True).stdout
    return json.loads(raw)


def feature_name(title):
    """中期目標の題名から、機能の名前（作る・試作などの言い回しを除く）。"""
    t = re.sub(r"(を|の)?(構築|実装|導入|試作|作成|作る|完成させる|動かす|基盤を作る|設計と実装|設計)(する)?$", "", title).strip()
    t = t.rstrip("・、と 　")
    return t or title


def features_section(mids):
    names = []
    for g in mids:
        if g.get("state") != "完了":  # できあがっていない機能は仕様に載せない（進み具合は進捗ページ）
            continue
        n = feature_name(g["title"])
        if n not in names:
            names.append(n)
    return "\n".join(f"- {n}" for n in names) or "（まだありません）"


def files_section(files):
    if not files:
        return "端末から作業場所のファイルの一覧が届くと、ここに部品ごとの役割が出ます。\n"
    by_dir = collections.defaultdict(list)
    for f in files:
        by_dir[f["p"].rsplit("/", 1)[0] if "/" in f["p"] else "（最上位）"].append(f)
    out = []
    for d in sorted(by_dir):
        out.append(f"#### {d}")
        out.append("| ファイル | 役割（ファイルの先頭の説明） |")
        out.append("|---|---|")
        for f in by_dir[d]:
            out.append(f"| {f['p'].rsplit('/', 1)[-1]} | {f.get('desc', '（説明なし）').replace('|', '／')} |")
        out.append("")
    nodesc = sum(1 for f in files if not f.get("desc"))
    if nodesc:
        out.append(f"先頭に説明の無いファイルが {nodesc} 件あります（役割が分からないもの）。")
    return "\n".join(out)


def page(meta, body):
    head = "\n".join(["---"] + [f"{k}: {v}" for k, v in meta.items()] + ["features:", "---", ""])
    return head + body


def main():
    l = load(sys.argv[1] if len(sys.argv) > 1 else None)
    mids = sorted(l.get("goalLedger", []), key=lambda g: g.get("createdAt", 0), reverse=True)
    world_ids = {g["id"] for g in mids if WORLD.search(g["title"])}
    world_mids = [g for g in mids if g["id"] in world_ids]
    other_mids = [g for g in mids if g["id"] not in world_ids]
    prod = l.get("products") or {}
    files = [dict(f, root=w["root"]) for w in prod.get("workspaces", []) for f in w.get("files", [])]
    wfiles = [f for f in files if f.get("parent") in world_ids or WORLD_PATH.search(f["p"])]
    ofiles = [f for f in files if f not in wfiles]
    note = ("このページは端末の書き戻しから scripts/build_products.py で自動で作っています（毎時の定期点検で作り直し。手で直さない）。\n\n")

    w_body = (
        "# 仮想世界（住人・記憶・感情・関係値など）\n\n" + note +
        "## 何か\n\n"
        "長期目標「人間のように自発的に考え、最終的に再帰的自己改善を実現する」（12/17 利用者の決定）の将来像として、"
        "ハーネスが自分の作業場所に作っている仮想世界のシミュレーションです。住人が時間の流れの中で生活し、"
        "記憶・性格・感情・ニーズにもとづいて自分で行動を決め、ほかの住人と関わります。"
        "中身の設計は利用者が決めたものではなく、ハーネスが作業の中で決めたものです。進み具合は進捗ページの中期目標の欄にあります。\n\n"
        "## 機能（できあがったもの）\n\n" + features_section(world_mids) + "\n\n"
        "## 部品と役割\n\n" + files_section(wfiles) + "\n")
    o_body = (
        "# ハーネスが自分で作ったもの（仮想世界以外）\n\n" + note +
        "ハーネス本体（このリポジトリのアプリ）の仕様は他のページにあります。ここは、ハーネスが自分の作業場所に作った道具の仕様です"
        "（自己診断の集計・CI の手順・状態の保存など）。利用者から渡された作業で作ったものは、公開のリポジトリなので載せません。"
        "進み具合は進捗ページにあります。\n\n"
        "## 機能（できあがったもの）\n\n" + features_section(other_mids) + "\n\n"
        "## 部品と役割\n\n" + files_section(ofiles) + "\n")
    common = {"category": "ハーネスが作ったもの", "files": "[]", "docs": "[]"}
    outs = {
        "50-world.md": page({"id": "world", "title": "仮想世界（住人・記憶・感情・関係値など）", **common, "order": 50, "related": "[goal, tasks]"}, w_body),
        "51-products.md": page({"id": "products", "title": "ハーネスが自分で作ったもの（仮想世界以外）", **common, "order": 51, "related": "[goal, improvement]"}, o_body),
    }
    for name, text in outs.items():
        p = os.path.join(PAGES, name)
        old = open(p, encoding="utf-8").read() if os.path.exists(p) else ""
        if old != text:
            open(p, "w", encoding="utf-8").write(text)
            print("更新", name)


if __name__ == "__main__":
    main()
