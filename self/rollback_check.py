#!/usr/bin/env python3
# rollback_check: patch 適用失敗時の中途半端状態(競合マーカー・残留ファイル・Git状態・構文)を検査する
"""修正案の適用(apply)失敗後に、ワークツリーが中途半端な状態になっていないかを
Git 状態・ファイル内容の両面から素早く検査する検証ユーティリティ。

使い方:
  python3 self/rollback_check.py              # 検査してレポート (常に exit 0)
  python3 self/rollback_check.py --strict     # 不整合があれば exit 1
  python3 self/rollback_check.py --self-test  # 自己検査 (SELFTEST_OK / SELFTEST_FAIL)
  python3 self/rollback_check.py --json       # JSON 出力
  python3 self/rollback_check.py --paths DIR  # 検査対象を限定
"""
import argparse
import ast
import fnmatch
import json
import os
import subprocess
import sys
import tempfile

SKIP_DIRS = {".git", "__pycache__", ".harness-scratch", "node_modules", ".gradle", "build"}
RESIDUE_PATTERNS = ("*.orig", "*.rej", "*.bak", "*~")
MAX_SIZE = 1_000_000  # 1MB を超えるファイルはスキップ
UNMERGED_CODES = {"UU", "AA", "DD", "AU", "UA", "DU", "UD"}
CONFLICT_START = ("<<<<<<<", ">>>>>>>")


def issue(level, path, message, line=None):
    return {"level": level, "path": path, "line": line, "message": message}


def is_binary(path):
    try:
        with open(path, "rb") as f:
            chunk = f.read(8192)
        if b"\x00" in chunk:
            return True
        chunk.decode("utf-8")
        return False
    except (OSError, UnicodeDecodeError):
        return True


def find_residue(root, issues):
    """patch/apply の失敗残留 (*.orig, *.rej, *.bak, *~) を検出する。"""
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        for name in filenames:
            if any(fnmatch.fnmatch(name, pat) for pat in RESIDUE_PATTERNS):
                issues.append(issue("ERROR", os.path.join(dirpath, name),
                                    "patch residue file left behind"))


def scan_conflict_markers(path, issues):
    """競合マーカー (<<<<<<< / ======= / >>>>>>>) を行単位で検出する。"""
    try:
        with open(path, "r", encoding="utf-8", errors="replace") as f:
            lines = f.readlines()
    except OSError:
        return
    in_block = False
    for i, line in enumerate(lines, 1):
        s = line.strip()
        if s.startswith(("<<<<<<<", ">>>>>>>")):
            issues.append(issue("ERROR", path, "conflict marker: %s" % s[:20], i))
            in_block = True
        elif in_block and s == "=======":
            issues.append(issue("ERROR", path, "conflict separator =======", i))
        elif s.startswith(">>>>>>>"):
            in_block = False


def scan_python_syntax(path, issues):
    """.py の構文エラー (部分的編集の兆候) を検出する。"""
    try:
        with open(path, "rb") as f:
            src = f.read()
        src.decode("utf-8")
    except UnicodeDecodeError:
        issues.append(issue("WARN", path, "not valid utf-8 (skipped syntax check)"))
        return
    except OSError:
        return
    try:
        ast.parse(src, filename=path)
    except SyntaxError as e:
        issues.append(issue("ERROR", path,
                            "syntax error: %s (line %s)" % (e.msg, e.lineno), e.lineno))
    except (ValueError, RecursionError):
        issues.append(issue("WARN", path, "cannot parse (too large or recursive)"))


def scan_files(root, issues, counters):
    """テキストファイルの競合マーカーと .py の構文を検査する。"""
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        for name in filenames:
            path = os.path.join(dirpath, name)
            try:
                size = os.path.getsize(path)
            except OSError:
                counters["skipped"] += 1
                continue
            if size > MAX_SIZE:
                counters["skipped"] += 1
                continue
            if is_binary(path):
                counters["skipped"] += 1
                continue
            counters["scanned"] += 1
            scan_conflict_markers(path, issues)
            if name.endswith(".py"):
                scan_python_syntax(path, issues)


def run_git(args, cwd):
    try:
        p = subprocess.run(["git"] + args, cwd=cwd, capture_output=True,
                           text=True, timeout=30)
        return p.returncode, p.stdout, p.stderr
    except (OSError, subprocess.TimeoutExpired):
        return None, "", ""


def find_repo_root(start):
    code, out, _ = run_git(["rev-parse", "--show-toplevel"], start)
    if code == 0 and out.strip():
        return out.strip()
    return None


def git_checks(root, issues):
    """Git 状態 (unmerged, merge/rebase 途中, diff --check) を検査する。"""
    repo = find_repo_root(root)
    if repo is None:
        return
    # unmerged entries
    code, out, _ = run_git(["status", "--porcelain"], repo)
    if code == 0:
        for line in out.splitlines():
            if len(line) >= 2 and line[:2] in UNMERGED_CODES:
                issues.append(issue("ERROR", os.path.join(repo, line[3:].strip()),
                                    "unmerged git state: %s" % line[:2]))
    # git directory (worktree 等でも対応できるよう rev-parse で確定)
    gitdir = os.path.join(repo, ".git")
    code, out, _ = run_git(["rev-parse", "--git-dir"], repo)
    if code == 0 and out.strip():
        gitdir = out.strip()
        if not os.path.isabs(gitdir):
            gitdir = os.path.join(repo, gitdir)
    # merge / rebase in progress
    for marker in ("MERGE_HEAD", "rebase-merge", "rebase-apply"):
        if os.path.exists(os.path.join(gitdir, marker)):
            issues.append(issue("ERROR", gitdir,
                                "git %s in progress (unfinished merge/rebase?)" % marker))
    # whitespace / conflict marker errors in the diff
    code, out, _ = run_git(["diff", "--check"], repo)
    if code == 0 and out.strip():
        for line in out.splitlines()[:50]:
            issues.append(issue("WARN", repo, "git diff --check: %s" % line.strip()))


def check_empty_modified(root, issues):
    """未コミットの変更対象が 0 バイトなら警告 (適用失敗で空になった疑い)。"""
    repo = find_repo_root(root)
    if repo is None:
        return
    code, out, _ = run_git(["status", "--porcelain"], repo)
    if code != 0:
        return
    for line in out.splitlines():
        if len(line) < 4:
            continue
        status, path = line[:2], line[3:].strip().strip('"')
        if "M" not in status and "?" not in status:
            continue
        full = os.path.join(repo, path)
        if os.path.isfile(full) and os.path.getsize(full) == 0:
            issues.append(issue("WARN", full, "modified file is empty (possible failed apply)"))


def scan(paths, do_git=True):
    """検査本体。Issue のリストとカウンタを返す。"""
    issues = []
    counters = {"scanned": 0, "skipped": 0}
    for root in paths:
        root = os.path.abspath(root)
        if not os.path.isdir(root):
            if os.path.isfile(root):
                name = os.path.basename(root)
                if any(fnmatch.fnmatch(name, pat) for pat in RESIDUE_PATTERNS):
                    issues.append(issue("ERROR", root, "patch residue file left behind"))
                elif not is_binary(root):
                    counters["scanned"] += 1
                    scan_conflict_markers(root, issues)
                    if name.endswith(".py"):
                        scan_python_syntax(root, issues)
            continue
        find_residue(root, issues)
        scan_files(root, issues, counters)
        if do_git:
            git_checks(root, issues)
            check_empty_modified(root, issues)
    # 重複除去 (複数 paths で同じリポジトリを指す場合)
    seen = set()
    uniq = []
    for it in issues:
        key = (it["level"], it["path"], it["line"], it["message"])
        if key not in seen:
            seen.add(key)
            uniq.append(it)
    return uniq, counters


def print_report(issues, counters):
    for it in issues:
        loc = it["path"]
        if it["line"]:
            loc += ":%d" % it["line"]
        print("[%s] %s: %s" % (it["level"], loc, it["message"]))
    print("SUMMARY errors=%d warnings=%d scanned=%d files" % (
        sum(1 for i in issues if i["level"] == "ERROR"),
        sum(1 for i in issues if i["level"] == "WARN"),
        counters["scanned"]))


def self_test():
    """既知の不整合を仕込んだ一時ディレクトリで検出能力を検証する。"""
    with tempfile.TemporaryDirectory(prefix="rollback_check_") as td:
        with open(os.path.join(td, "bad_conflict.py"), "w", encoding="utf-8") as f:
            f.write("def a():\n<<<<<<< HEAD\n    return 1\n=======\n    return 2\n>>>>>>> patch\n")
        with open(os.path.join(td, "x.py.rej"), "w", encoding="utf-8") as f:
            f.write("rej content\n")
        with open(os.path.join(td, "y.py.orig"), "w", encoding="utf-8") as f:
            f.write("orig content\n")
        with open(os.path.join(td, "broken.py"), "w", encoding="utf-8") as f:
            f.write("def f(:\n    pass\n")
        with open(os.path.join(td, "ok.py"), "w", encoding="utf-8") as f:
            f.write("def ok():\n    return True\n")
        issues, counters = scan([td], do_git=False)
        texts = [i["message"] for i in issues]
        paths = [i["path"] for i in issues]
        checks = [
            any("conflict marker" in m for m in texts),
            any(p.endswith("x.py.rej") for p in paths),
            any(p.endswith("y.py.orig") for p in paths),
            any("syntax error" in m for m in texts),
            not any(i["path"].endswith("ok.py") for i in issues),
        ]
        if all(checks):
            print("SELFTEST_OK detected=%d scanned=%d" % (len(issues), counters["scanned"]))
            return 0
        print("SELFTEST_FAIL checks=%s" % checks)
        return 1


def main(argv=None):
    ap = argparse.ArgumentParser(description="patch 適用失敗時の中途半端状態を検査する")
    ap.add_argument("--paths", nargs="*", default=None, help="検査対象 (省略時: self/ の親)")
    ap.add_argument("--strict", action="store_true", help="不整合 (ERROR) があれば exit 1")
    ap.add_argument("--self-test", action="store_true", help="自己検査モード")
    ap.add_argument("--json", action="store_true", help="JSON 出力")
    args = ap.parse_args(argv)

    if args.self_test:
        return self_test()

    if args.paths:
        paths = args.paths
    else:
        here = os.path.dirname(os.path.abspath(__file__))
        paths = [os.path.dirname(here)]  # self/ の親 = ワークスペースルート

    issues, counters = scan(paths)
    if args.json:
        print(json.dumps({"issues": issues, "counters": counters},
                         ensure_ascii=False, indent=1))
    else:
        print_report(issues, counters)
    if args.strict and any(i["level"] == "ERROR" for i in issues):
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
