#!/usr/bin/env python3
# 役割: 直近6時間のログから中断理由キーワードを文字列分割のみで抽出・集計し summary_6h.txt を生成する。
"""軽量版 直近6時間の中断理由サマリー。

re / json / datetime を使わず、ファイル操作と文字列分割だけで実現する。
  python3 scripts/interrupt_summary_6h_lite.py
（出力: カレントディレクトリの summary_6h.txt）
"""

import os
import time

JST_OFFSET = 9 * 3600  # 表示は JST（UTC+9）

# キーワード表（長い・具体的なものを先に。照合は小文字化して部分一致）
KEYWORDS = [
    ("output_loop_aborted", "出力ループ中断"),
    ("output_loop", "出力ループ中断"),
    ("loop_aborted", "出力ループ中断"),
    ("token_limit_reached", "トークン制限中断"),
    ("token_limit", "トークン制限中断"),
    ("token limit", "トークン制限中断"),
    ("verification_failed", "検証失敗中断"),
    ("verify_failed", "検証失敗中断"),
    ("check_failed", "検証失敗中断"),
    ("user_cancel", "ユーザー中止"),
    ("cancelled", "ユーザー中止"),
    ("crash", "クラッシュ中断"),
    ("exception", "例外中断"),
    ("traceback", "例外中断"),
    ("timeout", "タイムアウト"),
    ("io_error", "IOエラー"),
    ("parse_error", "パースエラー"),
]
FALLBACK_KEYWORDS = ["interrupted", "aborted", "中断", "failed", "error"]
FALLBACK_REASON = "その他中断/失敗"


def days_from_civil(y, m, d):
    """陽暦日付 → 1970-01-01 からの日数（整数演算のみ）。"""
    y -= 1 if m <= 2 else 0
    era = (y if y >= 0 else y - 399) // 400
    yoe = y - era * 400
    mp = m + (-3 if m > 2 else 9)
    doy = (153 * mp + 2) // 5 + d - 1
    doe = yoe * 365 + yoe // 4 - yoe // 100 + doy
    return era * 146097 + doe - 719468


def civil_from_days(z):
    """日数 → (年, 月, 日)。"""
    z += 719468
    era = (z if z >= 0 else z - 146096) // 146097
    doe = z - era * 146097
    yoe = (doe - doe // 1460 + doe // 36524 - doe // 146096) // 365
    y = yoe + era * 400
    doy = doe - (365 * yoe + yoe // 4 - yoe // 100)
    mp = (5 * doy + 2) // 153
    d = doy - (153 * mp + 2) // 5 + 1
    m = mp + (3 if mp < 10 else -9)
    return (y + (1 if m <= 2 else 0), m, d)


def parse_iso(token):
    """ISO 風文字列を epoch 秒へ（失敗時は None）。文字列分割のみ。"""
    if "T" not in token:
        return None
    date_s, time_s = token.split("T", 1)
    dp = date_s.split("-")
    if len(dp) != 3:
        return None
    try:
        y, mo, d = int(dp[0]), int(dp[1]), int(dp[2])
    except ValueError:
        return None
    if time_s.endswith("Z") or time_s.endswith("z"):
        time_s = time_s[:-1]
    sign = 1
    off_s = None
    if "+" in time_s:
        time_s, off_s = time_s.split("+", 1)
    elif "-" in time_s:
        time_s, off_s = time_s.split("-", 1)
        sign = -1
    tp = time_s.split(":")
    try:
        h = int(tp[0])
        mi = int(tp[1]) if len(tp) > 1 else 0
        s = int(float(tp[2])) if len(tp) > 2 else 0
    except (ValueError, IndexError):
        return None
    off = 0
    if off_s:
        op = off_s.split(":")
        try:
            oh = int(op[0])
            om = int(op[1]) if len(op) > 1 else 0
        except (ValueError, IndexError):
            return None
        off = sign * (oh * 3600 + om * 60)
    return days_from_civil(y, mo, d) * 86400 + h * 3600 + mi * 60 + s - off


def extract_epoch(line):
    """1 行から epoch 秒を取り出す。優先: "epoch" 数値 → "timestamp" 値 → 先頭 ISO。"""
    i = line.find('"epoch"')
    if i >= 0:
        j = line.find(":", i)
        if j >= 0:
            k = j + 1
            n = len(line)
            while k < n and line[k] == " ":
                k += 1
            start = k
            while k < n and (line[k].isdigit() or line[k] in ".+-"):
                k += 1
            if k > start:
                try:
                    return float(line[start:k])
                except ValueError:
                    pass
    for key in ('"timestamp"', '"time"'):
        i = line.find(key)
        if i >= 0:
            q1 = line.find('"', i + len(key))
            if q1 >= 0:
                q2 = line.find('"', q1 + 1)
                if q2 > q1:
                    ep = parse_iso(line[q1 + 1:q2])
                    if ep is not None:
                        return ep
    s = line.lstrip()
    if s.startswith("20"):
        tok = s.split(" ", 1)[0]
        ep = parse_iso(tok)
        if ep is not None:
            return ep
    return None


def classify(low):
    """小文字化した行から中断理由を 1 件決める（該当しなければ None）。"""
    for kw, name in KEYWORDS:
        if kw in low:
            return name
    if "failed" not in low and "error" not in low and "中断" not in low:
        return None
    for kw in FALLBACK_KEYWORDS:
        if kw in low:
            return FALLBACK_REASON
    return None


def jst_str(epoch):
    y, m, d = civil_from_days(int(epoch) // 86400)
    sec = int(epoch) % 86400 + JST_OFFSET
    sec = sec % (86400 * 365 * 4)  # 表示用（年越えは簡易）
    y2 = y + (1 if sec >= 86400 * 365 else 0)
    sec = sec % 86400
    hh, mm, ss = sec // 3600, (sec % 3600) // 60, sec % 60
    return "%04d-%02d-%02d %02d:%02d:%02d" % (y2, m, d, hh, mm, ss)


def find_logs(root):
    """対象ログ候補を列挙（jsonl / log / failure_log.txt）。"""
    cands = [
        os.path.join(root, "failure_log.txt"),
        os.path.join(root, "self", "logs", "self_repair_log.jsonl"),
        os.path.join(root, "self", "logs", "verification_failures.jsonl"),
        os.path.join(root, ".harness-scratch", "test_interrupt.jsonl"),
    ]
    seen, out = set(), []
    for c in cands:
        if os.path.isfile(c):
            rp = os.path.relpath(c, root)
            if rp not in seen:
                seen.add(rp)
                out.append(rp)
    return out


def main():
    root = os.getcwd()
    now = time.time()
    cutoff = now - 6 * 3600
    total = 0
    counts = {}
    detail = []
    for rel in find_logs(root):
        path = os.path.join(root, rel)
        try:
            fh = open(path, "r", encoding="utf-8", errors="replace")
        except OSError:
            continue
        with fh:
            for line in fh:
                line = line.strip()
                if not line:
                    continue
                ep = extract_epoch(line)
                if ep is None or ep < cutoff:
                    continue
                low = line.lower()
                reason = classify(low)
                if reason is None:
                    continue
                total += 1
                counts[reason] = counts.get(reason, 0) + 1
                detail.append((ep, rel, reason))

    lines = []
    lines.append("# 中断理由サマリー（直近6時間 / 中断 6h）")
    lines.append("")
    lines.append("生成時刻: %s JST" % jst_str(now))
    lines.append("対象期間: %s 〜 %s JST" % (jst_str(cutoff), jst_str(now)))
    lines.append("")
    lines.append("中断件数: %d 件（理由 %d 種類）" % (total, len(counts)))
    lines.append("")
    if counts:
        lines.append("理由別件数:")
        for reason, n in sorted(counts.items(), key=lambda kv: -kv[1]):
            lines.append("  - %s: %d 件" % (reason, n))
        lines.append("")
        lines.append("時系列（新しい順）:")
        for ep, rel, reason in sorted(detail, key=lambda t: -t[0]):
            lines.append("  - %s %s（%s）" % (jst_str(ep)[5:16], rel, reason))
    else:
        lines.append("期間内の中断記録はありません。")
    lines.append("")
    if counts:
        top = sorted(counts.items(), key=lambda kv: -kv[1])[0][0]
        lines.append("改善の推奨:")
        lines.append("  → 最多理由「%s」（%d 件）の再発防止策を先に検討する。" % (top, counts[top]))
    lines.append("")
    text = "\n".join(lines)
    with open(os.path.join(root, "summary_6h.txt"), "w", encoding="utf-8") as fh:
        fh.write(text + "\n")
    print(text)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
