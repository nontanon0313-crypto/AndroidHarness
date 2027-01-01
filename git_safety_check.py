# Git状態の安全確認ユーティリティ — リポジトリがクリーンなら0/True、変更があれば1/Falseを返す
"""修正作業前にリポジトリの安全を確保するためのチェックモジュール。

判定規則:
- 追跡ファイル（コミット済みのファイル）に未コミットの変更（ステージ済み・
  未ステージの両方）があれば「変更あり」→ False / 終了コード 1。
- 追跡ファイルの変更がなければ「クリーン」→ True / 終了コード 0。
  （.harness-scratch などの未追跡の作業生成物は既存コードを変更しないため
  変更ありとは判定しない: git status --untracked-files=no 相当）
- git リポジトリ外（.git なし）は変更管理の対象外としてクリーン扱い → True。
- git コマンドが実行不能な場合は安全を確認できないため False（unsafe）。
"""

from __future__ import annotations

import subprocess
import sys

GIT_SAFE_OPTS = ["-c", "safe.directory=*"]


def _run_git_status(path: str | None) -> subprocess.CompletedProcess | None:
    """指定パスで git status --porcelain を実行する。git 不在時は None。"""
    cmd = ["git", *GIT_SAFE_OPTS, "status", "--porcelain", "--untracked-files=no"]
    try:
        return subprocess.run(
            cmd,
            cwd=path,
            capture_output=True,
            text=True,
            check=False,
        )
    except (FileNotFoundError, OSError):
        return None


def is_repo_clean(path: str | None = None) -> bool:
    """リポジトリがクリーン（追跡ファイルに未コミット変更なし）なら True。

    変更があれば False。リポジトリ外なら True（変更管理対象外）。
    git が実行不能なら False（安全を確認できない）。
    """
    result = _run_git_status(path)
    if result is None:
        # git コマンド自体が無い環境: 安全確認不能 → 安全側の False
        return False
    if result.returncode == 128:
        # リポジトリ外（.git なし）: 変更管理対象外としてクリーン扱い。
        return True
    if result.returncode != 0:
        # その他の git エラー: 安全を確認できない → False
        return False
    return result.stdout.strip() == ""


def repo_dirty_files(path: str | None = None) -> list[str]:
    """未コミット変更がある追跡ファイルの行（porcelain 形式）を返す。"""
    result = _run_git_status(path)
    if result is None or result.returncode != 0:
        return []
    return [line for line in result.stdout.splitlines() if line.strip()]


def git_safety_exit_code(path: str | None = None) -> int:
    """リポジトリがクリーンなら 0、変更があれば 1 を返す。"""
    return 0 if is_repo_clean(path) else 1


def main(argv: list[str] | None = None) -> int:
    """CLI: 引数1つ目にリポジトリパス（省略時カレントディレクトリ）。"""
    argv = sys.argv[1:] if argv is None else argv
    path = argv[0] if argv else None
    code = git_safety_exit_code(path)
    if code == 0:
        print("CLEAN: リポジトリは修正作業開始前に安全です（未コミット変更なし）")
    else:
        dirty = repo_dirty_files(path)
        print("DIRTY: 未コミット変更があります。修正作業前にコミットしてください。")
        for line in dirty[:20]:
            print("  " + line)
    return code


if __name__ == "__main__":
    sys.exit(main())
