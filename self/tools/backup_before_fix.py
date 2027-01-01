#!/usr/bin/env python3
# 役割: 自己修正の直前に指定ファイルの状態を self/backups/ へ保存し、失敗時にロールバックできるようにするスクリプト。

"""
使い方:
  python3 self/tools/backup_before_fix.py <ファイル> [<ファイル> ...]

動作:
  - 実行ごとに self/backups/before-fix-<タイムスタンプ>/ フォルダを作成する。
  - 存在するファイルはコピー（mtime 保持）し、manifest.json に "copied" と記録。
  - 存在しないファイルはコピーせず、manifest.json に "missing" と記録する。
    （ロールバック時はそのファイルを削除すれば修正前の状態に戻る）
  - 成功すると出力の最終行に "backup_ok: <保存先>" を表示する。
"""

import json
import os
import shutil
import sys
import time

# self/tools/ の親（= self/）の下の backups フォルダを使う。
_TOOLS_DIR = os.path.dirname(os.path.abspath(__file__))
_SELF_DIR = os.path.dirname(_TOOLS_DIR)
BACKUP_ROOT = os.path.join(_SELF_DIR, "backups")


def _safe_name(rel_path: str) -> str:
    """パス名をフラットなファイル名に変換する（self/tools 直下に 1 ファイル 1 コピー）。"""
    return rel_path.replace(os.sep, "__").replace("/", "__")


def main(argv):
    targets = argv[1:]
    if not targets:
        print("usage: backup_before_fix.py <file> [file ...]")
        return 2

    stamp = time.strftime("%Y%m%d-%H%M%S", time.localtime())
    stamp_dir = os.path.join(BACKUP_ROOT, "before-fix-" + stamp)
    os.makedirs(stamp_dir, exist_ok=True)

    manifest = {
        "timestamp": stamp,
        "backup_dir": stamp_dir,
        "files": {},
    }
    # 同一秒の実行で同じディレクトリになる場合、既存の記録を消さずにマージする。
    manifest_path = os.path.join(stamp_dir, "manifest.json")
    if os.path.isfile(manifest_path):
        try:
            with open(manifest_path, "r", encoding="utf-8") as fh:
                old = json.load(fh)
            if isinstance(old.get("files"), dict):
                manifest["files"].update(old["files"])
        except (ValueError, OSError):
            pass

    copied = 0
    missing = 0
    for rel in targets:
        src = os.path.abspath(rel)
        if os.path.isfile(src):
            dest = os.path.join(stamp_dir, _safe_name(rel))
            shutil.copy2(src, dest)
            manifest["files"][rel] = "copied"
            copied += 1
        elif os.path.isdir(src):
            # ディレクトリは丸ごとコピーする。
            dest = os.path.join(stamp_dir, _safe_name(rel))
            shutil.copytree(src, dest)
            manifest["files"][rel] = "copied_dir"
            copied += 1
        else:
            # 修正前に存在しなかったことを記録する（ロールバックで削除できる）。
            manifest["files"][rel] = "missing"
            missing += 1

    manifest_path = os.path.join(stamp_dir, "manifest.json")
    with open(manifest_path, "w", encoding="utf-8") as fh:
        json.dump(manifest, fh, ensure_ascii=False, indent=2)
        fh.write("\n")

    print("copied=%d missing=%d -> %s" % (copied, missing, manifest_path))
    print("backup_ok: %s" % stamp_dir)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
