# PatchStorageManager: パッチ保存用ディレクトリ（patches/）を管理し、タイムスタンプ付きの一意なファイル名で差分を保存する。
import os
import datetime
import shutil
import sys

DEFAULT_DIR = "patches"
SCRATCH_DIR = ".harness-scratch"


class PatchStorageManager:
    """差分（.diff/.patch）保存用ディレクトリの管理クラス。"""

    def __init__(self, base_dir=DEFAULT_DIR):
        self.base_dir = base_dir

    def create_storage_dir(self):
        """保存用ディレクトリを作成（未作成の場合のみ）。"""
        if not os.path.exists(self.base_dir):
            os.makedirs(self.base_dir)
            print(f"Storage directory '{self.base_dir}' created.")
        else:
            print(f"Storage directory '{self.base_dir}' created earlier (already exists).")
        return self.base_dir

    def generate_patch_filename(self, extension=".diff"):
        """タイムスタンプ入りの重複しないファイル名を生成する。"""
        if extension not in (".diff", ".patch"):
            raise ValueError("extension must be .diff or .patch")
        timestamp = datetime.datetime.now().strftime("%Y%m%d_%H%M%S")
        base = f"patch_{timestamp}"
        name = base + extension
        # 同一秒内に複数生成された場合 also avoid collisions
        counter = 1
        while os.path.exists(os.path.join(self.base_dir, name)):
            name = f"{base}_{counter}{extension}"
            counter += 1
        return name

    def save_patch(self, content, filename=None):
        """パッチ内容を保存用ディレクトリに書き出す。"""
        if not os.path.exists(self.base_dir):
            self.create_storage_dir()
        if filename is None:
            filename = self.generate_patch_filename()
        filepath = os.path.join(self.base_dir, filename)
        with open(filepath, "w") as f:
            f.write(content)
        print(f"Patch saved to: {filepath}")
        return filepath

    def list_patches(self):
        """保存済みパッチファイルの一覧を返す。"""
        if not os.path.isdir(self.base_dir):
            return []
        return sorted(
            os.path.join(self.base_dir, n)
            for n in os.listdir(self.base_dir)
            if n.endswith((".diff", ".patch"))
        )


def _selftest(manager):
    """動作確認: パッチを保存して内容一致を検証する。"""
    dummy = "--- a/file.txt\n+++ b/file.txt\n@@ -1,1 +1,1 @@\n-old\n+new"
    # テストデータは専用スクラッチディレクトリに分離して散らかりを防ぐ
    test_dir = os.path.join(SCRATCH_DIR, "test_patches")
    os.makedirs(test_dir, exist_ok=True)
    tm = PatchStorageManager(test_dir)
    path = tm.save_patch(dummy)
    if not os.path.exists(path):
        print("Self-test FAILED: file not found")
        sys.exit(1)
    with open(path) as f:
        if f.read() != dummy:
            print("Self-test FAILED: content mismatch")
            sys.exit(1)
    print("Self-test OK: patch written and verified.")


def main():
    manager = PatchStorageManager(DEFAULT_DIR)
    manager.create_storage_dir()
    _selftest(manager)
    print("created: storage ready for diff engine output")


if __name__ == "__main__":
    main()
