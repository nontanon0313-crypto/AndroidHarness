#!/usr/bin/env python3
# rollback_check: 修正案適用前のバックアップと、適用失敗時の元への復元(ロールバック)を自分で作成して検証する安全ネット
"""修正案(パッチ)の適用に失敗した際、元のコードに戻せるかを確かめるスクリプト。

挙動:
  1. 変更対象ファイルを一時ディレクトリに用意する。
  2. 適用前にバックアップを取る (backup_file)。
  3. 「修正案の適用」をシミュレートする (apply_fix)。
     - 正常系: 全文置換で適用成功。
     - 失敗系: 途中まで書いてから例外 (部分的な破坏状態を再現)。
  4. 失敗時は restore_from_backup で元に戻し、バイト単位で一致を確認する。
  5. すべて成功したら "rollback ok" を出力して exit 0。

使い方:
  python3 tools/rollback_check.py            # 自己テスト (rollback ok / rollback FAIL)
"""
import filecmp
import os
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
WORKSPACE = os.path.dirname(HERE)
SCRATCH = os.path.join(WORKSPACE, ".harness-scratch")

ORIGINAL = "def compute(x):\n    # 元の安全な実装\n    return x + 1\n"
BROKEN_PARTIAL = "def compute(x):\n    # 修正案の途中まで...\n    return x"  # 適用失敗で残る中途半端な内容


class ApplyError(Exception):
    """修正案の適用に失敗したことを表す例外。"""


def backup_file(path, backup_dir):
    """ファイルを適用前の状態としてバックアップする。バックアップ先パスを返す。"""
    os.makedirs(backup_dir, exist_ok=True)
    dest = os.path.join(backup_dir, os.path.basename(path) + ".bak")
    shutil.copy2(path, dest)
    if not filecmp.cmp(path, dest, shallow=False):
        raise ApplyError("backup verification failed: %s != %s" % (path, dest))
    return dest


def apply_fix(path, new_content, fail_after_write=False):
    """修正案をファイルに適用する。

    fail_after_write=True の場合は途中で例外を出し、部分的に壊れた状態を残す。
    """
    if fail_after_write:
        with open(path, "w", encoding="utf-8") as f:
            f.write(BROKEN_PARTIAL)
        # 適用中に失敗 (例: コンパイルエラー検知)
        raise ApplyError("simulated failure during fix apply")
    with open(path, "w", encoding="utf-8") as f:
        f.write(new_content)


def restore_from_backup(path, backup_path):
    """バックアップから元の内容に戻す。"""
    shutil.copy2(backup_path, path)


def run_self_test():
    """バックアップ→適用失敗→復元のサイクルを検証する。失敗時は False。"""
    os.makedirs(SCRATCH, exist_ok=True)
    work_dir = os.path.join(SCRATCH, "rollback_check_selftest")
    backup_dir = os.path.join(work_dir, "backup")
    target = os.path.join(work_dir, "target.py")

    # クリーンな状態から開始 (前回失敗の残留を残さない)
    shutil.rmtree(work_dir, ignore_errors=True)
    os.makedirs(work_dir)

    steps = []

    def check(name, ok):
        steps.append((name, ok))
        print("  [%s] %s" % ("PASS" if ok else "FAIL", name))
        return ok

    # 1. 変更対象ファイルを用意
    with open(target, "w", encoding="utf-8") as f:
        f.write(ORIGINAL)
    check("target file created", os.path.isfile(target))

    # 2. 適用前にバックアップ
    backup_path = backup_file(target, backup_dir)
    check("backup created and verified", os.path.isfile(backup_path))

    # 3. 正常系の適用 (成功する場合)
    try:
        apply_fix(target, ORIGINAL + "\n# patched\n")
        ok_fix = "patched" in open(target, encoding="utf-8").read()
        check("normal apply succeeds", ok_fix)
        # 正常系後なので元に戻してやり直す
        restore_from_backup(target, backup_path)
    except ApplyError as e:
        check("normal apply succeeds (%s)" % e, False)

    # 4. 失敗系: 適用失敗 → 中途半端な状態になる
    failed = False
    try:
        apply_fix(target, "should not be here", fail_after_write=True)
    except ApplyError:
        failed = True
    check("failed apply raises ApplyError", failed)
    partial = open(target, encoding="utf-8").read()
    check("file left partially broken after failed apply", partial == BROKEN_PARTIAL)

    # 5. ロールバック: バックアップから元に戻す
    restore_from_backup(target, backup_path)
    restored = open(target, encoding="utf-8").read()
    check("rollback restores original content", restored == ORIGINAL)
    check("rollback matches backup byte-for-byte",
          filecmp.cmp(target, backup_path, shallow=False))

    # 6. バックアップが intact のまま残っていること (再ロールバック可能)
    check("backup still intact after rollback",
          open(backup_path, encoding="utf-8").read() == ORIGINAL)

    # 後片付け (scratch 内の自分のテストディレクトリのみ)
    shutil.rmtree(work_dir, ignore_errors=True)

    return all(ok for _, ok in steps)


def main():
    print("rollback_check: backup / failed-apply / restore self-test")
    ok = run_self_test()
    if ok:
        print("rollback ok")
        return 0
    print("rollback FAIL")
    return 1


if __name__ == "__main__":
    sys.exit(main())
