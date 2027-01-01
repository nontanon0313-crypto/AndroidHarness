# 安全なファイルバックアップと復元ユーティリティ（.bak コピーとリストア）
import os
import shutil


def create_backup(file_path: str):
    """指定されたファイルの内容を <file_path>.bak にコピーして保存する。

    Args:
        file_path: バックアップ対象のファイルパス。
    Raises:
        FileNotFoundError: 対象ファイルが存在しない場合。
    Returns:
        作成されたバックアップのパス。
    """
    if not os.path.exists(file_path):
        raise FileNotFoundError(f"File not found: {file_path}")
    backup_path = file_path + ".bak"
    shutil.copy2(file_path, backup_path)
    return backup_path


def restore_backup(file_path: str):
    """<file_path>.bak から指定されたファイルを復元する。

    Args:
        file_path: 復元対象（=.bak の元ファイル）のパス。
    Raises:
        FileNotFoundError: バックアップが存在しない場合。
    Returns:
        復元されたファイルのパス。
    """
    backup_path = file_path + ".bak"
    if not os.path.exists(backup_path):
        raise FileNotFoundError(f"Backup file not found: {backup_path}")
    shutil.copy2(backup_path, file_path)
    return file_path
