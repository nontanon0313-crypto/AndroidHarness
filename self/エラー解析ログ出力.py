# 役割: 検証失敗時に、どのコマンドでどう失敗したかを詳しく記録するエラー解析ログ出力ツール
# 使い方: python3 エラー解析ログ出力.py  （または import して record_failure() を呼ぶ）

import json
import os
import sys
import traceback
from datetime import datetime, timezone

# ログ出力先（self/ ディレクトリ内、このファイルの隣）
BASE_DIR = os.path.dirname(os.path.abspath(__file__))
LOG_PATH = os.path.join(BASE_DIR, "検証失敗ログ.jsonl")
DEBUG_LOG_PATH = os.path.join(BASE_DIR, "debug_log.txt")

MAX_DETAIL_LINES = 50  # 1 failures あたりの記録する stderr/stdout 行数上限


def _now_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def _trim_lines(text: str) -> list:
    """stderr/stdout を行分割して上限行数だけ残す。"""
    if not text:
        return []
    lines = text.strip().splitlines()
    if len(lines) > MAX_DETAIL_LINES:
        return lines[:MAX_DETAIL_LINES] + ["... (truncated)"]
    return lines


def classify_failure(exit_code, stderr_text: str) -> str:
    """失敗原因の簡易分類。"""
    s = (stderr_text or "").lower()
    if exit_code == 127 or "not found" in s or "no such file" in s:
        return "command_or_file_not_found"
    if "permission denied" in s:
        return "permission_denied"
    if "traceback" in s or "error:" in s:
        return "runtime_exception"
    if "timeout" in s or "timed out" in s:
        return "timeout"
    if exit_code != 0:
        return "nonzero_exit"
    return "unknown"


def record_failure(command, exit_code, stdout="", stderr="",
                   task=None, check_name=None, extra=None,
                   log_path=LOG_PATH, debug_path=DEBUG_LOG_PATH):
    """検証失敗 1 件を詳しく記録する。

    引数:
      command    失敗したコマンド（文字列またはリスト）
      exit_code  終了コード
      stdout/stderr コマンドの出力
      task/check_name  どのタスク・どの検証チェックで失敗したか
      extra      追加の辞書（任意）

    出力:
      log_path   JSONL 形式で 1 行追記（機械可読）
      debug_path 人間が読める形式で追記（デバッグ用）
    """
    entry = {
        "timestamp": _now_iso(),
        "event": "検証失敗",
        "command": command,
        "exit_code": exit_code,
        "failure_class": classify_failure(exit_code, stderr),
        "stdout_tail": _trim_lines(stdout),
        "stderr_tail": _trim_lines(stderr),
        "task": task,
        "check": check_name,
        "cwd": os.getcwd(),
    }
    if extra:
        entry["extra"] = extra

    os.makedirs(os.path.dirname(log_path) or ".", exist_ok=True)
    with open(log_path, "a", encoding="utf-8") as f:
        f.write(json.dumps(entry, ensure_ascii=False) + "\n")

    # 人間可読フォーマットも追記
    cmd_str = command if isinstance(command, str) else " ".join(map(str, command or []))
    readable = [
        "=" * 60,
        f"[検証失敗] {entry['timestamp']}",
        f"コマンド: {cmd_str}",
        f"終了コード: {exit_code}",
        f"分類: {entry['failure_class']}",
        f"タスク: {task}",
        f"チェック: {check_name}",
        f"カレントディレクトリ: {entry['cwd']}",
        "--- stderr (抜粋) ---",
    ]
    readable += [f"  {line}" for line in entry["stderr_tail"]] or ["  (なし)"]
    readable += ["--- stdout (抜粋) ---"]
    readable += [f"  {line}" for line in entry["stdout_tail"]] or ["  (なし)"]
    if extra:
        readable += [f"追加情報: {json.dumps(extra, ensure_ascii=False)}"]
    readable.append("")
    with open(debug_path, "a", encoding="utf-8") as f:
        f.write("\n".join(readable) + "\n")

    return entry


def record_exception(exc, command=None, task=None, log_path=LOG_PATH):
    """例外発生時にも失敗記録を残す。"""
    tb_lines = traceback.format_exception(type(exc), exc, exc.__traceback__)
    return record_failure(
        command=command or "(exception)",
        exit_code=1,
        stderr="".join(tb_lines),
        task=task,
        extra={"exception_type": type(exc).__name__},
        log_path=log_path,
        debug_path=DEBUG_LOG_PATH,
    )


def run_command_with_logging(command, task=None, check_name=None, cwd=None, timeout=60):
    """コマンドを実行し、失敗したら record_failure で詳しく記録する。

    成功時は exit_code=0 の entry を返す（失敗詳細は記録しない）。
    """
    import subprocess
    import shlex

    if isinstance(command, str):
        argv = shlex.split(command)
    else:
        argv = list(command)

    try:
        proc = subprocess.run(
            argv, cwd=cwd, capture_output=True, text=True, timeout=timeout
        )
        exit_code, stdout, stderr = proc.returncode, proc.stdout, proc.stderr
    except FileNotFoundError as e:
        entry = record_failure(
            command=command, exit_code=127, stderr=str(e),
            task=task, check_name=check_name,
        )
        return entry
    except subprocess.TimeoutExpired as e:
        entry = record_failure(
            command=command, exit_code=-1,
            stderr=f"timeout after {timeout}s: {e}",
            task=task, check_name=check_name,
        )
        return entry

    if exit_code != 0:
        return record_failure(
            command=command, exit_code=exit_code,
            stdout=stdout, stderr=stderr,
            task=task, check_name=check_name,
        )
    return {
        "timestamp": _now_iso(),
        "event": "検証成功",
        "command": command,
        "exit_code": 0,
    }


def _demo():
    """自己テスト: 失敗を 1 件記録し、ログファイルに書き出せることを確認する。"""
    # 意図的に失敗するコマンドを記録して出力を確認する
    result = run_command_with_logging(
        ["python3", "-c", "import sys; sys.stderr.write('demo error\\n'); sys.exit(3)"],
        task="selftest",
        check_name="demo_failure_check",
    )
    print(f"event={result.get('event')} exit_code={result.get('exit_code')}")
    print(f"classification={result.get('failure_class')}")

    assert os.path.exists(LOG_PATH), "検証失敗ログが作成されていない"
    assert os.path.exists(DEBUG_LOG_PATH), "デバッグログが作成されていない"

    with open(LOG_PATH, encoding="utf-8") as f:
        last = json.loads(f.readlines()[-1])
    assert last["event"] == "検証失敗", "JSONL に検証失敗記録がない"
    assert "demo error" in "\n".join(last["stderr_tail"]), "stderr が記録されていない"

    with open(DEBUG_LOG_PATH, encoding="utf-8") as f:
        debug_text = f.read()
    assert "検証失敗" in debug_text, "デバッグログに検証失敗の記載がない"

    print("OK: 検証失敗ログ出力の動作を確認")
    print(f"  - {LOG_PATH}")
    print(f"  - {DEBUG_LOG_PATH}")


if __name__ == "__main__":
    _demo()
