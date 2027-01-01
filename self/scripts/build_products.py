#!/usr/bin/env python3
"""ハーネスが作ったもの（仮想世界・それ以外）の仕様サイトのページを、端末の書き戻し（results/latest.json）から作る。

12/29 利用者「作ったものはハーネス自身のものも含めて仕様をすべてまとめる。でなければ何をしているか分からない」。
・docs/wiki/products/world/：仮想世界（長期目標の将来像）の機能と部品の役割（仕様サイトとは別のサイト）
・docs/wiki/products/tools/：それ以外に自分で作ったもの（自己診断・CI・状態の保存など）の機能と部品の役割
12/29 利用者「ハーネス自体の機能と、ハーネスが作ったものは wiki のページそのものを別に」「サイトそのものを分割するイメージ」。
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
SITES = os.path.join(ROOT, "docs/wiki/products")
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


def load_report():
    """端末が中で調べた仮想世界の報告書（ソースは含まない）。無ければ None。"""
    try:
        raw = subprocess.run(["git", "-C", ROOT, "show", "origin/harness-results:products/world/report.json"], capture_output=True, check=True).stdout
        return json.loads(raw)
    except Exception:
        return None


def world_status(r):
    """12/29 利用者「読む量が膨大になるのは困る」：数字と判定だけを短く。細かい一覧は折りたたむ。"""
    if not r:
        return "# 今の実態（自動の調査）\n\n端末の中での調査の結果が、まだ届いていません（6 時間に 1 回調べて届きます）。\n"
    c = r.get("counts", {})
    runs = r.get("runs", [])
    ok = [x for x in runs if x.get("rc") == 0]
    tout = [x for x in runs if x.get("timeout")]
    net = r.get("net", [])
    ui = r.get("ui", [])
    dup = r.get("dupContent", [])
    dupc = r.get("dupClasses", {})
    unref = r.get("unreferenced", [])
    const = r.get("constFuncs", [])
    def yn(b, y, n): return y if b else n
    rows = [
        ("仮想世界の部品（Python）", f"{c.get('worldPy', 0)} 個（文法の誤り {c.get('parseErrors', 0)}）"),
        ("動かす入口", f"{c.get('worldEntries', 0)} 個"),
        ("入口を実際に動かした", f"{len(runs)} 個中 正常に終わった {len(ok)}・時間切れ {len(tout)}・誤り {len(runs) - len(ok) - len(tout)}"),
        ("入口からつながっていない部品", f"{r.get('notReachedFromEntries', 0)} 個（どこからも使われていない {len(unref)} 個）"),
        ("AI モデル・ネットを呼ぶ部品", yn(net, f"{len(net)} 個", "0 個（住人の考えや会話に AI は使われていない）")),
        ("画面（描画）", yn(ui, f"{len(ui)} 個", "なし（観察する画面は無い）")),
        ("決まった値だけを返す関数がある部品", f"{len(const)} 個（仮の部品の疑い）"),
        ("中身が同じファイルの組", f"{len(dup)} 組"),
        ("同じ名前のクラスが複数ある", f"{len(dupc)} 種類"),
    ]
    out = ["# 今の実態（自動の調査）", "",
           "端末の中で、仮想世界のコードを読み、入口を実際に動かして調べた結果です（ソースは外に出していません）。", "",
           "| 項目 | 結果 |", "|---|---|"] + [f"| {a} | {b} |" for a, b in rows] + [""]
    roles = r.get("roles") or {}
    if roles:
        names = {"conversation": "会話", "decision": "行動・判断", "memory": "記憶", "knowledge": "知識の共有", "relation": "関係",
                 "log": "記録（ログ）", "observer": "観測者", "administrator": "管理者", "saveLoad": "保存と復元"}
        out += ["## 役割ごとの部品（候補）", "", "入口からつながって使われている部品と、どこにもつながっていない部品の数です。", "",
                "| 役割 | 使われている | つながっていない |", "|---|---|---|"]
        for k, n in names.items():
            v = roles.get(k, {})
            out.append(f"| {n} | {len(v.get('reached', []))} | {len(v.get('notReached', []))} |")
        out.append("")
    if runs:
        out += ["## 入口を動かした結果", "", "| 入口 | 結果 | 出力の先頭 |", "|---|---|---|"]
        for x in runs:
            res = "時間切れ" if x.get("timeout") else ("正常" if x.get("rc") == 0 else f"誤り（{x.get('rc')}）")
            first = (x.get("out") or x.get("err") or ["（出力なし）"])[0][:60].replace("|", "／")
            out.append(f"| {x['p']} | {res} | {first} |")
        out.append("")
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

    common = {"files": "[]", "docs": "[]"}
    outs = {
        "world/pages/02-status.md": page({"id": "status", "title": "今の実態（自動の調査）", "category": "仕様", "order": 2, **common}, world_status(load_report())),
        "tools/pages/01-overview.md": page({"id": "overview", "title": "機能", "category": "仕様", "order": 1, **common},
            "# 機能\n\n## 機能（できあがったもの）\n\n" + features_section(other_mids) + "\n"),
        "tools/pages/02-parts.md": page({"id": "parts", "title": "部品と役割", "category": "仕様", "order": 2, **common},
            "# 部品と役割\n\n" + files_section(ofiles) + "\n"),
    }
    for name, text in outs.items():
        p = os.path.join(SITES, name)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        old = open(p, encoding="utf-8").read() if os.path.exists(p) else ""
        if old != text:
            open(p, "w", encoding="utf-8").write(text)
            print("更新", name)


if __name__ == "__main__":
    main()
