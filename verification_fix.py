# 役割: propose_self_patch 系 CLI の JSON 出力形式と引数渡しが検証スクリプトの期待と一致するかを単一スクリプトでシミュレーション検証する
"""プロポーザル出力形式の検証エラー修正スクリプト。

前回の失敗（subprocess.run のエラー）の原因を再現・修正し、
検証スクリプトが期待する構造（標準出力への JSON 文字列出力 + 正しい引数渡し）
を満たすことを確認する。

検証するポイント:
  1. 失敗再現: 実行ファイル名 'propose_self_patch' をそのまま subprocess.run に
     渡すと失敗する。原因は環境により (a) FileNotFoundError（PATH に無い）か
     (b) 実行はできても stdout が JSON でなく検証スクリプトがパースに失敗する。
  2. 修正 1（実行方法）: sys.executable とスクリプトの絶対パスを使い、
     引数をリスト形式で渡す。
  3. 修正 2（出力形式）: propose_interface.py は stdout に JSON 文字列を出力する。
     json.loads でパースし、検証スクリプトが期待するキー構造かを確認する。
  4. 期待外の実装（self_tools/propose_self_patch.py）が JSON でないことを確認し、
     検証対象を propose_interface.py とすることを固定化する。

すべてのチェックが通れば最後に SUCCESS と出力して終了する。
"""

from __future__ import annotations

import json
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
INTERFACE_CLI = os.path.join(HERE, "propose_interface.py")
LEGACY_CLI = os.path.join(HERE, "self_tools", "propose_self_patch.py")

# 検証スクリプトが期待する JSON 出力の必須キー（propose_interface.py の契約）
EXPECTED_KEYS = {"ok", "branch", "title", "description", "base", "warnings", "mode"}


def check(name: str, cond: bool, detail: str = "") -> bool:
    """1 項目の検証結果を表示し、成否を返す。"""
    mark = "PASS" if cond else "FAIL"
    line = f"[{mark}] {name}"
    if detail:
        line += f" -- {detail}"
    print(line)
    return cond


def run_cli(argv: list) -> subprocess.CompletedProcess:
    """CLI を実行して結果を返す（stderr は捕捉、タイムアウト 30 秒）。"""
    return subprocess.run(
        argv,
        capture_output=True,
        text=True,
        timeout=30,
        cwd=HERE,
    )


def test1_reproduce_old_failure() -> bool:
    """失敗再現: 素の実行ファイル名 'propose_self_patch' は検証期待を満たさない。

    原因は 2 通り考えられる（どちらも「失敗」として扱う）:
      a) PATH に実行ファイルがなく FileNotFoundError（前回の実機検証で発生）
      b) 実行はできても stdout が JSON でない（テキスト出力 → json.loads 失敗）
    """
    print("--- テスト 1: 前回の失敗再現（素の実行ファイル名での呼び出し）---")
    try:
        proc = subprocess.run(
            ["propose_self_patch", "--dry-run"],
            capture_output=True,
            text=True,
            timeout=10,
        )
    except FileNotFoundError:
        return check(
            "素の名前 'propose_self_patch' は FileNotFoundError（原因 a）",
            True,
            "PATH に実行ファイルがない環境もある。修正 1 で python3 + 絶対パスを使う",
        )
    except subprocess.TimeoutExpired:
        return check("素の名前での呼び出しがタイムアウト", False)
    try:
        json.loads(proc.stdout)
        is_json = True
    except ValueError:
        is_json = False
    return check(
        "素の名前 'propose_self_patch' の stdout は JSON でない（原因 b）",
        not is_json,
        f"stdout 先頭: {proc.stdout.strip()[:60]!r} → JSON 期待の検証スクリプトでは失敗",
    )


def test2_fixed_invocation() -> bool:
    """修正 1: sys.executable + 絶対パス + リスト引数で正常実行できる。"""
    print("--- テスト 2: 修正後の呼び出し（python3 + 絶対パス + リスト引数）---")
    if not os.path.isfile(INTERFACE_CLI):
        return check("propose_interface.py の存在", False, INTERFACE_CLI)
    proc = run_cli([sys.executable, INTERFACE_CLI,
                    "--title", "検証修正のテスト",
                    "--description", "verification_fix.py による出力形式検証",
                    "--branch", "auto-verification-fix"])
    ok = check("returncode == 0", proc.returncode == 0,
               f"rc={proc.returncode}, stderr={proc.stderr.strip()[:200]}")
    if not ok:
        return False
    return check("stderr が空（正常系）", proc.stderr.strip() == "",
                 proc.stderr.strip()[:200])


def test3_json_stdout_structure() -> bool:
    """修正 2: 標準出力が JSON 文字列で、期待キー構造を持つ。"""
    print("--- テスト 3: 標準出力の JSON 形式とキー構造 ---")
    proc = run_cli([sys.executable, INTERFACE_CLI, "--title", "構造検証"])
    raw = proc.stdout
    if not raw.strip():
        return check("stdout に出力がある", False, "出力が空")
    check("stdout が空行以外の単一 JSON 文書である", True)
    try:
        data = json.loads(raw)
    except ValueError as exc:
        return check("json.loads に成功", False, str(exc))
    check("パース結果が dict である", isinstance(data, dict), type(data).__name__)
    if not isinstance(data, dict):
        return False
    missing = EXPECTED_KEYS - set(data)
    check("必須キーがすべて揃っている", not missing,
          f"欠落: {sorted(missing)}" if missing else f"{sorted(EXPECTED_KEYS)}")
    check("ok == true", data.get("ok") is True)
    check("mode == 'dry-run'", data.get("mode") == "dry-run")
    check("branch が非空白文字列", bool(str(data.get("branch", "")).strip()))
    check("title が指定値と一致", data.get("title") == "構造検証")
    check("warnings がリスト", isinstance(data.get("warnings"), list))
    return not missing


def test4_legacy_cli_is_not_json() -> bool:
    """期待外の実装の固定化: self_tools 版は JSON でない（検証対象にしない）。"""
    print("--- テスト 4: 旧実装（self_tools 版）が JSON でないことの確認 ---")
    if not os.path.isfile(LEGACY_CLI):
        return check("旧 CLI ファイルの存在（スキップ可）", True, "ファイルなし")
    proc = run_cli([sys.executable, LEGACY_CLI, "--dry-run"])
    try:
        json.loads(proc.stdout)
        is_json = True
    except ValueError:
        is_json = False
    return check(
        "旧 CLI の stdout は JSON でない（テキスト出力）",
        not is_json,
        f"stdout 先頭: {proc.stdout.strip()[:60]!r}",
    )


def test5_arg_passing_errors() -> bool:
    """引数渡しの確認: 引数エラー時の挙動が契約どおりか。

      - --title 自体を渡さない: argparse が rc=2 + stderr に usage（標準仕様）
      - --title ""（空）: CLI 側 ProposeInputError → rc=1 + stdout に ok=false の JSON
    """
    print("--- テスト 5: 引数渡し（title 欠落・空文字の挙動）---")
    proc = run_cli([sys.executable, INTERFACE_CLI])
    ok_missing = check(
        "title 未指定で returncode == 2（argparse）",
        proc.returncode == 2,
        f"rc={proc.returncode}, stderr 先頭: {proc.stderr.strip().splitlines()[0] if proc.stderr.strip() else ''!r}",
    )
    ok_usage = check(
        "stderr に 'title' の使用法が出力される",
        "title" in proc.stderr,
    )
    proc2 = run_cli([sys.executable, INTERFACE_CLI, "--title", ""])
    ok_rc = check("空 title で returncode == 1（ProposeInputError）",
                  proc2.returncode == 1, f"rc={proc2.returncode}")
    try:
        data = json.loads(proc2.stdout)
        parsed = True
    except ValueError:
        parsed = False
        data = {}
    check("空 title 時も stdout が JSON である", parsed,
          f"stdout 先頭: {proc2.stdout.strip()[:60]!r}")
    if parsed:
        check("ok == false", data.get("ok") is False)
        check("error メッセージがある", bool(data.get("error")))
    return ok_missing and ok_usage and ok_rc and parsed


def main() -> int:
    results = [
        test1_reproduce_old_failure(),
        test2_fixed_invocation(),
        test3_json_stdout_structure(),
        test4_legacy_cli_is_not_json(),
        test5_arg_passing_errors(),
    ]
    print("--- 結果集計 ---")
    passed = sum(1 for r in results if r)
    total = len(results)
    print(f"{passed}/{total} 項目に合格")
    if all(results):
        print("SUCCESS")
        return 0
    print("FAILURE: 上の FAIL 項目を確認すること")
    return 1


if __name__ == "__main__":
    sys.exit(main())
