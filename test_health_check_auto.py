# 役割: self/health_check.py が「OK」を出力するかを別スクリプトから自動判定するテスト（PASS/FAIL を出力し、検証失敗を防ぐ基盤）。
"""test_health_check_auto.py — 健康状態確認スクリプトの自動実行テスト。

self/health_check.py をサブプロセスとして実行し、標準出力に「OK」が
含まれるかを自動判定する。判定方法は完了検証コマンドと同一
（stdout を解析する。終了コードには依存しない）。

テスト内容:
  [1] self/health_check.py が存在する
  [2] health_check.py 実行時に OK が出力される（検証コマンドと同一判定）
  [3] 出力の最終行が OK である（より厳しい規約チェック）
  [4] 判定関数の自己点検: NG を出すスクリプトを正しく検出できる
      （誤 PASS を防ぐ、検証失敗防止基盤としての自己確認）

実行方法: python3 test_health_check_auto.py
成功時: 最終行に PASS を出力し終了コード 0
失敗時: 最終行に FAIL と理由を出力し終了コード 1
"""

import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
HEALTH_CHECK = ROOT / "self" / "health_check.py"
SCRATCH = ROOT / ".harness-scratch"


def python_cmd():
    """検証コマンドどおり python3 を使い、無い場合のみ現行実行環境にフォールバック。"""
    return "python3" if shutil.which("python3") else sys.executable


def run_health_check():
    """完了検証コマンドと同じ形で health_check.py を実行して結果を返す。"""
    return subprocess.run(
        [python_cmd(), "self/health_check.py"],
        cwd=str(ROOT),
        capture_output=True,
        text=True,
        timeout=300,
    )


def judge_ok(result):
    """判定: 標準出力に「OK」を含む（終了コードには依存しない）。"""
    return "OK" in (result.stdout or "")


def judge_last_line_ok(result):
    """より厳しい判定: 標準出力の最後の非空行が「OK」。"""
    lines = [ln for ln in (result.stdout or "").splitlines() if ln.strip()]
    return bool(lines) and lines[-1].strip() == "OK"


def main():
    results = []

    def check(label, ok, detail=""):
        results.append((label, ok))
        mark = "PASS" if ok else "FAIL"
        suffix = f" — {detail}" if detail and not ok else ""
        print(f"[{mark}] {label}{suffix}")

    print("=== 健康状態確認スクリプト 自動実行テスト ===")

    # [1] 対象スクリプトの存在
    check("self/health_check.py が存在する", HEALTH_CHECK.is_file(), str(HEALTH_CHECK))

    # [2] 検証コマンドと同一の判定（stdout に OK を含む）
    r = run_health_check()
    check("health_check.py が OK を出力する（検証コマンドと同一判定）",
          judge_ok(r),
          f"stdout={r.stdout.strip()!r} stderr={r.stderr.strip()!r}")

    # [3] 最終行が OK である規約（成功時の規約: 終了 0、最終行 OK）
    check("出力の最終行が OK", judge_last_line_ok(r),
          f"stdout={r.stdout.strip()!r}")

    # [4] 判定関数の自己点検（誤 PASS を防ぐ）
    SCRATCH.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=str(SCRATCH)) as td:
        ng_script = Path(td) / "ng_check.py"
        ng_script.write_text("print('NG: broken')\n", encoding="utf-8")
        rn = subprocess.run([python_cmd(), str(ng_script)],
                            capture_output=True, text=True, timeout=60)
        check("判定関数が NG 出力を正しく検出する（False を返す）",
              not judge_ok(rn),
              f"stdout={rn.stdout.strip()!r}")

        ok_script = Path(td) / "ok_check.py"
        ok_script.write_text("print('files: OK')\nprint('OK')\n", encoding="utf-8")
        ro = subprocess.run([python_cmd(), str(ok_script)],
                            capture_output=True, text=True, timeout=60)
        check("判定関数が OK 出力を正しく受理する（True を返す）",
              judge_ok(ro),
              f"stdout={ro.stdout.strip()!r}")

    failed = [label for label, ok in results if not ok]
    print("=== 結果 ===")
    if failed:
        for label in failed:
            print(f"  [FAIL] {label}")
        print("FAIL")
        return 1
    print(f"PASS: 全 {len(results)} チェック合格")
    return 0


if __name__ == "__main__":
    sys.exit(main())
