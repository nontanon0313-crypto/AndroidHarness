#!/usr/bin/env python3
# pr_pipeline.py: git add/commit/push/gh pr create を順に実行し、--dry-run なら表示のみ行う。
"""PR作成パイプライン: 指定の git/gh コマンドを順に実行し、各結果を標準出力へ出す。

使い方:
  python3 pr_pipeline.py --message "fix: something" --branch ai/fix --base main
  python3 pr_pipeline.py --dry-run --message "fix: something"

--dry-run を付けると、実際には実行せず実行するコマンドを表示するだけ。
"""

import argparse
import shutil
import subprocess
import sys


def run(cmd, dry_run):
    """1つのコマンドを実行（dry_runなら表示のみ）し、結果を標準出力へ出す。

    戻り値: (成功したか, コマンド)
    """
    joined = " ".join(cmd)
    print(f"$ {joined}")
    if dry_run:
        print("[dry-run] 実行せず表示のみ")
        return True
    try:
        proc = subprocess.run(cmd, capture_output=True, text=True)
    except FileNotFoundError:
        print(f"[error] コマンドが見つからない: {cmd[0]}", file=sys.stderr)
        return False
    if proc.stdout.strip():
        print(proc.stdout.rstrip())
    if proc.stderr.strip():
        print(proc.stderr.rstrip(), file=sys.stderr)
    if proc.returncode != 0:
        print(f"[error] 終了コード {proc.returncode}", file=sys.stderr)
        return False
    return True


def check_tool(name):
    """コマンドが存在するか確認する。"""
    if shutil.which(name) is None:
        print(f"[error] `{name}` がシステムに見つかりません", file=sys.stderr)
        return False
    return True


def build_steps(args):
    """実行するコマンドのリストを作る。"""
    commit_msg = args.message or "auto: update from pr_pipeline"
    push_cmd = ["git", "push", "-u", "origin", args.branch]
    pr_cmd = [
        "gh", "pr", "create",
        "--head", args.branch,
        "--base", args.base,
        "--title", args.title or commit_msg.splitlines()[0],
        "--body", commit_msg,
    ]
    if args.draft:
        pr_cmd.append("--draft")
    return [
        ["git", "add", "."],
        ["git", "commit", "-m", commit_msg],
        push_cmd,
        pr_cmd,
    ]


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="git add/commit/push と gh pr create を順に実行する"
    )
    parser.add_argument("--message", "-m", help="コミットメッセージ（PR本文にも使う）")
    parser.add_argument("--title", help="PRタイトル（未指定ならコミットメッセージの1行目）")
    parser.add_argument("--branch", "-b", default="ai/ai-branch", help="push するブランチ")
    parser.add_argument("--base", default="main", help="PR のベースブランチ")
    parser.add_argument("--draft", action="store_true", help="PR をドラフトで作成")
    parser.add_argument(
        "--dry-run", action="store_true",
        help="実行せず、実行するコマンドを表示するだけ"
    )
    args = parser.parse_args(argv)

    mode = "DRY-RUN（表示のみ）" if args.dry_run else "実行"
    print(f"=== PRパイプライン開始 [{mode}] ===")

    steps = build_steps(args)

    # dry-run でも実行前にツール確認を行い、無い場合は明示的にエラー表示
    for tool in ("git", "gh"):
        if not check_tool(tool):
            print(f"=== PRパイプライン中断（`{tool}` が見つからない） ===", file=sys.stderr)
            return 1

    for cmd in steps:
        ok = run(cmd, args.dry_run)
        if not ok:
            print("=== PRパイプライン中断（失敗） ===", file=sys.stderr)
            return 1

    print("=== PRパイプライン完了 ===")
    return 0


if __name__ == "__main__":
    sys.exit(main())
