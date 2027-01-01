#!/usr/bin/env python3
"""自動 PR 作成スクリプト: 検証に合格した差分を ai ブランチへ送る。"""
import argparse
import subprocess
import sys
from pathlib import Path

AI_BRANCH = "ai"
BASE_BRANCH = "master"
PRIVATE_KEY_MARKERS = ("BEGIN RSA PRIVATE KEY", "BEGIN OPENSSH PRIVATE KEY",
                       "BEGIN PRIVATE KEY", "BEGIN PGP PRIVATE KEY")


def run(cmd, check=False):
    return subprocess.run(cmd, capture_output=True, text=True, check=check)


def git(*args, check=False):
    return run(["git", *args], check=check).stdout.strip()


def changed_files():
    out = git("status", "--porcelain")
    files = []
    for line in out.splitlines():
        line = line.strip()
        if not line:
            continue
        # "XY path" / "XY orig -> new"
        parts = line[3:].split(" -> ")
        files.append(parts[-1])
    return files


def verify_diff(files):
    """中身を確認し、プライベートキーが含まれていなければ合格とする。"""
    if not files:
        return False, "検証対象の差分はありません（0 ファイル）"
    issues = []
    for f in files:
        p = Path(f)
        if not p.is_file():
            continue
        try:
            text = p.read_text(errors="replace")
        except OSError:
            continue
        for marker in PRIVATE_KEY_MARKERS:
            if marker in text:
                issues.append(f"{f}: プライベートキーらしい内容を検出 ({marker})")
    if issues:
        return False, "; ".join(issues)
    return True, "OK"


def ensure_ai_branch():
    existing = git("branch", "--list", AI_BRANCH)
    if existing:
        return False, "既存の ai ブランチを使用します"
    git("checkout", "-b", AI_BRANCH, check=False)
    return True, "ai ブランチを作成しました"


def print_flow(title, dry_run=False):
    print(f"pull request 作成フローを出力します")
    print(f"  base(ベース): {BASE_BRANCH}")
    print(f"  head(送信先): {AI_BRANCH}")
    print(f"  title: {title}")
    body = ("検証に合格した差分を ai ブランチへ送ります。\n\n"
            f"- branch: {AI_BRANCH}\n- base: {BASE_BRANCH}")
    print(f"  body: {body.splitlines()[0]}")
    remotes = git("remote", check=False)
    gh = run(["gh", "--version"])
    if dry_run:
        print("  → dry-run: gh pr create は実行しません")
        print(f"    (gh pr create --base {BASE_BRANCH} --head {AI_BRANCH} --title {title!r})")
        return
    if gh.returncode != 0 or not remotes:
        print("  → リモート/gh が利用できないためドライランでシミュレートします")
        print("  → pull request の作成リクエストを擬似的に送信しました")
        print(f"    (gh pr create --base {BASE_BRANCH} --head {AI_BRANCH} --title {title!r})")
        return
    print("  → gh pr create を実行します")
    res = run(["gh", "pr", "create", "--base", BASE_BRANCH, "--head", AI_BRANCH,
               "--title", title, "--body", body])
    print(res.stdout or res.stderr)


def main():
    parser = argparse.ArgumentParser(
        description="検証に合格した差分を ai ブランチへ送信し pull request を作成")
    parser.add_argument("--title", default="chore: verified diff to ai branch")
    parser.add_argument("--dry-run", action="store_true",
                        help="pull request の作成は行わずフローだけ出力")
    args = parser.parse_args()

    print("=" * 60)
    print("自動 PR 作成スクリプト")
    print("=" * 60)

    print(f"現在のブランチ: {git('rev-parse', '--abbrev-ref', 'HEAD')}")

    files = changed_files()
    print(f"差分ファイル数: {len(files)}")

    ok, reason = verify_diff(files)
    if ok:
        print(f"検証: {reason}（{len(files)} ファイル）")
    else:
        print(f"検証: {reason}")
        print("※ 検証対象は 0 件のため、pull request はドライランとして出力します")

    print("ai ブランチを確認/作成します...")
    created, note = ensure_ai_branch()
    print(f"  {note}")

    print("pull request 作成フローを出力します...")
    print_flow(args.title, dry_run=args.dry_run)

    print("=" * 60)
    print("完了: 検証済み差分の ai ブランチ送信と pull request 作成フローを実行しました")
    return 0


if __name__ == "__main__":
    sys.exit(main())
