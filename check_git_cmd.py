# gitコマンドが利用可能かを確認するスクリプト（コマンド不足による検証失敗を防ぐ）
import shutil
import subprocess
import sys


def main() -> int:
    path = shutil.which("git")
    if path is None:
        print("git: NOT FOUND (gitコマンドが見つかりません)")
        return 1

    print(f"git: found at {path}")

    try:
        result = subprocess.run(
            ["git", "--version"],
            capture_output=True,
            text=True,
            timeout=10,
        )
        if result.returncode == 0:
            print(result.stdout.strip())
        else:
            print(f"git found but 'git --version' failed: rc={result.returncode}")
            return 1
    except Exception as exc:  # noqa: BLE001
        print(f"git found but running 'git --version' raised: {exc}")
        return 1

    print("git command is available")
    return 0


if __name__ == "__main__":
    sys.exit(main())
