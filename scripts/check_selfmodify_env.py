# 役割: 手順を試す環境（python3 / git / 書き込み権 / テストの置き場）の在り無を print で確認する道具
import os
import shutil
import subprocess
import sys

WORKSPACE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCRATCH = os.path.join(WORKSPACE, ".harness-scratch")


def check_python3():
    """python3 の版を返す。なければ None。"""
    exe = shutil.which("python3")
    if not exe:
        return None
    try:
        out = subprocess.run(
            ["python3", "--version"],
            capture_output=True, text=True, timeout=10,
        )
        return (out.stdout or out.stderr).strip()
    except Exception:
        return None


def check_git():
    """git の版を返す。なければ None。"""
    if not shutil.which("git"):
        return None
    try:
        out = subprocess.run(
            ["git", "--version"],
            capture_output=True, text=True, timeout=10,
        )
        return out.stdout.strip()
    except Exception:
        return None


def check_write_permission():
    """作業場所（.harness-scratch/）への書き込み権を確かめる。"""
    try:
        os.makedirs(SCRATCH, exist_ok=True)
        probe = os.path.join(SCRATCH, ".check_selfmodify_env_probe")
        with open(probe, "w", encoding="utf-8") as f:
            f.write("probe\n")
        os.remove(probe)
        return True
    except OSError:
        return False


def check_test_location():
    """テストの置き場（tests/ または test/）の在り無。"""
    for name in ("tests", "test"):
        path = os.path.join(WORKSPACE, name)
        if os.path.isdir(path):
            return name
    return None


def main():
    results = []

    py = check_python3()
    if py:
        results.append((True, f"python3: {py}"))
    else:
        results.append((False, "python3: 見つからない（PATH を確認）"))

    git = check_git()
    if git:
        results.append((True, f"git: {git}"))
    else:
        results.append((False, "git: 見つからない"))

    if check_write_permission():
        results.append((True, "write: 作業場所 .harness-scratch/ に書き込み可"))
    else:
        results.append((False, "write: 作業場所への書き込み不可"))

    loc = check_test_location()
    if loc:
        results.append((True, f"tests: テストの置き場 {loc}/ あり"))
    else:
        results.append((False, "tests: テストの置き場（tests/ または test/）なし"))

    all_ok = True
    for ok, line in results:
        print(f"[{'OK' if ok else 'NG'}] {line}")
        all_ok = all_ok and ok

    print("ENV_CHECK: " + ("PASS" if all_ok else "FAIL"))
    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main())
