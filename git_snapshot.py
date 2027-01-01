# git_snapshot.py - git rev-parse HEAD と git diff --stat の結果を snapshots/ のタイムスタンプ付きファイルへ保存する（修復の参照点）
"""Git スナップショット記録スクリプト。

自律的なコード修復の試行に先立って、現在の状態の参照点（リファレンスポイント）
として次を snapshots/ ディレクトリ内のタイムスタンプ付きファイルへ保存する:

- git rev-parse HEAD の結果（現在のコミットハッシュ）
- git diff --stat の結果（作業ツリーの差分統計）

使い方:
    python3 git_snapshot.py [--dir SNAPSHOTS_DIR] [--message TEXT]

    --dir       スナップショット保存ディレクトリ（既定: snapshots/）
    --message   スナップショットに付けるメモ（修復の試行内容など）

終了コード:
    0  成功
    1  失敗（git リポジトリではない、git コマンド失敗など）
"""

import argparse
import os
import subprocess
import sys
from datetime import datetime

# スクリプトと同じ階層（ワークスペース直下）を既定の保存先に使う。
DEFAULT_SNAPSHOT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "snapshots")

TIMESTAMP_FMT = "%Y%m%d-%H%M%S"


def run_git(args, cwd=None):
    """git コマンドを実行し (終了コード, 標準出力) を返す。"""
    proc = subprocess.run(
        ["git"] + args,
        cwd=cwd,
        capture_output=True,
        text=True,
    )
    return proc.returncode, proc.stdout.strip()


def collect_state(cwd=None):
    """git rev-parse HEAD と git diff --stat を収集する。

    失敗した場合は (None, 理由) を、成功した場合は (辞書, None) を返す。
    """
    # 現在のコミットハッシュ
    code, head = run_git(["rev-parse", "HEAD"], cwd=cwd)
    if code != 0 or not head:
        return None, "git rev-parse HEAD が失敗しました（git リポジトリではない可能性があります）"

    # 作業ツリーの差分統計（変更なしなら空出力になるが、これは正常）
    code, diff_stat = run_git(["diff", "--stat"], cwd=cwd)
    if code != 0:
        return None, "git diff --stat が失敗しました"

    return {"head": head, "diff_stat": diff_stat}, None


def build_snapshot_text(head, diff_stat, message=None):
    """スナップショットファイルの内容組み立てる。"""
    now = datetime.now().strftime("%Y-%m-%dT%H:%M:%S")
    lines = [
        "# git snapshot",
        "timestamp: {}".format(now),
        "head: {}".format(head),
    ]
    if message:
        lines.append("message: {}".format(message))
    lines.append("")
    lines.append("--- git diff --stat ---")
    lines.append(diff_stat if diff_stat else "(no unstaged changes)")
    lines.append("")
    return "\n".join(lines)


def unique_path(snapshot_dir):
    """同じ秒で複数実行しても上書きしないファイルパスを返す。"""
    stamp = datetime.now().strftime(TIMESTAMP_FMT)
    path = os.path.join(snapshot_dir, "snapshot_{}.txt".format(stamp))
    counter = 1
    while os.path.exists(path):
        path = os.path.join(snapshot_dir, "snapshot_{}_{:02d}.txt".format(stamp, counter))
        counter += 1
    return path


def take_snapshot(snapshot_dir=DEFAULT_SNAPSHOT_DIR, message=None, cwd=None):
    """スナップショットを保存し、保存したファイルパスを返す。失敗時は None。"""
    state, error = collect_state(cwd=cwd)
    if state is None:
        print("エラー: {}".format(error), file=sys.stderr)
        return None

    try:
        os.makedirs(snapshot_dir, exist_ok=True)
    except OSError as exc:
        print("エラー: {} を作成できません: {}".format(snapshot_dir, exc), file=sys.stderr)
        return None

    text = build_snapshot_text(state["head"], state["diff_stat"], message=message)
    path = unique_path(snapshot_dir)
    with open(path, "w", encoding="utf-8") as fh:
        fh.write(text)
    return path


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="git rev-parse HEAD と git diff --stat の結果を snapshots/ へ保存する"
    )
    parser.add_argument(
        "--dir",
        default=DEFAULT_SNAPSHOT_DIR,
        help="スナップショット保存ディレクトリ（既定: スクリプト直下の snapshots/）",
    )
    parser.add_argument(
        "--message",
        default=None,
        help="スナップショットに付けるメモ（修復の試行内容など）",
    )
    args = parser.parse_args(argv)

    path = take_snapshot(snapshot_dir=args.dir, message=args.message)
    if path is None:
        return 1

    print("スナップショットを保存しました: {}".format(path))
    return 0


if __name__ == "__main__":
    sys.exit(main())
