#!/usr/bin/env python3
# 役割: self/ 内の git 操作を安全に行うための wrapper（差分が空・エラー時も安定した戻り値を返す）。

"""git_tools.py - self/ の git 差分取得の安定化用 wrapper 群。

最近の失敗（git diff での検証失敗）を減らすため、git コマンドを直接呼ぶ代わりに
このモジュールの関数を使う。主な方針:

  - 例外を投げずに常に GitResult（成功可否・stdout・stderr・終了コード）を返す。
  - リポジトリ外・git 未インストール・タイムアウトもエラーとして吸収する。
  - 差分が空の場合も「空であること」を明示するフラグ付きで返す（例外にしない）。
  - pager（less 等）やエディタを起動しないよう、git には --no-pager と
    非対話環境変数（GIT_TERMINAL_PROMPT=0 等）を必ず渡す。

主な関数:
  run_git(args, cwd)            : 任意の git コマンドの安全な実行
  is_git_repo(path)             : git リポジトリかどうか（例外を返さない）
  get_diff(paths, cwd, staged)  : 差分の取得（空でも安定した結果を返す）
  diff_files(cwd, staged)       : 変更ファイル一覧
  diff_summary(cwd)             : 差分の統計（行数・ファイル数）
  has_changes(cwd)              : 変更があるかどうか（True/False）

CLI 例:
  python3 -m self.git_tools --diff          # 現在の未ステージ差分
  python3 -m self.git_tools --summary       # 差分の統計
"""

from __future__ import annotations

import os
import shutil
import subprocess
import sys
from dataclasses import dataclass, field

# git の実行に与える安全な環境変数（対話プロンプト・ pager を防ぐ）
SAFE_GIT_ENV = {
    "GIT_TERMINAL_PROMPT": "0",   # 認証プロンプトでハングしない
    "GIT_PAGER": "cat",           # pager を起動しない
    "GIT_EDITOR": "true",         # エディタを起動しない
    "GIT_OPTIONAL_LOCKS": "0",    # 読み取り系で index.lock を取らない
}

DEFAULT_TIMEOUT_SECONDS = 60


@dataclass
class GitResult:
    """git コマンド 1 回の結果。成功・失敗・空差分のいずれでもこの形だけ返す。"""

    ok: bool                      # 終了コード 0 かつ実行成功
    stdout: str = ""
    stderr: str = ""
    returncode: int = -1
    error: str = ""               # 例外の種類（timeout/not_found/no_such_file 等）。正常時は ""
    empty: bool = False           # stdout が空だったかどうか
    args: list = field(default_factory=list)

    @property
    def lines(self):
        """stdoutを行のリストで返す（空なら空リスト）。"""
        return self.stdout.splitlines() if self.stdout else []


def _safe_env():
    """現在の環境変数に git 用の安全設定を重ねて返す。"""
    env = dict(os.environ)
    env.update(SAFE_GIT_ENV)
    return env


def _result_from_error(exc, args):
    """例外から安定した GitResult を作る（例外は外に投げない）。"""
    if isinstance(exc, subprocess.TimeoutExpired):
        err = "timeout"
        out = exc.output or b""
        if isinstance(out, bytes):
            out = out.decode("utf-8", "replace")
        return GitResult(ok=False, stdout=out, stderr="timeout after %ss"
                         % DEFAULT_TIMEOUT_SECONDS, returncode=-1,
                         error=err, args=list(args))
    if isinstance(exc, FileNotFoundError):
        # git コマンド自体が無い、または cwd が無い
        err = "git_not_found" if "git" in str(exc) else "no_such_file"
        return GitResult(ok=False, stderr=str(exc), error=err, args=list(args))
    return GitResult(ok=False, stderr=str(exc), error=type(exc).__name__.lower(),
                     args=list(args))


def run_git(args, cwd=".", timeout=DEFAULT_TIMEOUT_SECONDS):
    """git コマンドを安全に実行する wrapper。

    引数:
      args: git に渡す引数のリスト（先頭に 'git' は含めない。例: ["diff", "HEAD"]）
      cwd: 実行ディレクトリ
      timeout: 秒（既定 60）

    常に GitResult を返す。例外は発生しない。
    """
    if shutil.which("git") is None:
        return GitResult(ok=False, stderr="git executable not found",
                         error="git_not_found", args=list(args))
    git_args = ["git", "--no-pager"] + [str(a) for a in args]
    try:
        proc = subprocess.run(
            git_args,
            cwd=str(cwd),
            capture_output=True,
            text=True,
            timeout=timeout,
            env=_safe_env(),
            check=False,
        )
    except Exception as exc:  # noqa: BLE001 - wrapper は例外を外に出さない
        return _result_from_error(exc, args)
    out = proc.stdout or ""
    return GitResult(
        ok=(proc.returncode == 0),
        stdout=out,
        stderr=proc.stderr or "",
        returncode=proc.returncode,
        error="" if proc.returncode == 0 else "nonzero_exit",
        empty=(out.strip() == ""),
        args=list(args),
    )


def is_git_repo(path="."):
    """path が git リポジトリの中かどうかを True/False で返す（例外なし）。"""
    res = run_git(["rev-parse", "--is-inside-work-tree"], cwd=path, timeout=15)
    return res.ok and res.stdout.strip() == "true"


def get_diff(paths=None, cwd=".", staged=False, base=None, timeout=DEFAULT_TIMEOUT_SECONDS):
    """git diff の安定版 wrapper。

    引数:
      paths: 対象パスのリスト（None または [] で全体）
      cwd: リポジトリのパス
      staged: True でステージ済み差分（--cached）
      base: 比較基準（例: "HEAD"。None で作業ツリーとインデックス/HEAD の比較）

    戻り値の GitResult:
      - リポジトリでない・git エラー -> ok=False, error に理由
      - 差分なし -> ok=True, empty=True, stdout=""
      - 差分あり -> ok=True, empty=False, stdout に unified diff
    """
    if not is_git_repo(cwd):
        return GitResult(ok=False, stderr="not a git repository: %s" % cwd,
                         error="not_a_repo", empty=True,
                         args=["diff"] + list(paths or []))
    args = ["diff"]
    if staged:
        args.append("--cached")
    if base:
        args.append(base)
    if paths:
        args += ["--"] + [str(p) for p in paths]
    res = run_git(args, cwd=cwd, timeout=timeout)
    # diff は「変更なし」でも終了コード 0。空なら empty フラグで示す。
    return res


def diff_files(cwd=".", staged=False):
    """変更されたファイルのパス一覧を返す（GitResult。lines で行のリスト）。

    差分が空なら ok=True, lines=[]。リポジトリでなければ ok=False。
    """
    res = run_git(["diff", "--name-only"] + (["--cached"] if staged else []),
                  cwd=cwd)
    return res


def diff_summary(cwd=".", staged=False):
    """差分の統計（--stat の出力と行数数え上げ）を返す。

    GitResult.stdout に --stat 相当、error="" なら正常。
    空差分なら ok=True, empty=True。
    """
    if not is_git_repo(cwd):
        return GitResult(ok=False, stderr="not a git repository: %s" % cwd,
                         error="not_a_repo")
    stat = run_git(["diff", "--stat"] + (["--cached"] if staged else []), cwd=cwd)
    if not stat.ok:
        return stat
    numstat = run_git(["diff", "--numstat"] + (["--cached"] if staged else []), cwd=cwd)
    added = deleted = 0
    for line in numstat.lines:
        parts = line.split("\t")
        if len(parts) >= 2:
            if parts[0].isdigit():
                added += int(parts[0])
            if parts[1].isdigit():
                deleted += int(parts[1])
    summary = stat.stdout if stat.stdout.strip() else "(差分なし)\n"
    summary += "追加 %d 行 / 削除 %d 行\n" % (added, deleted)
    return GitResult(ok=True, stdout=summary, empty=(stat.empty and numstat.empty),
                     error="")


def has_changes(cwd=".", staged=False):
    """差分の有無を True/False で返す。判定できない場合は False（安全側）。"""
    res = get_diff(cwd=cwd, staged=staged, timeout=20)
    if not res.ok:
        return False
    return not res.empty


def main(argv=None):
    """CLI: --diff で現在の差分、--summary で統計を表示。"""
    argv = list(sys.argv[1:] if argv is None else argv)
    cwd = os.getcwd()
    if "--summary" in argv:
        res = diff_summary(cwd)
    else:
        res = get_diff(cwd=cwd)
    sys.stdout.write(res.stdout if res.stdout else "(出力なし)\n")
    if not res.ok:
        sys.stderr.write("error: %s %s\n" % (res.error or "failed", res.stderr))
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
