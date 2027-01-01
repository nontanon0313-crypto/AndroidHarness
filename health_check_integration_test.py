# 健康状態確認スクリプトの統合テスト: 「ファイル存在確認」と「Python文法バリデーション」の個別スクリプトを呼び出し、期待どおり OK / エラーを返すかを検証する
"""health_check_integration_test.py — ヘルスチェック系スクリプトの統合テスト。

検証する対象:
  1. self/health_check_files.py    : ファイル存在確認
  2. syntax_checker.py             : Python 文法バリデーション

各スクリプトをサブプロセスとして個別に呼び出し、
  - 正常ケース: 終了コード 0 かつ出力に OK を含む
  - 異常ケース: 終了コード 非 0 かつエラー出力を含む
を確認する。全ケースが期待通りなら「OK」を出力して終了コード 0 で終わる。

実行方法: python3 health_check_integration_test.py
"""

import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
HEALTH_FILES_SCRIPT = ROOT / "self" / "health_check_files.py"
SYNTAX_SCRIPT = ROOT / "syntax_checker.py"

PASS_COUNT = 0
FAIL_MESSAGES = []


def run_script(args):
    return subprocess.run(
        [sys.executable] + args,
        cwd=ROOT,
        capture_output=True,
        text=True,
        timeout=120,
    )


def check(label, ok, detail=""):
    """結果を記録し、失敗時はメッセージを保存する。"""
    global PASS_COUNT
    if ok:
        PASS_COUNT += 1
        print(f"  [PASS] {label}")
    else:
        detail_str = f" ({detail})" if detail else ""
        FAIL_MESSAGES.append(f"{label}{detail_str}")
        print(f"  [FAIL] {label}{detail_str}")


def test_file_existence_ok():
    print("[1] ファイル存在確認: 正常ケース（全項目が存在 → OK）")
    r = run_script([str(HEALTH_FILES_SCRIPT)])
    check(
        "健康チェックが exit 0 で OK を出力する",
        r.returncode == 0 and "OK" in r.stdout,
        f"exit={r.returncode}, out={r.stdout.strip()!r}, err={r.stderr.strip()!r}",
    )


def test_syntax_ok():
    print("[2] Python文法バリデーション: 正常ケース（構文正しい .py → OK）")
    with tempfile.TemporaryDirectory(dir=ROOT / ".harness-scratch") as td:
        good = Path(td) / "good.py"
        good.write_text("def ok(x):\n    return x + 1\n", encoding="utf-8")
        r = run_script([str(SYNTAX_SCRIPT), str(good)])
        check(
            "構文正しいファイルが exit 0 で OK を出力する",
            r.returncode == 0 and "OK" in r.stdout,
            f"exit={r.returncode}, out={r.stdout.strip()!r}, err={r.stderr.strip()!r}",
        )


def test_syntax_error():
    print("[3] Python文法バリデーション: 異常ケース（構文エラー → 非 0 とエラー出力）")
    with tempfile.TemporaryDirectory(dir=ROOT / ".harness-scratch") as td:
        bad = Path(td) / "bad.py"
        bad.write_text("def broken(:\n    pass\n", encoding="utf-8")
        r = run_script([str(SYNTAX_SCRIPT), str(bad)])
        check(
            "構文エラーファイルが非 0 でエラー出力を行う",
            r.returncode != 0 and ("ERROR" in r.stdout.upper() or "error" in r.stdout.lower() or r.stderr.strip()),
            f"exit={r.returncode}, out={r.stdout.strip()!r}, err={r.stderr.strip()!r}",
        )


def test_syntax_missing_path():
    print("[4] Python文法バリデーション: 異常ケース（存在しないパス → 非 0 とエラー出力）")
    missing = Path(".harness-scratch") / "health_check_nonexistent_target.py"
    r = run_script([str(SYNTAX_SCRIPT), str(missing)])
    check(
        "存在しないパスが非 0 を返す",
        r.returncode != 0,
        f"exit={r.returncode}, out={r.stdout.strip()!r}, err={r.stderr.strip()!r}",
    )


def main():
    print("=== 健康状態確認スクリプト統合テスト ===")

    if not HEALTH_FILES_SCRIPT.is_file():
        print(f"ヘルスチェック対象スクリプトが見つかりません: {HEALTH_FILES_SCRIPT}")
        return 1
    if not SYNTAX_SCRIPT.is_file():
        print(f"文法バリデーション対象スクリプトが見つかりません: {SYNTAX_SCRIPT}")
        return 1

    (ROOT / ".harness-scratch").mkdir(exist_ok=True)

    test_file_existence_ok()
    test_syntax_ok()
    test_syntax_error()
    test_syntax_missing_path()

    print("=== 結果 ===")
    if FAIL_MESSAGES:
        for msg in FAIL_MESSAGES:
            print(f"  [FAIL] {msg}")
        print(f"FAILED: {len(FAIL_MESSAGES)} case(s) failed, {PASS_COUNT} passed")
        return 1
    print(f"OK: all {PASS_COUNT} integration cases passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
