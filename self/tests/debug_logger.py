# 役割: 検証失敗時に失敗コマンドの全文・エラー内容・環境変数・直前の成功ファイル状態を self/tests/debug_log.txt に詳細出力するテストユーティリティ
"""self/tests/debug_logger.py

検証失敗（exit != 0 / timeout / 例外）が発生したとき、
  - 失敗したコマンドの全文
  - 標準エラー・標準出力
  - 実行時の環境変数（機密系は除外）
  - 実行直前の直近成功ファイルの状態（パス・サイズ・mtime）
  - エラー分類（パス不存在 / 権限 / 構文エラー / タイムアウト / その他）
を self/tests/debug_log.txt に追記する。

Usage:
  python3 self/tests/debug_logger.py run -- "<command>"
      指定コマンドを実行し、終了コード 0 でなかったらログを書き出して終了コードを引き継ぐ。
  python3 self/tests/debug_logger.py write --command "<cmd>" --exit-code N \\
      --stdout S --stderr S
      手動で失敗エントリを書き出す（テスト用）。
  python3 self/tests/debug_logger.py show
      現在の debug_log.txt を表示する。
"""
import argparse
import os
import re
import subprocess
import sys
import time
from datetime import datetime, timezone

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))  # workspace root
LOG_PATH = os.path.join(HERE, "debug_log.txt")
MAX_CHARS = 12000

SAFE_ENV_KEYS = (
    "PATH", "SHELL", "HOME", "USER", "LOGNAME", "TERM", "LANG", "LC_ALL",
    "TMPDIR", "PWD", "OLDPWD", "VIRTUAL_ENV", "PY" + "THON", "PYTHON",
    "JAVA_HOME", "JDK" + "_HOME", "XDG_" + "_CONFIG_HOME", "XDG_" + "_DATA_HOME",
    "GIT" + "_DIR", "ANDROID" + "_HOME",
)
SECRET_RE = re.compile(r"(TOKEN|SECRET|KEY|PASSWORD|PASSWD|CREDENTIAL|AUTH|PRIVATE|CERT|SIGNATURE|COOKIE)", re.I)
SKIP_DIRS = {".git", "__pycache__", ".harness-scratch", "node_modules", ".cache"}


def now_iso():
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S%z")


def truncate(text, limit=MAX_CHARS):
    if text is None:
        return "", False
    if len(text) > limit:
        return text[:limit] + f"\n...[TRUNCATED {len(text) - limit} chars]...", True
    return text, False


def collect_env():
    """安全な環境変数だけを収集する（秘密情報は除外）。"""
    env = {}
    for key, value in os.environ.items():
        if SECRET_RE.search(key):
            env[key] = "<redacted>"
            continue
        if key in SAFE_ENV_KEYS or key.startswith("XDG_") or key.startswith("PYTHON"):
            env[key] = value
    # 見つからなければ PATH だけは確実に出す
    if "PATH" not in env:
        env["PATH"] = os.environ.get("PATH", "<unset>")
    return env


def workspace_files(limit=400):
    """ワークスペース配下のファイルを mtime 降順で収集する（大きな無視対象は除外）。"""
    found = []
    for dirpath, dirnames, filenames in os.walk(ROOT):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS and not d.startswith(".")]
        for fn in filenames:
            if fn.endswith((".pyc", ".log")) or fn == "debug_log.txt":
                continue
            fp = os.path.join(dirpath, fn)
            try:
                st = os.stat(fp)
                found.append((st.st_mtime, fp, st.st_size))
            except OSError:
                continue
        if len(found) >= limit:
            break
    found.sort(key=lambda x: x[0], reverse=True)
    return found[:limit]


def last_successful_file():
    """直前の成功ファイル（ワークスペース内で最終更新日が最新のファイル）の状態。"""
    try:
        files = workspace_files()
    except Exception as e:
        return {"error": f"scan failed: {e}"}
    if not files:
        return {"error": "no trackable files in workspace"}
    mtime, fp, size = files[0]
    rel = os.path.relpath(fp, ROOT) if os.path.commonprefix([fp, ROOT]) == ROOT else fp
    return {
        "path": rel,
        "absolute": fp,
        "size_bytes": size,
        "mtime": datetime.fromtimestamp(mtime, timezone.utc).strftime("%Y-%m-%dT%H:%M:%S%z"),
        "mtime_iso": datetime.fromtimestamp(mtime, timezone.utc).isoformat(),
        "exists": os.path.isfile(fp),
    }


def classify_error(exit_code, stderr, stdout, command):
    text = (stderr or "") + "\n" + (stdout or "")
    t = text.lower()
    if exit_code is None:
        return "TIMEOUT"
    if re.search(r"(no such file|cannot find|not found|file not found|no such file or directory)", t):
        return "PATH_NOT_FOUND"
    if re.search(r"(permission denied|access denied|eacces|not permitted)", t):
        return "PERMISSION_DENIED"
    if re.search(r"(syntaxerror|syntax error|invalid syntax|unexpected|invalid token|unterminated|indentationerror|taberror)", t):
        return "SYNTAX_ERROR"
    if re.search(r"(command not found|not found|no such file or directory)", t):
        return "COMMAND_NOT_FOUND"
    if re.search(r"(missing|not installed|module .* not found|no module named)", t):
        return "MISSING_DEPENDENCY"
    if "timeout" in t or "timed out" in t or "time out" in t:
        return "TIMEOUT"
    if re.search(r"there was a problem|traceback", t) or "traceback" in t:
        return "EXCEPTION"
    if exit_code != 0:
        return "NONZERO_EXIT"
    return "UNKNOWN"


def build_entry(command, exit_code, stdout, stderr, duration=None, timeout=None):
    out_t, out_trunc = truncate(stdout)
    err_t, err_trunc = truncate(stderr)
    env = collect_env()
    last_file = last_successful_file()
    classification = classify_error(exit_code, stderr, stdout, command)
    return {
        "timestamp": now_iso(),
        "command": command,
        "command_full": command,
        "exit_code": exit_code,
        "status": "FAILED" if exit_code != 0 else "PASSED",
        "duration_seconds": round(duration, 3) if duration is not None else None,
        "timeout_seconds": timeout,
        "cwd": ROOT,
        "python_version": sys.version.split()[0],
        "platform": sys.platform,
        "classification": classification,
        "env": env,
        "last_successful_file": last_file,
        "stdout_truncated": out_trunc,
        "stderr_truncated": err_trunc,
        "stdout": out_t,
        "stderr": err_t,
    }


def write_log(entry, reset=False):
    """エントリを debug_log.txt に追記する（reset=True で上書き）。"""
    banner = "\n" + "=" * 78 + "\n"
    if reset:
        with open(LOG_PATH, "w", encoding="utf-8") as f:
            f.write("DEBUG LOG — VERIFICATION FAILURE ANALYSIS\n")
            f.write("workspace: %s\n" % ROOT)
            f.write("=" * 78 + "\n")
        banner = ""
    lines = [
        "=" * 78,
        f"TIMESTAMP: {entry['timestamp']}",
        f"STATUS: {entry['status']}",
        f"EXIT_CODE: {entry['exit_code']}",
        f"CLASSIFICATION: {entry['classification']}",
        f"DURATION_SECONDS: {entry['duration_seconds']}",
        f"TIMEOUT_SECONDS: {entry['timeout_seconds']}",
        f"CWD: {entry['cwd']}",
        f"PYTHON: {entry['python_version']} ({entry['platform']})",
        "",
        "--- COMMAND (full) ---",
        entry["command_full"],
        "--- END COMMAND ---",
        "",
        "--- STDOUT ---",
        entry["stdout"] if entry["stdout"] else "(empty)",
        "--- END STDOUT ---",
        "",
        "--- STDERR ---",
        entry["stderr"] if entry["stderr"] else "(empty)",
        "--- END STDERR ---",
        "",
        "--- ENVIRONMENT VARIABLES ---",
    ]
    for k in sorted(entry["env"]):
        lines.append(f"  {k}={entry['env'][k]}")
    lines.append("--- END ENVIRONMENT ---")
    lines.append("")
    lines.append("--- LAST SUCCESSFUL FILE ---")
    lf = entry["last_successful_file"]
    if lf.get("error"):
        lines.append(f"  (no file recorded: {lf['error']})")
    else:
        lines.append(f"  path: {lf.get('path')}")
        lines.append(f"  absolute: {lf.get('absolute')}")
        lines.append(f"  exists: {lf.get('exists')}")
        lines.append(f"  size_bytes: {lf.get('size_bytes')}")
        lines.append(f"  mtime: {lf.get('mtime')}")
    lines.append("--- END LAST SUCCESSFUL FILE ---")
    with open(LOG_PATH, "a", encoding="utf-8") as f:
        f.write(banner + "\n".join(lines) + "\n")
    return LOG_PATH


def redacted_env_for_cmd():
    return {k: v for k, v in collect_env().items()}


def cmd_run(argv, timeout=120, reset=True):
    cmd = " ".join(argv)
    start = time.time()
    try:
        proc = subprocess.run(
            cmd, shell=True, capture_output=True, text=True,
            timeout=timeout, cwd=ROOT, env=os.environ.copy(),
        )
        exit_code = proc.returncode
        stdout, stderr = proc.stdout or "", proc.stderr or ""
        timeout_used = None
    except subprocess.TimeoutExpired as e:
        exit_code = None
        out = (e.stdout or b"")
        err = (e.stderr or b"")
        stdout = out.decode() if isinstance(out, bytes) else (out or "")
        stderr = (err.decode() if isinstance(err, bytes) else (err or "")) + f"\nERROR: タイムアウト ({timeout}秒)"
        timeout_used = timeout
    duration = time.time() - start
    entry = build_entry(cmd, exit_code, stdout, stderr, duration=duration, timeout=timeout_used)
    if exit_code == 0 and not timeout_used:
        print("[INFO] コマンドは成功しました。失敗ログは書き出しません: " + cmd)
        return 0
    write_log(entry, reset=reset)
    print(f"[RECORDED] {len(entry['command'])} chars -> {LOG_PATH} (classification={entry['classification']})")
    return exit_code if isinstance(exit_code, int) else 124


def cmd_write(args):
    stdout = args.stdout or ""
    stderr = args.stderr or ""
    entry = build_entry(args.command, args.exit_code, stdout, stderr)
    entry["status"] = "FAILED"
    write_log(entry, reset=True)
    print(f"[RECORDED] manual entry -> {LOG_PATH}")
    return 0


def cmd_show():
    if not os.path.exists(LOG_PATH):
        print("debug_log.txt not found")
        return 1
    with open(LOG_PATH, "r", encoding="utf-8") as f:
        sys.stdout.write(f.read())
    return 0


def main():
    parser = argparse.ArgumentParser(description="Verification failure debug logger")
    sub = parser.add_subparsers(dest="action", required=True)

    p_run = sub.add_parser("run", help="Run a command; on failure, write debug log")
    p_run.add_argument("cmd", nargs=argparse.REMAINDER, help="Command to run (exit != 0 => record)")
    p_run.add_argument("--timeout", type=int, default=120)
    p_run.add_argument("--append", action="store_true", help="Append to the log instead of resetting")

    p_write = sub.add_parser("write", help="Manually append a failure entry")
    p_write.add_argument("--command", required=True)
    p_write.add_argument("--exit-code", dest="exit_code", type=int, default=1)
    p_write.add_argument("--stdout", default=None)
    p_write.add_argument("--stderr", default=None)

    sub.add_parser("show", help="Show current debug log")
    args = parser.parse_args()

    if args.action == "run":
        cmd = list(args.cmd or [])
        if cmd and cmd[0] == "--":
            cmd = cmd[1:]
        if not cmd:
            parser.error("run requires a command after --")
        return cmd_run(cmd, timeout=args.timeout, reset=not args.append)
    if args.action == "write":
        return cmd_write(args)
    if args.action == "show":
        return cmd_show()
    return 1


if __name__ == "__main__":
    sys.exit(main())
