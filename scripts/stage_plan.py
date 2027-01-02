#!/usr/bin/env python3
"""段階（stages.json）の期間を、予定表（ROADMAP.md）の項目から「作業中・前提待ち・見届け中」の具体的な区間に組み立てる。
2027-01-02 利用者「それは後続の作業を待っているのでは？確かめる作業を待っているのではなく。後続の作業があるなら、具体的なステータスを持つべきかな。」
前は段階の項目の終わりに「見届けの期間 N 日」を一律に足して「確かめの待ち」と描き、その中に後続の作業（4-1〜4-3 など）が入っていた。

区間の決め方（段階ごと・段階の順に）：
  作業     ＝ その段階の予定表の項目の最初の開始〜最後の終わり（終わった項目は実績、残りは見積もり）
  前提待ち ＝ needs の段階の作業がまだ終わらないとき、自分の作業の終わり〜前提の作業の終わり（何を待つかを書く）
  見届け   ＝ 作業と前提が全部終わってから observeDays 日（確かめ方 check の数字が続くのを見る）。作業が残っている間は始まらない
使い方: python3 scripts/stage_plan.py [--write] [--check]
  --write  app/src/main/assets/product/stages.json を書き直す（replan.py と build_wiki.py も同じ関数を使う）
  --check  食い違い（段階の目安より後に残る項目・古い waitFrom・区間の無い段階）を出す。anomalies.py の stage_plan_bad
"""
import datetime as dt
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JST = dt.timezone(dt.timedelta(hours=9))
STAGES = os.path.join(ROOT, "app/src/main/assets/product/stages.json")
ROADMAP = os.path.join(ROOT, "docs/autonomy/ROADMAP.md")

# 段階ごとの前提と見届けの日数。前提は stages.json の why に書いてあった依存を数字にした（12/30・12/31 利用者の決定の確かめ方）。
DEFAULTS = {
    2: {"needs": [], "observeDays": 1},
    3: {"needs": [2], "observeDays": 7},   # 自分を直せる道ができてから Claude が抜ける
    4: {"needs": [2], "observeDays": 3},   # ハーネス自身の直しで達成する
    5: {"needs": [2], "observeDays": 7},   # 段階 2 の自分の直しの道ができてから取り入れる
    6: {"needs": [], "observeDays": 5},    # ほかの段階に依存しない
    7: {"needs": [5], "observeDays": 10},  # 段階 5 の取り入れの道ができてから
}


def md(s, now):
    m = re.search(r"(\d+)/(\d+)(?:\s+(\d+):(\d+))?", s or "")
    if not m:
        return None
    t = dt.datetime(now.year, int(m[1]), int(m[2]), int(m[3] or 0), int(m[4] or 0), tzinfo=JST)
    if t < now - dt.timedelta(days=183):
        t = t.replace(year=now.year + 1)
    elif t > now + dt.timedelta(days=183):
        t = t.replace(year=now.year - 1)
    return t


def roadmap_items(path=ROADMAP):
    """予定表の「段階N」のフェーズの項目・子を段階の番号ごとに返す。"""
    out, cur = {}, None
    for line in open(path, encoding="utf-8"):
        c = [x.strip() for x in line.split("|")]
        if len(c) < 10:
            continue
        if c[1] == "フェーズ":
            m = re.match(r"段階(\d)", c[2])
            cur = int(m[1]) if m else None
        elif c[1] in ("項目", "子") and cur:
            out.setdefault(cur, []).append({"kind": c[1], "name": c[2], "state": c[3], "actualStart": c[4], "actualEnd": c[5],
                                            "estStart": c[6], "estEnd": c[7]})
    return out


def closed(x):
    return x["state"] == "完了" or x["state"].startswith("打ち切り")


def fmt(t):
    return t.strftime("%m/%d %H:%M")


def plan(S, items, now):
    """S（stages.json の中身）を書き換える。段階ごとに segments・statusNow・start・target を入れ、waitFrom・waitTo を消す。"""
    work_end = {}
    for st in S.get("stages", []):
        no = st.get("no")
        st.pop("waitFrom", None)
        st.pop("waitTo", None)
        if st.get("status") == "完了":
            st["segments"] = []
            st["statusNow"] = "完了" + (f"（{st.get('doneAt')}）" if st.get("doneAt") else "")
            work_end[no] = md(st.get("doneAt") or st.get("target"), now) or now
            continue
        d = DEFAULTS.get(no, {"needs": [], "observeDays": 0})
        st.setdefault("needs", d["needs"])
        st.setdefault("observeDays", d["observeDays"])
        its = items.get(no, [])
        top = [x for x in its if x["kind"] == "項目"] or its
        starts = [md(x["actualStart"] or x["estStart"], now) for x in its]
        starts = [t for t in starts if t]
        ends = [md(x["actualEnd"] if closed(x) else x["estEnd"], now) for x in its]
        ends = [t for t in ends if t]
        open_ = [x for x in its if not closed(x) and x["state"] != "保留"]
        ws = min(starts) if starts else now
        we = max(ends) if ends else ws
        if open_ and we < now:
            we = now  # 見積もりを過ぎて残っている項目は今も作業中（遅れは late_items が出す）
        work_end[no] = we
        pre = [(n, work_end.get(n)) for n in st["needs"]]
        pre = [(n, t) for n, t in pre if t and t > we]
        pe = max((t for _, t in pre), default=we)
        os_ = max(we, pe)
        oe = os_ + dt.timedelta(days=st["observeDays"])
        names = {s.get("no"): s.get("name", "") for s in S["stages"]}
        seg = [{"kind": "作業", "from": fmt(ws), "to": fmt(we),
                "detail": f"項目 {sum(1 for x in top if closed(x))}/{len(top)} 完了" + (f"・残り {len(open_)} 件" if open_ else "")}]
        if pe > we:
            seg.append({"kind": "前提待ち", "from": fmt(we), "to": fmt(pe),
                        "detail": "・".join(f"段階{n} {names.get(n, '')} の作業の終わり（{t:%m/%d %H:%M}）を待つ" for n, t in pre)})
        if st["observeDays"]:
            seg.append({"kind": "見届け", "from": fmt(os_), "to": fmt(oe),
                        "detail": f"{st['observeDays']} 日：{st.get('check', '')}（作業と前提が全部終わってから数える。条件を外れたら日数を 0 に戻し、直しの項目を足して作業中に戻す）"})
        st["segments"] = seg
        if now < ws and not any(closed(x) for x in its):
            st["statusNow"] = f"未着手（作業は {ws:%m/%d %H:%M} から）"
        elif open_ and any(x["state"] in ("実行中", "着手") for x in open_):
            st["statusNow"] = f"作業中（項目 {sum(1 for x in top if closed(x))}/{len(top)} 完了・残り {len(open_)} 件）"
        elif open_:
            nx = min(open_, key=lambda x: md(x["estStart"], now) or now)
            st["statusNow"] = f"次の作業の順番待ち（{nx['name'][:30]} を {nx['estStart'] or '未定'} から・今は優先の高い作業が先）"
        elif now < pe:
            st["statusNow"] = "前提待ち（" + seg[1]["detail"] + "）"
        elif now < oe:
            st["statusNow"] = f"見届け中（{(now - os_).days}/{st['observeDays']} 日経過・{st.get('check', '')}）"
        else:
            st["statusNow"] = "見届けの期間が終わった（確かめ方で判定して完了にする）"
        st["start"] = ws.strftime("%m/%d")
        st["target"] = oe.strftime("%m/%d")
        # stages.json の items の目安を予定表の見積もりに合わせる（前は 4-1 が 01/09 など、段階の目安より後に古い日付が残った）。
        for it in st.get("items", []):
            r = next((x for x in its if x["name"].split(" ")[0] == it.get("id")), None)
            if r:
                t = md(r["actualEnd"] if closed(r) else r["estEnd"], now)
                if t:
                    it["target"] = t.strftime("%m/%d")
                it["state"] = r["state"].split("（")[0]
    return S


def check(S, items, now):
    bad = []
    for st in S.get("stages", []):
        if st.get("status") == "完了":
            continue
        if "waitFrom" in st or "waitTo" in st:
            bad.append(f"段階{st.get('no')} に古い waitFrom・waitTo が残っている")
        if not st.get("segments"):
            bad.append(f"段階{st.get('no')} に区間（作業・前提待ち・見届け）が無い")
            continue
        obs = next((s for s in st["segments"] if s["kind"] == "見届け"), None)
        if obs:
            os_ = md(obs["from"], now)
            late = [x["name"][:24] for x in items.get(st.get("no"), []) if not closed(x) and x["state"] != "保留"
                    and (md(x["estEnd"], now) or now) > os_ + dt.timedelta(minutes=1)]
            if late:
                bad.append(f"段階{st.get('no')} の見届けの始まり {obs['from']} より後に終わる作業：" + "・".join(late[:3]))
        for it in st.get("items", []):
            t = md(it.get("target"), now)
            if t and md(st.get("target"), now) and t > md(st["target"], now):
                bad.append(f"段階{st.get('no')} の項目 {it.get('id')} の目安 {it.get('target')} が段階の目安 {st.get('target')} より後")
    return bad


def main(argv):
    now = dt.datetime.now(JST)
    S = json.load(open(STAGES, encoding="utf-8"))
    items = roadmap_items()
    if "--write" in argv:
        plan(S, items, now)
        json.dump(S, open(STAGES, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
        for st in S["stages"]:
            print(f"段階{st['no']} {st['name'][:14]}：{st.get('statusNow')}・{st.get('start')}〜{st.get('target')}")
    if "--check" in argv:
        bad = check(S, items, now)
        print(json.dumps(bad, ensure_ascii=False))
        return 1 if bad else 0
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
