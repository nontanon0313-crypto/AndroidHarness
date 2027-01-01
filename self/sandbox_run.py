# sandbox_run.py: 実行前後の作業場所のスナップショットを取り、ファイル単位の変化（追加/消滅/size変更）を報告する道具。
import argparse
import os
import shutil
import subprocess
import sys
import time

SCRATCH_DIRNAME = ".harness-scratch"


def snapshot(root):
    """root 以下の全ファイルの相対パス -> (サイズ, 更新時刻) の辞書を作る。"""
    state = {}
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d != "__pycache__"]
        for name in filenames:
            full = os.path.join(dirpath, name)
            rel = os.path.relpath(full, root)
            try:
                st = os.stat(full)
                state[rel] = (st.st_size, st.st_mtime)
            except OSError:
                state[rel] = (None, None)
    return state


def compare(before, after):
    """2 つのスナップショットを比べ、(追加, 消滅, 変更, 不変件数) を返す。

    変更は (パス, 前サイズ, 後サイズ) のリスト。
    """
    added = sorted(set(after) - set(before))
    removed = sorted(set(before) - set(after))
    changed = []
    unchanged = 0
    for path in sorted(set(before) & set(after)):
        b = before[path]
        a = after[path]
        if b[0] != a[0]:
            changed.append((path, b[0], a[0]))
        else:
            unchanged += 1
    return added, removed, changed, unchanged


def format_report(added, removed, changed, unchanged):
    lines = []
    lines.append("=== ファイル変化レポート ===")
    lines.append("追加: %d 件" % len(added))
    for p in added:
        lines.append("  + %s" % p)
    lines.append("消滅: %d 件" % len(removed))
    for p in removed:
        lines.append("  - %s" % p)
    lines.append("サイズ変更: %d 件" % len(changed))
    for p, bs, as_ in changed:
        lines.append("  ~ %s (%s -> %s bytes)" % (p, bs, as_))
    lines.append("不変: %d 件" % unchanged)
    return "\n".join(lines)


def run_command(cmd, cwd):
    """命令を shell で実行し、終了コードを返す。出力はそのまま流す。"""
    try:
        return subprocess.call(cmd, shell=True, cwd=cwd)
    except Exception as exc:  # 命令実行自体の失敗も報告として残す
        sys.stderr.write("命令実行に失敗しました: %r\n" % (exc,))
        return 127


def sandbox_run(cmd, target_dir):
    """target_dir を命令実行前後でスナップショットし、変化を報告して返す。"""
    before = snapshot(target_dir)
    rc = run_command(cmd, target_dir)
    after = snapshot(target_dir)
    added, removed, changed, unchanged = compare(before, after)
    print(format_report(added, removed, changed, unchanged))
    print("命令の終了コード: %d" % rc)
    return added, removed, changed, unchanged, rc


def make_sample_tree(root):
    """自己テスト用の見本ツリーを作る。"""
    os.makedirs(os.path.join(root, "sub"), exist_ok=True)
    with open(os.path.join(root, "a.txt"), "w") as f:
        f.write("hello")
    with open(os.path.join(root, "sub", "b.txt"), "w") as f:
        f.write("keep me")


def self_test():
    """内蔵の見本を比べ、期待どおりの変化を検出できたら SANDBOX_OK と印字する。"""
    base = os.path.join(os.getcwd(), SCRATCH_DIRNAME)
    os.makedirs(base, exist_ok=True)
    workdir = os.path.join(base, "sandbox_selftest_%d" % int(time.time() * 1000))
    try:
        make_sample_tree(workdir)
        before = snapshot(workdir)

        # 見本の変化を作る: 1 件追加、1 件消滅、1 件サイズ変更、1 件不変
        with open(os.path.join(workdir, "c.txt"), "w") as f:
            f.write("new file")
        os.remove(os.path.join(workdir, "a.txt"))
        with open(os.path.join(workdir, os.path.join("sub", "b.txt")), "w") as f:
            f.write("keep me and more")

        after = snapshot(workdir)
        added, removed, changed, unchanged = compare(before, after)

        checks = []
        checks.append(("追加の検出", added == ["c.txt"]))
        checks.append(("消滅の検出", removed == ["a.txt"]))
        checks.append(("サイズ変更の検出",
                       len(changed) == 1
                       and changed[0][0] == os.path.join("sub", "b.txt")
                       and changed[0][1] == 7
                       and changed[0][2] == 16))
        checks.append(("不変の検出", unchanged == 0))

        # 比較関数の基本性質: 同一スナップショット同士は差分ゼロ
        same_added, same_removed, same_changed, same_unchanged = compare(before, before)
        checks.append(("同一比較は差分ゼロ",
                       same_added == [] and same_removed == []
                       and same_changed == [] and same_unchanged == 2))

        report = format_report(added, removed, changed, unchanged)
        checks.append(("レポートに全種別が載る",
                       "追加" in report and "消滅" in report and "サイズ変更" in report))

        # 命令実行の往復: コマンドを渡して実際に変化が報告されるか
        cmd_dir = os.path.join(workdir, "cmdwork")
        os.makedirs(cmd_dir, exist_ok=True)
        with open(os.path.join(cmd_dir, "start.txt"), "w") as f:
            f.write("x")
        old_cwd = os.getcwd()
        try:
            os.chdir(workdir)
            sys.stdout = _QuietStdout()
            _added, _removed, _changed, _unchanged, rc = sandbox_run(
                "printf abc > made_by_cmd.txt", cmd_dir)
            sys.stdout = sys.__stdout__
        finally:
            os.chdir(old_cwd)
        checks.append(("命令実行で追加ファイルが報告される",
                       rc == 0 and "made_by_cmd.txt" in _added))

        all_ok = True
        for name, ok in checks:
            print("[%s] %s" % ("PASS" if ok else "FAIL", name))
            if not ok:
                all_ok = False
        total = len(checks)
        passed = sum(1 for _, ok in checks if ok)
        print("PASS %d/%d" % (passed, total))
        if all_ok:
            print("SANDBOX_OK")
        return 0 if all_ok else 1
    finally:
        shutil.rmtree(workdir, ignore_errors=True)


class _QuietStdout:
    """命令実行部分の標準出力を一時的に吞むための simple ダミー。"""

    def write(self, text):
        return len(text)

    def flush(self):
        pass


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="実行前後で作業場所のファイル変化を比べる道具")
    parser.add_argument("--self-test", action="store_true",
                        help="内蔵の見本を自分で比べ、SANDBOX_OK と印字する")
    parser.add_argument("--dir", default=".",
                        help="変化を監視する作業場所（既定: カレントディレクトリ）")
    parser.add_argument("command", nargs="*",
                        help="実行する命令（省略すると比較の報告のみ）")
    args = parser.parse_args(argv)

    if args.self_test:
        return self_test()

    target = os.path.abspath(args.dir)
    if not os.path.isdir(target):
        sys.stderr.write("作業場所が存在しません: %s\n" % target)
        return 2

    if args.command:
        cmd = " ".join(args.command)
        sandbox_run(cmd, target)
        return 0

    # 命令なし: 現在との比較はできないので、スナップショットの例を 1 回表示
    state = snapshot(target)
    print("スナップショット (%s): %d ファイル" % (target, len(state)))
    for rel, (size, _) in sorted(state.items()):
        print("  %s (%s bytes)" % (rel, size))
    return 0


if __name__ == "__main__":
    sys.exit(main())
