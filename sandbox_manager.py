"""差分生成・検証用の隔離 sandbox を作成・解決・クリーンアップするユーティリティ。"""

from __future__ import annotations

import contextlib
import fnmatch
import os
import shutil
import time
import uuid
from dataclasses import dataclass, field
from pathlib import Path
from typing import Iterator, List, Optional, Tuple

# デフォルトの sandbox 親ディレクトリ（ワークスペース直下）
DEFAULT_ROOT = Path(__file__).resolve().parent / ".sandbox-work"

# sandbox 作成時にコピーから除外するパターン（ビルド生成物・キャッシュなど）
DEFAULT_EXCLUDES = (
    ".git",
    "__pycache__",
    "*.pyc",
    "*.pyo",
    ".harness-scratch",
    ".harness-probe",
    "node_modules",
    ".venv",
    "venv",
)

# コピー時に許可する最大ファイル数・バイト数（巨大ディレクトリの誤コピー防止）
DEFAULT_MAX_FILES = 5000
DEFAULT_MAX_TOTAL_BYTES = 500 * 1024 * 1024  # 500 MiB

# 最後の更新時刻を sandbox 配下のこのファイルに記録し、クリーン判定に使う
_STAMP_NAME = ".sandbox-stamp"

# 古いと判定して削除対象にする idle 時間（秒）。省略時は 24 時間
DEFAULT_IDLE_SECONDS = 24 * 60 * 60


class SandboxError(RuntimeError):
    """sandbox 操作に関する共通例外。"""


def _new_sandbox_root() -> Path:
    """一意な既定 sandbox パスを返す（まだディレクトリは作成しない）。"""
    return DEFAULT_ROOT / f"sandbox-{uuid.uuid4().hex[:12]}"


@dataclass
class Sandbox:
    """1 つの隔離作業環境。

    属性:
      root: sandbox 本体のパス。省略時は一意な既定パスを自動採番（ディレクトリは未作成）
      source: 隔離元（コピー元）のパス。None の場合は空の sandbox
      _stamp: 作成時刻の記録ファイルパス（クリーン判定に使う）
      _cleaned: cleanup 済みフラグ。二重 cleanup による誤削除を防ぐ
    """

    root: Path = field(default_factory=_new_sandbox_root)
    source: Optional[Path] = None
    _stamp: Optional[Path] = field(default=None, repr=False)
    _cleaned: bool = field(default=False, repr=False)

    def path(self, *parts: str) -> Path:
        """sandbox 内の相対パスを安全に解決する。

        sandbox ルート外への脱出（../ など）を SandboxError で拒否する。
        """
        target = (self.root.joinpath(*parts) if parts else self.root).resolve()
        root_resolved = self.root.resolve()
        if target != root_resolved and root_resolved not in target.parents:
            raise SandboxError(
                f"パスが sandbox の外に解決されました: {target} (root={root_resolved})"
            )
        return target

    def write(self, relpath: str, content: str) -> Path:
        """sandbox 内のテキストファイルへ書き込む（親ディレクトリは自動作成）。"""
        p = self.path(relpath)
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(content, encoding="utf-8")
        return p

    def read(self, relpath: str) -> str:
        """sandbox 内のテキストファイルを読む。"""
        return self.path(relpath).read_text(encoding="utf-8")

    def _write_stamp(self) -> None:
        """作成時刻のスタンプを書き、idle 判定の根拠にする。"""
        self._stamp = self.root / _STAMP_NAME
        try:
            self._stamp.write_text(str(time.time()), encoding="utf-8")
        except OSError:
            self._stamp = None

    def cleanup(self) -> None:
        """sandbox ディレクトリを丸ごと削除する。既に削除済みなら何もしない。

        _cleaned フラグで多重削除を防ぐ（Path("") はカレントディレクトリ
        として存在判定が通ってしまうため、パスの書き換えでは不十分）。
        """
        if self._cleaned:
            return
        self._cleaned = True
        if self.root.exists():
            shutil.rmtree(self.root, ignore_errors=True)

    def __enter__(self) -> "Sandbox":
        return self

    def __exit__(self, exc_type, exc, tb) -> bool:
        self.cleanup()
        return False


def _copy_tree(src: Path, dst: Path, excludes, max_files: int, max_bytes: int) -> int:
    """src を dst へコピーする。除外パターンと容量制限を適用し、コピー数を返す。

    途中で上限超過した場合は呼び出し側が dst を削除する（ゴミを残さないための契約）。
    """
    copied = 0
    total = 0

    def ignored(name: str) -> bool:
        return any(fnmatch.fnmatch(name, pat) for pat in excludes)

    for dirpath, dirnames, filenames in os.walk(src):
        dirnames[:] = [d for d in dirnames if not ignored(d)]
        rel = os.path.relpath(dirpath, src)
        dst_dir = dst if rel == "." else dst / rel
        dst_dir.mkdir(parents=True, exist_ok=True)
        for name in filenames:
            if ignored(name):
                continue
            sfile = Path(dirpath) / name
            if sfile.is_symlink():
                continue  # シンボリックリンクは外部参照の原因になるためコピーしない
            size = sfile.stat().st_size
            if copied + 1 > max_files or total + size > max_bytes:
                raise SandboxError(
                    f"コピー上限超過: files>{max_files} or bytes>{max_bytes} ({src})"
                )
            shutil.copy2(sfile, dst_dir / name)
            copied += 1
            total += size
    return copied


def create_sandbox(
    source: Optional[Path] = None,
    root: Optional[Path] = None,
    name: Optional[str] = None,
    excludes=DEFAULT_EXCLUDES,
    max_files: int = DEFAULT_MAX_FILES,
    max_bytes: int = DEFAULT_MAX_TOTAL_BYTES,
    copy: bool = True,
    keep_on_error: bool = False,
) -> Sandbox:
    """隔離 sandbox を作成して返す。

    引数:
      source: 隔離元ディレクトリ。copy=True なら中身をコピーする。
              None または copy=False なら空の sandbox。
      root: sandbox 本体パス。省略時は root 親 + 一意な名前。
      name: sandbox 名（root 省略時の名前付けに使う）。
      keep_on_error: True の場合、コピー失敗時のみ作成したディレクトリを
                     残してデバッグを容易にする（デフォルト False で自動削除）。

    コピー途中で SandboxError が発生した場合:
      - keep_on_error=False (デフォルト): 作成したゴミを自動で削除して例外を再送出
      - keep_on_error=True: 作成されたディレクトリを保持したまま例外を送出
    """
    if root is None:
        tag = name or f"sandbox-{uuid.uuid4().hex[:12]}"
        DEFAULT_ROOT.mkdir(parents=True, exist_ok=True)
        root = DEFAULT_ROOT / tag
    root = Path(root)
    if root.exists():
        # 既存の同名 sandbox は消さずに拒否（事故での上書き防止）
        raise SandboxError(f"sandbox が既に存在します: {root}")
    root.mkdir(parents=True, exist_ok=False)

    sb = Sandbox(root=root, source=None)
    try:
        src_resolved = None
        if source is not None:
            src_resolved = Path(source).resolve()
            if not src_resolved.is_dir():
                raise SandboxError(f"隔離元ディレクトリが存在しません: {source}")
            if copy:
                _copy_tree(src_resolved, root, excludes, max_files, max_bytes)
        sb.source = src_resolved
        sb._write_stamp()
    except BaseException:
        if not keep_on_error:
            sb.cleanup()  # ゴミを残さない: 失敗時に自動削除
        raise
    return sb


@contextlib.contextmanager
def managed_sandbox(source: Optional[Path] = None, **kwargs) -> Iterator[Sandbox]:
    """コンテキストマネージャ版。ブロックを抜けたら必ずクリーンアップする。

    使い方:
        with managed_sandbox(Path("self")) as sb:
            sb.write("example.py", "print('hi')")
    """
    sb = create_sandbox(source, **kwargs)
    try:
        yield sb
    finally:
        sb.cleanup()


def cleanup_all(root: Optional[Path] = None) -> int:
    """親ディレクトリ配下の sandbox をすべて削除し、削除数を返す。"""
    base = Path(root) if root is not None else DEFAULT_ROOT
    if not base.exists():
        return 0
    removed = 0
    for child in base.iterdir():
        if child.is_dir():
            shutil.rmtree(child, ignore_errors=True)
            removed += 1
    return removed


def _stamp_time(sb_dir: Path) -> Optional[float]:
    """sandbox 配下のスタンプファイルから作成時刻を読む。"""
    stamp = sb_dir / _STAMP_NAME
    if not stamp.exists():
        return None
    try:
        return float(stamp.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def collect_stale(
    root: Optional[Path] = None,
    idle_seconds: Optional[int] = None,
) -> List[Path]:
    """idle 時間が閾値を超えた古い sandbox を列挙して返す。

    引数:
      root: 基準の親ディレクトリ。省略時は DEFAULT_ROOT。
      idle_seconds: 「古い」と判定する idle 秒数。省略時は DEFAULT_IDLE_SECONDS。
      サンプル: コピー失敗やプロセス死亡でクリーンアップし忘れたゴミを検出する。
    戻り値: 削除対象の sandbox ディレクトリの Path リスト（古い順）。
    """
    base = Path(root) if root is not None else DEFAULT_ROOT
    if not base.exists():
        return []
    now = time.time()
    threshold = DEFAULT_IDLE_SECONDS if idle_seconds is None else idle_seconds
    stale: List[Path] = []
    for child in base.iterdir():
        if not child.is_dir():
            continue
        t = _stamp_time(child)
        if t is None:
            stale.append(child)  # サンプルが読めない古い sandbox もゴミとみなす
        elif now - t >= threshold:
            stale.append(child)
    stale.sort(key=lambda p: _stamp_time(p) or 0.0)
    return stale


def cleanup_stale(
    root: Optional[Path] = None,
    idle_seconds: Optional[int] = None,
) -> int:
    """collect_stale で見つかった古い sandbox をすべて削除し、削除数を返す。"""
    count = 0
    for sb in collect_stale(root, idle_seconds):
        shutil.rmtree(sb, ignore_errors=True)
        count += 1
    return count


def resolve_in_workspace(relpath: str, workspace_root: Optional[Path] = None) -> Path:
    """ワークスペース相対パスを安全に解決する（ワークスペース外は拒否）。

    self/ などの元ディレクトリを指すパス解決に使う。脱出の試みは SandboxError。
    """
    base = (workspace_root or Path.cwd()).resolve()
    target = (base / relpath).resolve()
    if target != base and base not in target.parents:
        raise SandboxError(f"ワークスペース外のパスです: {relpath}")
    return target


if __name__ == "__main__":
    # 最小の自己確認: 作成 → 書き込み → 読み戻し → 失敗時の自動クリーンアップ確認
    import sys

    with managed_sandbox(name="selfcheck") as sb:
        sb.write("probe.txt", "sandbox-ok")
        assert sb.read("probe.txt") == "sandbox-ok"
        assert str(sb.path("a", "b")) == str(sb.path("a/b"))
        try:
            sb.path("..", "..", "escape")
            print("NG: エスケープが許された")
            sys.exit(1)
        except SandboxError:
            pass

    # 失敗時の自動クリーンアップ確認: コピー上限超過でゴミが消えていることを確認
    tmp = DEFAULT_ROOT / "selfcheck-failcase"
    (DEFAULT_ROOT / "selfcheck-failcase-src").mkdir(parents=True, exist_ok=True)
    try:
        (DEFAULT_ROOT / "selfcheck-failcase-src" / "big.bin").write_bytes(
            b"x" * (DEFAULT_MAX_TOTAL_BYTES + 1)
        )
        try:
            create_sandbox(
                source=DEFAULT_ROOT / "selfcheck-failcase-src",
                root=tmp,
                max_bytes=16,  # 意図的に小さい上限でコピー失敗を強制
            )
            print("NG: 上限超過で失敗しない")
            sys.exit(1)
        except SandboxError:
            pass
        if tmp.exists():
            print("NG: 失敗時にゴミが残留")
            sys.exit(1)
    finally:
        shutil.rmtree(DEFAULT_ROOT / "selfcheck-failcase-src", ignore_errors=True)

    # 古い sandbox 自動クリーンアップの確認: サンプルを過去に設定して cleanup_stale
    old = DEFAULT_ROOT / "selfcheck-old"
    old.mkdir(parents=True, exist_ok=True)
    (old / _STAMP_NAME).write_text(
        str(time.time() - DEFAULT_IDLE_SECONDS - 1), encoding="utf-8"
    )
    removed = cleanup_stale(idle_seconds=DEFAULT_IDLE_SECONDS)
    if removed < 1 or old.exists():
        print(f"NG: 古い sandbox が削除されない (removed={removed}, exists={old.exists()})")
        sys.exit(1)

    print("OK: sandbox_manager の作成・解決・クリーンアップを確認")
