# 役割: 指定したテストファイル(unittest 形式)を実行し、結果を文字列で返す最小テストランナー
import subprocess
import sys


def run_test_file(path: str, timeout: int = 120) -> str:
    """指定パスのテストファイルを `python3 -m unittest` で実行し、結果文字列を返す。"""
    cmd = [sys.executable, "-m", "unittest", path]
    try:
        proc = subprocess.run(
            cmd,
            capture_output=True,
            text=True,
            timeout=timeout,
            cwd=".",
        )
    except FileNotFoundError:
        return "ERROR: python3 が見つかりません"
    except subprocess.TimeoutExpired:
        return f"ERROR: タイムアウト ({timeout}秒) で打ち切りました: {path}"

    output = (proc.stdout or "") + (proc.stderr or "")
    status = "OK" if proc.returncode == 0 else "FAILED"
    return f"[{status}] exit={proc.returncode}\n{output}".strip()


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print("使い方: python3 test_runner_stub.py <test_file.py> [...]")
        sys.exit(1)
    results = [run_test_file(p) for p in sys.argv[1:]]
    text = "\n\n".join(results)
    print(text)
    sys.exit(0 if all(r.startswith("[OK]") for r in results) else 1)
