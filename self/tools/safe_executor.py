#!/usr/bin/env python3
# 役割: 検証コマンド実行前にカレントディレクトリと環境変数の状態を確認・リセットし、実行後に同じ不合格の再現を防ぐラッパー

"""safe_executor.py - 検証コマンドの冪等性チェック用ラッパー（試作）

VERIFICATION_FAILED の「同じ不合格の繰り返し」対策として、検証コマンドを
実行する前に次の状態を確認・リセットする:

  1. カレントディレクトリ (cwd): 指定 cwd に移動する。存在しなければ作成。
  2. 環境変数: 汚染しやすい既知のキー（TMPDIR, PYTHONPATH, JAVA_TOOL_OPTIONS,
     HARNESS_SCRATCH など）を、実行環境のベースラインからクリアまたは
     指定値で上書きする。
  3. 事前チェック: 実行前に状態スナップショットを取り、コマンド終了後に
     比較して「残された汚染」を報告する（--report）。

使い分け（冪等性の確保方法）:
  - mode=reset  : 実行前に状態をクリーンにする（毎回同じ状態から開始）
  - mode=check  : 実行前に状態を確認し、想定外なら中止する（安全側）
  - mode=none   : 何もしない（比較レポートのみ）

CLI 例:
  python3 safe_executor.py --mode reset -- python3 tests/test_x.py
  python3 safe_executor.py --mode check --check-dir .harness-scratch -- ls
  python3 safe_executor.py --self-test   # 内部動作の自己テスト
"""

from __future__ import annotations

import argparse
import json
import os
import shutil
import subprocess
import sys
import time
from dataclasses import dataclass, field

# 検証実行のたびにリセットすべき「汚染されやすい」環境変数キー
POLLUTABLE_ENV_KEYS = (
    "TMPDIR",
    "TEMP",
    "TMP",
    "PYTHONPATH",
    "PYTHONHOME",
    "JAVA_TOOL_OPTIONS",
    "CLASSPATH",
    "HARNESS_SCRATCH",
)

# 実行前に「残っている」とき警告する一時ファイルの接尾辞/パターン
STALE_FILE_HINTS = (".tmp", ".temp", ".swp", "~", ".pyc")
STALE_DIR_HINTS = ("__pycache__",)


@dataclass
class EnvSnapshot:
    """環境変数の状態スナップショット。"""

    env: dict = field(default_factory=dict)

    @classmethod
    def capture(cls, env: dict | None = None) -> "EnvSnapshot":
        env = dict(os.environ if env is None else env)
        return cls(env=env)

    def diff(self, other: "EnvSnapshot") -> dict:
        """self -> other の変更点を {added, removed, changed} で返す。"""
        added = {k: other.env[k] for k in other.env if k not in self.env}
        removed = {k: self.env[k] for k in self.env if k not in other.env}
        changed = {
            k: (self.env[k], other.env[k])
            for k in other.env
            if k in self.env and self.env[k] != other.env[k]
        }
        return {"added": added, "removed": removed, "changed": changed}


@dataclass
class DirSnapshot:
    """カレントディレクトリの状態スナップショット（軽量版）。"""

    cwd: str = ""
    entries: list = field(default_factory=list)

    @classmethod
    def capture(cls, path: str | None = None) -> "DirSnapshot":
        path = path or os.getcwd()
        try:
            entries = sorted(os.listdir(path))
        except OSError:
            entries = []
        return cls(cwd=os.path.realpath(path), entries=entries)

    def find_stale(self) -> list:
        """前回実行の残査（一時ファイル・キャッシュディレクトリ）を列挙。"""
        stale = []
        for name in self.entries:
            if name.endswith(STALE_FILE_HINTS) or name in STALE_DIR_HINTS:
                stale.append(name)
        return stale


class SafeExecutor:
    """検証コマンドを「毎回クリーンな状態」で実行するラッパー。

    reset_mode:
      True  -> 実行前にカレントディレクトリと環境変数をリセット
      False -> リセットはせず、実行前に状態を確認（不整合なら中止）だけ
    """

    def __init__(self, workdir: str | None = None, reset_mode: bool = True,
                 env_overrides: dict | None = None, timeout: int = 300):
        self.workdir = os.path.realpath(workdir or os.getcwd())
        self.reset_mode = reset_mode
        self.env_overrides = env_overrides or {}
        self.timeout = timeout
        self.last_report: dict = {}
        # 起動時の環境を「期待されるベースライン」として記録する。
        # check モードではベースラインからのズレ（ドリフト）だけを汚染とみなす。
        self._baseline_env = dict(os.environ)

    # --- 状態のリセット・確認 -------------------------------------------

    def reset_cwd(self) -> str:
        """作業ディレクトリを保証し、そのパスを返す（必要なら作成）。"""
        os.makedirs(self.workdir, exist_ok=True)
        return self.workdir

    def clean_env(self, base: dict | None = None) -> dict:
        """汚染キーをベースラインから取り除き、上書き値を適用した env を返す。"""
        base = dict(os.environ if base is None else base)
        for key in POLLUTABLE_ENV_KEYS:
            base.pop(key, None)
        base.update(self.env_overrides)
        return base

    def preflight(self) -> dict:
        """実行前の状態確認。{ok, problems} を返す。"""
        problems = []
        snap = DirSnapshot.capture(self.workdir if os.path.isdir(self.workdir) else None)
        if not os.path.isdir(self.workdir):
            problems.append(f"workdir missing: {self.workdir}")
        else:
            stale = snap.find_stale()
            if stale and not self.reset_mode:
                problems.append(f"stale files present: {stale}")
        for key in POLLUTABLE_ENV_KEYS:
            if self.reset_mode or key in self.env_overrides:
                continue
            cur = os.environ.get(key)
            base = self._baseline_env.get(key)
            if cur is not None and cur != base:
                problems.append(f"polluted env key (drift): {key}={cur}")
        return {"ok": not problems, "problems": problems, "snapshot": snap}

    def reset_all(self) -> dict:
        """リセットモードで実行前に状態をクリーンにする。"""
        cwd = self.reset_cwd()
        env = self.clean_env()
        env["HARNESS_SCRATCH"] = os.path.join(cwd, ".harness-scratch")
        os.makedirs(env["HARNESS_SCRATCH"], exist_ok=True)
        return {"cwd": cwd, "env": env}

    # --- コマンド実行 -----------------------------------------------------

    def run(self, cmd: list[str], capture: bool = True) -> dict:
        """検証コマンドを安全な状態で実行し、結果レポートを返す。"""
        start = time.time()
        if self.reset_mode:
            state = self.reset_all()
            run_cwd, run_env = state["cwd"], state["env"]
        else:
            pre = self.preflight()
            if not pre["ok"]:
                return {
                    "cmd": cmd,
                    "ok": False,
                    "aborted": True,
                    "problems": pre["problems"],
                    "exit_code": None,
                }
            run_cwd, run_env = self.workdir, dict(os.environ)
            run_env.update(self.env_overrides)

        before_dir = DirSnapshot.capture(run_cwd)
        before_env = EnvSnapshot.capture(run_env)

        if capture:
            proc = subprocess.run(
                cmd, cwd=run_cwd, env=run_env,
                capture_output=True, text=True, timeout=self.timeout,
            )
            stdout, stderr = proc.stdout, proc.stderr
        else:
            proc = subprocess.run(cmd, cwd=run_cwd, env=run_env, timeout=self.timeout)
            stdout = stderr = ""

        after_dir = DirSnapshot.capture(run_cwd)
        after_env = EnvSnapshot.capture(run_env)

        report = {
            "cmd": cmd,
            "exit_code": proc.returncode,
            "ok": proc.returncode == 0,
            "aborted": False,
            "stdout": stdout,
            "stderr": stderr,
            "elapsed_sec": round(time.time() - start, 3),
            "cwd_before": before_dir.cwd,
            "cwd_after": after_dir.cwd,
            "dir_changed_entries": [
                n for n in set(before_dir.entries) ^ set(after_dir.entries)
            ],
            "env_changed": before_env.diff(after_env),
            "mode": "reset" if self.reset_mode else "check",
        }
        self.last_report = report
        return report


# --- CLI ---------------------------------------------------------------

def _build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(
        prog="safe_executor.py",
        description="検証コマンド実行前に状態を確認/リセットするラッパー（usage）",
    )
    p.add_argument("--mode", choices=["reset", "check"], default="reset",
                   help="reset=実行前にリセット, check=実行前に確認のみ")
    p.add_argument("--workdir", default=None, help="作業ディレクトリ（既定: カレント）")
    p.add_argument("--timeout", type=int, default=300, help="コマンドのタイムアウト秒")
    p.add_argument("--set-env", action="append", default=[], metavar="K=V",
                   help="実行時に設定する環境変数（複数可）")
    p.add_argument("--self-test", action="store_true", help="内部動作の自己テストを実行")
    p.add_argument("cmd", nargs=argparse.REMAINDER, help="実行する検証コマンド")
    return p


def _self_test() -> int:
    """safe_executor の主要関数を一時ディレクトリで検証する。"""
    scratch = os.path.join(os.getcwd(), ".harness-scratch",
                           "safe_executor_selftest_%d" % os.getpid())
    os.makedirs(scratch, exist_ok=True)
    try:
        ex = SafeExecutor(workdir=scratch, reset_mode=True)

        # 1. リセット後は cwd が保証され、HARNESS_SCRATCH が内向きになる
        state = ex.reset_all()
        assert os.path.isdir(state["cwd"]), "reset_cwd が作業ディレクトリを作れない"
        assert state["env"]["HARNESS_SCRATCH"].startswith(scratch), \
            "HARNESS_SCRATCH が作業ディレクトリ外向き"
        for key in POLLUTABLE_ENV_KEYS:
            if key == "HARNESS_SCRATCH":
                continue
            assert key not in state["env"] or state["env"][key] in ex.env_overrides.values(), \
                f"汚染キー {key} が残っている"

        # 2. preflight: クリーンなら ok、汚染があれば check モードで problems
        assert ex.preflight()["ok"], "クリーンな環境で preflight が失敗"
        check_ex = SafeExecutor(workdir=scratch, reset_mode=False)
        try:
            os.environ["PYTHONPATH"] = "/polluted/path"  # ベースライン記録後に汚染
            pre = check_ex.preflight()
            assert not pre["ok"], "汚染検知できない"
            assert any("PYTHONPATH" in p for p in pre["problems"]), "汚染キーの報告漏れ"
        finally:
            os.environ.pop("PYTHONPATH", None)

        # 3. run: コマンドが成功し、レポートが入る
        rep = ex.run([sys.executable, "-c", "print('safe_executor_ok')"])
        assert rep["ok"], f"自己テストコマンド失敗: {rep.get('stderr')}"
        assert "safe_executor_ok" in rep["stdout"], "stdout が取得できない"
        assert rep["mode"] == "reset", "mode レポートが違う"

        # 4. EnvSnapshot.diff
        a = EnvSnapshot.capture({"X": "1", "Y": "2"})
        b = EnvSnapshot.capture({"X": "1", "Z": "3"})
        d = a.diff(b)
        assert d["removed"] == {"Y": "2"} and d["added"] == {"Z": "3"}, "diff 誤り"

        # 5. 失敗コマンドは ok=False として報告される（abort ではない）
        rep2 = ex.run([sys.executable, "-c", "import sys; sys.exit(3)"])
        assert rep2["ok"] is False and rep2["exit_code"] == 3, "失敗報告誤り"

        print("SELF_TEST_PASSED")
        return 0
    finally:
        shutil.rmtree(scratch, ignore_errors=True)


def main(argv: list[str] | None = None) -> int:
    args = _build_parser().parse_args(argv)

    if args.self_test:
        return _self_test()

    cmd = args.cmd
    if cmd and cmd[0] == "--":
        cmd = cmd[1:]
    if not cmd:
        print("usage: safe_executor.py [--mode reset|check] [--workdir DIR] -- <command>",
              file=sys.stderr)
        return 2

    overrides = {}
    for item in args.set_env:
        if "=" not in item:
            print(f"invalid --set-env: {item}", file=sys.stderr)
            return 2
        k, v = item.split("=", 1)
        overrides[k] = v

    ex = SafeExecutor(workdir=args.workdir, reset_mode=(args.mode == "reset"),
                      env_overrides=overrides, timeout=args.timeout)
    report = ex.run(cmd)

    if report.get("aborted"):
        print("PREFLIGHT_FAILED: " + "; ".join(report["problems"]), file=sys.stderr)
        return 1
    sys.stdout.write(report["stdout"] or "")
    sys.stderr.write(report["stderr"] or "")
    print(json.dumps({k: v for k, v in report.items()
                      if k in ("ok", "exit_code", "mode", "elapsed_sec",
                               "dir_changed_entries")},
                     ensure_ascii=False), file=sys.stderr)
    return 0 if report["ok"] else report["exit_code"] or 1


if __name__ == "__main__":
    sys.exit(main())
