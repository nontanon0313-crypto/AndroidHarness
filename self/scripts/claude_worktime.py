# 役割：Claude（定期点検）の作業時間を git の記録から推定し、日ごとの分を出す（V-6。ハーネスの時間と分けて見るため）。
# 推定のしかた：作者が Claude のコミットを、直前の「HH:32」（定期の起動時刻）が同じものを 1 回として束ね、回の始まりをその HH:32、終わりを最後のコミットとする。
"""
使い方:
  python3 scripts/claude_worktime.py            # 直近 7 日の日ごとの回数・分（推定）を表示
  python3 scripts/claude_worktime.py --json     # 同じものを JSON で出す（進捗ページ用）
"""
import datetime as dt
import json
import subprocess
import sys

JST = dt.timezone(dt.timedelta(hours=9))


def commits(days=7):
    out = subprocess.run(["git", "log", f"--since={days} days ago", "--author=Claude", "--format=%aI"],
                         capture_output=True, text=True).stdout.split()
    return sorted(dt.datetime.fromisoformat(x).astimezone(JST) for x in out)


def sessions(ts):
    """コミットの時刻を回に束ねる（直前の HH:32 が同じものを 1 回とする）。戻り値は (始まりの推定, 終わり, コミット数) の一覧。"""
    groups = {}
    for t in ts:
        start = t.replace(minute=32, second=0, microsecond=0)
        if t.minute < 32:
            start -= dt.timedelta(hours=1)
        groups.setdefault(start, []).append(t)
    return [(s, c[-1], len(c)) for s, c in sorted(groups.items())]


def by_day(days=7):
    d = {}
    for s, e, n in sessions(commits(days)):
        k = s.strftime("%m/%d")
        x = d.setdefault(k, {"day": k, "runs": 0, "minutes": 0, "commits": 0})
        x["runs"] += 1
        x["minutes"] += max(1, round((e - s).total_seconds() / 60))
        x["commits"] += n
    return [d[k] for k in sorted(d)]


if __name__ == "__main__":
    rows = by_day()
    if "--json" in sys.argv:
        print(json.dumps({"kind": "推定（git のコミット時刻から）", "days": rows}, ensure_ascii=False, indent=1))
    else:
        for r in rows:
            print(f"{r['day']}  回 {r['runs']:>3}  分 {r['minutes']:>5}（推定）  コミット {r['commits']}")
