#!/usr/bin/env python3
# unittest の実行結果（OK / FAILED / ERROR）を判定して終了コードを返すスクリプト
"""
python3 -m unittest の出力を読み取り、成功か失敗かを判定する。

使い方:
    python3 -m unittest ... 2>&1 | python3 scripts/test_result_parser.py
    python3 scripts/test_result_parser.py result.txt   # ファイルから読み取り

終了コード:
    0 = 全テスト成功（OK）
    1 = 失敗あり（FAILED / FAIL / ERROR あり、または判定不能）
"""
import re
import sys


def classify(output: str) -> tuple[str, int]:
    """unittest の出力文字列を (判定ラベル, 失敗数) に分類する。

    判定ルール:
      - "FAILED (" があれば FAILED（失敗数つきの正常な失敗出力）
      - "OK" が standalone であれば OK（"OK (skipped=..." も OK 扱い）
      - どの結果行もない出力は INCONCLUSIVE（判定不能）→ 失敗として扱う
    """
    #unittest の結果行の典型例:
    #  OK / OK (skipped=1)
    #  FAILED (failures=2, errors=1)
    #  FAILED (tests=1)
    if re.search(r"^FAILED\b", output, re.MULTILINE):
        m = re.search(r"FAILED\s*\(([^)]*)\)", output)
        count = 0
        if m:
            for part in m.group(1).split(","):
                num = re.search(r"(\d+)", part)
                if num:
                    count += int(num.group(1))
        return "FAILED", count if count > 0 else 1
    if re.search(r"^OK\b", output, re.MULTILINE):
        return "OK", 0
    return "INCONCLUSIVE", 1


def main(argv: list[str]) -> int:
    if len(argv) > 1:
        # ファイルパスが指定されればそれを読み取る
        try:
            with open(argv[1], encoding="utf-8") as f:
                output = f.read()
        except OSError as e:
            print(f"ファイル読み取りエラー: {e}", file=sys.stderr)
            return 1
    else:
        # 標準入力から読み取る（パイプ経由を想定）
        output = sys.stdin.read()

    verdict, fail_count = classify(output)

    # 判定の内訳を結果行のみ表示（混ざったログでも確認しやすくする）
    result_lines = [
        ln for ln in output.splitlines()
        if re.match(r"^(OK|FAILED|Ran|ERROR|FAIL:)", ln)
    ]
    if result_lines:
        print("結果行:")
        for ln in result_lines:
            print(f"  {ln}")

    print(f"判定: {verdict}")
    if verdict == "FAILED":
        print(f"失敗数: {fail_count}")

    if verdict == "OK":
        return 0
    if verdict == "INCONCLUSIVE":
        print("警告: 結果行（OK/FAILED）が見つかりません。", file=sys.stderr)
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
