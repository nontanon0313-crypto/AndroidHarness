#!/usr/bin/env python3
"""仕様サイト（Wiki）を作る。GitHub Actions（.github/workflows/wiki.yml）で main の更新のたびに動く。手元でも動く。

使い方: python3 scripts/build_wiki.py <出力フォルダ>
入力（二重管理を避けるため、既存の文書をそのまま使う）:
  - docs/wiki/pages/*.md   … 人が書く設計の意図・図・機能の状態（front matter）
  - docs/autonomy/*.md, BUILD_PROCEDURE.md, FEATURES.md, README.md … 設計書（原文のまま表示）
  - repowiki/*.md          … 元のアプリの解説（英語）
自動で作るもの: 実装ファイルの有無と最終更新・仕様より実装が新しいかの検出、DB の表の一覧と版、機能一覧、変更履歴。
外部の通信や AI の呼び出しはしない。
"""
import json
import re, os, re, subprocess, sys, shutil, datetime

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REPO_URL = "https://github.com/nontanon0313-crypto/AndroidHarness/blob/main/"
STATUSES = ["検証済み", "実装済み", "一部", "設計のみ", "未実装", "構想", "未確認"]


def git(*args):
    try:
        return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True, check=True).stdout.strip()
    except Exception:
        return ""


def last_commit(path):
    return git("log", "-1", "--format=%cI", "--", path) or None


def parse_front(text):
    if not text.startswith("---\n"):
        return {}, text
    end = text.index("\n---\n", 4)
    head, body = text[4:end], text[end + 5:]
    meta, key = {}, None
    for line in head.split("\n"):
        if re.match(r"^\s+- ", line) and key:
            meta.setdefault(key, []).append(line.strip()[2:].strip())
            continue
        m = re.match(r"^(\w+):\s*(.*)$", line)
        if not m:
            continue
        key, val = m.group(1), m.group(2).strip()
        if val.startswith("[") and val.endswith("]"):
            meta[key] = [v.strip() for v in val[1:-1].split(",") if v.strip()]
        elif val == "":
            meta[key] = []
        else:
            meta[key] = val
    return meta, body


# 2027-01-03 利用者「段階2とかいう言葉はおかしい。機能の内容がわかる名前を書くべき」：「段階 N」を段階の名前に置き換えて出す。
def stage_names():
    try:
        S = json.load(open(os.path.join(ROOT, "app/src/main/assets/product/stages.json"), encoding="utf-8"))
        return {int(x["no"]): x["name"].split("（")[0] for x in S.get("stages", [])}
    except Exception:
        return {}


STAGE = stage_names()


def name_stages(t):
    if not t or not STAGE:
        return t
    def rng(m):
        a, b = int(m.group(1)), int(m.group(2))
        return f"「{STAGE.get(a, a)}」から「{STAGE.get(b, b)}」までの段階" if a in STAGE and b in STAGE else m.group(0)
    t = re.sub(r"段階\s*(\d)\s*[〜~～-]\s*(\d)(?![\d-])", rng, t)
    def one(m):
        n = int(m.group(1))
        if n not in STAGE:
            return m.group(0)
        sub = m.group(2)
        return f"「{STAGE[n]}」の段階" + (f"の {n}{sub}" if sub else "")
    return re.sub(r"段階\s*(\d)((?:-\d+[a-z]?)+)?(?!\s*[「（(]?\s*(?:" + "|".join(re.escape(v[:2]) for v in STAGE.values()) + "))", one, t)


FILE_JA = {k: v for k, v in json.load(open(os.path.join(ROOT, "docs/wiki/file_names.json"), encoding="utf-8")).items() if not k.startswith("_")} \
    if os.path.exists(os.path.join(ROOT, "docs/wiki/file_names.json")) else {}


def file_info(path, page_date):
    full = os.path.join(ROOT, path)
    exists = os.path.exists(full)
    lc = last_commit(path) if exists else None
    newer = bool(exists and lc and page_date and lc > page_date)
    return {"path": path, "exists": exists, "lastCommit": lc, "url": REPO_URL + path, "newerThanPage": newer}


def features(meta):
    out = []
    for f in meta.get("features", []):
        parts = [p.strip() for p in f.split("|")]
        name = parts[0]
        status = parts[1] if len(parts) > 1 and parts[1] in STATUSES else "未確認"
        out.append({"name": name, "status": status, "evidence": parts[2] if len(parts) > 2 else ""})
    return out


def database_tables():
    src = open(os.path.join(ROOT, "app/src/main/java/com/androidharness/app/data/db/Database.kt"), encoding="utf-8").read()
    ver = re.search(r"version = (\d+),", src)
    tables = []
    for m in re.finditer(r"@Entity\(", src):
        seg = src[m.start():m.start() + 1500]
        dc = re.search(r"data class (\w+)", seg)
        tn = re.search(r'tableName\s*=\s*"([a-z_0-9]+)"', seg[:dc.start()] if dc else seg)
        if not dc or not tn:
            continue
        before = src[:m.start()].rstrip()
        doc = ""
        if before.endswith("*/"):
            j = before.rfind("/**")
            if j >= 0:
                doc = re.sub(r"\s*\*\s?", " ", before[j + 3:-2]).strip()[:160]
        tables.append({"table": tn.group(1), "entity": dc.group(1), "doc": doc})
    return (int(ver.group(1)) if ver else None), tables


def doc_page(path, category, order):
    text = open(os.path.join(ROOT, path), encoding="utf-8").read()
    title = next((l[2:].strip() for l in text.split("\n") if l.startswith("# ")), os.path.basename(path))
    pid = "doc-" + re.sub(r"[^a-z0-9]+", "-", path.lower()).strip("-")
    return {"id": pid, "title": title, "category": category, "order": order, "source": path,
            "sourceUrl": REPO_URL + path, "updated": last_commit(path), "body": text, "kind": "doc"}


def roadmap():
    """docs/autonomy/ROADMAP.md の予定表をダッシュボード用の一覧にする。"""
    path = os.path.join(ROOT, "docs/autonomy/ROADMAP.md")
    if not os.path.exists(path):
        return None
    text = open(path, encoding="utf-8").read()
    cols = ["区分", "名前", "状態", "実績開始", "実績完了", "見積もり開始", "見積もり完了", "当初の見積もり完了", "補足"]
    keys = ["kind", "name", "state", "actualStart", "actualEnd", "estStart", "estEnd", "baseEnd", "note"]
    items, phase, item = [], None, None
    for line in text.split("\n"):
        if not line.startswith("|") or line.startswith("|---"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if cells[0] == "区分" or len(cells) < len(cols):
            continue
        row = dict(zip(keys, cells))
        if row["kind"] == "フェーズ":
            phase = row["name"]; row["phase"] = None; item = None
        else:
            row["phase"] = phase
            # 「子」の行は、直前の「項目」の子（項目の進捗率＝完了した子 ÷ 子の数）。
            if row["kind"] == "子":
                row["parent"] = item
            else:
                item = row["name"]
        items.append(row)
    # 12/26 利用者「進捗が 100% になったのにまだ実行中のものがある」：子がすべて完了した項目は、表の書き忘れがあっても完了として出す
    # （実績完了は子の実績完了の最も遅いもの）。予定表の本体は定期確認が直す。
    for it in items:
        if it["kind"] != "項目" or it["state"] == "完了":
            continue
        kids = [c for c in items if c.get("kind") == "子" and c.get("parent") == it["name"] and c.get("phase") == it.get("phase")]
        if kids and all(c["state"] == "完了" for c in kids):
            it["state"] = "完了"
            it["actualEnd"] = it["actualEnd"] or max((c["actualEnd"] for c in kids if c["actualEnd"]), default="")
            it["note"] = (it["note"] + " （子の作業がすべて完了したので完了として表示）").strip()
    def section(title):
        m = re.search(r"^## " + re.escape(title) + r"\n(.*?)(?=^## |\Z)", text, re.S | re.M)
        return m.group(1).strip() if m else ""
    return {"updated": last_commit("docs/autonomy/ROADMAP.md"), "year": datetime.date.today().year, "items": items,
            "basis": section("見積もりの根拠"), "changes": section("見積もりの変更")}


def product_sites():
    base = os.path.join(ROOT, "docs/wiki/products")
    if not os.path.isdir(base):
        return []
    out = []
    for sid in sorted(os.listdir(base)):
        f = os.path.join(base, sid, "site.json")
        if os.path.exists(f):
            out.append((sid, json.load(open(f, encoding="utf-8"))))
    return sorted(out, key=lambda x: x[1].get("order", 50))


def site_links(sites, cur, prefix):
    """サイトの一覧（prefix は今のサイトから仕様サイトの一番上への相対の道）。"""
    links = [{"id": "harness", "title": "AndroidHarness 仕様（ハーネス本体）", "url": prefix or "./", "summary": "ハーネス本体の機能と動き", "current": cur == "harness"}]
    for sid, meta in sites:
        links.append({"id": sid, "title": meta["title"], "url": f"{prefix}products/{sid}/", "summary": meta.get("summary", ""), "current": cur == sid})
    return links


def build_product_site(out, sid, meta, sites, generated, commit):
    os.makedirs(out, exist_ok=True)
    pdir = os.path.join(ROOT, "docs/wiki/products", sid, "pages")
    pages = []
    for f in sorted(os.listdir(pdir)) if os.path.isdir(pdir) else []:
        if not f.endswith(".md"):
            continue
        path = f"docs/wiki/products/{sid}/pages/{f}"
        m, body = parse_front(open(os.path.join(ROOT, path), encoding="utf-8").read())
        pages.append({"id": m.get("id", f[:-3]), "title": m.get("title", f), "category": m.get("category", "仕様"), "order": int(m.get("order", 50)),
                      "source": path, "sourceUrl": REPO_URL + path, "updated": last_commit(path), "files": [], "docs": [], "related": [],
                      "taskMatch": [], "features": [], "auto": None, "body": name_stages(re.sub(r"^# .*\n+", "", body.lstrip())), "kind": "spec", "stale": [], "missing": []})
    data = {"generatedAt": generated, "commit": commit, "statuses": STATUSES, "pages": pages, "root": "../../../",
            "site": {"id": sid, "title": meta["title"], "intro": meta.get("intro", "")}, "sites": site_links(sites, sid, "../../")}
    with open(os.path.join(out, "data.json"), "w", encoding="utf-8") as fp:
        json.dump(data, fp, ensure_ascii=False)
    shutil.copy(os.path.join(ROOT, "docs/wiki/template.html"), os.path.join(out, "index.html"))


def main(out):
    os.makedirs(out, exist_ok=True)
    pages = []
    doc_ids = {}
    # 設計書・手順書（原文のまま）
    docs = sorted(f"docs/autonomy/{f}" for f in os.listdir(os.path.join(ROOT, "docs/autonomy")) if f.endswith(".md"))
    for i, p in enumerate(docs + ["BUILD_PROCEDURE.md", "FEATURES.md", "README.md"]):
        if os.path.exists(os.path.join(ROOT, p)):
            d = doc_page(p, "設計書・手順書（原文）", 100 + i)
            pages.append(d); doc_ids[p] = d["id"]
    rw = sorted(f for f in os.listdir(os.path.join(ROOT, "repowiki")) if f.endswith(".md") and f != "README.md")
    for i, f in enumerate(rw):
        d = doc_page("repowiki/" + f, "元のアプリの解説（英語・自律化の前）", 200 + i)
        pages.append(d); doc_ids["repowiki/" + f] = d["id"]
    # 人が書く仕様のページ
    ver, tables = database_tables()
    pdir = os.path.join(ROOT, "docs/wiki/pages")
    for f in sorted(os.listdir(pdir)):
        if not f.endswith(".md"):
            continue
        path = f"docs/wiki/pages/{f}"
        meta, body = parse_front(open(os.path.join(ROOT, path), encoding="utf-8").read())
        updated = last_commit(path)
        files = [file_info(p, updated) for p in meta.get("files", [])]
        # 本文の [docs/…md] を中の頁へのリンクにする
        body = re.sub(r"\[([\w./-]+\.md)\](?!\()", lambda m: f"[{m.group(1)}](#{doc_ids[m.group(1)]})" if m.group(1) in doc_ids else m.group(0), body)
        body = name_stages(body)
        for x in files:
            x["ja"] = FILE_JA.get(x["path"].rsplit("/", 1)[-1], "")
        page = {"about": name_stages(meta.get("about", "")), "forYou": name_stages(meta.get("forYou", "")),"id": meta.get("id", f[:-3]), "title": meta.get("title", f), "category": meta.get("category", "その他"),
                "order": int(meta.get("order", 50)), "source": path, "sourceUrl": REPO_URL + path, "updated": updated,
                "files": files, "docs": [{"path": d, "id": doc_ids.get(d), "url": REPO_URL + d} for d in meta.get("docs", [])],
                "related": meta.get("related", []), "taskMatch": meta.get("taskMatch", []), "features": [dict(f, name=name_stages(f["name"]), evidence=name_stages(f["evidence"])) for f in features(meta)],
                "auto": meta.get("auto"), "body": body, "kind": "spec",
                "stale": [x["path"] for x in files if x["newerThanPage"]], "missing": [x["path"] for x in files if not x["exists"]]}
        if page["auto"] == "database":
            page["dbVersion"], page["tables"] = ver, tables
        pages.append(page)
    # 機能一覧（各ページの機能の状態を集める）
    allf = [dict(f, page=p["id"], pageTitle=p["title"]) for p in pages if p["kind"] == "spec" for f in p["features"]]
    pages.append({"id": "features", "title": "機能一覧と実装の状態", "category": "全体", "order": 4, "kind": "features",
                  "features": allf, "body": "", "updated": None})
    log = git("log", "-80", "--date=format:%m/%d %H:%M", "--format=%ad\t%h\t%s").split("\n")
    pages.append({"id": "changelog", "title": "変更履歴（直近 80 件）", "category": "評価と進捗", "order": 42, "kind": "changelog",
                  "commits": [dict(zip(["at", "sha", "subject"], l.split("\t", 2))) for l in log if l], "body": "", "updated": None})
    # 12/29 利用者「新しくできるようになったこと、をどこかにまとめてほしい」：進捗ページが読む一覧（新しい順）。
    caps = []
    cp = os.path.join(ROOT, "docs/autonomy/CAPABILITIES.md")
    if os.path.exists(cp):
        for line in open(cp, encoding="utf-8"):
            m = re.match(r"^- (\d\d/\d\d) \| ([^|]+) \| (.+)$", line.strip())
            if m:
                caps.append({"day": m.group(1), "kind": m.group(2).strip(), "text": m.group(3).strip()})
    with open(os.path.join(out, "capabilities.json"), "w", encoding="utf-8") as fp:
        json.dump(list(reversed(caps)), fp, ensure_ascii=False)
    # 12/29 利用者「完成像の可視化とプロダクト設計基盤」：製品紹介ページ（harness-results の product.html）が読む元。
    pdir = os.path.join(out, "product")
    os.makedirs(pdir, exist_ok=True)
    for src in ["docs/product/features.json", "docs/product/scenarios.json", "app/src/main/assets/product/stages.json"]:
        if os.path.exists(os.path.join(ROOT, src)):
            shutil.copy(os.path.join(ROOT, src), os.path.join(pdir, os.path.basename(src)))
    # 01/02 利用者「後続の作業があるなら、具体的なステータスを持つべきかな」：進捗ページの段階の帯は、予定表の今の項目から
    # 作業・前提待ち・見届けの区間と今のステータスを組み立て直して置く（stages.json の書き直しを待たずに画面が予定表に追い付く）。
    try:
        import importlib.util as iu
        spec = iu.spec_from_file_location("stage_plan", os.path.join(ROOT, "scripts/stage_plan.py"))
        sp = iu.module_from_spec(spec); spec.loader.exec_module(sp)
        sj = os.path.join(pdir, "stages.json")
        now = datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=9)))
        S = sp.plan(json.load(open(sj, encoding="utf-8")), sp.roadmap_items(os.path.join(ROOT, "docs/autonomy/ROADMAP.md")), now)
        json.dump(S, open(sj, "w", encoding="utf-8"), ensure_ascii=False)
    except Exception as e:  # noqa: BLE001
        print("段階の区間を組み立てられない:", e)
    sites = product_sites()
    data = {"generatedAt": datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=9))).isoformat(timespec="seconds"),
            "commit": git("rev-parse", "--short", "HEAD"), "statuses": STATUSES, "pages": pages,
            "root": "../", "site": {"id": "harness", "title": "AndroidHarness 仕様"}, "sites": site_links(sites, "harness", "")}
    # 12/29 利用者「ハーネス自体の機能と、ハーネスが作ったものは wiki のページそのものを別に」「サイトそのものを分割するイメージ」：
    # ハーネスが作ったもの（docs/wiki/products/<名前>/）は products/<名前>/ に別のサイトとして作り、互いにリンクを置く。
    for sid, meta in sites:
        build_product_site(os.path.join(out, "products", sid), sid, meta, sites, data["generatedAt"], data["commit"])
    with open(os.path.join(out, "data.json"), "w", encoding="utf-8") as fp:
        json.dump(data, fp, ensure_ascii=False)
    shutil.copy(os.path.join(ROOT, "docs/wiki/template.html"), os.path.join(out, "index.html"))
    rm = roadmap()
    if rm:
        # 12/24 利用者「Claude が作業しないと進捗が見えないのはおかしい」：予定表の手書きとは別に、
        # 実際の改修（main のコミット）を時刻つきで自動で載せる。予定表の最終更新時刻も出す。
        jst = datetime.timezone(datetime.timedelta(hours=9))
        def at(ts): return datetime.datetime.fromtimestamp(int(ts), jst).strftime("%m/%d %H:%M")
        recent = []
        for l in git("log", "-30", "--no-merges", "--format=%at\t%h\t%s").split("\n"):
            if not l: continue
            ts, sha, subj = l.split("\t", 2)
            kind = "修正" if subj.startswith("fix") else "機能" if subj.startswith("feat") else "文書" if subj.startswith("docs") else "整理" if subj.startswith("chore") else "その他"
            recent.append({"at": at(ts), "sha": sha, "kind": kind, "subject": subj.split(":", 1)[-1].strip()[:140]})
        rm["recent"] = recent
        # 12/26 利用者「今後発生する問題も原因究明しなきゃいけない」：失敗の原因の登録簿を画面に渡す。
        fc = os.path.join(ROOT, "docs/autonomy/FAILURE_CAUSES.md")
        if os.path.exists(fc):
            causes = []
            for line in open(fc, encoding="utf-8").read().split("\n"):
                if not line.startswith("|") or line.startswith("|---"):
                    continue
                c = [x.strip() for x in line.strip().strip("|").split("|")]
                if len(c) >= 5 and c[0] != "見分け方":
                    causes.append({"match": c[0], "label": c[1], "cause": c[2], "fix": c[3], "state": c[4]})
            rm["failureCauses"] = causes
        last = git("log", "-1", "--format=%at", "--", "docs/autonomy/ROADMAP.md").strip()
        rm["roadmapUpdated"] = at(last) if last else None
        with open(os.path.join(out, "roadmap.json"), "w", encoding="utf-8") as fp:
            json.dump(rm, fp, ensure_ascii=False)
    # 12/27 利用者「私が確認しないと気が付かない作りは構造的に問題」：違和感の自動検知の結果を進捗ページへ（scripts/anomalies.py）。
    try:
        import anomalies
        latest = anomalies.load_latest()
        if latest:
            res = anomalies.evaluate(latest)
            with open(os.path.join(out, "anomalies.json"), "w", encoding="utf-8") as fp:
                json.dump(res, fp, ensure_ascii=False)
            # 01/02 利用者「足りないらしいよ」：端末の状態の推定（観測・推定・確かさ・過去の途切れ）と、状態の変わり目の記録を進捗ページへ。
            ds = dict(res["detail"].get("device_state") or {})
            hp = os.path.join(ROOT, "scripts/device_state_history.json")
            ds["history"] = (json.load(open(hp, encoding="utf-8")) if os.path.exists(hp) else [])[-10:]
            with open(os.path.join(out, "device_state.json"), "w", encoding="utf-8") as fp:
                json.dump(ds, fp, ensure_ascii=False)
    except Exception as e:
        print(f"  違和感の検知に失敗: {e}")
    # 12/31 利用者の参考「開発スケジュール・工数管理の可視化改善」：予定表の履歴から当初・実績・残り・予測・超過を作る（scripts/build_effort.py）。
    try:
        import build_effort
        with open(os.path.join(out, "effort.json"), "w", encoding="utf-8") as fp:
            json.dump(build_effort.build(), fp, ensure_ascii=False)
    except Exception as e:
        print(f"  工数の集計に失敗: {e}")
    stale = [(p["id"], p["stale"]) for p in pages if p.get("stale")]
    missing = [(p["id"], p["missing"]) for p in pages if p.get("missing")]
    print(f"ページ {len(pages)}・仕様のページ {sum(p['kind'] == 'spec' for p in pages)}・機能 {len(allf)}")
    for pid, s in missing:
        print(f"  存在しない実装ファイル: {pid}: {s}")
    for pid, s in stale:
        print(f"  実装の方が新しい: {pid}: {len(s)} 件")
    return 1 if missing else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "build/wiki")))
