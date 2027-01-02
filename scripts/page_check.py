#!/usr/bin/env python3
"""進捗ページ（harness-results の index.html）を実際に描画し、利用者に指摘された表示の約束が守られているかを確かめる画面検査。
2027-01-02 利用者「毎回更新漏ればかりだけど、毎回その場で対応してるんだね？それじゃダメ。今後は失敗しないように対策まで行って。」
利用者が表示の漏れを指摘したら、直すのと同じコミットでここに検査を 1 つ足す（CHECKS の reason に指摘を書く）。

使い方: python3 scripts/page_check.py [--site DIR] [--out FILE] [--now 2027-01-02T00:40]
  --site を省くと origin/harness-results を一時フォルダに展開して検査する。
  失敗した検査は「表示」の違和感 page_check として anomalies.py が出す（結果は wiki/page_check.json にも置く）。
"""
import datetime as dt
import functools
import http.server
import json
import os
import subprocess
import sys
import tempfile
import threading

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JST = dt.timezone(dt.timedelta(hours=9))

# 検査ごとに、元になった利用者の指摘を残す（消さない）。
REASONS = {
    "loaded": "12/28 利用者：欄が「読み込み中…」「読めませんでした」のまま残っていないこと",
    "today_label": "01/02 利用者「0時に更新されているようにして。0時過ぎたら前日の成果を確認しているため」：今日・昨日の欄が今日の日付で出ること",
    "done_sorted": "01/02 利用者「今日・昨日に終わったことが時系列順じゃない」：一覧が終わった時刻の新しい順に並ぶこと",
    "cap_all_recent": "01/02 利用者「新しくできるようになったことは1件のみ？」：今日・昨日の分が畳まれず全部出ること",
    "cap_thin": "01/02 利用者「新しくできるようになったことは1件のみ？」：前日に開発の項目が終わったのに、できるようになったことが書かれていない（書き漏れ）",
    "eff_latest_day": "01/02 利用者「作業効率がまた下がってるけど」：効率の推移の最新の終わった日が昨日であること（年をまたぐ並びの誤りで 12/31 が出た）",
    "eff_order": "01/02 同上：効率の推移の日付が古い順に正しく並ぶこと",
    "wiki_fresh": "01/02 利用者「0時に更新されているようにして」：0:30 を過ぎたら、ページの元データ（effort.json）が今日の 0 時より後に作られていること",
    "no_overflow": "12/28 利用者：狭い画面（320px）で横にはみ出さないこと",
    "device_state": "01/02 利用者「どっちも動いてるけど」「足りないらしいよ」：端末の状態の欄が、観測した事実（最後の生存通知・最後の書き戻しからの分）と推定・原因の確定かを分けて出し、端末の停止を確定と出さないこと",
    "plan_status": "01/02 利用者「それは後続の作業を待っているのでは？…後続の作業があるなら、具体的なステータスを持つべきかな」：全体の計画に「確かめの待ち」が無く、終わっていない段階ごとに今のステータスと区間（作業・前提待ち・見届け）が出ること",
}

JS = r"""
() => {
  const txt = id => (document.getElementById(id) || {}).innerText || '';
  const out = {};
  out.loading = [...document.querySelectorAll('section')].filter(s => s.offsetParent !== null)
    .filter(s => /読み込み中…|読めませんでした/.test(s.innerText)).map(s => (s.querySelector('h2') || {}).innerText || s.id);
  const done = document.getElementById('g-done');
  out.doneLabels = done ? [...done.querySelectorAll('b')].map(b => b.innerText) : [];
  out.doneLists = done ? [...done.querySelectorAll('ul.iss')].map(ul => [...ul.querySelectorAll(':scope > li')].filter(li => li.textContent.trim() !== 'なし').map(li => li.textContent.trim().slice(0, 5))) : [];
  const cap = document.getElementById('g-cap');
  out.capTop = cap ? [...cap.querySelectorAll(':scope > ul li')].map(li => (li.querySelector('span.small') || {}).innerText || '') : [];
  out.effDays = [...document.querySelectorAll('#g-eff .lab .small')].map(s => s.innerText).filter(t => /^（\d\d\/\d\d）$/.test(t));
  out.scrollW = document.documentElement.scrollWidth;
  const plan = document.getElementById('plan-ms');
  out.planText = plan ? plan.innerText : '';
  out.planStatus = [...document.querySelectorAll('#g-plan text.st-now')].map(t => t.textContent);
  out.dst = txt('g-dst');
  return out;
}
"""


def extract_site():
    d = tempfile.mkdtemp(prefix="pagecheck_")
    subprocess.run(["git", "-C", ROOT, "fetch", "-q", "origin", "+refs/heads/harness-results:refs/remotes/origin/harness-results"], check=False)
    # 01/02：生存通知（results/heartbeat.json）も検査に使うので results を丸ごと出す。
    tar = subprocess.run(["git", "-C", ROOT, "archive", "origin/harness-results", "index.html", "results", "wiki", "eval"],
                         capture_output=True)
    if tar.returncode != 0:
        tar = subprocess.run(["git", "-C", ROOT, "archive", "origin/harness-results", "index.html", "results", "wiki"], capture_output=True)
    subprocess.run(["tar", "-x", "-C", d], input=tar.stdout, check=True)
    return d


def serve(site):
    class Quiet(http.server.SimpleHTTPRequestHandler):
        def log_message(self, *a):
            pass
    h = functools.partial(Quiet, directory=site)
    srv = http.server.ThreadingHTTPServer(("127.0.0.1", 0), h)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    return srv


def render(site, now, width):
    from playwright.sync_api import sync_playwright
    srv = serve(site)
    try:
        with sync_playwright() as p:
            exe = next((x for x in ("/usr/bin/google-chrome", "/usr/bin/chromium", "/usr/bin/chromium-browser") if os.path.exists(x)), None)
            b = p.chromium.launch(executable_path=exe, args=["--no-sandbox"]) if exe else p.chromium.launch(args=["--no-sandbox"])
            ctx = b.new_context(viewport={"width": width, "height": 900}, timezone_id="Asia/Tokyo", locale="ja-JP")
            pg = ctx.new_page()
            # ページの Date を検査の時刻に合わせる（--now の再現用）。
            ms = int(now.timestamp() * 1000)
            pg.add_init_script(f"""(()=>{{const R=Date,off={ms}-R.now();class D extends R{{constructor(...a){{a.length?super(...a):super(R.now()+off)}}static now(){{return R.now()+off}}}}window.Date=D}})()""")
            pg.route("**/*", lambda r: r.abort() if not r.request.url.startswith(f"http://127.0.0.1:{srv.server_port}") else r.continue_())
            pg.goto(f"http://127.0.0.1:{srv.server_port}/index.html")
            pg.wait_for_timeout(5000)
            res = pg.evaluate(JS)
            b.close()
            return res
    finally:
        srv.shutdown()


def md_key(s, now):
    m, d = int(s[:2]), int(s[3:5])
    k = m * 100 + d
    return (now.year - (k > now.month * 100 + now.day)) * 10000 + k


def check(site, now):
    r = render(site, now, 360)
    narrow = render(site, now, 320)
    today = now.strftime("%m/%d")
    yest = (now - dt.timedelta(days=1)).strftime("%m/%d")
    fails = []

    def fail(cid, why):
        fails.append({"id": cid, "why": why, "reason": REASONS[cid]})

    if r["loading"]:
        fail("loaded", "読み込めていない欄：" + "・".join(r["loading"][:6]))
    if r["doneLabels"] and not any(today in x for x in r["doneLabels"][:1]):
        fail("today_label", f"今日の欄の日付 {r['doneLabels'][:1]}・今は {today}")
    for i, lst in enumerate(r["doneLists"]):
        ts = [t for t in lst if len(t) >= 5 and t[2] == ":"]
        if len(ts) < len(lst):
            fail("done_sorted", f"{i + 1} 番目の一覧に時刻の無い行がある（{len(lst) - len(ts)} 行）")
            break
        if ts != sorted(ts, reverse=True):
            fail("done_sorted", f"{i + 1} 番目の一覧の時刻が新しい順でない：{' '.join(ts[:6])}")
            break
    caps = json.load(open(os.path.join(site, "wiki/capabilities.json"), encoding="utf-8"))
    want = sum(1 for c in caps if c.get("day") in (today, yest))
    if len(r["capTop"]) != want:
        fail("cap_all_recent", f"今日・昨日の分 {want} 件のうち画面に出ているのは {len(r['capTop'])} 件")
    try:
        rm = json.load(open(os.path.join(site, "wiki/roadmap.json"), encoding="utf-8"))
        ydone = sum(1 for x in rm.get("items") or [] if x.get("state") == "完了" and str(x.get("actualEnd", "")).startswith(yest)
                    and x.get("kind") in ("項目", "子"))
        ycap = sum(1 for c in caps if c.get("day") == yest)
        # 終わった項目 4 件につき 1 件は能力として書かれているはず（01/01：18 件終わって 1 件だけだった）。
        if now.hour >= 1 or now.minute >= 30:
            if ydone >= 4 and ycap < ydone // 4:
                fail("cap_thin", f"昨日（{yest}）終わった開発の項目 {ydone} 件に対し、新しくできるようになったこと {ycap} 件")
    except Exception as e:  # noqa: BLE001
        fail("cap_thin", f"予定表を読めない：{e}")
    latest = json.load(open(os.path.join(site, "results/latest.json"), encoding="utf-8"))
    effdays = sorted({x[:5] for x in latest.get("efficiency") or [] if isinstance(x, str) and x[2:3] == "/"}, key=lambda s: md_key(s, now))
    shown = [x.strip("（）") for x in r["effDays"]]
    if shown and yest in effdays and now.hour >= 1 and shown[0] != yest:
        fail("eff_latest_day", f"効率の推移の最新の終わった日が {shown[0]}（昨日 {yest} の行は端末の記録にある）")
    if effdays and effdays[-1] == today:
        effdays = effdays[:-1]
    # 画面の並びは parseEff 後の days 配列に依存するので、元データ側で年またぎの並びを確かめる。
    dev_order = [x[:5] for x in latest.get("efficiency") or [] if isinstance(x, str) and x[2:3] == "/"]
    if dev_order and [md_key(s, now) for s in dev_order] != sorted([md_key(s, now) for s in dev_order], reverse=True):
        # 端末の並びが崩れていても画面が並べ直していれば表示は正しい。画面の最新の日で判定する。
        if shown and effdays and shown[0] != effdays[-1]:
            fail("eff_order", f"端末の並び {' '.join(dev_order[:4])}・画面の最新 {shown[0]}・正しい最新 {effdays[-1]}")
    try:
        ef = json.load(open(os.path.join(site, "wiki/effort.json"), encoding="utf-8"))
        ga = dt.datetime.fromisoformat(str(ef.get("generatedAt")).replace("Z", "+00:00"))
        if ga.tzinfo is None:
            ga = ga.replace(tzinfo=JST)
        if (now.hour, now.minute) >= (0, 30) and ga.astimezone(JST) < now.replace(hour=0, minute=0, second=0, microsecond=0):
            fail("wiki_fresh", f"effort.json は {ga.astimezone(JST):%m/%d %H:%M} 作成（今日の 0 時より前）")
    except Exception as e:  # noqa: BLE001
        fail("wiki_fresh", f"effort.json を読めない：{e}")
    try:
        sj = json.load(open(os.path.join(site, "wiki/product/stages.json"), encoding="utf-8"))
        open_st = [x for x in sj.get("stages", []) if x.get("status") != "完了"]
        probs = []
        if "確かめの待ち" in r.get("planText", ""):
            probs.append("「確かめの待ち」の表示が残っている")
        if len(r.get("planStatus") or []) < len(sj.get("stages", [])):
            probs.append(f"ステータスの行 {len(r.get('planStatus') or [])} 件・段階 {len(sj.get('stages', []))} 件")
        if any(not x.get("segments") or not x.get("statusNow") for x in open_st):
            probs.append("区間かステータスの無い段階：" + "・".join(f"段階{x.get('no')}" for x in open_st if not x.get("segments") or not x.get("statusNow")))
        if probs:
            fail("plan_status", "・".join(probs))
    except Exception as e:  # noqa: BLE001
        fail("plan_status", f"段階を読めない：{e}")
    dst = r.get("dst") or ""
    probs = []
    if "推定：" not in dst or "観測した事実" not in dst or "原因：" not in dst:
        probs.append("推定・観測した事実・原因の確定かの欄が無い")
    if os.path.exists(os.path.join(site, "results/latest.json")) and "最後の書き戻しから" not in dst:
        probs.append("最後の書き戻しからの分が無い")
    if os.path.exists(os.path.join(site, "results/heartbeat.json")) and "最後の生存通知から" not in dst:
        probs.append("生存通知が届いているのに、最後の生存通知からの分が無い")
    if "停止" in dst.split("\n")[0] and "未確定" not in dst:
        probs.append("端末の停止を確定として出している")
    if probs:
        fail("device_state", "・".join(probs))
    if narrow["scrollW"] > 322:
        fail("no_overflow", f"320px の幅でページの横幅が {narrow['scrollW']}px")
    return {"checkedAt": now.isoformat(timespec="seconds"), "checks": len(REASONS), "fails": fails}


def main(argv):
    site = argv[argv.index("--site") + 1] if "--site" in argv else extract_site()
    now = dt.datetime.fromisoformat(argv[argv.index("--now") + 1]).replace(tzinfo=JST) if "--now" in argv else dt.datetime.now(JST)
    res = check(site, now)
    if "--out" in argv:
        json.dump(res, open(argv[argv.index("--out") + 1], "w", encoding="utf-8"), ensure_ascii=False)
    print(f"画面検査 {res['checks']} 種・失敗 {len(res['fails'])}")
    for f in res["fails"]:
        print(f"- {f['id']}：{f['why']}（{f['reason']}）")
    return 1 if res["fails"] else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
