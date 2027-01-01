#!/usr/bin/env python3
# 役割: 修正コードを一時ディレクトリへコピーしてテストを実行し、作業ディレクトリを汚さずに検証する。
"""
run_isolated_test.py

修正したコードを現在の作業ディレクトリを汚さずに、一時的なディレクトリへ
コピーしてテストを実行するスクリプト。

使い方:
    python3 run_isolated_test.py <source_dir> -- <test command...>
    python3 run_isolated_test.py . -- python3 -m pytest

オプション:
    --keep        失敗時や成功後もコピー先を残す（デフォルトは常にクリーンアップ）
    --scratch     コピー先の親ディレクトリ（デフォルト: .harness-scratch/isolated-tests）
    --exclude     コピーから除外する glob パターン（複数指定可、例: --exclude '*.pyc'）
    --dry-run     テストコマンドを実際に実行せず、コピーだけ行って経路を表示

動作:
    1. source_dir を <scratch>/run-<timestamp>-<pid>/ 以下へコピー（rsync 風の実装）
    2. TMPDIR / JAVA_TOOL_OPTIONS / PYTHONDONTWRITEBYTECODE を設定
       （ Gradle / Java / Python の一時ファイル発生源をコピー先へ向け、
         本体の作業ディレクトリへ書き込みが漏れないようにする）
    3. コピー先ディレクトリでテストコマンドを実行し、終了コードを返す
    4. finally でコピー先を削除（--keep 指定時は残す）
"""

import argparse
import fnmatch
import os
import shutil
import subprocess
import sys
import time
from pathlib import Path

DEFAULT_SCRATCH = ".harness-scratch/isolated-tests"

# コピー時に常に除外するパターン（実行生成物やキャッシュは検証対象外）
ALWAYS_EXCLUDE = [
    ".git",
    "__pycache__",
    "*.pyc",
    "*.pyo",
    ".pytest_cache",
    ".mypy_cache",
    ".ruff_cache",
    ".harness-scratch",
    "node_modules",
    ".gradle",
    "build",
    "dist",
]


def _is_excluded(rel_path: Path, patterns: list[str]) -> bool:
    """パス（source_dir からの相対）が除外パターンに該当するかを判定する。"""
    parts = rel_path.parts
    for pattern in patterns:
        # ディレクトリ名そのものの除外（例: .git, build）
        if any(fnmatch.fnmatch(part, pattern) for part in parts):
            return True
        # ファイル名・パス全体への glob（例: *.pyc, temp/*.log）
        if fnmatch.fnmatch(str(rel_path), pattern):
            return True
    return False


def copy_tree(src: Path, dst: Path, exclude: list[str]) -> int:
    """src を dst へコピーする。除外パターンに合致しないファイルを数えて返す。"""
    copied = 0
    dst.mkdir(parents=True, exist_ok=True)
    for root, dirs, files in os.walk(src):
        root_path = Path(root)
        rel_root = root_path.relative_to(src)
        # walk 中に dirs を書き換えて除外ディレクトリを下らないようにする
        dirs[:] = [
            d for d in dirs
            if not _is_excluded((rel_root / d), exclude)
        ]
        out_dir = dst / rel_root
        out_dir.mkdir(parents=True, exist_ok=True)
        for name in files:
            rel_file = rel_root / name
            if _is_excluded(rel_file, exclude):
                continue
            src_file = root_path / name
            dst_file = out_dir / name
            try:
                shutil.copy2(src_file, dst_file)
                copied += 1
            except (OSError, PermissionError) as e:
                print(f"[warn] skip {rel_file}: {e}", file=sys.stderr)
    return copied


def build_env(copy_dir: Path, scratch_root: Path) -> dict[str, str]:
    """テスト実行用の環境変数を作る。一時書き込み先をコピー先へ寄せる。"""
    env = os.environ.copy()
    tmpdir = copy_dir / ".isolated-tmp"
    tmpdir.mkdir(parents=True, exist_ok=True)
    env["TMPDIR"] = str(tmpdir)
    env["TMP"] = str(tmpdir)
    env["TEMP"] = str(tmpdir)
    env["PYTHONDONTWRITEBYTECODE"] = "1"
    # Gradle / Java 系ツール向け（未使用でも害はない）
    existing = env.get("JAVA_TOOL_OPTIONS", "")
    jvm_flag = f"-Djava.io.tmpdir={tmpdir}"
    if jvm_flag not in existing:
        env["JAVA_TOOL_OPTIONS"] = f"{existing} {jvm_flag}".strip()
    return env


def run_tests(cmd: list[str], copy_dir: Path, env: dict[str, str]) -> int:
    """コピー先ディレクトリでテストコマンドを実行し、終了コードを返す。"""
    print(f"[isolated-test] cwd: {copy_dir}")
    print(f"[isolated-test] cmd: {' '.join(cmd)}")
    try:
        proc = subprocess.run(cmd, cwd=str(copy_dir), env=env)
        return proc.returncode
    except FileNotFoundError:
        print(f"[error] command not found: {cmd[0]}", file=sys.stderr)
        return 127
    except OSError as e:
        print(f"[error] failed to run command: {e}", file=sys.stderr)
        return 126


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="作業ディレクトリを汚さずに、一時ディレクトリへコピーしてテストを実行する"
    )
    parser.add_argument("source_dir", help="テスト対象のコードがあるディレクトリ")
    parser.add_argument(
        "--scratch",
        default=DEFAULT_SCRATCH,
        help=f"コピー先を作る親ディレクトリ（デフォルト: {DEFAULT_SCRATCH}）",
    )
    parser.add_argument(
        "--exclude",
        action="append",
        default=[],
        metavar="PATTERN",
        help="コピーから除外する glob パターン（複数回指定可）",
    )
    parser.add_argument(
        "--keep",
        action="store_true",
        help="終了後もコピー先ディレクトリを削除しない",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="テストコマンドを実行せず、コピーだけ行って情報を表示する",
    )
    parser.add_argument(
        "test_cmd",
        nargs=argparse.REMAINDER,
        help="-- の後にテストコマンドを書く（例: -- python3 -m pytest）",
    )
    args = parser.parse_args(argv)

    src = Path(args.source_dir).resolve()
    if not src.is_dir():
        print(f"[error] source_dir is not a directory: {src}", file=sys.stderr)
        return 2

    # -- を挟まない呼び方のために先頭の '--- 除去
    test_cmd = list(args.test_cmd)
    if test_cmd and test_cmd[0] == "--":
        test_cmd = test_cmd[1:]
    if not test_cmd and not args.dry_run:
        print("[error] no test command given (use: -- <command>)", file=sys.stderr)
        return 2

    exclude = ALWAYS_EXCLUDE + list(args.exclude)

    # コピー先の作成: <scratch>/run-<timestamp>-<pid>/
    scratch_root = Path(args.scratch).resolve()
    scratch_root.mkdir(parents=True, exist_ok=True)
    run_dir = scratch_root / f"run-{time.strftime('%Y%m%d-%H%M%S')}-{os.getpid()}"
    copy_dir = run_dir / "workspace"

    print(f"[isolated-test] copying {src} -> {copy_dir}")
    try:
        copied = copy_tree(src, copy_dir, exclude)
        print(f"[isolated-test] copied {copied} file(s)")

        if args.dry_run:
            print(f"[isolated-test] dry-run: test command would be: {test_cmd}")
            return 0

        env = build_env(copy_dir, scratch_root)
        rc = run_tests(test_cmd, copy_dir, env)
        print(f"[isolated-test] test exit code: {rc}")
        return rc
    finally:
        if args.keep:
            print(f"[isolated-test] kept copy at: {run_dir}")
        else:
            shutil.rmtree(run_dir, ignore_errors=True)
            print("[isolated-test] cleaned up temporary copy")


if __name__ == "__main__":
    sys.exit(main())
