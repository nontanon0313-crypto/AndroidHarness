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


# 2027-01-03 利用者「wikiのページ、項目名だけ書いてあって意味がわからない。wikiには説明文を書くべき」「段階2とかいう言葉はおかしい」
# 「ファイル名が書いてあるだけで何も内容がわからない。説明も英語が混じっている」「これらは私にとって何の役に立つのか？を考えた上で日本語で清書して」：
# 目標とファイルを目的（docs/wiki/products/tools/themes.json）ごとにまとめ、何をするものか・利用者にとっての役立ち・本体に入ったかを日本語で書く。
# ファイルは日本語の名前（先頭の説明・作った作業の題名・themes.json の names）で出し、ファイル名は括弧で添えるだけにする。
JA = re.compile(r"[ぁ-んァ-ン一-龥]")
THEMES_PATH = os.path.join(SITES, "tools", "themes.json")


def themes():
    return json.load(open(THEMES_PATH, encoding="utf-8"))


def clean_title(t, names):
    t = names.get(t, t)
    t = re.sub(r"^段階\s*\d+(-\d+)?\s*[:：]\s*", "", t)
    t = re.sub(r"（段階\s*\d+）", "", t)
    t = re.sub(r"(?<![A-Za-z])PR(?![A-Za-z])", "提案", t)
    t = re.sub(r"(を|の)?(構築|実装|導入|試作|作成|作る|完成させる|動かす|基盤を作る|設計と実装)(する)?$", "", t).strip().rstrip("・、と 　")
    return t


def kind(p):
    low = p.lower()
    base = low.rsplit("/", 1)[-1]
    if low.startswith(("tests/", "test/")) or "/tests/" in low or base.startswith("test_") or "fixtures/" in low or "test_env" in low:
        return "確認"
    if base.endswith((".py", ".sh", ".kt", ".js", ".ts")):
        return "道具"
    if base.endswith(".md"):
        return "説明書"
    if base.endswith((".yaml", ".yml", ".toml", ".ini")) or "config" in base or ".github/" in low:
        return "設定"
    return "記録"


def jname(f, names):
    """ファイルの日本語の名前：themes.json の names → 先頭の説明（日本語）→ 作った作業の題名（日本語）。無ければ None。"""
    if f["p"] in names:
        return names[f["p"]]
    base = f["p"].rsplit("/", 1)[-1]
    if base in names:
        return names[base]
    d = (f.get("desc") or "").strip()
    if d and JA.search(d):
        d = re.sub(r"^(役割|Role|概要|目的)\s*[:：]\s*", "", d)
        d = re.sub(r"^[\w./-]+\.(py|md|sh|json|ya?ml)\s*[-—:：]\s*", "", d)
        d = re.split(r"[。\n]", d)[0].strip()
        head, sep, tail = re.split(r"\s*([:：—]|\s-\s)\s*", d, maxsplit=1)[0], None, None
        parts = re.split(r"\s*(?:[:：—]|\s-\s)\s*", d, maxsplit=1)
        if len(parts) == 2 and len(parts[0]) <= 18 and JA.search(parts[1]):
            d = parts[1]
        return plain(d) or None
    t = (f.get("title") or "").strip()
    if t and JA.search(t):
        return plain(clean_title(t, names)) or None
    return None


# 説明に混じる英語の言い方を日本語に（利用者「説明も英語が混じっている」）。置き換えられない英字の名前は消す。
JARGON = [(r"(?<![A-Za-z])PRs?(?![A-Za-z])", "提案"), (r"プルリクエスト", "提案"), (r"(?i)\bdiff\b", "差分"), (r"(?i)\bpatch(es)?\b|パッチ", "直し"),
          (r"(?<![A-Za-z])CI(?![A-Za-z])", "自動ビルド"), (r"(?i)\bE2E\b", "通しの"), (r"(?i)\bCLI\b", "コマンド"), (r"ドライラン", "試し動かし"),
          (r"(?i)webhook", "通知"), (r"ユーティリティ", "道具"), (r"スクリプト", "道具"), (r"パッケージ", "まとまり"), (r"モジュール", "部品"),
          (r"(?i)\bJSON\b", "記録の形式"), (r"(?i)\bCSV\b", "表の形式"), (r"(?i)\bAPI\b", "呼び出し口"), (r"(?i)\bregex\b", "正規表現"),
          (r"(?i)\bmerge\b|マージ", "本体に入れる"), (r"(?i)\bbranch\b|ブランチ", "枝"), (r"(?i)\bcommit\b|コミット", "変更の記録"),
          (r"(?i)\btrue\b", "はい"), (r"(?i)\bfalse\b", "いいえ"), (r"(?i)\bpass\b", "合格"), (r"(?i)\bfail\b", "不合格"),
          (r"(?i)\bsubprocess\b", "別の処理"), (r"(?i)\bgit apply\b", "直しを当てる"), (r"(?i)\bgit\b", "Git"), (r"(?i)\bgh pr create\b", "提案を出す"),
          (r"(?i)\bstdout\b|標準出力", "画面"), (r"(?i)\bsafety[_ ]check\b", "安全の確かめ"), (r"(?i)\bself/", "自分の写し")]
KEEP = {"GitHub", "AI", "Git", "Slack", "Discord"}


def plain(t):
    for a, b in JARGON:
        t = re.sub(a, b, t)
    # ファイル名・変数名のような英字（_ や . を含む語・全部大文字の語）は読めないので消す
    t = re.sub(r"[A-Za-z0-9_./-]*[_.][A-Za-z0-9_./-]+|(?<![A-Za-z])[A-Z][A-Z0-9_]{3,}(?![A-Za-z])", "", t)
    t = re.sub(r"\(\s*\)|（\s*）|\[\s*\]", "", t)
    t = re.sub(r"\s{2,}", " ", t).strip(" 　:：,、・-—.")
    t = re.sub(r"(道具|通知|提案|差分)\s*\1", r"\1", t)
    t = re.sub(r"\s+(?=[ぁ-んァ-ン一-龥、。（）])|(?<=[ぁ-んァ-ン一-龥、。（）])\s+", "", t)
    if len(t) > 44:
        t = t[:43].rstrip("、・ ") + "…"
    return t


def good_ex(n):
    """例に出せる名前：日本語で始まり、助詞で始まらず、英字の語・省略の無い 8〜36 文字。"""
    return bool(n) and 8 <= len(n) <= 36 and not re.search(r"[A-Za-z]{3,}|…", n) and not re.match(r"[にをのとがはでへもや]|から|まで", n) and JA.match(n)


def theme_of(text, ths):
    for th in ths:
        if re.search(th["match"], text, re.I):
            return th["id"]
    return ths[-1]["id"]


def merged_self_patches():
    """自分の直しの提案（self-patch/ の枝）のうち本体に入った数。数えられなければ None。"""
    try:
        out = subprocess.run(["gh", "api", "repos/nontanon0313-crypto/AndroidHarness/pulls?state=closed&per_page=100",
                              "-q", "[.[]|select(.merged_at!=null and (.head.ref|startswith(\"self-patch/\")))]|length"],
                             capture_output=True, text=True, timeout=30)
        return int(out.stdout.strip()) if out.returncode == 0 and out.stdout.strip().isdigit() else None
    except Exception:
        return None


def tools_pages(mids, files, self_patch):
    T = themes()
    ths, names = T["themes"], T.get("names", {})
    done = [g for g in mids if g.get("state") == "完了"]
    by_goal = collections.defaultdict(list)
    for g in done:
        by_goal[theme_of(g["title"], ths)].append(g)
    by_file = collections.defaultdict(list)
    for f in files:
        k = kind(f["p"])
        if k in ("確認", "記録"):
            text = f"{f['p']} {f.get('desc', '')} {f.get('title', '')}"
        else:
            text = f"{f['p']} {f.get('desc', '')} {f.get('title', '')}"
        by_file[theme_of(text, ths)].append(dict(f, kind=k, jn=jname(f, names)))
    merged = merged_self_patches()
    prop = (self_patch or {}).get("proposed")
    merged_txt = f"{merged} 件" if merged is not None else "未確認"
    # 1 ページ目：全体像
    o = ["# 全体像", "",
         "## このサイトで分かること", "",
         "ハーネスが、自分の力を上げるために端末の作業場所に自分で作ったプログラムと説明書を、目的ごとにまとめたものです。"
         "あなたが頼んだ作業の成果物は載せていません（公開の場所なので）。ハーネス本体（アプリ）の働きは、もう一つの仕様サイトにあります。", "",
         "## あなたにとっての役立ち", "",
         "- ハーネスが今、何をできるようになろうとしているかが分かります。",
         "- 作ったものが本体に入って効いているのか、作業場所に置いてあるだけなのかが分かります。",
         "- 同じ目的のものを何度も作っていないか（無駄）が分かります。", "",
         "## いちばん大事な点", "",
         f"ここにある道具は、ハーネス本体にはまだ入っていません。自分の直しとして出した提案は {prop if prop is not None else '未確認'} 件、そのうち本体に入ったものは {merged_txt}です。"
         "今、本体の働きを変えているのは Claude が直した分だけです。ここにある道具が本体に入るようになることが、長期目標の 2 つ目の段階「自分を直せる」です。", "",
         "## 目的ごとのまとめ", "",
         "| 目的 | 目標の数 | 道具 | 説明書 | 確認 | 記録 |", "|---|---|---|---|---|---|"]
    for th in ths:
        fs = by_file.get(th["id"], [])
        c = collections.Counter(x["kind"] for x in fs)
        o.append(f"| {th['name']} | {len(by_goal.get(th['id'], []))} | {c['道具']} | {c['説明書']} | {c['確認']} | {c['記録']} |")
    o += ["", "目標の数は、ハーネスがその目的で立てて終えた中期目標の数です。道具＝動くプログラム、確認＝試験、記録＝動かした結果やデータです。", ""]
    for th in ths:
        gs = by_goal.get(th["id"], [])
        fs = by_file.get(th["id"], [])
        if not gs and not fs:
            continue
        o += [f"## {th['name']}", "", f"**何をするものか**：{th['what']}", "", f"**あなたにとって**：{th['forYou']}", ""]
        if th["id"] == "selfpatch":
            o += [f"**今の状態**：提案 {prop if prop is not None else '未確認'} 件・断ったもの {(self_patch or {}).get('refused', '未確認')} 件・本体に入ったもの {merged_txt}。", ""]
        if len(gs) >= 10:
            o += [f"**気になる点**：同じ目的の中期目標を {len(gs)} 回立てています。名前は違っても中身が重なっているものが多く、作り直しの無駄の疑いがあります。", ""]
        if gs:
            seen, ex = set(), []
            for g in gs:
                n = plain(clean_title(g["title"], names))
                if n not in seen and JA.search(n):
                    seen.add(n); ex.append(n)
            o += ["**最近の目標（新しい順・5 件まで）**", ""] + [f"- {n}" for n in ex[:5]] + [""]
    nojn = [f for fs in by_file.values() for f in fs if f["kind"] in ("道具", "説明書", "設定") and not f["jn"]]
    p1 = "\n".join(o)
    # 2 ページ目：道具と説明書の一覧
    o = ["# 道具と説明書の一覧", "",
         "## このページで分かること", "",
         "ハーネスが作ったプログラム（道具）・説明書・設定が、目的ごとにどんな役割の部品でできているかをまとめたものです。"
         "一つ一つのファイルは各目的の「ファイルの一覧」を開くと、日本語の名前（ハーネスが書いた説明を、英語の言い方を日本語に直して短くしたもの）とファイル名で見られます。"
         "試験（確認）と動かした結果（記録）は数だけ出します。", "",
         "## あなたにとっての役立ち", "",
         "目的ごとに何がそろっているか・足りないかが分かります。道具が無く説明書だけの目的は、まだ考えただけの段階です。", ""]
    for th in ths:
        fs = by_file.get(th["id"], [])
        if not fs:
            continue
        c = collections.Counter(x["kind"] for x in fs)
        o += [f"## {th['name']}", "", th["what"], "",
              f"道具 {c['道具']}・説明書 {c['説明書']}・設定 {c['設定']}・確認 {c['確認']}・記録 {c['記録']}", "",
              "| 部品の役割 | 道具・説明書・設定の数 | 例（ハーネスが書いた説明） |", "|---|---|---|"]
        mains = [f for f in fs if f["kind"] in ("道具", "説明書", "設定")]
        left = list(mains)
        for part in th.get("parts", []):
            hit = [f for f in left if not part["match"] or re.search(part["match"], f"{f['p']} {f.get('desc', '')} {f['jn'] or ''}", re.I)]
            left = [f for f in left if f not in hit]
            clean = sorted({f["jn"] for f in hit if good_ex(f["jn"])}, key=len)
            if hit:
                o.append(f"| {part['name']} | {len(hit)} | {'／'.join(clean[:2]) or '（日本語の説明なし）'} |")
        if left:
            clean = sorted({f["jn"] for f in left if good_ex(f["jn"])}, key=len)
            o.append(f"| そのほか | {len(left)} | {'／'.join(clean[:2]) or '（日本語の説明なし）'} |")
        o += ["", f"<details><summary>ファイルの一覧（{len(mains)} 件・日本語の名前とファイル名）</summary>", "",
              "| 名前（何をするか） | ファイル名 |", "|---|---|"]
        seen = set()
        for f in sorted(mains, key=lambda x: (x["kind"], x["jn"] or "～")):
            key = (f["jn"], f["p"])
            if key in seen:
                continue
            seen.add(key)
            o.append(f"| {(f['jn'] or '（説明なし）').replace('|', '／')} | {f['p'].rsplit('/', 1)[-1]} |")
        o += ["", "</details>", ""]
    if nojn:
        o += ["## 役割の説明が無いもの", "",
              f"先頭に日本語の説明が無く、作った作業の題名も英語のものが {len(nojn)} 件あります。何をするものか分からないため、ハーネスに説明を書かせるか、片付ける対象です。", ""]
        o += [f"- {f['p']}" for f in nojn[:30]] + [""]
    p2 = "\n".join(o)
    return p1, p2, len(nojn)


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
           "## このページで分かること", "",
           "端末の中で、仮想世界のプログラムを読み、動かす入口を実際に動かして調べた結果です（プログラムそのものは外に出していません）。6 時間に 1 回調べ直します。", "",
           "## あなたにとって", "",
           "ハーネスが「仮想世界を作った」と言っていても、実際に動くか・住人が AI で考えているか・眺める画面があるかを、ここで確かめられます。", "",
           "## 調べた結果", "",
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
        out += ["## 入口を動かした結果", "", "出力の先頭は、動かしたときに画面に出た文そのままです（英語のことがあります）。", "", "| 入口 | 結果 | 出力の先頭 |", "|---|---|---|"]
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
    p1, p2, _ = tools_pages(other_mids, ofiles, l.get("selfPatch"))
    outs = {
        "world/pages/02-status.md": page({"id": "status", "title": "今の実態（自動の調査）", "category": "仕様", "order": 2, **common}, world_status(load_report())),
        "tools/pages/01-overview.md": page({"id": "overview", "title": "全体像", "category": "仕様", "order": 1, **common}, p1 + "\n"),
        "tools/pages/02-parts.md": page({"id": "parts", "title": "道具と説明書の一覧", "category": "仕様", "order": 2, **common}, p2 + "\n"),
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
