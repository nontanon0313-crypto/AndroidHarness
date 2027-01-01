# 差分適用前に元ファイルを保護するための一時ファイル作成・削除ヘルパー
import os


def create_temp(filename: str, base_dir: str = ".harness-scratch") -> str:
    """作業ディレクトリ内に一時コピーファイルを作成してそのパスを返す。"""
    os.makedirs(base_dir, exist_ok=True)
    tmp_path = os.path.join(base_dir, f".tmp_{os.getpid()}_{filename}")
    if os.path.exists(filename):
        with open(filename, "r") as src:
            with open(tmp_path, "w") as dst:
                dst.write(src.read())
    else:
        open(tmp_path, "w").close()
    return tmp_path


def delete_temp(path: str) -> None:
    """一時ファイルを削除する（存在しない場合は何もしない）。"""
    if os.path.exists(path):
        os.remove(path)
