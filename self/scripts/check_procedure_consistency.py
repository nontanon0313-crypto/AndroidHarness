# 役割: 手順書 3 種が「読む」「直す」「出す」の各要素のキーワードを含んでいるかを確認する簡易チェッカー
#!/usr/bin/env python3
"""手順書の一貫性チェッカー。

self/docs/autonomy/ の手順書 3 種について、
それぞれ必要なキーワード（読む/直す/出す の要素）が含まれているかを
テキスト検索で簡易チェックする。

使い方:
    python3 self/scripts/check_procedure_consistency.py
    python3 self/scripts/check_procedure_consistency.py --verbose

終了コード:
    0 = 全ファイル合格
    1 = 不合格のファイルあり、またはファイルが存在しない
"""

import argparse
import os
import sys

# チェック対象: (ファイルパス, 役割, 必須キーワード)
# 各ファイルはその役割に対応するキーワードを 1 つ以上含む必要がある。
CHECKS = [
    (
        "self/docs/autonomy/READ_SELF_PROCEDURE.md",
        "読む",
        ["読む", "読み", "把握", "確認"],
    ),
    (
        "self/docs/autonomy/MODIFY_SELF_PROCEDURE.md",
        "直す",
        ["直す", "修正", "変更"],
    ),
    (
        "self/docs/autonomy/SUBMIT_FIX_PROCEDURE.md",
        "出す",
        ["出す", "提出", "報告", "提示"],
    ),
]


def check_file(path: str, role: str, keywords: list) -> tuple:
    """1 ファイルをチェックする。

    戻り値: (ok, missing_keywords, found_keyword, error)
    """
    if not os.path.exists(path):
        return False, keywords, None, "ファイルが存在しない"

    try:
        with open(path, "r", encoding="utf-8") as f:
            text = f.read()
    except OSError as e:
        return False, keywords, None, f"読み取りエラー: {e}"

    found = [kw for kw in keywords if kw in text]
    missing = [kw for kw in keywords if kw not in text]

    if not found:
        return False, missing, None, None

    # 役割キーワードは最低 1 つ含まれていれば合格（簡易チェックのため）。
    return True, missing, found[0], None


def main() -> int:
    parser = argparse.ArgumentParser(description="手順書の一貫性簡易チェック")
    parser.add_argument(
        "--verbose",
        action="store_true",
        help="各ファイルの詳細（見つかったキーワード等）も表示する",
    )
    args = parser.parse_args()

    workspace_root = os.path.dirname(
        os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    )

    total = len(CHECKS)
    passed = 0
    failures = []

    for rel_path, role, keywords in CHECKS:
        path = os.path.join(workspace_root, rel_path)
        ok, missing, found_kw, error = check_file(rel_path, role, keywords)

        # 相対パス解決に失敗した場合のみ絶対パスで再試行
        if not os.path.exists(rel_path):
            ok, missing, found_kw, error = check_file(path, role, keywords)

        if ok:
            passed += 1
            if args.verbose:
                print(f"[合格] {rel_path} (役割: {role}) 検出キーワード: {found_kw}")
            else:
                print(f"[合格] {rel_path} (役割: {role})")
        else:
            detail = error if error else f"必須キーワード未検出: {missing}"
            failures.append((rel_path, role, detail))
            print(f"[不合格] {rel_path} (役割: {role}) {detail}")

    print("-" * 40)
    print(f"結果: {passed}/{total} 合格")

    # 機械可読な最終行（標準マーカ）: 人間向け出力とは別の 1 行で結果を表す
    if not failures:
        print(f"PROCEDURE_CHECK_OK {passed}/{total}")
    else:
        print(f"PROCEDURE_CHECK_NG {passed}/{total}")

    if failures:
        print("\n不足している要素:")
        for rel_path, role, detail in failures:
            print(f"  - {rel_path} ({role}): {detail}")
        return 1

    return 0


if __name__ == "__main__":
    sys.exit(main())
