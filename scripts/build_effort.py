# 役割：予定表（docs/autonomy/ROADMAP.md）の git の履歴から、項目ごとの当初の見積もり（最初に予定表へ載ったときの見積もり開始〜完了）・
# 実績（実績開始〜完了、または今まで）・残り・完了予測・超過を作り、進捗ページの工数の欄（wiki/effort.json）に渡す。
# 当初の見積もりは履歴から取るので、予定表の見積もりを書き換えても過去の超過は消えない（12/31 利用者の参考の 8）。
# 時間は「経過時間」（開始から完了までの時間。Claude が実際に手を動かした時間ではない）。記録の無いものは「不明」（null）にする。
import datetime as dt
import json
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PATH = "docs/autonomy/ROADMAP.md"
JST = dt.timezone(dt.timedelta(hours=9))


def git(*a):
    return subprocess.run(["git", *a], cwd=ROOT, capture_output=True, text=True).stdout


def parse_time(s):
    m = re.match(r"(\d+)/(\d+)(?:\s+(\d+):(\d+))?", (s or "").strip())
    if not m:
        return None
    mo, d = int(m[1]), int(m[2])
    return dt.datetime(2026 if mo >= 10 else 2027, mo, d, int(m[3] or 0), int(m[4] or 0), tzinfo=JST)


def rows(text):
    """予定表の行を (区分, 名前, 状態, 実績開始, 実績完了, 見積もり開始, 見積もり完了, 当初, 補足, フェーズ) で返す。"""
    out, phase = [], None
    for line in text.split("\n"):
        if not line.startswith("|") or line.startswith("|---"):
            continue
        c = [x.strip() for x in line.strip().strip("|").split("|")]
        if len(c) < 9 or c[0] not in ("フェーズ", "項目", "子"):
            continue
        if c[0] == "フェーズ":
            phase = c[1]
            continue
        out.append({"kind": c[0], "name": c[1], "state": c[2], "as": c[3], "ae": c[4], "es": c[5], "ee": c[6],
                    "base": c[7], "note": c[8], "phase": phase})
    return out


def key(name):
    # 名前の先頭 24 文字で同じ項目とみなす（後ろに補足を書き足して名前が伸びることがあるため）
    return re.sub(r"\s+", "", name)[:24]


def hours(a, b):
    return round((b - a).total_seconds() / 3600, 1) if a and b and b >= a else None


def ensure_full_history():
    """01/01 05:49：定期点検の作業場所が浅い取得（履歴 1 版）だと、最初の見積もり＝今の見積もりになり、遅れが 0 に見えて
    違和感 reestimate_due が点検では 0 件・手元では 4 件と食い違った。浅ければ履歴を取り直す（取れなければそのまま）。"""
    try:
        if git("rev-parse", "--is-shallow-repository").strip() == "true":
            subprocess.run(["git", "-C", ROOT, "fetch", "-q", "--unshallow"], timeout=120, check=False)
    except Exception:
        pass


def history():
    """項目ごとに、最初に見積もり開始・完了が両方載った版の値と、見積もり完了が変わった回数。
    あわせて、日ごとの最後の版での「終わっていない項目の見積もり完了のいちばん遅い日」（完成予測の推移）。"""
    first, changes, last_ee, trend = {}, {}, {}, {}
    for line in git("log", "--reverse", "--format=%H %cI", "--", PATH).splitlines():
        h, at = line.split(" ", 1)
        rs = rows(git("show", f"{h}:{PATH}"))
        ends = [parse_time(r["ee"]) for r in rs if r["kind"] == "項目" and r["state"] not in ("完了", "保留") and parse_time(r["ee"])]
        if ends:
            trend[at[5:10].replace("-", "/")] = {"end": max(ends).strftime("%m/%d"), "open": len(ends)}
        for r in rs:
            if r["kind"] != "項目":
                continue
            k = key(r["name"])
            s, e = parse_time(r["es"]), parse_time(r["ee"])
            if k not in first and s and e:
                first[k] = {"start": s, "end": e, "at": at[:16]}
            if e and last_ee.get(k) and last_ee[k] != e:
                changes[k] = changes.get(k, 0) + 1
            if e:
                last_ee[k] = e
    return first, changes, trend


def build(now=None):
    now = now or dt.datetime.now(JST)
    allr = rows(open(os.path.join(ROOT, PATH), encoding="utf-8").read())
    cur, kids, last = [], {}, None
    for r in allr:
        if r["kind"] == "項目":
            cur.append(r); last = key(r["name"])
        elif last:
            kids.setdefault(last, []).append(r)
    ensure_full_history()
    first, changes, trend = history()
    y1 = now.replace(hour=0, minute=0, second=0, microsecond=0)
    y0 = y1 - dt.timedelta(days=1)
    items = []
    for r in cur:
        k = key(r["name"])
        f = first.get(k)
        # 予定表の「当初の見積もり完了」の列があれば、履歴より先にそれを当初の見積もりにする（履歴が浅くても遅れを測れる）。
        b = parse_time(r.get("base"))
        # 01/01 16:25 利用者「タスク進捗ページはなんで変わってないの？」：引き直し（scripts/replan.py）で当初の見積もり完了を新しくしても、
        # 履歴の最初の見積もりの方が早いとそちらを使っていたので、予定差・超過ランキング・全体の計画が引き直す前のままだった。予定表の列を正とする。
        if b:
            # 始まりも予定表の見積もり開始（引き直しでは着手済みは実績の着手）を使う。
            f = dict(f or {"at": None}, start=parse_time(r["es"]) or (f or {}).get("start") or b, end=b)
            # まだ着手していない項目は、残りの数え方（今か見積もり開始の遅い方から）に合わせて始まりを今より前にしない（2-1c の -41h）。
            if not parse_time(r["as"]) and f["start"] and f["start"] < now and r.get("state") not in ("完了", "保留"):
                f["start"] = min(now, b)
            if f["start"] and f["start"] > b:
                f["start"] = b
        a_s, a_e = parse_time(r["as"]), parse_time(r["ae"])
        e_s, e_e = parse_time(r["es"]), parse_time(r["ee"])
        plan = hours(f["start"], f["end"]) if f else None
        held = r["state"] == "保留"
        if r["state"] == "完了" or (r["state"].startswith("打ち切り") and a_e):
            actual = hours(a_s, a_e)
            remain = 0.0 if actual is not None else None
        elif a_s:
            actual = hours(a_s, min(now, a_e) if a_e else now)
            remain = 0.0 if held else (hours(now, e_e) if e_e and e_e > now else 0.0)
        else:
            actual = 0.0
            remain = 0.0 if held else hours(max(e_s, now) if e_s else now, e_e) if e_e else None
        fc = round(actual + remain, 1) if actual is not None and remain is not None else None
        over = round(fc - plan, 1) if fc is not None and plan is not None else None
        # 終わっていない項目は、見積もり完了を過ぎていたら残りを 0 にしているので、遅れの分も超過に入れる
        late = hours(e_e, now) if e_e and r["state"] in ("実行中", "未着手") and e_e < now else None
        # 12/31 05:49 利用者「168H も超過を放置し続けてるのは何？」：経過時間で数えるので、週 1 回の繰り返しの作業（1 回 1 時間ほど）が
        # 1 週間ずっと「実行中」で +168h に見え、本当に止まっていた「利用者の判断待ち」（5 日聞いていない）が埋もれていた。
        # 繰り返しの作業は超過に数えず、止まっている理由（利用者の判断待ち・手動インストール待ち）を項目に付ける。
        recurring = bool(re.match(r"(週\s*1\s*回|毎日|毎週|日曜)", r["name"]))
        open_notes = [r["note"]] * (r["state"] not in ("完了",)) + [c["note"] for c in kids.get(k, []) if c["state"] not in ("完了",)]
        blocked = next((w for w in ("利用者の判断待ち", "手動インストール待ち") if any(re.search(w + r"[。．）]|" + w + "$", n) for n in open_notes)), None) \
            if r["state"] != "完了" else None
        if recurring:
            over = None
        items.append({
            "name": r["name"], "phase": r["phase"], "state": r["state"], "recurring": recurring, "blocked": blocked,
            "plan": plan, "planEnd": f["end"].strftime("%m/%d %H:%M") if f else None,
            "plannedAt": f["at"] if f else None, "actual": actual, "remain": remain, "forecast": fc,
            "over": over, "lateH": late, "estChanges": changes.get(k, 0),
            "start": (a_s or e_s).strftime("%m/%d %H:%M") if (a_s or e_s) else None,
            "end": (a_e or e_e).strftime("%m/%d %H:%M") if (a_e or e_e) else None,
            "note": r["note"][-400:],
            # 12/31 07:32：補足の後ろ 400 字だけ見ると、前の方の「整理：」を見落として遅れの整理の漏れに誤って数えた。
            "sortedNote": bool(re.search(r"整理(し直し)?：", r["note"])),
            # 01/01 20:54 利用者「グラフ系は昨日1日分の進捗を色変えてほしいな」：昨日（0 時〜24 時）に動いていた時間と、昨日終わったか。
            "kind": r["kind"],
            "yday": round(hours(max(a_s, y0), min(a_e or now, y1)), 1) if a_s and max(a_s, y0) < min(a_e or now, y1) else 0.0,
            "ydayDone": bool(a_e and y0 <= a_e < y1 and r["state"] == "完了"),
        })
    known = [x for x in items if x["plan"] is not None and x["forecast"] is not None]
    by = {}
    for x in known:
        p = by.setdefault(x["phase"] or "－", {"phase": x["phase"] or "－", "plan": 0, "actual": 0, "remain": 0, "items": 0, "done": 0})
        # 01/01 16:47 利用者「6 効率の改善 +117h…まだ24h越えのタスクが残っている。引き直し方が悪いのでは？」：フェーズの超過に、終わった項目の昔の超過
        # （当初の見積もりが無い・0 の項目は実績の全部）を足していた。引き直した後の予定は「終わった分は実績・残りは引き直した見積もり」なので、
        # 終わった・打ち切った項目は実績をそのまま予定にし、超過は終わっていない項目の分だけにする（昔の超過は項目ごとの記録に残る）。
        closed = x["state"] in ("完了", "保留") or str(x["state"]).startswith("打ち切り")
        p["plan"] += x["actual"] if closed else x["plan"]; p["actual"] += x["actual"]; p["remain"] += x["remain"]; p["items"] += 1
        p["done"] += x["state"] == "完了"
        p["histOver"] = p.get("histOver", 0) + ((x["over"] or 0) if closed else 0)
        # 昨日の進捗は子の無い行（子、または子を持たない項目）だけで足す（親と子で二重に数えない）。
        if x["kind"] == "子" or not any(y["kind"] == "子" and y["phase"] == x["phase"] for y in items):
            p["yday"] = p.get("yday", 0) + x["yday"]
        p["ydayDone"] = p.get("ydayDone", 0) + (1 if x["ydayDone"] else 0)
    phases = sorted(({**v, "plan": round(v["plan"], 1), "actual": round(v["actual"], 1), "remain": round(v["remain"], 1),
                      "histOver": round(v.get("histOver", 0), 1), "yday": round(v.get("yday", 0), 1), "ydayDone": v.get("ydayDone", 0),
                      "over": round(v["actual"] + v["remain"] - v["plan"], 1)} for v in by.values()),
                    key=lambda v: -(v["actual"] + v["remain"]))
    ends = [parse_time(x["end"]) for x in items if x["end"] and x["state"] not in ("完了", "保留")]
    # 01/01 16:25：予定の終わりも、各行の当初の見積もり完了（引き直した値）から出す（履歴の最初の値だと 02/21 のような古い計画が残った）。
    first_ends = [parse_time(x["planEnd"]) for x in items if x.get("planEnd") and x["state"] not in ("保留",) and not str(x["state"]).startswith("打ち切り")]
    first_ends = [t for t in first_ends if t]
    s = {
        "items": len(items), "known": len(known), "unknown": len(items) - len(known),
        "done": sum(x["state"] == "完了" for x in items),
        "plan": round(sum((x["actual"] if (x["state"] in ("完了", "保留") or str(x["state"]).startswith("打ち切り")) else x["plan"]) for x in known), 1),
        "actual": round(sum(x["actual"] for x in known), 1),
        "remain": round(sum(x["remain"] for x in known), 1), "forecast": round(sum(x["forecast"] for x in known), 1),
        "planEnd": max(first_ends).strftime("%m/%d") if first_ends else None,
        "forecastEnd": max(ends).strftime("%m/%d") if ends else None,
    }
    s["over"] = round(s["forecast"] - s["plan"], 1)
    s["progress"] = round(100 * s["actual"] / s["forecast"]) if s["forecast"] else None
    if first_ends and ends:
        s["delayDays"] = (max(ends).date() - max(first_ends).date()).days
    # 01/01 16:30：終わった・打ち切った項目は超過のランキングに残さない（利用者「色んなページに完了したタスクが残り続けている」）。
    over = sorted((x for x in items if (x["over"] or 0) > 0 and x["state"] not in ("完了", "保留") and not str(x["state"]).startswith("打ち切り")),
                  key=lambda x: -x["over"])[:10]
    tl = [{"day": d, **v} for d, v in trend.items()]
    if tl:
        s["firstPlanEnd"] = tl[0]["end"]
        s["firstPlanAt"] = tl[0]["day"]
    return {"generatedAt": now.isoformat(timespec="minutes"), "unit": "経過時間（時間）", "summary": s, "trend": tl,
            "phases": phases, "overrun": over, "items": items,
            "note": "当初＝その項目が初めて予定表に見積もり付きで載ったときの見積もり（git の履歴から）。実績＝実績開始から完了（または今）まで。"
                    "残り＝今から見積もり完了まで。完了予測＝実績＋残り。時間は経過時間で、Claude やハーネスが手を動かした時間ではない。"
                    "当初の見積もりが無い項目は数えず「不明」に入れる。"}


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else None
    res = build()
    if out:
        with open(out, "w", encoding="utf-8") as fp:
            json.dump(res, fp, ensure_ascii=False)
    print(json.dumps(res["summary"], ensure_ascii=False))
    for p in res["phases"][:8]:
        print(p["phase"][:30], p)
    for o in res["overrun"][:5]:
        print("超過", o["over"], o["name"][:40], o["plan"], o["actual"], o["remain"])
