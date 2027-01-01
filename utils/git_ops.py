# Feature ブランチ管理用 Git 操作ユーティリティ（feature/self-patch-<date> の作成・切り替え・確認）
from __future__ import annotations

import datetime
import re
import subprocess
from typing import Optional, Tuple

# 許容する feature ブランチ名の形式（self-patch-YYYY-MM-DD または -<suffix> 付き）
BRANCH_PATTERN = re.compile(r"^feature/self-patch-\d{4}-\d{2}-\d{2}(-[A-Za-z0-9._-]+)?$")


class GitOpsError(RuntimeError):
    """Git 操作の失敗を表す例外。"""


def run_git(*args: str, cwd: Optional[str] = None, check: bool = True) -> str:
    """git コマンドを実行し、stdout を返す。失敗時は GitOpsError。"""
    try:
        proc = subprocess.run(
            ["git", *args],
            cwd=cwd,
            capture_output=True,
            text=True,
            timeout=30,
        )
    except FileNotFoundError as exc:
        raise GitOpsError(f"git 実行コマンドが見つからない: {exc}") from exc
    except subprocess.TimeoutExpired as exc:
        raise GitOpsError(f"git コマンドがタイムアウト: git {' '.join(args)}") from exc

    if check and proc.returncode != 0:
        raise GitOpsError(
            f"git {' '.join(args)} が失敗 (exit {proc.returncode}): "
            f"{proc.stderr.strip() or proc.stdout.strip()}"
        )
    return proc.stdout.strip()


def current_branch(cwd: Optional[str] = None) -> str:
    """現在のブランチ名を返す。 detached HEAD の場合は 'HEAD'。"""
    name = run_git("rev-parse", "--abbrev-ref", "HEAD", cwd=cwd)
    return name if name else "HEAD"


def is_clean(cwd: Optional[str] = None) -> bool:
    """作業ディレクトリに未コミットの変更がないかを返す。"""
    status = run_git("status", "--porcelain", cwd=cwd)
    return status == ""


def assert_clean(cwd: Optional[str] = None) -> None:
    """未コミットの変更があれば GitOpsError。"""
    if not is_clean(cwd):
        dirty = run_git("status", "--porcelain", cwd=cwd)
        raise GitOpsError(f"作業ツリーがクリーンではない:\n{dirty}")


def branch_exists(name: str, cwd: Optional[str] = None) -> bool:
    """指定ブランチがローカルに存在するかを返す。"""
    proc = subprocess.run(
        ["git", "rev-parse", "--verify", f"refs/heads/{name}"],
        cwd=cwd,
        capture_output=True,
        text=True,
    )
    return proc.returncode == 0


def validate_branch_name(name: str) -> str:
    """feature/self-patch-<date> 形式を検証し、問題なければそのまま返す。"""
    if not BRANCH_PATTERN.match(name):
        raise GitOpsError(
            f"不正なブランチ名: {name!r} "
            "(期待形式: feature/self-patch-YYYY-MM-DD[-suffix])"
        )
    return name


def make_feature_branch_name(date: Optional[datetime.date] = None,
                             suffix: Optional[str] = None) -> str:
    """feature/self-patch-<date> 形式の新しいブランチ名を生成する。"""
    d = date or datetime.date.today()
    name = f"feature/self-patch-{d.isoformat()}"
    if suffix:
        name = f"{name}-{suffix}"
    return validate_branch_name(name)


def checkout_branch(name: str, create: bool = True, require_clean: bool = True,
                    cwd: Optional[str] = None) -> str:
    """指定ブランチへ切り替える。存在しなければ作成する。

    - validate_branch_name で形式検証する
    - require_clean が True のとき、未コミットの変更があれば切り替えを拒否する
    """
    validate_branch_name(name)
    if require_clean:
        assert_clean(cwd)

    if branch_exists(name, cwd=cwd):
        run_git("checkout", name, cwd=cwd)
    elif create:
        run_git("checkout", "-b", name, cwd=cwd)
    else:
        raise GitOpsError(f"ブランチが存在しない: {name}")

    got = current_branch(cwd)
    if got != name:
        raise GitOpsError(f"切り替え確認に失敗: {name!r} ではなく {got!r} にいる")
    return got


def switch_or_create_feature_branch(date: Optional[datetime.date] = None,
                                    suffix: Optional[str] = None,
                                    require_clean: bool = True,
                                    cwd: Optional[str] = None) -> str:
    """今日の日付の feature/self-patch-<date> ブランチへ切り替える（無ければ作成）。"""
    name = make_feature_branch_name(date, suffix)
    return checkout_branch(name, create=True, require_clean=require_clean, cwd=cwd)


def ensure_feature_branch(date: Optional[datetime.date] = None,
                          require_clean: bool = True,
                          cwd: Optional[str] = None) -> Tuple[str, str]:
    """feature ブランチを保証して (ブランチ名, 現在のブランチ) を返す。"""
    name = make_feature_branch_name(date)
    now = checkout_branch(name, create=True, require_clean=require_clean, cwd=cwd)
    return name, now


if __name__ == "__main__":
    import sys

    if len(sys.argv) < 2:
        print(f"現在ブランチ: {current_branch()}")
    elif sys.argv[1] == "status":
        print(f"branch={current_branch()} clean={is_clean()}")
    elif sys.argv[1] == "feature":
        print(switch_or_create_feature_branch())
    else:
        print(checkout_branch(sys.argv[1]))
