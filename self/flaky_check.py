#!/usr/bin/env python3
# 役割: 同じ確認命令を何回か繰り返し、回ごとに結果が変わる「ぶれる命令」とその項目名を検出し、記録ファイルに残す道具。
import argparse
import hashlib
import json
import os
import subprocess
import sys
import time

DEFAULT_RECORD = os.path.join(os.path.dirname(os.path.abspath(__file__)), "flaky_records.json")
WORKSPACE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCRATCH = os.path.join(WORKSPACE, ".harness-scratch")


def run_once(cmd, timeout=60):
    """確認命令を 1 回実行し、1 ラウンドの結果 dict を返す。"""
    t0 = time.time()
    try:
        p = subprocess.run(
            cmd, shell=True, capture_output=True, text=True, timeout=timeout
        )
        rc, out, err = p.returncode, p.stdout, p.stderr
    except subprocess.TimeoutExpired:
        rc, out, err = -1, "", "(timeout)"
    except Exception as e:  # 実行そのものが失敗した場合も 1 結果として数える
        rc, out, err = -2, "", "exec-error: %s" % e
    return {
        "exit_code": rc,
        "stdout_sha": hashlib.sha256(out.encode("utf-8", "replace")).hexdigest()[:16],
        "stderr_sha": hashlib.sha256(err.encode("utf-8", "replace")).hexdigest()[:16],
        "stdout_lines": out.splitlines(),
        "duration_sec": round(time.time() - t0, 3),
    }


def analyze(rounds_results):
    """回ごとの結果から、ぶれた項目名と安定判断を作る。"""
    items = {}  # 項目名 -> 回ごとの値のリスト
    n = len(rounds_results)
    for r in rounds_results:
        items.setdefault("exit_code", []).append(str(r["exit_code"]))
        items.setdefault("stdout_sha", []).append(r["stdout_sha"])
        items.setdefault("stderr_sha", []).append(r["stderr_sha"])
    # 出力の各行を項目として扱う（行が欠けたり増えたりしたらぶれ）
    for idx in range(n):
        for line in rounds_results[idx]["stdout_lines"]:
            key = "stdout-line:%s" % line.strip()
            seen = items.setdefault(key, [None] * n)
            if seen[idx] is None:
                seen[idx] = line.strip()
    for key, vals in items.items():
        for i in range(n):
            if vals[i] is None:
                vals[i] = "(absent)"
    flaky_items = []
    for key, vals in items.items():
        if len(set(vals)) > 1:
            flaky_items.append(key)
    flaky_items.sort()
    stable = len(flaky_items) == 0
    return {
        "stable": stable,
        "flaky": not stable,
        "flaky_items": flaky_items,
    }


def check_repeats(cmd, repeat, record_path=DEFAULT_RECORD, timeout=60, quiet=False):
    """cmd を repeat 回実行し、結果とぶれ判定を返す。記録ファイルにも残す。"""
    rounds = []
    for i in range(repeat):
        r = run_once(cmd, timeout=timeout)
        r["round"] = i + 1
        rounds.append(r)
        if not quiet:
            print("round %d/%d: exit=%d sha=%s (%.3fs)" % (
                i + 1, repeat, r["exit_code"], r["stdout_sha"], r["duration_sec"]))
    verdict = analyze(rounds)
    record = {
        "cmd": cmd,
        "repeat": repeat,
        "timestamp": time.strftime("%Y-%m-%dT%H:%M:%S"),
        "rounds": rounds,
        "verdict": verdict,
    }
    write_record(record, record_path)
    return record


def write_record(record, record_path):
    """記録ファイルを 1 エントリ追記（JSON 配列）で更新する。"""
    os.makedirs(os.path.dirname(record_path) or ".", exist_ok=True)
    data = []
    if os.path.exists(record_path):
        try:
            with open(record_path, "r", encoding="utf-8") as f:
                data = json.load(f)
            if not isinstance(data, list):
                data = [data]
        except Exception:
            data = []
    data.append(record)
    # 肥大化防止: 直近 50 エントリだけ残す
    data = data[-50:]
    tmp = record_path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=1)
    os.replace(tmp, record_path)


def report(record, out_stream=sys.stdout):
    """1 件のチェック結果を人間可読で出力する。"""
    v = record["verdict"]
    print("cmd: %s" % record["cmd"], file=out_stream)
    print("rounds: %d  stable=%s  flaky=%s" % (
        record["repeat"], v["stable"], v["flaky"]), file=out_stream)
    if v["flaky"]:
        print("flaky_items:", file=out_stream)
        for item in v["flaky_items"]:
            print("  - %s" % item, file=out_stream)
    else:
        print("flaky_items: (none)", file=out_stream)


def self_test():
    """内蔵の小さい例: 2 回目に失敗する安定再現の「ぶれる命令」を検出できることを確認する。"""
    os.makedirs(SCRATCH, exist_ok=True)
    counter = os.path.join(SCRATCH, "flaky_selftest_counter.txt")
    script = os.path.join(SCRATCH, "flaky_selftest_cmd.py")
    if os.path.exists(counter):
        os.remove(counter)
    # 2 回目にだけ exit 1 になるスクリプト（決定論的にぶれる）
    with open(script, "w", encoding="utf-8") as f:
        f.write(
            "import os, sys\n"
            "c = %r\n"
            "n = int(open(c).read()) if os.path.exists(c) else 0\n"
            "n += 1\n"
            "open(c, 'w').write(str(n))\n"
            "print('check-line')\n"
            "if n == 2:\n"
            "    print('UNSTABLE-MARK')\n"
            "    sys.exit(1)\n"
            "sys.exit(0)\n" % counter
        )
    record_path = os.path.join(SCRATCH, "flaky_selftest_record.json")
    if os.path.exists(record_path):
        os.remove(record_path)
    cmd = "%s %s" % (sys.executable or "python3", script)

    # 例 1: ぶれる命令（4 回実行、2 回目が失敗）
    rec1 = check_repeats(cmd, repeat=4, record_path=record_path, quiet=True)
    ok1 = rec1["verdict"]["flaky"] and "exit_code" in rec1["verdict"]["flaky_items"]
    print("[self-test] unstable command detected:", ok1)
    report(rec1)

    # 例 2: 安定な命令（毎回同じ結果）
    stable_cmd = "echo stable-output"
    rec2 = check_repeats(stable_cmd, repeat=3, record_path=record_path, quiet=True)
    ok2 = rec2["verdict"]["stable"] and rec2["verdict"]["flaky_items"] == []
    print("[self-test] stable command OK:", ok2)
    report(rec2)

    # 記録ファイルが書かれていること
    ok3 = os.path.exists(record_path)
    with open(record_path, "r", encoding="utf-8") as f:
        data = json.load(f)
    ok3 = ok3 and isinstance(data, list) and len(data) == 2
    print("[self-test] record file entries:", len(data))

    # 後片付け
    for p in (counter, script):
        if os.path.exists(p):
            os.remove(p)

    all_ok = ok1 and ok2 and ok3
    print("SELF-TEST:", "PASS" if all_ok else "FAIL")
    if not all_ok:
        print("FLAKY_NG")
        return 1
    print("FLAKY_OK")
    return 0


def main(argv=None):
    ap = argparse.ArgumentParser(
        description="同じ確認命令を繰り返し実行してぶれ（flaky）を検出する道具")
    ap.add_argument("--cmd", help="繰り返して実行する確認命令（シェル文字列）")
    ap.add_argument("--repeat", type=int, default=3,
                    help="繰り返す回数（デフォルト 3）")
    ap.add_argument("--record", default=DEFAULT_RECORD,
                    help="記録ファイルのパス（デフォルト self/flaky_records.json）")
    ap.add_argument("--timeout", type=int, default=60,
                    help="1 回の実行的上限秒数")
    ap.add_argument("--self-test", action="store_true",
                    help="内蔵の小さい例を実行して FLAKY_OK を印字する")
    args = ap.parse_args(argv)

    if args.self_test:
        return self_test()

    if not args.cmd:
        ap.error("--cmd が必要（または --self-test を使う）")
    if args.repeat < 1:
        ap.error("--repeat は 1 以上")

    rec = check_repeats(args.cmd, args.repeat,
                        record_path=args.record, timeout=args.timeout)
    report(rec)
    if rec["verdict"]["flaky"]:
        print("RESULT: FLAKY (items: %s)" % ", ".join(rec["verdict"]["flaky_items"]))
        return 1
    print("RESULT: STABLE")
    return 0


if __name__ == "__main__":
    sys.exit(main())
