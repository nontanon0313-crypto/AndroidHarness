#!/usr/bin/env python3
# 役割: 自己リポジトリへのパッチが安全条件（許可パス・行数上限・削除ゼロ）を満たすかを検査する。

from dataclasses import dataclass, field

# 許可された自己コード配下（相対パスプレフィックス）
ALLOWED_SELF_DIRS = (
    "self/",
    "self_tools/",
    "tests/",
    "utils/",
)

# 変更行数の上限（追加+削除の合計）
MAX_CHANGED_LINES = 50

# 削除行数の上限（既存行の削除は原則禁止）
MAX_DELETIONS = 0


@dataclass
class DiffResult:
    """検査結果。ok=True のとき reasons は空。"""
    ok: bool
    reasons: list = field(default_factory=list)


def check_diff(diff_text: str, *,
               max_changed_lines: int = MAX_CHANGED_LINES,
               allowed_prefixes: tuple = ALLOWED_SELF_DIRS) -> DiffResult:
    """
    統一形式差分が 3 条件を満たすかを検査する。

    条件:
      1) 変更対象ファイルがすべて 許可された自己コード配下 の .py である
      2) 変更行数（+ と - の合計）が max_changed_lines 以内
      3) 既存行の削除行数が 0

    diff_text には "diff --git a/x b/x" で始まる複数ファイルの統一形式差分を渡す。
    空文字列は「変更なし」として安全とみなす。
    """
    reasons: list = []
    if not diff_text.strip():
        return DiffResult(ok=True, reasons=[])

    # --- 差分をパース ---
    # ファイル境界は "diff --git a/... b/..." で識別する。
    # その直後の "--- a/..." と "+++ b/..." がファイルパス。
    # hunk 内の + / - / 行（スペース） は変更内容。
    files: list = []          # [(path, added, deleted), ...]
    current: list = None      # 現在解析中のファイルエントリ
    total_added = 0
    total_deleted = 0

    for line in diff_text.splitlines():
        # ファイル境界
        if line.startswith("diff --git "):
            current = None
            continue

        # ファイルパスヘッダー（diff --git の直後）
        if line.startswith("+++ ") and not line.startswith("+++ /dev/null"):
            # +++ b/path → path 抽出（b/ プレフィックス除去）
            path = line[4:]
            if path.startswith("b/"):
                path = path[2:]
            current = [path, 0, 0]
            files.append(current)
            continue
        if line.startswith("--- ") and not line.startswith("--- /dev/null"):
            # 削除されるファイルの旧パス（--- a/...）。
            # 新ファイル作成時は "--- /dev/null" なのでここではパスを記録しない。
            pass

        # 差分内容行（hunk 内）
        if current is None:
            continue
        if line.startswith("+") and not line.startswith("+++"):
            total_added += 1
            current[1] += 1
        elif line.startswith("-") and not line.startswith("---"):
            total_deleted += 1
            current[2] += 1
        # コンテキスト行（スペース）はカウントしない

    # --- 条件1: 全ファイルが 許可パス配下の .py ---
    for path, _, _ in files:
        norm = path.replace("\\", "/")
        if norm.startswith("/"):
            norm = norm[1:]
        allowed = any(norm.startswith(p) for p in allowed_prefixes)
        if not allowed:
            reasons.append(f"未許可パス: {path}")
        elif not path.endswith(".py"):
            reasons.append(f"非 .py ファイル: {path}")

    # --- 条件2: 変更行数が上限以内 ---
    total_changed = total_added + total_deleted
    if total_changed > max_changed_lines:
        reasons.append(f"変更行数 {total_changed} が上限 {max_changed_lines} を超過")

    # --- 条件3: 削除行数が 0 ---
    if total_deleted > MAX_DELETIONS:
        reasons.append(f"削除行数 {total_deleted} が上限 {MAX_DELETIONS} を超過")

    return DiffResult(ok=(len(reasons) == 0), reasons=reasons)


def is_safe(diff_text: str) -> bool:
    """check_diff の結果を bool で返すショートカット。"""
    return check_diff(diff_text).ok


if __name__ == "__main__":
    import sys
    text = open(sys.argv[1], encoding="utf-8").read() if len(sys.argv) > 1 else sys.stdin.read()
    r = check_diff(text)
    print("SAFE" if r.ok else "UNSAFE")
    for reason in r.reasons:
        print(f"  - {reason}")
    sys.exit(0 if r.ok else 1)
