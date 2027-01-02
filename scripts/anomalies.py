# 役割：端末の記録（results/latest.json）と予定表から「違和感」をしきい値で自動検知する（毎時の点検の最初・進捗ページの表示に使う）。
"""
12/27 利用者「私が確認しないと気が付かない作りは構造的に問題がある。問題検知する仕組みを強化し、しきい値等を用いて違和感を検知出来るように」
「今起きている問題だけでなく、根本的に見直して」。

しきい値は scripts/anomaly_rules.json（1 か所）。設計と、過去に利用者が先に見つけた問題の一覧（検知漏れの記録）は
docs/autonomy/ANOMALY_DETECTION.md。

使い方：
  python3 scripts/anomalies.py                 # origin/harness-results の latest.json を読み、結果を表示
  python3 scripts/anomalies.py --latest X.json --out wiki/anomalies.json
"""
import json, os, re, subprocess, sys, datetime as dt

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JST = dt.timezone(dt.timedelta(hours=9))
sys.path.insert(0, os.path.join(ROOT, "scripts"))


def git(*a):
    try:
        return subprocess.run(["git", *a], cwd=ROOT, capture_output=True, text=True, timeout=60).stdout
    except Exception:
        return ""


def load_latest(path=None):
    if path:
        return json.load(open(path, encoding="utf-8"))
    for ref in ("origin/harness-results", "refs/remotes/origin/harness-results", "harness-results"):
        s = git("show", f"{ref}:results/latest.json")
        if s.strip():
            return json.loads(s)
    return None


def md(s, now):
    """「MM/DD HH:MM」（年なし）を、今から半年以内になる年で読む。"""
    m = re.search(r"(\d+)/(\d+)(?:\s+(\d+):(\d+))?", s or "")
    if not m:
        return None
    def at(y):
        try:
            return dt.datetime(y, int(m[1]), int(m[2]), int(m[3] or 0), int(m[4] or 0), tzinfo=JST)
        except ValueError:
            return None
    t = at(now.year)
    if t is None:
        return None
    half = dt.timedelta(days=183)
    if t < now - half:
        t = at(now.year + 1)
    elif t > now + half:
        t = at(now.year - 1)
    return t


def num(pat, s, f=float):
    m = re.search(pat, s or "")
    return f(m[1]) if m else None


def order_efficiency(latest, gen):
    """01/02：端末は日ごとの行を "MM/DD" の文字列で並べていて、年をまたぐと 12/31 が 01/01 より前（新しい側）に来た。
    今日より後の日は前の年として新しい順に並べ直す。
    01/02 02:40：「daily の実行の 6 割未満の日は途中」は誤りだった（daily の runs は再開を含む実行の回数で、作業の数ではない。
    12/31 は作業 392・実行 1,058 で、初回合格 48% のためやり直しが多かっただけ）。途中の日は端末が出さない（SelfDiagnosis の読み込みの上限の判定）。"""
    eff = [x for x in latest.get("efficiency") or [] if isinstance(x, str)]
    today = gen.month * 100 + gen.day
    def key(line):
        try:
            md = int(line[:2]) * 100 + int(line[3:5])
        except ValueError:
            return -1
        return (gen.year - (md > today)) * 10000 + md
    latest["efficiency"] = sorted(eff, key=key, reverse=True)


def day_stats(line):
    return {
        "day": (line or "")[:5],
        "done": num(r"完了 (\d+)/", line, int), "runs": num(r"完了 \d+/(\d+)", line, int),
        "first": num(r"初回合格 (\d+)%", line), "conc": num(r"同時 平均 ([\d.]+)", line),
        "stop": num(r"止まり (\d+) 分", line, int),
        "tokPerOk": num(r"成功 1 件 (\d+)k", line, int),
        "idleReady": num(r"空き 平均（[^）]*始められる作業あり ([\d.]+)", line),
    }


def mix_adjusted_rise(latest, base_md, cur_md):
    """daily.byModel から、今の日のモデルの組み合わせのまま基準の日のモデルごとの成功 1 件のトークンと比べた倍率。"""
    days = {str(x.get("day", ""))[5:].replace("-", "/"): x for x in latest.get("daily") or [] if isinstance(x, dict)}
    b, c = days.get(base_md), days.get(cur_md)
    if not b or not c:
        return None
    bm = {x["model"]: x for x in b.get("byModel") or [] if x.get("completed")}
    cm = [x for x in c.get("byModel") or [] if x.get("completed") and x.get("model") in bm]
    n = sum(x["completed"] for x in cm)
    if n < 50:
        return None
    actual = sum(x["tokens"] for x in cm)
    expect = sum(bm[x["model"]]["tokens"] / bm[x["model"]]["completed"] * x["completed"] for x in cm)
    return round(actual / expect, 2) if expect else None


def done_drop_why(latest, a, b):
    """合格の増減を 動いていた分 × 1 分あたりの実行 × 合格率 に分け、待ちの理由の上位と並べた 1 行（a＝前の日・b＝後の日）。"""
    days = {str(x.get("day", ""))[5:].replace("-", "/"): x for x in latest.get("daily") or [] if isinstance(x, dict)}
    def mins(d):
        x = days.get(d["day"])
        return sum((v.get("minutes") or 0) for v in ((x or {}).get("byStatus") or {}).values()) if x else None
    def pct(p, q):
        return f"{(q / p - 1) * 100:+.0f}%" if p else "－"
    parts = [f"合格 {a['done']}→{b['done']}（{pct(a['done'], b['done'])}）"]
    ma, mb = mins(a), mins(b)
    if ma and mb:
        parts.append(f"動いていた分 {ma}→{mb}（{pct(ma, mb)}）")
        if a.get("runs") and b.get("runs"):
            parts.append(f"1 分あたりの実行 {a['runs'] / ma:.3f}→{b['runs'] / mb:.3f}（{pct(a['runs'] / ma, b['runs'] / mb)}）")
    if a.get("runs") and b.get("runs"):
        parts.append(f"合格率 {a['done'] * 100 // a['runs']}→{b['done'] * 100 // b['runs']}%")
    if a.get("conc") is not None and b.get("conc") is not None:
        parts.append(f"同時 {a['conc']}→{b['conc']}")
    line = next((x for x in latest.get("efficiency") or [] if isinstance(x, str) and x.startswith(b["day"])), "")
    w = re.search(r"時刻待ちの理由 ([^）]*)", line)
    if w:
        top = sorted(((int(n), r.strip()) for r, n in re.findall(r"([^:]+?):(\d+)", w[1])), reverse=True)[:2]
        if top:
            parts.append("待ちの理由の上位 " + "・".join(f"{r} {n} 回" for n, r in top))
    return "・".join(parts)


def heavy_models(latest, cur_md):
    days = {str(x.get("day", ""))[5:].replace("-", "/"): x for x in latest.get("daily") or [] if isinstance(x, dict)}
    c = days.get(cur_md)
    if not c:
        return ""
    ms = sorted((x for x in c.get("byModel") or [] if (x.get("completed") or 0) >= 5),
                key=lambda x: -x["tokens"] / x["completed"])[:3]
    return "・成功 1 件の多いモデル " + "・".join(f"{x['model'].split('/')[-1]} {x['tokens'] // x['completed'] // 1000}k（{x['completed']} 件）" for x in ms) if ms else ""


def roadmap_end(text):
    """予定表の、終わっていない項目・子の見積もり完了のいちばん遅いもの（(月日の並び順, 表示, 名前)）。"""
    best = None
    for line in text.split("\n"):
        c = [x.strip() for x in line.strip().strip("|").split("|")]
        if not line.startswith("|") or len(c) < 7 or c[0] not in ("項目", "子") or c[2] in ("完了", "保留"):
            continue
        mm = re.match(r"(\d+)/(\d+)", c[6])
        if not mm:
            continue
        mo, d = int(mm[1]), int(mm[2])
        key = ((mo if mo >= 10 else mo + 12), d)
        if best is None or key > best[0]:
            best = (key, c[6], c[1])
    return best


def metrics(latest, items, causes, now):
    m, detail = {}, {}
    gen = dt.datetime.fromisoformat(latest["generatedAt"]).astimezone(JST)
    order_efficiency(latest, gen)
    m["stale_min"] = round((now - gen).total_seconds() / 60)
    # 12/29 01:32：書き戻しを作り始めてから harness-results に記録されるまでが 3 分→27 分に伸びた後、書き戻しが 2 時間止まった。
    # 直近 3 回の遅れの最大を見る（作るのが遅いと 15 分ごとの作業者の時間の上限で書き戻しが落ちる）。
    lags = []
    for line in git("log", "-3", "--format=%cI|%s", "origin/harness-results", "--", "results/latest.json").splitlines():
        c, _, subj = line.partition("|")
        if "results: " in subj:
            try:
                lags.append((dt.datetime.fromisoformat(c) - dt.datetime.fromisoformat(subj.split("results: ")[1].strip())).total_seconds() / 60)
            except ValueError:
                pass
    if lags:
        m["report_lag_min"] = round(max(lags))
    # 01/02 18:45 利用者「どっちも動いてるけど」：書き戻しの PUT が 60 秒の時間切れで 12 回続けて失敗していたのに、
    # stale を「端末の停止・省電力」と読んで利用者に確認を頼んだ。直近の書き戻しの試みの失敗を数える。
    att = [a for a in (latest.get("reportAttempts") or []) if isinstance(a, str)]
    fails = [a for a in att if "失敗" in a or "取り消し" in a]
    m["report_fail"] = len(fails)
    if fails:
        import device_state
        detail["report_fail_why"] = f"直近 {len(att)} 回のうち失敗 {len(fails)} 回・最後 {fails[-1][:90]}［{device_state.classify(fails[-1])}］"
    # 01/02 利用者「足りないらしいよ」：書き戻しとは別の生存通知（results/heartbeat.json）と合わせて状態を推定する（scripts/device_state.py）。
    # 観測した事実と推定を分け、証拠が無いときは「判定できない」と出す。
    try:
        import device_state
        beats, _lt, rep_recv = device_state.load()
        ds = device_state.evaluate(now, beats, latest, rep_recv)
    except Exception as e:  # noqa: BLE001
        ds = {"state": "判定できない", "inference": f"状態の推定に失敗：{e}", "certainty": "判定できない", "facts": [], "evidence": []}
    detail["device_state"] = ds
    detail["stale_why"] = (f"推定：{ds['inference']}（{ds['certainty']}）・観測：" + "／".join(ds.get("facts") or [])
                           + ("・根拠：" + "／".join(ds["evidence"]) if ds.get("evidence") else ""))
    hb = ds.get("heartbeat") or {}
    m["report_path_min"] = round((ds.get("report") or {}).get("ageMin") or 0) if ds["state"] in ("書き戻しの通信の障害", "書き戻しの異常の疑い") else 0
    m["hb_path_min"] = round(hb.get("ageMin") or 0) if ds["state"] == "生存通知の異常の疑い" else 0
    detail["device_path_why"] = f"{ds['inference']}（{ds['certainty']}）・観測：" + "／".join(ds.get("facts") or [])

    # 処理量：始められる作業・動いている作業・最後に始めた時刻
    order = (latest.get("queue") or {}).get("order") or []
    ready = len(order)
    running = sum(1 for t in latest.get("tasks") or [] if t.get("state") == "進行中")
    # 12/28：tasks は最近の自分の作業 10 件などに絞った一覧なので、全体の数（evaluation.snapshot）があればそれを使う。
    snap = ((latest.get("evaluation") or {}).get("snapshot") or {}).get("進行中") or {}
    if isinstance(snap.get("v"), (int, float)):
        # 12/29 12:32：snapshot は評価の集計の初め（書き戻しの作成の初め）の数で、queue・tasks は作成の終わり（10〜20 分後）の数。
        # 12:04 の snapshot 3 件に対し 12:21 の tasks は進行中 7 件で、時刻のずれで少なく出た。tasks は最大 10 件に絞った一覧なので下限として使う。
        running = max(int(snap["v"]), running)
    fu = latest.get("featureUsage") or {}
    last = md((re.search(r"最後 (\d+/\d+ \d+:\d+)", fu.get("resumeStarted", "")) or [None, ""])[1], now)
    ref = max([gen] + [t for t in (md((re.search(r"最後 (\d+/\d+ \d+:\d+)", v) or [None, ""])[1], now) for v in fu.values()) if t and t <= now])
    m["min_since_last_start_with_ready"] = round((ref - last).total_seconds() / 60) if (last and ready > 0) else None
    # 12/30 19:32：18:28 に始めた後、18:45 の再開の判定は同時に動かす上限に達して止めていた（resumeLimitReached 最後 18:45）。
    # 上限まで動いているときは「始められる作業」ではないので数えない（上限の取り残しは low_running・進行中の取り残しの見回りで見る）。
    lim = md((re.search(r"最後 (\d+/\d+ \d+:\d+)", fu.get("resumeLimitReached", "")) or [None, ""])[1], now)
    if m["min_since_last_start_with_ready"] is not None and lim and last and lim > last and (ref - lim).total_seconds() <= 10 * 60:
        detail["no_start_limit_bound"] = f"再開の判定が上限で止めた最後 {lim:%H:%M}"
        m["min_since_last_start_with_ready"] = None
    # 12/30 00:32：定期評価の多モデルの回（48 問）が snapshot（00:29）の後の 00:31 に作られ、queue だけに入って誤検知。
    # 作成が書き戻しの時刻から 10 分以内（後を含む）の定期評価の回の問題は、始められる作業から外す。
    for b in latest.get("bench") or []:
        mm = re.match(r"m(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})$", str(b.get("run", "")))
        if mm and gen:
            bt = gen.replace(month=int(mm[2]), day=int(mm[3]), hour=int(mm[4]), minute=int(mm[5]), second=0, microsecond=0)
            if (bt - gen).total_seconds() >= -600 and not b.get("finished"):
                ready = max(0, ready - sum(1 for o in order if "定期評価" in o and "多モデル" not in o))
    # 12/30 01:32：多モデルの定期評価の問題はモデルが決まっていて、そのモデルが休み中だと始められない
    # （12/30 の時刻待ちの理由「定期評価で決めたモデルが休み中」平均 20 件・queue 25 件中 20 件）。始められる作業から外す。
    ready = max(0, ready - sum(1 for o in order if "定期評価" in o and "多モデル" in o))
    detail["ready_bench_pinned"] = sum(1 for o in order if "定期評価" in o and "多モデル" in o)
    m["running_when_ready10"] = running if ready >= 10 else None
    # 12/28 17:32：電池 50% 未満・高温では同時の上限が 3・2 になる（Discovery.limitFor の決まり）。上限の 1 つ手前まで
    # 動いていれば、空きは設計どおりなので数えない（runLimitNow が無い古い記録はそのまま）。
    lim = (latest.get("runLimitNow") or {}).get("v")
    if isinstance(lim, int) and running >= lim - 1:
        m["running_when_ready10"] = None
    # 01/02 03:32：03:30 の書き戻しの一瞬（03:24 に再開の判定が動き作業が終わった直後）で進行中 4・始められる 11 と出たが、
    # 今日の見回り 66 回の「空き 平均 始められる作業あり」は 2.8 枠（上限 平均 24.4）で、始められる作業を置いたままの空きは小さかった。
    # 再開の判定が書き戻しの 10 分以内に動き、今日の見回りの平均の空き（始められる作業あり）が 3 枠以下なら、一瞬の谷として数えない。
    eff0 = [day_stats(x) for x in latest.get("efficiency") or [] if isinstance(x, str)]
    t0 = eff0[0] if eff0 and eff0[0]["day"] == gen.strftime("%m/%d") else None
    # 01/02 10:32：handoffResume（09:59）があると resumeStarted（10:29）を見ず、新しい方の再開の判定を見落として誤検知した。両方の新しい方を使う。
    rs = max([t for t in (md((re.search(r"最後 (\d+/\d+ \d+:\d+)", fu.get(k, "")) or [None, ""])[1], now)
                          for k in ("handoffResume", "resumeStarted")) if t] or [None])
    if m["running_when_ready10"] is not None and t0 and t0.get("idleReady") is not None and t0["idleReady"] <= 3 \
            and rs and abs((gen - rs).total_seconds()) <= 10 * 60:
        detail["low_running_transient"] = f"今日の見回りの平均の空き（始められる作業あり）{t0['idleReady']} 枠・再開の判定 {rs:%H:%M}"
        m["running_when_ready10"] = None
    detail["limit_now"] = latest.get("runLimitNow")
    detail["running"], detail["ready"] = running, ready

    # 日ごと：今日と直近の終わった日（3 日）
    eff = [day_stats(x) for x in latest.get("efficiency") or [] if isinstance(x, str)]
    today_key = gen.strftime("%m/%d")
    today = eff[0] if eff and eff[0]["day"] == today_key else None
    prev = [d for d in eff[1:4] if d["done"] is not None] if today else [d for d in eff[:3] if d["done"] is not None]
    hours = (gen - gen.replace(hour=0, minute=0, second=0, microsecond=0)).total_seconds() / 3600
    avg = lambda k: (sum(d[k] for d in prev if d[k] is not None) / max(1, sum(1 for d in prev if d[k] is not None))) if prev else None
    if today and hours >= 3 and prev:
        pd = avg("done")
        m["today_pace_ratio"] = round((today["done"] / hours) / (pd / 24), 2) if pd else None
        pc = avg("conc")
        m["concurrency_ratio"] = round(today["conc"] / pc, 2) if (pc and today["conc"] is not None) else None
        # 01/02 03:32：同時の平均は 4.3（直近 3 日 平均 15.7）で 0.27 倍と出たが、合格のペースは直近 3 日の 2.0 倍だった。
        # 前の日の同時の数には「確認・後続の実行中」（01/01 平均 8.3・今日 0.5）の待ちが入っていて、減ったのは詰まりが解けた分。
        # 同時の数は合格を増やす手段なので、合格のペースが直近の日以上なら数えない。
        if m["concurrency_ratio"] is not None and m.get("today_pace_ratio") is not None and m["today_pace_ratio"] >= 1.0:
            detail["concurrency_pace_ok"] = f"同時 {m['concurrency_ratio']} 倍・合格のペース {m['today_pace_ratio']} 倍"
            m["concurrency_ratio"] = None
        pf = avg("first")
        # 12/29 03:32：朝の 63 回（標準誤差 約 6 ポイント）で 9.7 ポイント下がったと出た。数の少ない朝は誤差で 8 ポイントを超えるので、今日の実行が 150 回（誤差 約 4 ポイント）に届くまで数えない。
        m["first_pass_drop_pt"] = round(pf - today["first"], 1) if (pf is not None and today["first"] is not None and (today.get("runs") or 0) >= 150) else None
        detail["today"] = today; detail["prev"] = prev
    m["stop_min_today"] = today["stop"] if today else None
    # 01/02 14:32：止まり 39 分は 12:1x〜12:5x の分で、直し（314f046）が 13:17 に入ってから増えていないのに、今日の累計のため夜まで出続けた。
    # 01/02 21:32：その直し「版が変わって 90 分増えていなければ 0 分」は、21:03 の更新の入れ替え（3 分）と 21:26 の中期目標の完了から
    # 次の登録まで（3 分）の短い止まりで累計が 39→45 分に増えただけで外れ、また急ぎで出た。急ぎは「今止まり続けている」ことを知らせるものなので、
    # 累計が 30 分以上のときは直近 3 時間に増えた分で判定する（累計は内訳 stop_3h に残す。3 時間で 30 分以上増えればすぐ出る）。
    if today and today["stop"] and today["stop"] >= 30 and latest.get("generatedAt"):
        day0 = str(latest.get("generatedAt", ""))[:10]
        try:
            now = dt.datetime.fromisoformat(str(latest["generatedAt"]))
        except (ValueError, TypeError):
            now = None
        base, base_at = None, None
        if now:
            for h in git("log", "--since=8 hours ago", "--format=%h", "origin/harness-results", "--", "results/latest.json").split():
                try:
                    old = json.loads(git("show", f"{h}:results/latest.json") or "{}")
                    og = dt.datetime.fromisoformat(str(old.get("generatedAt")))
                except (ValueError, TypeError):
                    continue
                if str(old.get("generatedAt", ""))[:10] != day0:
                    base, base_at = 0, "0:00"
                    break
                if (now - og).total_seconds() >= 180 * 60:
                    ol = next((x for x in old.get("efficiency") or [] if isinstance(x, str) and x[:5] == today["day"]), None)
                    base, base_at = (day_stats(ol)["stop"] or 0) if ol else 0, str(old.get("generatedAt"))[11:16]
                    break
        if base is not None:
            grew = today["stop"] - base
            detail["stop_3h"] = f"今日の止まり 累計 {today['stop']} 分・{base_at} の {base} 分から直近 3 時間で {grew} 分増えた（3 時間の増えで判定）"
            m["stop_min_today"] = grew
    # 12/29 利用者「効率は 2 日間上がってない」：1 件ごとの効率（初回合格・成功 1 件のトークン）が、終わった日の推移で良くなっていないのを検知する。
    fin = [d for d in (eff[1:] if today else eff) if d["done"] is not None][:3]
    if len(fin) == 3 and all(d["first"] is not None for d in fin):
        # 新しい日 − 3 日前（ポイント）。改善が 1 ポイント以下なら横ばい。
        m["first_pass_gain_3d"] = round(fin[0]["first"] - fin[2]["first"], 1)
    if len(fin) == 3 and all(d.get("tokPerOk") for d in fin):
        raw = round(fin[0]["tokPerOk"] / fin[2]["tokPerOk"], 2)
        m["tok_per_ok_rise_3d"] = raw
        # 12/30 13:32：12/28→12/29 の増加（193k→249k）は、トークンの多いモデル（laguna 等）の合格が増えた組み合わせの変化でほぼ全部説明できた
        # （12/28 のモデルごとの値で 12/29 の組み合わせなら 255k）。モデルごとの値が増えたときだけ数えるよう、組み合わせを揃えた倍率で見る。
        # daily は 3 日分しか持たないので、3 日前が無ければ持っている中でいちばん古い終わった日と比べる。
        mb = fin[2]
        mix = mix_adjusted_rise(latest, fin[2]["day"], fin[0]["day"])
        if mix is None:
            mb = fin[1]
            mix = mix_adjusted_rise(latest, fin[1]["day"], fin[0]["day"])
        # 12/31 01:25 利用者「効率が 3 日間上がってないのは何故？」：組み合わせを揃えた倍率（1.09）で見ていたので、
        # トークンの多いモデルへ作業が寄った分（205k→313k の大半）を違和感にしていなかった。組み合わせの寄りも
        # 振り分けの効率の問題なので、実際の倍率で検知し、内訳（組み合わせの分・モデルごとの増えの分）を欄に出す。
        if mix is not None:
            detail["tok_per_ok_why"] = (f"成功 1 件 {fin[2]['tokPerOk']}k→{fin[0]['tokPerOk']}k（{raw} 倍）・"
                                        f"{mb['day']}→{fin[0]['day']} で比べると {mb['tokPerOk']}k→{fin[0]['tokPerOk']}k のうち、同じモデルでの増え {mix} 倍・"
                                        f"トークンの多いモデルへ合格が寄った分 {round(fin[0]['tokPerOk'] / mb['tokPerOk'] / mix, 2)} 倍"
                                        + heavy_models(latest, fin[0]["day"]))

    # 12/31 利用者「意識的に確かめないと分からない作りにしないで」：12/29→12/30 の合格 855→625（-27%）を検知していなかった。
    # 終わった日の合格が前の終わった日より減ったら検知し、どの要因が減ったか（動いていた分・1 分あたりの合格・合格率・待ちの理由の上位）を
    # 違和感の欄にそのまま出す（利用者や点検が記録を開いて確かめなくても原因の当たりが見える）。
    if len(fin) >= 2 and fin[0]["done"] and fin[1]["done"]:
        m["done_drop_pct"] = round((1 - fin[0]["done"] / fin[1]["done"]) * 100, 1)
        detail["done_drop_why"] = done_drop_why(latest, fin[1], fin[0])

    # 12/31 01:25 利用者「完了見込みが急に 1 ヶ月先になったのは何故？」：12/30 05 時台に段階 2〜4 を予定表に足して
    # 全体の完了見込みが 01/04→02/07 に動いたのを、理由つきで出していなかった。24 時間前の予定表と比べて 3 日以上動いたら、
    # どの項目が最後になったか・範囲を足したのか遅れたのかを欄に出す。
    try:
        rp = os.path.join(ROOT, "docs/autonomy/ROADMAP.md")
        cur = roadmap_end(open(rp, encoding="utf-8").read())
        rev = git("rev-list", "-1", "--before=" + (now - dt.timedelta(hours=24)).isoformat(), "HEAD").strip()
        old = roadmap_end(git("show", f"{rev}:docs/autonomy/ROADMAP.md")) if rev else None
        if cur and old:
            days = (dt.date(2026 + (cur[0][0] > 12), (cur[0][0] - 1) % 12 + 1, cur[0][1]) -
                    dt.date(2026 + (old[0][0] > 12), (old[0][0] - 1) % 12 + 1, old[0][1])).days
            m["eta_shift_days"] = days
            added = cur[2] not in git("show", f"{rev}:docs/autonomy/ROADMAP.md")
            detail["eta_shift_why"] = (f"全体の完了見込み {old[1]}→{cur[1]}（{days:+d} 日）・最後の項目「{cur[2][:40]}」"
                                       + ("（24 時間以内に予定表に足した項目＝範囲の追加）" if added else "（前からある項目の見積もり直し＝遅れ）"))
    except Exception:
        pass

    # 01/01 16:40：実行用アプリの道具一式が壊れたまま（入れ替えの失敗で python3 が無い）、14:40〜16:27 の約 2 時間、合格が 14 件に落ちていたのに、
    # 終わった日で見る違和感しかなく気付けなかった。作業の記録・片付け・自分のソースの展開に出る「道具一式が無い」印を数える。
    try:
        marks = ("toolchain not ready in the executor", "python3: inaccessible or not found", "could not move the new environment")
        hits = []
        # 01/01 17:40：直した版の実行用アプリが入った後も、入る前の作業の記録と、時刻の無い selfSource・workspaceTidy の古い文言で
        # 出続けていた（誤検知）。最後に実行用アプリが入った時刻より前の作業の記録は数えず、入った後の作業でシェルが
        # 道具一式の印なしに終了コード 0 で動いていれば、時刻の無い 2 つの文言は古い記録として数えない。
        inst = 0.0
        for ln in latest.get("autoInstall") or []:
            mm = re.match(r"(\d+)/(\d+) (\d+):(\d+) com\.androidharness\.executor\d* をインストールした", str(ln))
            if mm:
                yy = now.year if int(mm[1]) <= now.month else now.year - 1
                inst = dt.datetime(yy, int(mm[1]), int(mm[2]), int(mm[3]), int(mm[4]), tzinfo=JST).timestamp()
        # 01/01 21:32：autoInstall は最新 20 行だけで、実行用アプリの行が流れると inst が 0 に戻り、入る前（17:16）の作業で
        # 急ぎの誤検知が出た。道具一式の印なしにシェルが終了コード 0 で動いた作業のうち最も新しいものより前の記録も、直った後の古い記録として数えない。
        def _broken(t):
            return any(x in json.dumps(t, ensure_ascii=False) for x in marks)
        clean = [(t.get("updatedAt") or 0) / 1000 for t in (latest.get("tasks") or [])
                 if "exit code: 0" in str(t.get("trace", "")) and not _broken(t)]
        if clean:
            inst = max(inst, max(clean))
        after = [t for t in (latest.get("tasks") or []) if (t.get("updatedAt") or 0) / 1000 >= inst]
        shell_ok = bool(clean) or inst and any("exit code: 0" in str(t.get("trace", "")) and not any(x in json.dumps(t, ensure_ascii=False) for x in marks)
                                for t in after)
        for k in ("workspaceTidy", "selfSource"):
            v = str(latest.get(k) or "")
            if any(x in v for x in marks) and not shell_ok:
                hits.append(f"{k}：{v[:60]}")
        tn = sum(1 for t in after if any(x in json.dumps(t, ensure_ascii=False) for x in marks))
        if tn:
            hits.append(f"作業の記録 {tn} 件にシェルの「toolchain not ready」")
        m["executor_env_broken"] = len(hits)
        detail["executor_env_broken_why"] = "・".join(hits)
    except Exception:
        pass

    # 12/31 02:12 利用者「元からできることはどんどん進めろと言ってる。それをあなたが守ってない」：段階の確かめの待ち（数字が続くのを見る期間）の
    # 後ろに次の段階の作業を一列に並べ、待ちの間に何も作業が無い期間を作っていた。段階（stages.json）の作業の期間（開始〜待ちの始まり）を重ね、
    # 今から最後の作業までの間に、作業が 1 つも並んでいない日数を数える。
    try:
        sj = json.load(open(os.path.join(ROOT, "app/src/main/assets/product/stages.json"), encoding="utf-8"))
        def pd(x):
            mm = re.match(r"(\d+)/(\d+)", x or "")
            return dt.datetime(2026 if int(mm[1]) >= 10 else 2027, int(mm[1]), int(mm[2]), tzinfo=JST) if mm else None
        work = []
        for st in (sj.get("pre") or []) + (sj.get("stages") or []):
            if st.get("status") == "完了":
                continue
            # 01/02：段階は作業・前提待ち・見届けの区間（stage_plan.py）。作業の区間の終わりまでを作業として数える。
            wseg = next((x for x in st.get("segments") or [] if x.get("kind") == "作業"), None)
            a, b = pd(st.get("start")), pd((wseg or {}).get("to") or st.get("target"))
            if a and b and b > now:
                work.append((max(a, now), b, st.get("name", "")))
        work.sort()
        gaps, ce = [], None
        for a, b, nm in work:
            if ce and a > ce:
                gaps.append(f"{ce:%m/%d}〜{a:%m/%d}（次は「{nm}」）")
                m["work_gap_days"] = m.get("work_gap_days", 0) + (a - ce).days
            ce = max(ce, b) if ce else b
        m.setdefault("work_gap_days", 0)
        detail["work_gap_why"] = "作業の並んでいない期間：" + "・".join(gaps) if gaps else ""
    except Exception:
        pass

    # 12/31 02:19 利用者「サボってるモデルをなるべく作らないこと」：接続の確かめで使える（OK）モデルのうち、休ませている割合と、
    # 休んでいないのに直近 2 日で 1 回も使っていないモデルを数え、長く休ませているモデルを内訳に出す。
    ok = [x.split()[1] for x in latest.get("models") or [] if isinstance(x, str) and x.startswith("OK ")]
    okn = {x.split(":", 1)[1] if ":" in x else x for x in ok}
    cool = {}
    for c in latest.get("cooling") or []:
        mm = re.match(r"(.+?) あと (\d+) 分", c)
        if mm:
            cool[mm[1]] = int(mm[2])
    used = {x.get("model") for d in latest.get("daily") or [] for x in d.get("byModel") or [] if x.get("runs")}
    if okn:
        # 12/31 02:41 利用者「大迷惑だろ…発見出来なかったことも含めて問題」：接続の確かめで使える（OK）のに、1 日の上限の戻り（最長 約 25 時間）より
        # 長く休ませているのは、記録どうしの食い違い（休ませる判定の誤り）。Gemini 13 個を 30 日休ませていたのを 1 週間見逃した。急ぎで出す。
        long = sorted(((cool[n], n) for n in okn if cool.get(n, 0) > 26 * 60), reverse=True)
        reasons = {}
        for c in latest.get("cooling") or []:
            mm = re.match(r"(.+?) あと \d+ 分（理由：(.+)）", c)
            if mm:
                reasons[mm[1]] = mm[2]
        # 12/31 04:32：同じ名前のモデルが別の提供元（同じ表示名「カスタムエンドポイント」）で OK のことがある。試し直して使えないと
        # 確かめた休み（理由「試し直しても使えない」）は食い違いではないので除き、内訳に数だけ出す。
        confirmed = [x for x in long if reasons.get(x[1], "").startswith("試し直しても使えない")]
        long = [x for x in long if x not in confirmed]
        m["bench_contradiction"] = len(long)
        detail["bench_confirmed"] = len(confirmed)
        detail["bench_contradiction_why"] = "接続の確かめは OK なのに長く休ませている：" + "・".join(
            f"{n.split('/')[-1]} {round(v / 60)} 時間" + (f"（{reasons[n][:40]}）" if n in reasons else "（理由の記録なし）") for v, n in long[:6]) if long else ""
        resting = sorted(((cool[n], n) for n in okn if n in cool), reverse=True)
        unused = sorted(n for n in okn if n not in cool and n not in used)
        # 01/01 16:00：休ませている 40 のうち 39 以上は提供元の上限（HTTP 429）・試し直しても使えない（401 等）で、ハーネスが選んで休ませているのではない。
        # 上限で休むのは使えないので、割合は「上限でも使えないでもないのに休ませている」だけで見る（上限の数は内訳に出す）。
        limited = [x for x in resting if reasons.get(x[1], "").startswith(("上限", "試し直しても使えない"))]
        chosen = [x for x in resting if x not in limited]
        m["models_resting_pct"] = round(100 * len(chosen) / len(okn))
        detail["models_resting_why"] = (f"使えるモデル {len(okn)}・休ませている {len(resting)}（うち提供元の上限・試し直しても使えない {len(limited)}・それ以外 {len(chosen)}）・休んでいないのに 2 日使っていない {len(unused)}"
                                        + ("（" + "・".join(unused[:5]) + "）" if unused else "")
                                        + "・長く休ませている " + "・".join(f"{n.split('/')[-1]} {round(v / 60)} 時間" for v, n in resting[:5]))

    # 12/31 05:32 E-1d：作業の後の確かめ（確認用アプリ）が列に並んで、進行中が「確認・後続の実行中」のまま動かない。
    # verifyPreTime の今日の平均（分）を見る。内訳に順番待ちの数・1 回の確かめの時間（入った版から）を出す。
    def fu_today(key):
        mm = re.search(r"今日 (\d+) 回 平均 (\d+) 秒", fu.get(key, ""))
        return (int(mm[1]), int(mm[2])) if mm else None
    vp = fu_today("verifyPreTime")
    # 01/01 18:32：今日の平均は直す前の壊れていた時間も含み、直した後も夜まで下がらない（alert_repeat が続く）。
    # 端末が「この 2 時間」を出す版からは、5 回以上あればそちらで判定する（今日の平均は内訳に残す）。
    def fu_recent(key):
        mm = re.search(r"この 2 時間 (\d+) 回 平均 (\d+) 秒", fu.get(key, ""))
        return (int(mm[1]), int(mm[2])) if mm else None
    vr = fu_recent("verifyPreTime")
    use = vr if vr and vr[0] >= 5 else vp
    # 01/02 10:32 E-7c：本体 7a8b34e が 09:58 に入った後の 11 回は平均 30 秒だったが、「この 2 時間」は入る前の壊れていた 1.5 時間を含み
    # 16 分と出て、直した後も alert_repeat が続いた。本体の版がこの 2 時間のうちに変わっていれば、入った最初の書き戻しの「今日」の累計との差から
    # 入った後の平均を出し、5 回以上あればそちらで判定する（同じ日のときだけ・差は書き戻しの丸めで ±20 秒ほど）。
    since = None
    if vp and latest.get("appSha"):
        first = None
        for line in git("log", "--since=2 hours ago", "--format=%h", "origin/harness-results", "--", "results/latest.json").split():
            try:
                old = json.loads(git("show", f"{line}:results/latest.json") or "{}")
            except ValueError:
                continue
            if old.get("appSha") != latest["appSha"]:
                break
            first = old
        if first and first.get("generatedAt", "")[:10] == str(latest.get("generatedAt", ""))[:10] and first.get("generatedAt") != latest.get("generatedAt"):
            mm = re.search(r"今日 (\d+) 回 平均 (\d+) 秒", (first.get("featureUsage") or {}).get("verifyPreTime", ""))
            if mm and vp[0] - int(mm[1]) >= 5:
                n = vp[0] - int(mm[1])
                since = (n, max(0, (vp[0] * vp[1] - int(mm[1]) * int(mm[2])) // n), first["generatedAt"][11:16])
                use = since[:2]
                detail["verify_wait_since_install"] = f"本体 {latest['appSha']} が入った {since[2]} から {n} 回・平均 {since[1]} 秒（判定に使用）"
    m["verify_wait_min"] = round(use[1] / 60) if use and use[0] >= 5 else None
    if vr:
        detail["verify_wait_recent"] = f"この 2 時間 {vr[0]} 回・平均 {round(vr[1] / 60)} 分"
    if vp:
        q, solo = fu_today("verifyCmdQueue"), fu_today("verifyCmdSolo")
        detail["verify_wait_why"] = (f"今日の確かめ {vp[0]} 回・平均 {round(vp[1] / 60)} 分"
            + (f"・頼んだときの順番待ち 平均 {q[1]} 件" if q else "・順番待ちの記録なし（E-1d の版の前）")
            + (f"・待ちの無いときの 1 回 平均 {solo[1]} 秒" if solo else "")
            + (f"・この 2 時間 {vr[0]} 回 平均 {round(vr[1] / 60)} 分" + ("" if since else "（判定に使用）") if vr and vr[0] >= 5 else "")
            + (f"・{detail['verify_wait_since_install']}" if since else ""))
        # 01/02 06:32 E-7：差分の写しが毎回失敗して全部を写すやり方（鍵の中・1 列）に戻っていたのが、内訳から分からなかった。
        # 差分の写しの最後の成功（verifyCopyWritten）と、差分の失敗（verifyCopyDiffError_*）の最後・回数を出す。
        def last_at(v):
            mm = re.search(r"最後 (\d\d/\d\d \d\d:\d\d)", v or "")
            return mm[1] if mm else None
        errs = {k[len("verifyCopyDiffError_"):]: v for k, v in fu.items() if k.startswith("verifyCopyDiffError_")}
        if errs:
            top = max(errs.items(), key=lambda kv: last_at(kv[1]) or "")
            ok_at = last_at(fu.get("verifyCopyWritten"))
            detail["verify_wait_why"] += (f"・差分の写しの最後の成功 {ok_at or 'なし'}・最後の差分の失敗 {last_at(top[1])}（{top[0]}・{top[1].split('・')[0]}）"
                + ("→差分の写しが失敗し続け、全部を写すやり方（1 列）に戻っている" if ok_at and last_at(top[1]) and last_at(top[1]) > ok_at else ""))
        mx = fu.get("verifyManifestExecTime")
        if mx:
            detail["verify_wait_why"] += f"・実行用アプリの manifest {mx.split('・', 1)[-1][:40]}"

    # 12/31 05:49 利用者「168H も超過を放置し続けてるのは何？」：子「calc を作業の道具として渡す」が 12/26 17:32 から利用者の判断待ちのまま、
    # 毎日見積もりを 1 日ずつ延ばすだけで 5 日間利用者に聞いていなかった。予定表の終わっていない行で「利用者の判断待ち」「手動インストール待ち」が
    # 書かれてから 24 時間を過ぎたものを数え、急ぎで出す（違和感の欄は利用者が最初に見るので、そのまま聞く役にもなる）。
    try:
        txt = open(os.path.join(ROOT, "docs/autonomy/ROADMAP.md"), encoding="utf-8").read()
        waits = []
        for line in txt.split("\n"):
            c = [x.strip() for x in line.strip().strip("|").split("|")]
            if len(c) < 9 or c[0] not in ("項目", "子") or c[2] == "完了":
                continue
            ws = list(re.finditer(r"(\d+)/(\d+) (\d+):(\d+)：(利用者の判断待ち|手動インストール待ち)", c[8]))
            # いちばん後ろの記録が待ちのときだけ数える（その後に別の時刻の記録＝解いた・進めたがあれば、待ちは終わっている）
            if ws and not re.search(r"\d+/\d+ \d+:\d+", c[8][ws[-1].end():]):
                mm = ws[-1]
                t = dt.datetime(2026 if int(mm[1]) >= 10 else 2027, int(mm[1]), int(mm[2]), int(mm[3]), int(mm[4]), tzinfo=JST)
                waits.append(((now - t).total_seconds() / 3600, c[1], mm[5]))
        waits = [w for w in waits if w[0] >= 24]
        m["user_wait_items"] = len(waits)
        detail["user_wait_why"] = "・".join(f"「{n[:36]}」{w} {round(h / 24, 1)} 日" for h, n, w in sorted(waits, reverse=True)[:5])
    except Exception:
        pass

    # 12/31 06:03 利用者「タスクが遅延してたら整理しないといけないのでは？」：当初の見積もり完了より 24 時間以上遅れた終わっていない項目を、
    # 原因と対処（続ける・分ける・段階へ移す・保留を提案する・利用者に聞く）を書かずに「後ろへ」と延ばすだけにしていた（17 件）。
    # 遅れているのに補足に「整理：」が無い項目を数える。
    try:
        import build_effort
        ef = build_effort.build(now)
        unsorted = []
        for x in ef["items"]:
            # 01/01 19:10：閉じた「打ち切り（理由）」の項目（2 計算の道具）を遅れとして数えていた誤検知。打ち切りは数えない。
            if x["state"] in ("完了", "保留") or str(x["state"]).startswith("打ち切り") or x["recurring"] or not x["planEnd"] or not x["end"]:
                continue
            lag = (build_effort.parse_time(x["end"]) - build_effort.parse_time(x["planEnd"])).total_seconds() / 3600
            if lag >= 24 and not x.get("sortedNote"):
                unsorted.append((lag, x["name"]))
        m["delay_unsorted"] = len(unsorted)
        detail["delay_unsorted_why"] = "・".join(f"「{n[:30]}」{round(h)}h 遅れ" for h, n in sorted(unsorted, reverse=True)[:6])
        # 01/01 利用者「予定が完成予定時刻から24時間以上遅延してしまった場合は再見積もりしてくれ。優先順位が変わったなら再度スケジュールを引き直す。
        # 問題があって停滞しているなら原因調査する」：補足に「整理：」が一度あれば数えなかったので、見積もりを 5〜9 回延ばすだけの項目
        # （phase 8 の子は 74〜226 時間遅れ）が出なかった。最後の見積もり直し・整理から 24 時間たった遅れを数え直す。
        def last_mark(note, words=("見積もり直し", "整理：", "引き直し", "原因：")):
            best = None
            for mm in re.finditer(r"(\d+)/(\d+) (\d+):(\d+)", note or ""):
                tail = (note or "")[mm.end():mm.end() + 14]
                if any(w in tail for w in words):
                    t = dt.datetime(2026 if int(mm[1]) >= 10 else 2027, int(mm[1]), int(mm[2]), int(mm[3]), int(mm[4]), tzinfo=JST)
                    best = t if best is None or t > best else best
            return best
        def last_any(note):
            ts = [dt.datetime(2026 if int(a) >= 10 else 2027, int(a), int(b), int(c), int(d), tzinfo=JST)
                  for a, b, c, d in re.findall(r"(\d+)/(\d+) (\d+):(\d+)", note or "")]
            return max(ts) if ts else None
        reest, stalled = [], []
        for x in ef["items"]:
            # 01/01 19:10：閉じた「打ち切り（理由）」の項目（2 計算の道具）を遅れとして数えていた誤検知。打ち切りは数えない。
            if x["state"] in ("完了", "保留") or str(x["state"]).startswith("打ち切り") or x["recurring"] or not x["planEnd"] or not x["end"]:
                continue
            lag = (build_effort.parse_time(x["end"]) - build_effort.parse_time(x["planEnd"])).total_seconds() / 3600
            mark = last_mark(x.get("note"))
            if lag >= 24 and (mark is None or (now - mark).total_seconds() >= 24 * 3600):
                reest.append((lag, x["name"], x.get("estChanges", 0)))
            la = last_any(x.get("note"))
            # 01/02 07:32：06:40 に始めた E-7 を「24 時間記録なし」と数えた誤検知（補足に日時が無く、名前の「01/02 04:00」も見ていなかった）。始めた時刻も記録として数える。
            st = build_effort.parse_time(x.get("start")) if x.get("start") else None
            if st and (la is None or st > la):
                la = st
            if x["state"] in ("実行中", "着手") and (la is None or (now - la).total_seconds() >= 24 * 3600) and \
                    build_effort.parse_time(x["end"]) < now + dt.timedelta(hours=24):
                stalled.append((x["name"], x.get("blocked") or "記録なし"))
        m["reestimate_due"] = len(reest)
        detail["reestimate_why"] = "・".join(f"「{n[:30]}」{round(h)}h 遅れ・延ばした {c} 回" for h, n, c in sorted(reest, reverse=True)[:12])
        m["stalled_items"] = len(stalled)
        detail["stalled_why"] = "・".join(f"「{n[:30]}」（{b}）" for n, b in stalled[:8])
    except Exception:
        pass

    # 12/31 09:32：EFFICIENCY_LOG.md の「直したことの効果」の表で、判定が「途中」「未」のまま 3 日たった行が 13 件残っていたのに検知していなかった。
    # 直した日時から 48 時間（端末に入るまでの待ち＋24 時間）たっても判定の無い行を数える。
    try:
        el = open(os.path.join(ROOT, "docs/autonomy/EFFICIENCY_LOG.md"), encoding="utf-8").read()
        sec = el.split("## 直したことの効果", 1)[1] if "## 直したことの効果" in el else ""
        stale = []
        for line in sec.split("\n"):
            c = [x.strip() for x in line.strip().strip("|").split("|")]
            if not line.startswith("|") or line.startswith("|---") or len(c) < 7 or c[0] == "直した日時":
                continue
            j = c[-1]
            if j and not j.startswith("途中") and not j.startswith("未"):
                continue
            t = md(c[0], now)
            if t and (now - t).total_seconds() >= 48 * 3600:
                stale.append((c[0], c[2]))
        m["effect_stale"] = len(stale)
        detail["effect_stale_why"] = "・".join(f"{d}「{n[:24]}」" for d, n in stale[:6])
    except Exception:
        pass

    # 12/31 06:50：知識を渡した作業の初回合格が、渡さない対照群より低い（3 日 45.8% 対 50.7%）のを検知していなかった（記録は前からあった）。
    mem = (((latest.get("evaluation") or {}).get("windows") or {}).get("3d") or {}).get("memory") or {}
    w, c = mem.get("firstPassWithMemory") or {}, mem.get("firstPassControl") or {}
    if (w.get("n") or 0) >= 100 and (c.get("n") or 0) >= 100 and w.get("v") is not None and c.get("v") is not None:
        m["memory_gap_pt"] = round(c["v"] - w["v"], 1)
        detail["memory_gap_why"] = f"3 日の初回合格：知識を渡した {w['v']}%（{w['n']} 件）・渡さない対照群 {c['v']}%（{c['n']} 件）"
        # 12/31 8-2：絞り込みの組と従来の組（retrieval_audit の routes）を内訳に並べる
        try:
            ra = json.loads(git("show", "origin/harness-results:results/retrieval_audit.json") or "{}").get("routes") or {}
            # 01/01：同じ時期（絞り込みを入れた後）の対照群も並べる（全期間の対照群は古い時期を含み、組の差に時期の差が混ざる）
            arms = [(k, ra[k]) for k in ra if k.startswith(("絞り込みの組", "従来の組", "対照群（絞り込み", "経路 PROVEN", "経路 TRIAL"))]
            if arms:
                detail["memory_gap_why"] += "・全期間の経路別：" + "・".join(f"{k} {v.get('firstPass')}%（{v.get('n')} 件）" for k, v in arms)
            # 01/02 00:45：01/01 20:08 から対照群以外は全部「絞り込みの組」（8-2a）。3 日の窓は広げる前の従来の組を含むので、
            # 同じ時期の 2 組がどちらも 200 件以上あれば、今の渡し方の良し悪しはその 2 組の差で見る（3 日の差は内訳に残す）。
            nar = next((v for k, v in ra.items() if k.startswith("絞り込みの組")), None)
            ctl = next((v for k, v in ra.items() if k.startswith("対照群（絞り込み")), None)
            if nar and ctl and (nar.get("n") or 0) >= 200 and (ctl.get("n") or 0) >= 200 and nar.get("firstPass") is not None and ctl.get("firstPass") is not None:
                m["memory_gap_pt"] = round(ctl["firstPass"] - nar["firstPass"], 1)
                detail["memory_gap_why"] = f"同じ時期の今の渡し方：絞り込みの組 {nar['firstPass']}%（{nar['n']} 件）・対照群 {ctl['firstPass']}%（{ctl['n']} 件）／" + detail["memory_gap_why"]
        except Exception:
            pass

    # 12/31 21:32 点検：送る履歴を縮めた組の初回合格が縮めない組より 22pt 低い（45.8% 48 件 対 68.4% 38 件）のを規則で検知していなかった。
    # 試しの組（ContextCompiler・ExecArm）ごとに、従来の組より初回合格が大きく下がっていないかを見る。両方 30 件以上のときだけ。
    try:
        mem24 = (((latest.get("evaluation") or {}).get("windows") or {}).get("24h") or {}).get("memory") or {}
        eff = latest.get("evaluation", {}).get("windows", {}).get("24h", {}).get("efficiency") or {}
        src = {**eff, **mem24}
        pairs = [("送る履歴を縮めた組", "firstPassCompiled", "tokensPerOkCompiled", "縮めない組", "firstPassUncompiled", "tokensPerOkUncompiled"),
                 ("送る履歴と道具の説明を縮めた組（22:00 以降）", "firstPassCompiledTools", "-", "縮めない組", "firstPassUncompiledTools", "-"),
                 ("縮め方を弱めた組（01/01 02:00 以降・版 2）", "firstPassCompiledV2", "tokensPerOkCompiledV2", "縮めない組", "firstPassUncompiledV2", "tokensPerOkUncompiledV2"),
                 ("実行フローの組", "firstPassArmFlow", "tokensPerOkArmFlow", "従来の組", "firstPassArmPlain", "tokensPerOkArmPlain"),
                 ("役割分けの組", "firstPassArmSplit", "tokensPerOkArmSplit", "従来の組", "firstPassArmPlain", "tokensPerOkArmPlain")]
        gaps, why = [], []
        for an, af, at, bn, bf, bt in pairs:
            a, b = src.get(af) or {}, src.get(bf) or {}
            if (a.get("n") or 0) >= 30 and (b.get("n") or 0) >= 30 and a.get("v") is not None and b.get("v") is not None:
                g = round(b["v"] - a["v"], 1); gaps.append(g)
                why.append(f"{an} {a['v']}%（{a['n']} 件・成功 1 件 {round((src.get(at) or 0)/1000)}k）対 {bn} {b['v']}%（{b['n']} 件・{round((src.get(bt) or 0)/1000)}k）")
        if gaps:
            m["arm_first_pass_gap_pt"] = max(gaps)
            detail["arm_gap_why"] = "24h の初回合格：" + "・".join(why)
    except Exception:
        pass

    # 12/31 21:32 点検：端末の作業が「利用者の判断待ち」（UserDecisionGate）で止まったままでも違和感に出ていなかった（今日の行の時刻待ちの理由に 3 種）。
    try:
        effl = latest.get("efficiency") or []
        today = effl[0] if effl and isinstance(effl[0], str) else ""
        waits = sorted(set(re.findall(r"利用者の判断待ち_([^:：\s]+)", today)))
        # 01/01 05:32 点検：821b77e（03:55 に端末入り）から見回りが判断待ちの作業を毎回続けさせる（featureUsage userWaitRuleResumed）。
        # 今日の行は 00:00 からの累計なので、続けさせた後も 3 種が残って見えていた。今日続けさせていれば、その後の
        # 再開待ちだけの回の数（今日の行の数）と比べられないので、続けさせた最後の時刻を内訳に出し、件数は数えない。
        fu = (latest.get("featureUsage") or {}).get("userWaitRuleResumed", "")
        gd = gen.strftime("%m/%d")
        resumed_today = isinstance(fu, str) and f"最後 {gd}" in fu
        m["app_user_wait_kinds"] = 0 if resumed_today and waits else len(waits)
        if resumed_today and waits:
            detail["app_user_wait_note"] = f"今日の累計に判断待ち {len(waits)} 種があるが、見回りが続けさせた（{fu}）ので数えない"
        detail["app_user_wait_why"] = "今日の時刻待ちの理由にある判断待ち：" + "・".join(waits) + "（端末の作業一覧で中身を見て、ハーネスが自分で決められるものは決まりを直す）"
    except Exception:
        pass

    # 12/31 12:32 利用者「それは以前からわかってる。改善もしていると言っていた。なのに何日も対応できていなかったどころか認識すら漏れてたのが問題」：
    # 「記憶を同じ失敗の防止に効かせる」は 12/26 に「効果：なし（記憶ありの再発 10.0%→14.3%）」と判定したのに「子の作業がすべて完了したので完了」で閉じ、
    # 次の手も同じく閉じて、誰も見なくなった。最後の判定が「効果：なし」のまま完了にした項目で、続きの終わっていない項目（補足に元の名前の頭を書いたもの）が
    # 無いものを数える。子の作業が終わったことは完了ではない。
    try:
        txt = open(os.path.join(ROOT, "docs/autonomy/ROADMAP.md"), encoding="utf-8").read()
        rows_ = [[x.strip() for x in l.strip().strip("|").split("|")] for l in txt.split("\n") if l.startswith("| 項目") or l.startswith("| 子")]
        rows_ = [c for c in rows_ if len(c) >= 9]
        # 子の後ろに続く兄弟の子（同じ項目の下）を覚える：後の兄弟が効果ありで完了・まだ終わっていなければ、元の子は放っていない
        later_sibs, cur = {}, []
        for c in rows_:
            if c[0] == "項目":
                cur = []
            else:
                for prev in cur:
                    later_sibs.setdefault(id(prev), []).append(c)
                cur.append(c)
        open_text = " ".join(c[1] + " " + c[8] for c in rows_ if c[2] != "完了")
        # 12/31 13:32：補足に「次の手：「…」」と続きの項目の名前を書いたものは、その続きの項目をたどって判定する
        # （続きが終わっていない・効果ありで完了なら、元の項目は放っていない）。続きが見つからない・続きも効果なしで止まっているものだけ数える。
        norm = lambda t: re.sub(r"[\s…。、]", "", t)
        def last_judge(c):
            js = re.findall(r"効果：(あり|なし|保留|判定できない|不明)", c[8])
            return js[-1] if js else ""
        def find_row(ref):
            k = norm(ref)[:14]
            return next((r for r in rows_ if k and norm(r[1]).startswith(k)), None)
        def followed(c, depth=0):
            if depth > 6:
                return False
            if c[2] != "完了" or last_judge(c) != "なし":
                return True
            tail = c[8].split("効果：なし")[-1] if "効果：なし" in c[8] else c[8]
            if "打ち切り" in tail or norm(c[1])[:16] in norm(open_text):
                return True
            if any(r[2] != "完了" or last_judge(r) == "あり" for r in later_sibs.get(id(c), [])):
                return True
            key = norm(c[1])[:16]
            conts = [r for r in rows_ if r is not c and ("元の項目：" + key) in norm(r[8])]
            if any(followed(r, depth + 1) for r in conts):
                return True
            refs = re.findall(r"次の手(?:は下の|は|：)?「(.+?)」", c[8])
            return any((r := find_row(ref)) is not None and r is not c and followed(r, depth + 1) for ref in refs[-2:])
        dead = []
        for c in rows_:
            if c[2] == "完了" and last_judge(c) == "なし" and not followed(c):
                dead.append(c[1])
        m["closed_no_effect"] = len(dead)
        detail["closed_no_effect_why"] = "・".join(f"「{n[:28]}」" for n in dead[:6]) + (f" ほか {len(dead) - 6} 件" if len(dead) > 6 else "")
    except Exception:
        pass

    # 12/31 12:39 利用者「このフォークは無効になっていますと出たので有効にしたぞ」：Actions が 09:08 ごろから止まり、main に 4 回 push しても
    # Debug build が 1 回も動かなかったのを、急ぎとして利用者に知らせていなかった。最後の main の版から 30 分たっても Debug build が無ければ急ぎで出す。
    try:
        # Debug build は app/・executor/・nightly.yml の変更でだけ動く（paths の絞り込み）。scripts/・docs/ だけの版は数えない（12/31 13:32 の誤検知）。
        head = git("log", "-1", "--format=%H %ct", "origin/main", "--", "app", "executor", ".github/workflows/nightly.yml").split()
        if head and now.timestamp() - int(head[1]) > 1800:
            out = subprocess.run(["gh", "run", "list", "-w", "Debug build", "-L", "20", "--json", "headSha", "-q", ".[].headSha"],
                                 cwd=ROOT, capture_output=True, text=True, timeout=30)
            if out.returncode == 0:
                built = set(out.stdout.split())
                mins = round((now.timestamp() - int(head[1])) / 60)
                m["ci_not_running"] = 0 if head[0] in built else mins
                detail["ci_not_running_why"] = "" if head[0] in built else f"main の {head[0][:8]} から {mins} 分、Debug build が動いていない（GitHub Actions が止まっていないか、利用者に確かめてもらう）"
    except Exception:
        pass

    # 原因究明：登録簿に当たらない理由
    w = ((latest.get("evaluation") or {}).get("windows") or {}).get("24h") or {}
    kinds = [x.get("reason", "") for x in (w.get("retries") or {}).get("pauseReasons") or []]
    kinds += [x.get("reason", "") for x in (w.get("outcome") or {}).get("failReasons") or []]
    # 12/30 19:32：確認の出力の切れ端（「1件 / 合格率: 50.0% …」）が「その他」に数えられていた。例が全部切れ端なら、
    # 端末の版が Evaluation.kt の直し（記録の切り分けの誤り）を持つ前でも登録簿の「記録の切り分けの誤り」に当てる。
    frag = re.compile(r"^\d+ ?件 / 合格率")
    kinds += [("記録の切り分けの誤り" if x.get("kind") == "その他" and x.get("examples") and all(frag.match(e or "") for e in x["examples"]) else x.get("kind", ""))
              for x in (w.get("outcome") or {}).get("verifyFailKinds") or []]
    keys = [k.strip().lower() for c in causes for k in c.split("、") if k.strip()]
    un = sorted({k for k in kinds if k and not any(x in k.lower() for x in keys)})
    m["unregistered_kinds"] = len(un); detail["unregistered"] = un[:10]

    # データの鮮度：端末の版より後の、動きの変わるコミット
    sha = latest.get("appSha")
    m["install_lag_hours"] = None
    if sha and git("cat-file", "-t", sha).strip() == "commit":
        ref_main = "origin/main" if git("rev-parse", "--verify", "-q", "origin/main").strip() else "HEAD"
        oldest = None
        for line in git("log", "--format=%H %at", f"{sha}..{ref_main}").split("\n"):
            if not line.strip():
                continue
            h, t = line.split()
            files = [f for f in git("show", "--name-only", "--format=", h).split("\n") if f.strip()]
            if any(not (f.startswith(("app/src/test/", "app/src/androidTest/", "executor/src/test/", "docs/", "scripts/", "wiki/")) or f.endswith(".md")) for f in files):
                oldest = int(t)
        if oldest:
            m["install_lag_hours"] = round((now.timestamp() - oldest) / 3600, 1)

    # 予定表
    late, absurd, kids_done, inv, forgot, starve = [], [], [], [], [], []
    cur_item, cur_kids = None, []
    def close_item():
        if cur_item and cur_kids and all(k["state"] == "完了" for k in cur_kids) and cur_item["state"] != "完了":
            kids_done.append(cur_item["name"][:50])
    last_start_by_phase = {}
    for x in items:
        if x["kind"] == "フェーズ":
            close_item(); cur_item, cur_kids = None, []; continue
        if x["kind"] == "項目":
            close_item(); cur_item, cur_kids = x, []
        elif x["kind"] == "子":
            cur_kids.append(x)
        st = x.get("state")
        ee = md(x.get("estEnd"), now)
        if st in ("実行中", "未着手") and ee and ee < now and not (x.get("phase") or "").startswith("フェーズ 7"):
            late.append(x["name"][:50])
            if (now - ee).days > 30:
                absurd.append(x["name"][:50])
        for k in ("estStart", "estEnd", "actualStart", "actualEnd"):
            t = md(x.get(k), now)
            if t and abs((t - now).days) > 120:
                absurd.append(f"{x['name'][:40]}（{k} {x.get(k)}）")
        if st == "未着手" and x["kind"] in ("項目", "子"):
            es = md(x.get("estStart"), now)
            ph = x.get("phase") or ""
            if es:
                prev_es = last_start_by_phase.get(ph)
                if prev_es and es < prev_es[0] - dt.timedelta(hours=1):
                    inv.append(f"{x['name'][:40]}（{x.get('estStart')} が前の {prev_es[1]} より早い）")
                last_start_by_phase[ph] = (max(es, prev_es[0]) if prev_es else es, x.get("estStart"))
        if (x.get("phase") or "").startswith("反省") and x["kind"] in ("項目", "子"):
            n = x.get("note") or ""
            js = list(re.finditer(r"効果：(あり|なし|不明|判定できない|保留)([^。]*)|効果なし", n))
            j = js[-1] if js else None
            k = (j.group(1) or "なし") if j else None
            a = md(x.get("actualStart"), now)
            age = (now - a).total_seconds() / 3600 if a else 0
            if k in ("あり", "なし", "判定できない", "保留"):
                pass
            elif k == "不明" and "記録を足しただけ" in (j.group(2) or ""):
                if age >= 48 and "分かったこと：" not in n[j.start():]:
                    forgot.append(x["name"][:50])
            elif st in ("完了", "実行中") and age >= 30:
                forgot.append(x["name"][:50])
            be = md(x.get("baseEnd"), now)
            if st == "未着手" and be and now - be > dt.timedelta(hours=24):
                starve.append(x["name"][:50])
    close_item()
    m["late_items"], m["absurd_dates"], m["children_done_not_closed"] = len(late), len(absurd), len(kids_done)
    m["order_inversions"], m["judge_forgotten"], m["starved_next_steps"] = len(inv), len(forgot), len(starve)
    detail.update(late=late[:10], absurd=absurd[:10], children_done=kids_done[:10], order=inv[:10], forgot=forgot[:10], starve=starve[:10])

    # 目標
    mids = [g for g in latest.get("goals") or [] if isinstance(g, str) and g.split(" ")[0] == "GOAL_MID"]
    m["open_mid_goals"] = sum(1 for g in mids if (g.split(" ") + ["", ""])[2] != "完了") if mids else None
    # 12/28 18:32：電池が少ない・自分で作った作業が上限のとき作業探しを止めるのは設計どおり（Discovery の負荷の止め）。
    # 最後の作業探しの記録が「負荷：」なら、中期目標 0 件は作業の元が尽きたのではないので数えない。
    disc = [x for x in latest.get("discovery") or [] if isinstance(x, str)]
    if m["open_mid_goals"] == 0 and disc and " 負荷：" in disc[-1][:20]:
        m["open_mid_goals"] = None
        detail["mid_goals_paused"] = disc[-1][:80]
    # 12/30 02:32：最後の中期目標が完了して 60 分以内は、次の作業探しの前（モデルが休み中で探せなかった回を含む）なので数えない。
    if m["open_mid_goals"] == 0:
        done = [g.get("completedAt") for g in latest.get("goalLedger") or [] if isinstance(g, dict) and g.get("completedAt")]
        gat = latest.get("generatedAt")
        if done and gat:
            try:
                ago = dt.datetime.fromisoformat(gat).timestamp() - max(done) / 1000
                if 0 <= ago < 3600:
                    m["open_mid_goals"] = None
                    detail["mid_goals_just_done"] = f"{int(ago // 60)} 分前に完了"
            except ValueError:
                pass

    # 予定表の完了が 24 時間増えていないのに項目だけ増えた
    def counts(text):
        rows = [r for r in text.split("\n") if r.startswith("| 項目 |") or r.startswith("| 子 |")]
        return len(rows), sum(1 for r in rows if "| 完了 |" in r)
    old_sha = git("rev-list", "-1", f"--before={int(now.timestamp()) - 86400}", "HEAD", "--", "docs/autonomy/ROADMAP.md").strip()
    m["progress_flat_24h"] = None
    if old_sha:
        ot, od = counts(git("show", f"{old_sha}:docs/autonomy/ROADMAP.md"))
        nt, nd = counts(open(os.path.join(ROOT, "docs/autonomy/ROADMAP.md"), encoding="utf-8").read())
        m["progress_flat_24h"] = 1 if (nd <= od and nt > ot) else 0
        detail["progress"] = {"before": [od, ot], "now": [nd, nt]}

    # 12/28 03:32：補足の中の縦棒（例「TASK_FAILED|…」）で表の列が切れ、効果の判定が読めず判定し忘れと出た（01:32・03:32 の 2 回）。
    rt = open(os.path.join(ROOT, "docs/autonomy/ROADMAP.md"), encoding="utf-8").read()
    wide = [l.strip().strip("|").split("|")[1].strip()[:40] for l in rt.split("\n")
            if l.startswith("|") and not l.startswith("|---") and len(l.strip().strip("|").split("|")) > 9]
    m["roadmap_extra_columns"] = len(wide)
    detail["wide_rows"] = wide[:10]

    # 定期評価（問題集）：最新の回が終わらないまま時間がたっていないか（12/28 05:45：多モデルの回で 1 つのモデルが休み続け、5 時間で 39 問中 19 問だけ）
    m["bench_unfinished_hours"] = None
    b = (latest.get("bench") or [None])[0] if isinstance(latest.get("bench"), list) else None
    if b and b.get("finished") is not None and b.get("problems") and b["finished"] < b["problems"]:
        mm = re.match(r"m?(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})", str(b.get("run", "")))
        if mm:
            t = dt.datetime(2000 + int(mm[1]), int(mm[2]), int(mm[3]), int(mm[4]), int(mm[5]), tzinfo=JST)
            m["bench_unfinished_hours"] = round((gen - t).total_seconds() / 3600, 1)
            detail["bench"] = f"{b.get('run')}：{b.get('finished')}/{b.get('problems')} 問が終わった・残り " + "・".join(str(x)[:90] for x in (b.get("pending") or [])[:3])

    # 12/28 利用者「wiki は更新されてるのか？仕様が決まる度に更新が必須」：仕様のページより、そのページの実装ファイルの方が新しいページを数える
    stale = []
    pages_dir = os.path.join(ROOT, "docs/wiki/pages")
    if os.path.isdir(pages_dir):
        for f in sorted(os.listdir(pages_dir)):
            if not f.endswith(".md"):
                continue
            text = open(os.path.join(pages_dir, f), encoding="utf-8").read()
            mfiles = re.search(r"^files:\s*\[(.*?)\]", text, re.M)
            if not mfiles:
                continue
            pt = git("log", "-1", "--format=%ct", "--", f"docs/wiki/pages/{f}").strip()
            if not pt:
                continue
            # 12/28 08:32：件名に「記録だけ」とあるコミット（数える項目を足しただけで仕様は変わらない）は数えない（RunManager.kt に 2 行足しただけで 3 ページ出た誤検知）
            def spec_ct(x):
                for line in git("log", "-20", "--format=%ct %s", "--", x).splitlines():
                    ct, _, subj = line.partition(" ")
                    if "記録だけ" not in subj:
                        return ct
                return "0"
            newer = [x.strip() for x in mfiles[1].split(",") if x.strip() and spec_ct(x.strip()) > pt]
            if newer:
                stale.append(f"{f}（{len(newer)} ファイル）")
    m["wiki_stale_pages"] = len(stale); detail["wiki_stale"] = stale[:15]

    # 範囲外の値
    insane = []
    for d in eff:
        if d["first"] is not None and not 0 <= d["first"] <= 100:
            insane.append(f"{d['day']} 初回合格 {d['first']}%")
        if d["done"] is not None and d["runs"] is not None and d["done"] > d["runs"]:
            insane.append(f"{d['day']} 完了 {d['done']}/{d['runs']}")
    for d in latest.get("daily") or []:
        for s, v in (d.get("byStatus") or {}).items():
            if (v.get("minutes") or 0) < 0 or (v.get("tokens") or 0) < 0:
                insane.append(f"{d.get('day')} {s} が負の値")
    m["insane_values"] = len(insane); detail["insane"] = insane[:10]

    # 12/31 16:32：14:47 から合格が 153 のまま 1 時間 40 分止まったのに、確認の不合格が「作業の誤りでない待ち」扱いで
    # 失敗・中断に出ず、どの規則にも掛からなかった。今日の合格数が最後に増えた時刻からの分を、書き戻しの履歴で測る。
    # 01/01 01:32：日付が変わった後も efficiency の先頭が前の日の行のままで、前の日の合格が「増えていない」と誤検知した。
    # 書き戻した時刻の日の daily（実行の完了数）を使い、無いときだけ efficiency の先頭を使う。
    def done_of(d):
        try:
            day = dt.datetime.fromisoformat(d["generatedAt"]).astimezone(JST).strftime("%Y-%m-%d")
        except (KeyError, ValueError, TypeError):
            day = None
        for x in d.get("daily") or []:
            if day and x.get("day") == day:
                n = ((x.get("byStatus") or {}).get("completed") or {}).get("runs", 0)
                return (day, n, max(n, x.get("runs", 0)))
        e = (d.get("efficiency") or [""])[0] if isinstance(d.get("efficiency"), list) else ""
        mm = re.search(r"^(\d+/\d+) 完了 (\d+)/(\d+)", e or "")
        return (mm.group(1), int(mm.group(2)), int(mm.group(3))) if mm else None
    cur = done_of(latest)
    if cur and cur[2] >= 10:
        since = gen
        for h in git("log", "-60", "--format=%h", "origin/harness-results", "--", "results/latest.json").split():
            try:
                d = json.loads(git("show", f"{h}:results/latest.json"))
            except ValueError:
                continue
            o = done_of(d)
            if not o or o[0] != cur[0] or o[1] != cur[1]:
                break
            since = dt.datetime.fromisoformat(d["generatedAt"]).astimezone(JST)
        running = len([t for t in latest.get("tasks") or [] if t.get("state") == "進行中"])
        if running:
            m["pass_stalled_min"] = round((gen - since).total_seconds() / 60)
    # 進行中の作業のうち、最後の確認が作業の誤りでない理由（写し・確認用アプリ・準備）で動かなかったもの。
    infra = re.compile(r"作業場所の写しに失敗しました|確認用アプリが応答しませんでした|確認用アプリの準備に失敗しました")
    blocked, kinds = 0, {}
    for t in latest.get("tasks") or []:
        v = (t.get("verifications") or [])
        if t.get("state") == "進行中" and v and infra.search(str(v[-1])):
            blocked += 1
            k = re.search(r"(作業場所の写しに失敗しました: [^（(]*|確認用アプリが応答しませんでした|確認用アプリの準備に失敗しました)", str(v[-1])).group(1)[:60]
            kinds[k] = kinds.get(k, 0) + 1
    m["verify_infra_blocked"] = blocked
    if kinds:
        detail["verify_infra"] = "・".join(f"{k} {n} 件" for k, n in sorted(kinds.items(), key=lambda x: -x[1]))
    if m.get("pass_stalled_min") is not None:
        detail["pass_stalled"] = f"今日の合格 {cur[1]} が {since.strftime('%H:%M')} から増えていない・進行中 {running}" + (f"・確認が動かない {blocked} 件（{detail['verify_infra']}）" if kinds else "")
    # 01/01 利用者「対処済みになっている問題が再発してないか確認しているか？課題がいつも『コマンドが失敗し繰り返し実行している』になっている」：
    # (1) 原因の登録簿で「対処済み」の原因が、直近 3 時間にまた起きていないか。(2) 確認の不合格の 1 番目が「その他」のように
    # 原因を隠す受け皿になっていないか（12/31 は「コマンドが失敗：その他」65 回の中身が確認用アプリの準備の失敗だった）。
    try:
        import build_wiki
        fcs = build_wiki.roadmap().get("failureCauses") or []
        w24 = (((latest.get("evaluation") or {}).get("windows") or {}).get("24h") or {})
        vf = (w24.get("outcome") or {}).get("verifyFailKinds") or []
        pr = (w24.get("retries") or {}).get("pauseReasons") or []
        texts = [(f"{x.get('kind', '')} {' '.join(x.get('examples') or [])}", x.get("last3h", 0)) for x in vf]
        for x in pr:
            t = md(x.get("last"), now)
            texts.append((x.get("reason", ""), x.get("runs", 0) if t and (now - t).total_seconds() <= 3 * 3600 else 0))
        rec = []
        for c in fcs:
            if c.get("state") != "対処済み":
                continue
            keys = [k.strip().lower() for k in (c.get("match") or "").split("、") if k.strip()]
            n = sum(cnt for txt, cnt in texts if cnt and any(k in txt.lower() for k in keys))
            if n:
                rec.append((n, c.get("label") or c.get("match")))
        m["resolved_recurred"] = len(rec)
        detail["resolved_recurred_why"] = "・".join(f"「{l[:36]}」直近 3 時間 {n} 回" for n, l in sorted(rec, reverse=True)[:6])
        top = max(vf, key=lambda x: x.get("count", 0)) if vf else None
        total = sum(x.get("count", 0) for x in vf)
        m["catchall_top"] = 1 if top and "その他" in top.get("kind", "") and total and top["count"] / total >= 0.3 else 0
        if m["catchall_top"]:
            detail["catchall_why"] = f"「{top['kind']}」{top['count']}/{total} 回・例：{(top.get('examples') or [''])[0][:120]}"
    except Exception:
        pass
    # 01/01 14:12 利用者「終わったよね？なんで誰もスケジュール更新せず、遅延タスクの再評価をしないの？」：
    # 補足の最後の記録が「〜待ち」の項目で、端末の本体の版（appSha のコミット時刻）がその記録より 1 時間以上新しいもの。
    try:
        sha = latest.get("appSha") or ""
        ct = subprocess.run(["git", "-C", ROOT, "show", "-s", "--format=%ct", sha], capture_output=True, text=True, timeout=20).stdout.strip() if sha else ""
        if ct:
            app_at = dt.datetime.fromtimestamp(int(ct), JST)
            res = []
            for line in open(os.path.join(ROOT, "docs/autonomy/ROADMAP.md"), encoding="utf-8"):
                c = [x.strip() for x in line.split("|")]
                if len(c) < 10 or c[1] not in ("項目", "子") or c[3] in ("完了", "保留", "打ち切り"):
                    continue
                note = c[9]
                stamps = list(re.finditer(r"(\d+)/(\d+) (\d+):(\d+)", note))
                if not stamps:
                    continue
                last = stamps[-1]
                if not re.search(r"端末確認待ち|インストール待ち|入るのを待|入った後の書き戻しで判定", note[last.start():]):
                    continue
                t = dt.datetime(2026 if int(last[1]) >= 10 else 2027, int(last[1]), int(last[2]), int(last[3]), int(last[4]), tzinfo=JST)
                if app_at - t >= dt.timedelta(hours=1) and now - app_at >= dt.timedelta(hours=1):
                    res.append(c[2][:36])
            m["wait_resolved"] = len(res)
            detail["wait_resolved_why"] = f"端末の本体 {sha}（{app_at:%m/%d %H:%M} のコミット）・" + "・".join(f"「{n}」" for n in res[:8])
    except Exception:
        pass
    # 01/03 02:49 利用者「wikiには説明文を書くべき」「ファイル名を英語で書かれても、日本語じゃないと読むことができない」
    # 「これらは私にとって何の役に立つのか？を考えた上で日本語で清書して」：仕様サイトが読める日本語かを数える（wiki_readable.py）。
    try:
        import wiki_readable
        wr = wiki_readable.check()
        m["wiki_unreadable"] = len(wr)
        detail["wiki_unreadable_why"] = "・".join(wr[:5])
    except Exception as e:  # noqa: BLE001
        detail["wiki_unreadable_err"] = str(e)[:100]
    # 01/02 14:31 利用者「それは後続の作業を待っているのでは？…後続の作業があるなら、具体的なステータスを持つべきかな」：
    # 段階の見届けの区間の中に作業が残る・段階の目安より後に項目の目安がある・区間の無い段階を数える（stage_plan.py の check）。
    try:
        import stage_plan
        sj2 = json.load(open(os.path.join(ROOT, "app/src/main/assets/product/stages.json"), encoding="utf-8"))
        bad = stage_plan.check(stage_plan.plan(sj2, stage_plan.roadmap_items(), now), stage_plan.roadmap_items(), now)
        raw = json.load(open(os.path.join(ROOT, "app/src/main/assets/product/stages.json"), encoding="utf-8"))
        if any("waitFrom" in x or not x.get("segments") for x in raw.get("stages", []) if x.get("status") != "完了"):
            bad.append("stages.json が区間（作業・前提待ち・見届け）で書かれていない（python3 scripts/stage_plan.py --write）")
        m["stage_plan_bad"] = len(bad)
        detail["stage_plan_why"] = "・".join(bad[:5])
    except Exception as e:  # noqa: BLE001
        detail["stage_plan_err"] = str(e)[:100]
    # 01/02 02:01 利用者「やはり昨日はスケジュールがあまり進まなかったように見えるな。改善出来るものを洗い出して、取り込んで」：
    # 01/01 は終わった項目 18 件に対し実行中が 40 件（うち端末確認・インストール待ち 24）。リトルの法則（仕掛り＝1 日の完了×所要）で
    # 所要は 40/18.3 ≒ 2.2 日。1 日で終わる流れ（所要 24 時間以内）を保つには仕掛り ≤ 1 日の完了（直近 3 日）にする。
    try:
        its = [x for x in items if x.get("kind") in ("項目", "子")]
        par, kids = None, {}
        for x in items:
            if x.get("kind") == "項目":
                par = x["name"]; kids[par] = []
            elif x.get("kind") == "子" and par:
                kids[par].append(x)
        closed = lambda x: x.get("state") == "完了" or str(x.get("state", "")).startswith("打ち切り")
        # 子を持つ親は仕掛りに数えない（子で数える）。保留も数えない。
        wip = [x for x in its if x.get("state") in ("実行中", "着手") and not (x.get("kind") == "項目" and kids.get(x["name"]))]
        d0 = now.replace(hour=0, minute=0, second=0, microsecond=0)
        done3 = sum(1 for x in its if closed(x) and x.get("actualEnd") and (d0 - dt.timedelta(days=3)) <= md(x["actualEnd"], now) < d0)
        rate = max(1.0, done3 / 3)
        m["wip_over"] = round(len(wip) / rate, 2)
        waits = [x for x in wip if re.search(r"端末確認待ち|インストール待ち|入るのを待", x.get("note", "")[-160:])]
        detail["wip_over_why"] = f"仕掛り {len(wip)} 件（うち端末確認・インストール待ち {len(waits)}）・直近 3 日の完了 1 日 {rate:.1f} 件 → 所要の見込み {len(wip) / rate:.1f} 日"
        # 子が 10 件以上あって終わらない親（範囲を足し続けて閉じない）。
        sprawl = [f"{k[:30]}（子 {len(v)}・残り {sum(1 for c in v if not closed(c))}）" for k, v in kids.items()
                  if len(v) >= 10 and any(not closed(c) for c in v) and next((x for x in items if x["name"] == k), {}).get("state") in ("実行中", "着手")]
        m["parent_sprawl"] = len(sprawl)
        detail["parent_sprawl_why"] = "・".join(sprawl[:6])
        # 最後に項目が閉じて（完了・打ち切り）から何時間か。仕掛りがあるのに 4 時間閉じなければ進んでいない。
        ends = [md(x["actualEnd"], now) for x in its if closed(x) and x.get("actualEnd")]
        ends = [e for e in ends if e and e <= now]
        m["no_close_h"] = round((now - max(ends)).total_seconds() / 3600, 1) if ends and wip else 0
        detail["no_close_why"] = f"最後に閉じた項目 {max(ends):%m/%d %H:%M}・仕掛り {len(wip)} 件" if ends else ""
    except Exception as e:  # noqa: BLE001
        detail["wip_err"] = str(e)[:100]
    # 01/02 利用者「毎回更新漏ればかりだけど、毎回その場で対応してるんだね？それじゃダメ。今後は失敗しないように対策まで行って。」：
    # 進捗ページを実際に描画して、利用者に指摘された表示の約束（scripts/page_check.py の REASONS）を毎回確かめる。
    # 描画できない環境（CI の anomalies など）では、仕様サイトの作り直しの後に CI が置いた wiki/page_check.json を読む。
    try:
        pc = None
        try:
            import importlib.util
            if importlib.util.find_spec("playwright") and "--no-page-check" not in sys.argv:
                import page_check
                pc = page_check.check(page_check.extract_site(), now)
        except Exception as e:  # noqa: BLE001
            detail["page_check_err"] = f"描画できない：{e}"[:120]
        if pc is None:
            raw = subprocess.run(["git", "-C", ROOT, "show", "origin/harness-results:wiki/page_check.json"], capture_output=True, text=True, timeout=20).stdout
            pc = json.loads(raw) if raw.strip() else None
        if pc is not None:
            m["page_check_fail"] = len(pc.get("fails") or [])
            detail["page_check_why"] = "・".join(f"{f['id']}：{f['why']}" for f in (pc.get("fails") or [])[:6])
            # 01/03 0:32：GitHub の定時（0:01・0:20）が遅れて元データが前日のままだった。wiki_fresh の失敗は作り直しを起こして自分で直す
            # （見張りの .github/workflows/wiki_midnight.yml が動かなかったときの予備）。
            if "--record" in sys.argv and any(f.get("id") == "wiki_fresh" for f in (pc.get("fails") or [])):
                r = subprocess.run(["gh", "api", "-X", "POST", "repos/nontanon0313-crypto/androidharness/actions/workflows/wiki.yml/dispatches", "-f", "ref=main"],
                                   capture_output=True, text=True, timeout=30)
                detail["wiki_fresh_dispatch"] = "作り直しを起こした" if r.returncode == 0 else f"起こせない：{(r.stderr or '')[:80]}"
    except Exception:
        pass
    # 01/01 16:25 利用者「更新を別タスクにせず、画面描画とセットにしないと意味無い」：進捗ページが読む wiki の元データが、予定表の最後の変更に追い付いているか。
    try:
        rm = subprocess.run(["git", "-C", ROOT, "log", "-1", "--format=%ct", "--", "docs/autonomy/ROADMAP.md"], capture_output=True, text=True, timeout=20).stdout.strip()
        subprocess.run(["git", "-C", ROOT, "fetch", "-q", "origin", "+refs/heads/harness-results:refs/remotes/origin/harness-results"], timeout=60, check=False)
        wj = subprocess.run(["git", "-C", ROOT, "log", "-1", "--format=%ct", "origin/harness-results", "--", "wiki/effort.json"], capture_output=True, text=True, timeout=20).stdout.strip()
        if rm and wj:
            lag = (int(rm) - int(wj)) / 60
            m["page_stale_min"] = round(max(0, lag)) if (now.timestamp() - int(rm)) / 60 >= 30 else 0
            detail["page_stale_why"] = f"予定表の最後の変更 {dt.datetime.fromtimestamp(int(rm), JST):%m/%d %H:%M}・ページの元データ {dt.datetime.fromtimestamp(int(wj), JST):%m/%d %H:%M}（仕様サイトの作り直しが止まった・失敗した疑い）"
    except Exception:
        pass
    # 01/01 05:56 利用者「またインストール通知が来たんだが？」：通知を出さなくしたので、Android の確認が要って入らないアプリは記録にだけ残る。
    try:
        # 01/01 10:32：アプリごとに最後の行で決める（利用者が手で入れた後も、前の版の失敗が 6 時間残って急ぎに数えていた）。
        # 本体は版が変わるので「本体」でまとめ、今入っている版（appSha）の失敗は数えない。
        last = {}
        for x in latest.get("autoInstall") or []:
            t = md(x[:11], now)
            if not t or (now - t).total_seconds() > 6 * 3600:
                continue
            body = re.sub(r"^\d+/\d+ \d+:\d+ ", "", x)
            name = body.split(" ")[0] if not body.startswith("本体 ") else "本体"
            if name.startswith("com.") or name == "本体":
                last[name] = body
        app = str(latest.get("appSha") or "")
        blocked = sorted(n if n != "本体" else b.split(" のインストール失敗")[0] for n, b in last.items()
                         if ("確認が必要" in b or "インストール失敗" in b or "インストールに失敗" in b) and not (n == "本体" and app and app in b))
        m["install_blocked"] = len(blocked)
        # 01/01 11:32：「自動インストールに失敗: Too many active sessions」も入らない（検知漏れだった）。理由も出す。
        detail["install_blocked_why"] = "・".join(f"{n}（{re.sub(r'^.*?(確認が必要|失敗)', r'\1', last.get(n, last.get('本体', '')))[:50]}）" for n in blocked)
    except Exception:
        pass
    # 01/01 利用者「昨日新しくできるようになったことが何も無いが、何も進まなかったのか？」：できるようになったことの一覧の最後の日。
    try:
        cp = os.path.join(ROOT, "docs/autonomy/CAPABILITIES.md")
        days = re.findall(r"^- (\d\d)/(\d\d) \|", open(cp, encoding="utf-8").read(), re.M)
        if days:
            lastd = max(dt.datetime(2026 if int(a) >= 10 else 2027, int(a), int(b), tzinfo=JST) for a, b in days)
            # 01/02 00:50：前の日の能力は日が変わってから書くので、昨日を基に数える（今日の 0 時を基にすると、前の日の分を書いても毎日 1 日と出ていた）
            m["capability_gap_days"] = max(0, (now.replace(hour=0, minute=0, second=0, microsecond=0) - dt.timedelta(days=1) - lastd).days)
    except Exception:
        pass
    # 01/01 利用者「使われていない道具は何のために作ったの？」：TOOLS.md の帳簿の道具で、見せた回数が多いのに使われていないもの。
    try:
        tp = os.path.join(ROOT, "docs/autonomy/TOOLS.md")
        unused = []; overdue = 0
        for line in open(tp, encoding="utf-8"):
            c = [x.strip() for x in line.strip().strip("|").split("|")]
            if not line.startswith("|") or len(c) < 8 or c[0] in ("名前", "---") or c[0].startswith("-"):
                continue
            name = c[0].split("（")[0].strip()
            # 01/01 L-8a：片付けて自動の作業に見せなくした道具は数えない（見せた回数は累計なので減らない）。
            if "見せない" in c[7]:
                continue
            fu = latest.get("featureUsage") or {}
            off = num(r"^(\d+) 回", fu.get(f"offer_{name}", ""), int) or 0
            use = num(r"^(\d+) 回", fu.get(f"use_{name}", ""), int) or 0
            due = md(c[5] + " 00:00", now) if re.match(r"\d+/\d+$", c[5]) else None
            if off >= 200 and use == 0:
                unused.append(f"{name}（見せた {off} 回・使った 0 回・判定の日 {c[5]}・理由：{c[2][:40]}）" + ("・判定の日を過ぎた" if due and now >= due else ""))
                # 01/01 04:40：TOOLS.md の決まり（見せた 200 回以上・0 回・判定の日を過ぎた）のとおり、判定の日の前の道具は数えない（内訳には出す）。
                if due is None or now >= due:
                    overdue += 1
        m["tool_unused"] = overdue
        detail["tool_unused_why"] = "・".join(unused[:6])
    except Exception:
        pass
    return m, detail, gen


def evaluate(latest, now=None):
    now = now or dt.datetime.now(JST)
    rules = json.load(open(os.path.join(ROOT, "scripts/anomaly_rules.json"), encoding="utf-8"))["rules"]
    import build_wiki
    items = build_wiki.roadmap().get("items") or []
    causes = []
    fc = os.path.join(ROOT, "docs/autonomy/FAILURE_CAUSES.md")
    if os.path.exists(fc):
        for line in open(fc, encoding="utf-8").read().split("\n"):
            c = [x.strip() for x in line.strip().strip("|").split("|")]
            if line.startswith("|") and not line.startswith("|---") and len(c) >= 3 and c[0] != "見分け方":
                causes.append(c[0])
    m, detail, gen = metrics(latest, items, causes, now)
    ops = {">=": lambda a, b: a >= b, "<=": lambda a, b: a <= b, "<": lambda a, b: a < b, ">": lambda a, b: a > b}
    alerts = []
    for r in rules:
        v = m.get(r["metric"])
        if v is None or not ops[r["op"]](v, r["threshold"]):
            continue
        a = {k: r[k] for k in ("id", "category", "level", "title", "op", "threshold", "unit")} | {"value": v}
        if r.get("why") and detail.get(r["why"]):
            a["why"] = detail[r["why"]]
        alerts.append(a)
    order = {"急ぎ": 0, "効率": 1, "表示": 2}
    alerts.sort(key=lambda a: order.get(a["level"], 9))
    # 同じ指標の重い方だけ残す（no_start と no_start_long など）
    seen, uniq = set(), []
    for a in alerts:
        key = next(r["metric"] for r in rules if r["id"] == a["id"])
        if key in seen:
            continue
        seen.add(key); uniq.append(a)
    return {"checkedAt": now.isoformat(timespec="seconds"), "dataAt": gen.isoformat(timespec="seconds"),
            "alerts": uniq, "metrics": m, "detail": detail, "rules": len(rules)}


def main(argv):
    path = argv[argv.index("--latest") + 1] if "--latest" in argv else None
    out = argv[argv.index("--out") + 1] if "--out" in argv else None
    latest = load_latest(path)
    if latest is None:
        print("latest.json を読めませんでした"); return 1
    res = evaluate(latest)
    # 01/01 14:14 利用者「違和感の報告だけじゃなくて、次違和感として上がらないよう対応までしろって言ってるの」：
    # 点検ごとに出た違和感を残し（scripts/anomaly_history.json・最近 48 回）、3 回続けて出ている違和感は「扱いが効いていない」として先頭に足す。
    # 残すのは定期点検（--record）のときだけ。
    if "--record" in argv:
        hp = os.path.join(ROOT, "scripts/anomaly_history.json")
        hist = json.load(open(hp, encoding="utf-8")) if os.path.exists(hp) else []
        # 01/01 17:50：1 回の定期点検の中で直した後に --record を動かし直すと、同じ時間の記録が 3 つ並んで alert_repeat が出た（誤検知）。
        # 同じ時間（JST の時まで同じ）の記録は最後の 1 つに置き換え、1 時間ごとの点検を 1 回と数える。
        hist = [h for h in hist if str(h.get("at", ""))[:13] != str(res["checkedAt"])[:13]]
        hist = (hist + [{"at": res["checkedAt"], "ids": [a["id"] for a in res["alerts"]]}])[-48:]
        json.dump(hist, open(hp, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
        # 01/02：端末の状態の推定が変わったときだけ残す（発生と復旧を追う・最近 200 件）。
        ds = res["detail"].get("device_state") or {}
        sp = os.path.join(ROOT, "scripts/device_state_history.json")
        sh = json.load(open(sp, encoding="utf-8")) if os.path.exists(sp) else []
        if ds and (not sh or sh[-1].get("state") != ds.get("state")):
            sh = (sh + [{"at": res["checkedAt"], "state": ds.get("state"), "certainty": ds.get("certainty"), "inference": ds.get("inference"),
                         "facts": (ds.get("facts") or [])[:4]}])[-200:]
            json.dump(sh, open(sp, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
        if len(hist) >= 3:
            # 01/01 18:32：終わった日で測る規則（period=day）は 1 日 1 回しか変わらないので、日付で 3 日続けて出たときだけ数える。
            dayrule = {r["id"] for r in json.load(open(os.path.join(ROOT, "scripts/anomaly_rules.json"), encoding="utf-8"))["rules"] if r.get("period") == "day"}
            days = {}
            for h in hist:
                days.setdefault(str(h.get("at", ""))[:10], set()).update(h["ids"])
            last3 = [days[d] for d in sorted(days)[-3:]]

            def repeated(a):
                if a["id"] in dayrule:
                    return len(last3) >= 3 and all(a["id"] in s for s in last3)
                return all(a["id"] in h["ids"] for h in hist[-3:])
            rep = [a for a in res["alerts"] if repeated(a)]
            if rep:
                res["alerts"].insert(0, {"id": "alert_repeat", "category": "扱い", "level": "急ぎ",
                    "title": "同じ違和感が 3 回続けて出ている（報告だけで、次に出ないところまで直していない）", "op": ">=", "threshold": 3, "unit": "種",
                    "value": len(rep), "why": "・".join(a["title"][:40] for a in rep[:8])})
    if out:
        with open(out, "w", encoding="utf-8") as fp:
            json.dump(res, fp, ensure_ascii=False)
    print(f"違和感 {len(res['alerts'])} 件（規則 {res['rules']}・データ {res['dataAt']}）")
    for a in res["alerts"]:
        print(f"- [{a['level']}] {a['title']}：{a['value']}{a['unit']}（しきい値 {a['op']} {a['threshold']}）")
        if a.get("why"):
            print(f"  内訳：{a['why']}")
    ds = res["detail"].get("device_state") or {}
    if ds:
        print(f"端末の状態：{ds.get('state')}（{ds.get('certainty')}）{ds.get('inference')}")
    for k, v in res["detail"].items():
        if isinstance(v, list) and v:
            print(f"  {k}: " + " / ".join(map(str, v[:5])))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
