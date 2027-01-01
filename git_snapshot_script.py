# git_snapshot_script.py - 修正開始前のファイル状態を一時ディレクトリ（既定）または git stash で退避し、退避後の変更ファイルを正確に比較できるようにする
"""修正前状態の退避スクリプト（git_snapshot_script.py）。

目的:
    コード修正を始める直前のファイル状態を退避し、検証失敗時に
    「どのファイルがどの状態から変わったか」を正確に比較できるようにする。

退避方法:
    - copy（既定）: git 追跡ファイルを snapshots/ 配下のタイムスタンプ付き
      ディレクトリへコピーし、MANIFEST.txt（sha256/サイズ/更新時刻）を残す。
      ※ この実行環境では git stash が exit 128（Permission denied）で失敗
        するため、copy を既定にする。
    - stash: 非破壊の `git stash create` で退避コミットを作成する
      （SHA を STASH_COMMIT.txt に記録）。作業ツリーには一切触れない。
      ※ `git stash push` は exit 128 の途中で untracked ファイルを消す
        事故が確認されているため、このスクリプトでは使わない。
      失敗した場合は警告を出して copy にフォールバックする。

サブコマンド:
    save      現在の状態を退避する（既定。引数なしでも save として動作）
    list      退避済みスナップショットの一覧を表示する
    compare   スナップショットとの差分（追加/削除/変更）を表示する

終了コード:
    0  成功 / 1  失敗
"""

import argparse
import hashlib
import os
import shutil
import subprocess
import sys
from datetime import datetime

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
DEFAULT_SNAPSHOT_DIR = os.path.join(SCRIPT_DIR, "snapshots", "pre-fix")
TIMESTAMP_FMT = "%Y%m%d-%H%M%S"
SKIP_DIRS = {".git", "__pycache__", ".harness-scratch"}
MAX_FILE_BYTES = 5 * 1024 * 1024  # 5MB を超えるファイルはコピーをスキップ


def run_git(args, cwd=None):
    """git コマンドを実行し (終了コード, stdout, stderr) を返す。"""
    try:
        proc = subprocess.run(
            ["git"] + args, cwd=cwd, capture_output=True, text=True, timeout=60
        )
        return proc.returncode, proc.stdout, proc.stderr
    except (OSError, subprocess.TimeoutExpired) as exc:
        return 1, "", str(exc)


def is_git_repo(cwd):
    code, _, _ = run_git(["rev-parse", "--git-dir"], cwd=cwd)
    return code == 0


def sha256_of(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def file_list(cwd, include_untracked=False, only_modified=False):
    """退避対象のファイル相対パス一覧を返す。失敗時は None。"""
    if only_modified:
        code, out, _ = run_git(
            ["status", "--porcelain", "--untracked-files=all"], cwd=cwd
        )
        if code != 0:
            return None
        paths = []
        for line in out.splitlines():
            marker, _, path = line[:2], line[2:3], line[3:]
            path = path.strip('"')
            if " -> " in path:  # リネームは先頭側だけを対象にする
                path = path.split(" -> ")[0]
            if path and not path.startswith("-"):
                paths.append(path)
        return sorted(set(paths))

    code, out, _ = run_git(["ls-files"], cwd=cwd)
    if code != 0:
        return None
    paths = [p for p in out.splitlines() if p.strip()]
    if include_untracked:
        code, out_u, _ = run_git(
            ["ls-files", "--others", "--exclude-standard"], cwd=cwd
        )
        if code == 0:
            paths.extend(p for p in out_u.splitlines() if p.strip())
    # 巨大ディレクトリや一時ディレクトリはスキップ
    paths = [
        p for p in paths
        if not any(part in SKIP_DIRS for part in p.split(os.sep))
    ]
    return sorted(set(paths))


def copy_snapshot(cwd, dest, paths, message=None):
    """paths を dest へコピーし、MANIFEST.txt を書く。成功時に.manifest を返す。"""
    os.makedirs(dest, exist_ok=True)
    manifest_lines = [
        "# MANIFEST: 修正前状態のスナップショット",
        "timestamp: {}".format(datetime.now().isoformat(timespec="seconds")),
        "cwd: {}".format(cwd),
    ]
    if message:
        manifest_lines.append("message: {}".format(message))
    manifest_lines.append("")

    copied = skipped = 0
    for rel in paths:
        src = os.path.join(cwd, rel)
        if not os.path.isfile(src):
            continue
        size = os.path.getsize(src)
        if size > MAX_FILE_BYTES:
            manifest_lines.append("SKIP\t{}\tsize={} exceeds cap".format(rel, size))
            skipped += 1
            continue
        dst = os.path.join(dest, rel)
        os.makedirs(os.path.dirname(dst) or dest, exist_ok=True)
        try:
            shutil.copy2(src, dst)
        except OSError as exc:
            manifest_lines.append("SKIP\t{}\tcopy failed: {}".format(rel, exc))
            skipped += 1
            continue
        try:
            digest = sha256_of(src)
        except OSError as exc:
            digest = "ERROR:{}".format(exc)
        mtime = datetime.fromtimestamp(os.path.getmtime(src)).isoformat(
            timespec="seconds"
        )
        manifest_lines.append(
            "FILE\t{}\tsha256={}\tsize={}\tmtime={}".format(rel, digest, size, mtime)
        )
        copied += 1

    manifest_path = os.path.join(dest, "MANIFEST.txt")
    with open(manifest_path, "w", encoding="utf-8") as fh:
        fh.write("\n".join(manifest_lines) + "\n")
    print(
        "退避完了: {} ファイル ({} Skipped) -> {}".format(copied, skipped, dest)
    )
    return dest


def stash_snapshot(cwd, message, dest=None):
    """非破壊の git stash create で退避コミットを作成し、SHA を記録する。

    注意: `git stash push` は作業ツリーをリセットするため、この実行環境では
    exit 128（Permission denied）の途中で untracked ファイルが消える事故が
    確認されている。そのため push は使わず、作業ツリーに触れない
    `git stash create` のみを使う。
    """
    msg = message or "pre-fix snapshot {}".format(
        datetime.now().strftime(TIMESTAMP_FMT)
    )
    code, out, err = run_git(["stash", "create", msg], cwd=cwd)
    sha = out.strip()
    if code == 0 and not sha:
        print("警告: 退避対象の変更がありません（stash コミットなし）", file=sys.stderr)
        return False
    if code == 0 and sha:
        print("git stash create で退避コミットを作成: {} ({})".format(sha[:12], msg))
        if dest:
            note = os.path.join(dest, "STASH_COMMIT.txt")
            try:
                with open(note, "w", encoding="utf-8") as fh:
                    fh.write(sha + "\n")
            except OSError:
                pass
        return True
    detail = (err.strip() or out.strip())[:200]
    print("警告: git stash create が失敗 (exit {}) {} ({})".format(
        code, sha or "", detail), file=sys.stderr)
    return False


def unique_dest(base_dir):
    """既存と衝突しない退避先ディレクトリパスを返す。"""
    stamp = datetime.now().strftime(TIMESTAMP_FMT)
    dest = os.path.join(base_dir, "pre-fix_" + stamp)
    counter = 1
    while os.path.exists(dest):
        dest = os.path.join(base_dir, "pre-fix_{}_{:02d}".format(stamp, counter))
        counter += 1
    return dest


def cmd_save(args):
    cwd = os.path.abspath(args.cwd)
    if not is_git_repo(cwd):
        print("エラー: {} は git リポジトリではありません".format(cwd), file=sys.stderr)
        return 1

    base = os.path.abspath(args.dir) if args.dir else DEFAULT_SNAPSHOT_DIR
    try:
        os.makedirs(base, exist_ok=True)
    except OSError as exc:
        print("エラー: {} を作成できません: {}".format(base, exc), file=sys.stderr)
        return 1

    if args.mode == "stash":
        dest = unique_dest(base)
        os.makedirs(dest, exist_ok=True)
        if stash_snapshot(cwd, args.message, dest=dest):
            return 0
        print("copy モードにフォールバックします", file=sys.stderr)

    paths = file_list(
        cwd,
        include_untracked=args.include_untracked,
        only_modified=args.only_modified,
    )
    if paths is None:
        print("エラー: ファイル一覧の取得に失敗しました", file=sys.stderr)
        return 1
    if not paths:
        print("退避対象のファイルがありません", file=sys.stderr)
        return 1

    dest = unique_dest(base)
    copy_snapshot(cwd, dest, paths, message=args.message)
    return 0


def cmd_list(args):
    base = os.path.abspath(args.dir) if args.dir else DEFAULT_SNAPSHOT_DIR
    if not os.path.isdir(base):
        print("スナップショットディレクトリがありません: {}".format(base))
        return 0
    entries = sorted(
        name for name in os.listdir(base)
        if os.path.isdir(os.path.join(base, name))
    )
    if not entries:
        print("スナップショットはありません: {}".format(base))
        return 0
    for name in entries:
        d = os.path.join(base, name)
        manifest = os.path.join(d, "MANIFEST.txt")
        count = 0
        if os.path.isfile(manifest):
            with open(manifest, encoding="utf-8") as fh:
                count = sum(1 for line in fh if line.startswith("FILE\t"))
        print("{}\t{} files\t{}".format(name, count, d))
    return 0


def read_manifest(snapshot_dir):
    """MANIFEST.txt から {相対パス: sha256} を返す。ファイルがなければ {}。"""
    result = {}
    manifest = os.path.join(snapshot_dir, "MANIFEST.txt")
    if not os.path.isfile(manifest):
        return result
    with open(manifest, encoding="utf-8") as fh:
        for line in fh:
            if line.startswith("FILE\t"):
                parts = line.rstrip("\n").split("\t")
                if len(parts) >= 3:
                    rel = parts[1]
                    sha = parts[2].split("=", 1)[1] if "=" in parts[2] else ""
                    result[rel] = sha
    return result


def cmd_compare(args):
    base = os.path.abspath(args.dir) if args.dir else DEFAULT_SNAPSHOT_DIR
    cwd = os.path.abspath(args.cwd)
    snapshot_dir = args.snapshot
    if not snapshot_dir:
        if not os.path.isdir(base):
            print("エラー: スナップショットディレクトリがありません: {}".format(base),
                  file=sys.stderr)
            return 1
        entries = sorted(
            name for name in os.listdir(base)
            if os.path.isdir(os.path.join(base, name))
        )
        if not entries:
            print("エラー: スナップショットがありません: {}".format(base), file=sys.stderr)
            return 1
        snapshot_dir = os.path.join(base, entries[-1])  # 最新を使う
    if not os.path.isdir(snapshot_dir):
        print("エラー: スナップショットがありません: {}".format(snapshot_dir), file=sys.stderr)
        return 1

    old = read_manifest(snapshot_dir)
    changed, missing, unchanged = [], [], 0
    for rel, old_sha in sorted(old.items()):
        cur = os.path.join(cwd, rel)
        if not os.path.isfile(cur):
            missing.append(rel)
            continue
        try:
            new_sha = sha256_of(cur)
        except OSError:
            changed.append(rel + " (読取エラー)")
            continue
        if new_sha != old_sha:
            changed.append(rel)
        else:
            unchanged += 1
    print("比較対象: {} (unchanged={})".format(snapshot_dir, unchanged))
    print("--- 変更されたファイル (修正前 -> 現在) ---")
    for rel in changed:
        print("CHANGED\t{}".format(rel))
    for rel in missing:
        print("MISSING\t{}".format(rel))
    if not changed and not missing:
        print("(差分なし)")
    return 0


def build_parser():
    parser = argparse.ArgumentParser(
        prog="git_snapshot_script.py",
        description=(
            "修正前のファイル状態を一時ディレクトリ（copy, 既定）または "
            "git stash で退避し、退避後と比較する。"
        ),
    )
    sub = parser.add_subparsers(dest="command")

    p_save = sub.add_parser("save", help="現在の状態を退避する（既定）")
    p_save.add_argument("--cwd", default=".", help="対象リポジトリのパス（既定: カレント）")
    p_save.add_argument("--dir", default=None, help="退避先ベースディレクトリ")
    p_save.add_argument("--message", default=None, help="スナップショットに付けるメモ")
    p_save.add_argument("--mode", choices=["copy", "stash"], default="copy",
                        help="copy=ファイルコピー(既定), stash=git stash(失敗時 copy に falls back)")
    p_save.add_argument("--include-untracked", action="store_true",
                        help="git 追跡ファイル以外の untracked も退避する")
    p_save.add_argument("--only-modified", action="store_true",
                        help="追跡ファイル全件ではなく変更/未追跡のみ退避する")
    p_save.set_defaults(func=cmd_save)

    p_list = sub.add_parser("list", help="スナップショット一覧を表示する")
    p_list.add_argument("--dir", default=None, help="退避先ベースディレクトリ")
    p_list.set_defaults(func=cmd_list)

    p_cmp = sub.add_parser("compare", help="最新スナップショットとの差分を表示する")
    p_cmp.add_argument("--dir", default=None, help="退避先ベースディレクトリ")
    p_cmp.add_argument("--cwd", default=".", help="比較する現在のワークスペース")
    p_cmp.add_argument("--snapshot", default=None, help="比較するスナップショットディレクトリ")
    p_cmp.set_defaults(func=cmd_compare)
    return parser


def main(argv=None):
    parser = build_parser()
    args = parser.parse_args(argv)
    if args.command is None:
        # 引数なしなら save として扱う（--help は parser が処理して終了する）
        args = parser.parse_args((argv or sys.argv[1:]) + ["save"]) \
            if argv is not None else parser.parse_args(["save"])
    return args.func(args)


if __name__ == "__main__":
    sys.exit(main())
