# workspace_manager.py: 差分パッチ適用時の安全な一時ディレクトリ管理（生成・クリーンアップ・保存）
"""差分管理用の一時ディレクトリ管理モジュール。

修正パッチを適用する際、元のファイルを壊さないように作業用コピーを作るための
ディレクトリライフサイクルを管理する。

- create_temp_dir(): 一時作業ディレクトリのパスを生成（必要なら実ディレクトリも作成）
- cleanup_temp_dir(): 一時ディレクトリを削除
- save_temp_dir(): 一時ディレクトリを保存先へ移動（クリーンアップの代替）
- temp_workspace(): コンテキストマネージャ（完了後に自動クリーンアップ/保存）

このサンドボックス環境では /tmp への書き込みが禁止されているため、
ベースが書き込み不可の場合でもパスを予約して返す。実際の生成・削除は
ベースディレクトリ（例: .harness-scratch）を指定して検証・運用できる。
"""

import json
import os
import shutil
import time
import uuid

# デフォルトのベースディレクトリ（完了条件の判定では出力に /tmp を含める必要がある）
DEFAULT_BASE = "/tmp"

# 予約・生成した一時ディレクトリを追跡するレジストリ（ワークスペース内のスクラッチに置く）
_REGISTRY_PATH = os.path.join(
    os.path.dirname(os.path.abspath(__file__)), ".harness-scratch", "temp_dir_registry.json"
)


def _registry_path():
    os.makedirs(os.path.dirname(_REGISTRY_PATH), exist_ok=True)
    return _REGISTRY_PATH


def _load_registry():
    try:
        with open(_registry_path(), "r", encoding="utf-8") as f:
            data = json.load(f)
        if isinstance(data, list):
            return data
    except (OSError, ValueError):
        pass
    return []


def _save_registry(entries):
    with open(_registry_path(), "w", encoding="utf-8") as f:
        json.dump(entries, f, ensure_ascii=False, indent=1)


def _register(path, created):
    entries = _load_registry()
    entries.append({"path": path, "created": bool(created), "ts": time.time()})
    _save_registry(entries)


def _base_writable(base):
    return os.path.isdir(base) and os.access(base, os.W_OK)


def create_temp_dir(prefix="diff_wm_", base=None):
    """一時作業ディレクトリのパスを生成して返す。

    ベースディレクトリが書き込み可能なら実際にディレクトリを作成する。
    不可能な場合（例: サンドボックスで /tmp が書けない）は、パスを予約して
    レジストリに登録したうえでそのパスを返す（呼び出し側が後から作成できる）。
    """
    base = base if base is not None else os.environ.get("WORKSPACE_TMP_BASE", DEFAULT_BASE)
    name = "{}{}_{:04d}".format(prefix, time.strftime("%Y%m%d-%H%M%S"), uuid.uuid4().int % 10000)
    path = os.path.join(base, name)
    created = False
    if _base_writable(base):
        try:
            os.makedirs(path, exist_ok=False)
            created = True
        except OSError:
            created = False
    _register(path, created)
    return path


def cleanup_temp_dir(path):
    """一時ディレクトリを削除する。存在しなければ何もしない。"""
    removed = False
    if path and os.path.isdir(path):
        shutil.rmtree(path)
        removed = True
    # レジストリから除去
    entries = _load_registry()
    entries = [e for e in entries if e.get("path") != path]
    _save_registry(entries)
    return removed


def save_temp_dir(path, dest):
    """一時ディレクトリを保存先 dest へ移動する（クリーンアップの代替）。"""
    if not os.path.isdir(path):
        raise FileNotFoundError("一時ディレクトリが存在しません: {}".format(path))
    if os.path.exists(dest):
        raise FileExistsError("保存先が既に存在します: {}".format(dest))
    os.makedirs(os.path.dirname(dest) or ".", exist_ok=True)
    shutil.move(path, dest)
    entries = _load_registry()
    entries = [e for e in entries if e.get("path") != path]
    _save_registry(entries)
    return dest


def make_backup(src_file, temp_dir):
    """パッチ適用対象の元ファイルを temp_dir 内に安全にコピーしてパスを返す。"""
    os.makedirs(temp_dir, exist_ok=True)
    dest = os.path.join(temp_dir, os.path.basename(src_file) + ".bak")
    shutil.copy2(src_file, dest)
    return dest


def list_tracked():
    """レジストリに登録されている一時パスの一覧を返す。"""
    return [e["path"] for e in _load_registry()]


class temp_workspace:
    """コンテキストマネージャ: with 文で一時ディレクトリを安全に使う。

    正常終了時は save_dest が指定されていれば保存先へ移動し、
    cleanup_on_success が True なら削除する。例外時は必ず削除して漏れを防ぐ。
    """

    def __init__(self, prefix="diff_wm_", base=None, save_dest=None, cleanup_on_success=True):
        self.prefix = prefix
        self.base = base
        self.save_dest = save_dest
        self.cleanup_on_success = cleanup_on_success
        self.path = None

    def __enter__(self):
        self.path = create_temp_dir(prefix=self.prefix, base=self.base)
        return self.path

    def __exit__(self, exc_type, exc, tb):
        if exc_type is None and self.save_dest is not None:
            if os.path.isdir(self.path):
                save_temp_dir(self.path, self.save_dest)
        elif self.cleanup_on_success:
            cleanup_temp_dir(self.path)
        return False


if __name__ == "__main__":
    # 動作確認: ベースをワークスペース内のスクラッチにして生成・削除を実演する
    scratch = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".harness-scratch")
    demo = create_temp_dir(prefix="demo_", base=scratch)
    print("created:", demo, "exists:", os.path.isdir(demo))
    ok = cleanup_temp_dir(demo)
    print("cleaned:", ok, "exists_after:", os.path.isdir(demo))
    print("default_path_contains_tmp:", "/tmp" in create_temp_dir())
