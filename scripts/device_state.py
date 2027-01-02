#!/usr/bin/env python3
"""端末の状態を、生存通知（results/heartbeat.json）と書き戻し（results/latest.json）の観測から推定する（anomalies.py・build_wiki.py が使う）。
観測した事実（facts）と推定（inference）と確かさ（certainty）を分けて返す。証拠が無いまま端末の停止・省電力・通信断と決めない。
2027-01-02 利用者「どっちも動いてるけど」「足りないらしいよ」：書き戻しの古さだけで端末の停止と誤って知らせたため。

使い方: python3 scripts/device_state.py            # origin/harness-results から今の状態を表示
        python3 scripts/device_state.py --selftest # 10 の場面で判定を確かめる
"""
import datetime as dt
import json
import os
import re
import statistics
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JST = dt.timezone(dt.timedelta(hours=9))
REF = "origin/harness-results"

# しきい値（分）。生存通知は 5 分ごと、書き戻しは 3〜15 分ごとに来る。
HB_FRESH = 15        # これ以下なら生存通知は届いている
HB_SILENT = 30       # これより上なら届いていない（間は「遅れ」：省電力の実行遅れでも起きる）
REPORT_SILENT = 30   # 書き戻しがこれより上なら届いていない
INFLIGHT_STUCK = 30  # 書き戻しを作り始めて終わりの記録が無いまま、これより上なら固まった疑い
DELAYED = 10         # 受け取りと作成の差がこれより上の通知は「遅れて届いた」とみなし、今動いている証拠にしない
AGENT_IDLE = 90      # 作業中なのに状態の表示がこれより長く変わらなければ停滞の疑い

# 失敗の文から種類を決める（端末の NetFailure と同じ言葉）。端末が［種類］を付けていればそれを使う。
CLASS_PATTERNS = [
    (r"UnknownHost", "名前解決の失敗"),
    (r"SocketTimeoutException: (failed to )?connect", "接続の時間切れ"),
    (r"SocketTimeout|InterruptedIOException: timeout|timeout", "読み書きの時間切れ"),
    (r"ConnectException|NoRouteToHost", "未接続・接続拒否"),
    (r"SSL", "暗号化通信の失敗"),
    (r"→ 429|rate limit", "API の回数制限"),
    (r"→ 40[13]", "認証の失敗"),
    (r"→ 413|too large", "サイズの上限"),
    (r"→ 409|→ 422", "書き込みの競合"),
    (r"→ 5\d\d", "GitHub 側の障害"),
    (r"→ \d{3}", "HTTP のエラー"),
    (r"取り消し|途中=", "アプリ内部の例外"),
]


def classify(text):
    t = text or ""
    m = re.search(r"失敗［([^］]+)］", t)
    if m:
        return m.group(1)
    for pat, name in CLASS_PATTERNS:
        if re.search(pat, t):
            return name
    # 12/29〜01/02 の記録は 80 文字で切れていて「→ Soc」などで終わる（種類は決められない）。
    return "原因不明（文が途中で切れている）" if re.search(r"→ \w{1,12}$", t) else "原因不明"


def _t(s):
    if not s:
        return None
    try:
        d = dt.datetime.fromisoformat(str(s).replace("Z", "+00:00"))
        return d if d.tzinfo else d.replace(tzinfo=JST)
    except ValueError:
        return None


def _git(*a):
    return subprocess.run(["git", "-C", ROOT, *a], capture_output=True, text=True).stdout


def load(limit=12):
    """生存通知の直近 limit 件（受け取り＝GitHub の記録の時刻つき）と、書き戻しの今の中身・受け取り時刻。"""
    beats = []
    for line in _git("log", f"-{limit}", "--format=%H|%cI", REF, "--", "results/heartbeat.json").splitlines():
        h, _, c = line.partition("|")
        try:
            b = json.loads(_git("show", f"{h}:results/heartbeat.json"))
        except ValueError:
            continue
        b["_receivedAt"] = c
        beats.append(b)
    latest, rep_recv = None, None
    try:
        latest = json.loads(_git("show", f"{REF}:results/latest.json"))
        rep_recv = _git("log", "-1", "--format=%cI", REF, "--", "results/latest.json").strip()
    except ValueError:
        pass
    return beats, latest, rep_recv


def _mins(a, b):
    return round((a - b).total_seconds() / 60, 1)


def evaluate(now, beats, latest, rep_recv):
    """観測（facts）・推定（inference）・確かさ（certainty：確定／推定／判定できない）・根拠（evidence）・過去の途切れ（outages）。"""
    facts, evidence, notes = [], [], []
    out = {"evaluatedAt": now.isoformat(timespec="seconds"), "facts": facts, "evidence": evidence, "notes": notes,
           "thresholds": {"hbFresh": HB_FRESH, "hbSilent": HB_SILENT, "reportSilent": REPORT_SILENT, "delayed": DELAYED}}
    # 書き戻しの観測
    rep_gen = _t((latest or {}).get("generatedAt"))
    rep_rx = _t(rep_recv) or rep_gen
    rep_age = _mins(now, rep_rx) if rep_rx else None
    att = [a for a in (latest or {}).get("reportAttempts") or [] if isinstance(a, str)]
    fails = [a for a in att if "失敗" in a or "取り消し" in a]
    out["report"] = {"ageMin": rep_age, "generatedAt": rep_gen.isoformat() if rep_gen else "",
                     "attempts": len(att), "fails": len(fails), "lastFailClass": classify(fails[-1]) if fails else ""}
    if rep_age is not None:
        facts.append(f"書き戻しが最後に届いてから {rep_age:g} 分（端末の作成 {rep_gen:%m/%d %H:%M}）")
    if fails:
        kinds = {}
        for f in fails:
            kinds[classify(f)] = kinds.get(classify(f), 0) + 1
        facts.append(f"その書き戻しの中の直近 {len(att)} 回の試みのうち失敗 {len(fails)} 回（" + "・".join(f"{k} {v}" for k, v in kinds.items()) + "）")

    # 生存通知の観測：重複（同じ起動・同じ連番）を除き、端末の作成時刻で新しい順に並べる（届く順の逆転に強く）。
    seen, uniq = set(), []
    for b in beats:
        key = (b.get("processStartAt"), b.get("seq"))
        if key in seen:
            continue
        seen.add(key)
        g, r = _t(b.get("generatedAt")), _t(b.get("_receivedAt"))
        if g and r:
            uniq.append((g, r, b))
    if not uniq:
        out.update(state="判定できない", inference="生存通知がまだ届いていない（書き戻しの観測だけ）", certainty="判定できない", heartbeat=None)
        if rep_age is not None and rep_age > REPORT_SILENT:
            out["inference"] = ("書き戻しが届いていない。生存通知が無いので、端末の停止と送信の失敗を分けられない"
                                + (f"（最後の書き戻しの中では送信の失敗 {len(fails)} 回）" if fails else ""))
        return out
    uniq.sort(key=lambda x: x[0], reverse=True)
    # 端末の時計と GitHub の時計のずれ：遅れて届いたものを除いた受け取り−作成の中央値。
    diffs = [(r - g).total_seconds() for g, r, _ in uniq if abs((r - g).total_seconds()) < DELAYED * 60]
    skew = statistics.median(diffs) if diffs else 0.0
    g0, r0, b0 = uniq[0]
    alive_at = g0 + dt.timedelta(seconds=skew)   # 端末が最後に動いていたと言える時刻（GitHub の時計に直した作成時刻）
    hb_age = _mins(now, alive_at)
    delay = _mins(r0, g0) - skew / 60
    out["heartbeat"] = {"ageMin": hb_age, "seq": b0.get("seq"), "generatedAt": b0.get("generatedAt"), "receivedAt": b0.get("_receivedAt"),
                        "skewSec": round(skew), "appSha": b0.get("appSha"), "via": b0.get("via"),
                        "device": b0.get("device") or {}, "agent": b0.get("agent") or {}, "report": b0.get("report") or {},
                        "transitions": (b0.get("transitions") or [])[-8:]}
    facts.append(f"生存通知が最後に作られてから {hb_age:g} 分（連番 {b0.get('seq')}・{b0.get('via', '')}・時計のずれ {round(skew)} 秒）")
    if delay > DELAYED:
        facts.append(f"最新の生存通知は作成から {delay:.0f} 分遅れて届いた（今動いている証拠にはしない）")
    dev = b0.get("device") or {}
    dev_txt = "・".join(x for x in (f"通信 {dev['network']}" if dev.get("network") else "", "省電力 オン" if dev.get("powerSave") else "",
                                  "端末の休止中" if dev.get("deviceIdle") else "") if x)
    if dev_txt:
        facts.append(f"最後の生存通知の時点の端末：{dev_txt}")
    # 再起動：同じ通知の中の変わり目と、起動時刻・プロセスの変化。
    if len(uniq) > 1:
        g1, _, b1 = uniq[1]
        if b1.get("bootAt") and b0.get("bootAt") and abs(((_t(b0["bootAt"]) or g0) - (_t(b1["bootAt"]) or g0)).total_seconds()) > 60:
            notes.append(f"端末が再起動した（{g1:%H:%M} と {g0:%H:%M} の通知の間）")
        elif b1.get("processStartAt") != b0.get("processStartAt"):
            notes.append(f"アプリが起動し直した（{g1:%H:%M} と {g0:%H:%M} の通知の間）")
        elif (b0.get("seq") or 0) < (b1.get("seq") or 0):
            notes.append("連番が戻った（記録の消去か同じ起動の重複の疑い）")

    hb_ok = hb_age <= HB_FRESH
    hb_silent = hb_age > HB_SILENT
    rep_silent = rep_age is not None and rep_age > REPORT_SILENT
    hr = b0.get("report") or {}
    inflight = _t(hr.get("inFlightSince"))
    if hb_ok:
        evidence.append("生存通知が届いているので、端末とアプリは動いていて GitHub に届く通信がある")
        if not rep_silent:
            state, inf, cert = "正常", "正常に動いている", "確定"
            ag = b0.get("agent") or {}
            ls = _t(ag.get("lastStatusAt"))
            if ag.get("active") and ls and _mins(g0, ls) > AGENT_IDLE:
                state, inf, cert = "作業の停滞の疑い", f"作業中なのに状態の表示が {_mins(g0, ls):g} 分変わっていない", "推定"
        elif inflight and _mins(g0, inflight) > INFLIGHT_STUCK:
            state, inf, cert = "書き戻しの異常の疑い", f"書き戻しを作り始めて {_mins(g0, inflight):g} 分終わっていない（作成が固まった疑い）", "推定"
        elif (hr.get("consecutiveFails") or 0) > 0:
            state, inf, cert = "書き戻しの通信の障害", f"書き戻しの送信が続けて {hr['consecutiveFails']} 回失敗している［{hr.get('lastFailClass', '原因不明')}］", "確定"
            evidence.append(f"生存通知の中の書き戻しの記録：最後の失敗 {(_t(hr.get('lastFailAt')) or g0):%H:%M}・{hr.get('lastFailText', '')[:60]}")
        elif _t(hr.get("lastAttemptAt")) and _mins(g0, _t(hr["lastAttemptAt"])) > REPORT_SILENT:
            state, inf, cert = "書き戻しの異常の疑い", f"書き戻しが {_mins(g0, _t(hr['lastAttemptAt'])):g} 分試みられていない（定期の回が動いていない疑い）", "推定"
        else:
            state, inf, cert = "書き戻しの異常の疑い", "端末では書き戻しが失敗と記録されていないのに届いていない", "判定できない"
    elif not hb_silent:
        state, inf, cert = "生存通知の遅れ", f"生存通知が {hb_age:g} 分遅れている（省電力の実行の遅れでも起きる）", "判定できない"
    elif not rep_silent and rep_age is not None:
        state, inf, cert = "生存通知の異常の疑い", "書き戻しは届いているのに生存通知が届かない", "推定"
        evidence.append("書き戻しが届いているので、端末とアプリは動いている")
    else:
        state = "端末の停止か通信断"
        inf = "生存通知も書き戻しも届いていない。端末の停止・アプリの停止・通信断のどれかは、届いた記録からは分けられない"
        cert = "判定できない"
        if dev.get("network") in ("なし", "つながっているが外に出られない"):
            evidence.append(f"最後の生存通知では通信が「{dev['network']}」だった（通信断の方が疑わしい）")
        if dev.get("powerSave") or dev.get("deviceIdle"):
            evidence.append("最後の生存通知では省電力か端末の休止中だった（省電力の実行の遅れの方が疑わしい）")
        if (hr.get("consecutiveFails") or 0) > 0:
            evidence.append(f"最後の生存通知の時点で書き戻しは続けて {hr['consecutiveFails']} 回失敗していた［{hr.get('lastFailClass', '')}］")
    out.update(state=state, inference=inf, certainty=cert)
    out["outages"] = outages(uniq, skew)
    return out


def outages(uniq, skew):
    """届いた生存通知の間の 20 分を超える途切れと、復旧後に届いた端末側の変わり目で、その途切れを見直す。"""
    res = []
    chron = sorted(uniq, key=lambda x: x[0])
    trans = []
    for _, _, b in chron:
        for t in b.get("transitions") or []:
            if t not in trans:
                trans.append(t)
    for (ga, _, _), (gb, _, bb) in zip(chron, chron[1:]):
        gap = _mins(gb, ga)
        if gap <= 20:
            continue
        inside = [t for t in trans if ga.strftime("%m/%d %H:%M") <= t[:11] <= gb.strftime("%m/%d %H:%M")]
        text = " ".join(inside)
        if "生存通知が送れなくなった" in text or "生存通知が戻った" in text:
            why = "端末は動いていて、生存通知の送信が失敗していた（" + (re.search(r"［([^］]+)］", text) or [None, "種類不明"])[1] + "）"
        elif "再起動" in text:
            why = "端末が再起動した"
        elif "起動し直した" in text:
            why = "アプリが止まって起動し直した"
        elif "繰り返しが" in text:
            why = "アプリは動いていたが生存通知の繰り返しが止まっていた"
        else:
            why = "端末側の記録に手がかりが無い（端末かアプリが止まっていた疑い・未確定）"
        res.append({"from": ga.isoformat(timespec="minutes"), "to": gb.isoformat(timespec="minutes"), "min": gap, "why": why, "transitions": inside[:6]})
    return res[-5:]


def _beat(now, ago_min, seq, recv_delay=0.5, **kw):
    g = now - dt.timedelta(minutes=ago_min)
    b = {"seq": seq, "generatedAt": g.isoformat(), "processStartAt": kw.pop("ps", "p1"), "bootAt": kw.pop("boot", "2027-01-01T00:00:00+09:00"),
         "_receivedAt": (g + dt.timedelta(minutes=recv_delay)).isoformat(), "via": "繰り返し"}
    b.update(kw)
    return b


def selftest():
    """検証の 10 場面。観測できる情報（作った通知と書き戻し）から出る判定が、期待と一致するかを見る（端末での確かめではない）。"""
    now = dt.datetime(2027, 1, 2, 20, 0, tzinfo=JST)
    ok_rep = {"generatedAt": (now - dt.timedelta(minutes=5)).isoformat(), "reportAttempts": ["01/02 19:55 作成 30秒・全体 35秒・書いた"]}
    rep_recv = (now - dt.timedelta(minutes=4)).isoformat()
    old_rep = {"generatedAt": (now - dt.timedelta(minutes=100)).isoformat(), "reportAttempts": ["01/02 18:10 作成 80秒・全体 99秒・失敗：PUT /x → SocketTimeoutException: timeout"]}
    old_recv = (now - dt.timedelta(minutes=99)).isoformat()
    fine = [_beat(now, 3, 30), _beat(now, 8, 29), _beat(now, 13, 28)]
    cases = [
        ("1 正常", fine, ok_rep, rep_recv, "正常"),
        ("2 書き戻しだけ失敗", [_beat(now, 3, 30, report={"consecutiveFails": 6, "lastFailClass": "読み書きの時間切れ", "lastFailAt": now.isoformat()})] + fine[1:], old_rep, old_recv, "書き戻しの通信の障害"),
        ("3 生存通知だけ失敗", [_beat(now, 60, 18), _beat(now, 65, 17)], ok_rep, rep_recv, "生存通知の異常の疑い"),
        ("4 両方の通信が失敗", [_beat(now, 100, 10, device={"network": "つながっているが外に出られない"}), _beat(now, 105, 9)], old_rep, old_recv, "端末の停止か通信断"),
        ("5 アプリの停止", [_beat(now, 100, 10, device={"network": "つながっている"}), _beat(now, 105, 9)], old_rep, old_recv, "端末の停止か通信断"),
        ("6 作業だけ停止", [_beat(now, 3, 30, agent={"active": True, "lastStatusAt": (now - dt.timedelta(minutes=200)).isoformat()})] + fine[1:], ok_rep, rep_recv, "作業の停滞の疑い"),
        ("7 名前解決の失敗", [_beat(now, 3, 30, report={"consecutiveFails": 2, "lastFailClass": "名前解決の失敗", "lastFailAt": now.isoformat()})] + fine[1:], old_rep, old_recv, "書き戻しの通信の障害"),
        ("8 通信の復旧", [_beat(now, 2, 40, transitions=["01/02 18:40 生存通知が送れなくなった［名前解決の失敗］", "01/02 19:57 生存通知が戻った（送れなかった 15 回・最初 01/02 18:40［名前解決の失敗］）"]), _beat(now, 85, 24)], ok_rep, rep_recv, "正常"),
        ("9 アプリの再起動", [_beat(now, 3, 1, ps="p2"), _beat(now, 30, 50, ps="p1")], ok_rep, rep_recv, "正常"),
        ("10 古い通知の遅れた到着", [_beat(now, 70, 20, recv_delay=69)], old_rep, old_recv, "端末の停止か通信断"),
    ]
    bad = 0
    for name, beats, rep, rr, want in cases:
        r = evaluate(now, beats, rep, rr)
        extra = ""
        if name.startswith("8"):
            extra = (r.get("outages") or [{}])[-1].get("why", "")
            if "生存通知の送信が失敗" not in extra:
                want += "（途切れの見直し）"
        if name.startswith("9") and not any("起動し直した" in n for n in r["notes"]):
            want += "（再起動の記録）"
        if name.startswith("7") and "名前解決の失敗" not in r["inference"]:
            want += "（名前解決の種類）"
        ok = r["state"] == want
        bad += not ok
        print(f"{'OK ' if ok else 'NG '} {name}: {r['state']}・{r['certainty']}・{r['inference'][:50]} {extra}")
    print("分類:", classify("01/02 21:59 … 失敗：GET /x → UnknownHostEx"), "/", classify("失敗：PUT /x → Soc"),
          "/", classify("失敗［読み書きの時間切れ］：PUT"))
    return bad


def main(argv):
    if "--selftest" in argv:
        return 1 if selftest() else 0
    now = dt.datetime.now(JST)
    print(json.dumps(evaluate(now, *load()), ensure_ascii=False, indent=1))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
