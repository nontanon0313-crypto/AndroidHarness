#!/usr/bin/env python3
# 役割: git コマンドの失敗メッセージからエラー種別（リポジトリ状態/認証/ネットワーク等）を判定する小型ユーティリティ。

"""git_error_classifier — Git 操作エラーの種別判定ユーティリティ。

背景:
    PR 作成や push 時に「コマンドが失敗しました」と出ても、原因が
    「リポジトリの状態（未コミット・マージコンフリクト等）」なのか
    「認証エラー」なのかによって取るべき再試行方針が変わる。
    このスクリプトはエラーメッセージをパターン照合して種別を判定し、
    再試行ロジック（盲目再試行するか / 修正方針を変えるか）への材料を提供する。

使い方:
    python3 git_error_classifier.py            # 組み込みサンプルで一斉判定して表示
    python3 git_error_classifier.py "error text"  # 任意の 1 件を判定

API:
    from git_error_classifier import classify_git_error
    kind = classify_git_error("fatal: Authentication failed")
    # -> "AUTH_ERROR"
"""

from __future__ import annotations

import re
import sys
from typing import List, Tuple

# ---------------------------------------------------------------------------
# 判定カテゴリ
# ---------------------------------------------------------------------------
REPO_STATE = "REPO_STATE_ERROR"      # リポジトリの状態（未コミット・コンフリクト等）
AUTH_ERROR = "AUTH_ERROR"            # 認証・認可エラー
NETWORK_ERROR = "NETWORK_ERROR"      # ネットワーク接続エラー
PATH_ERROR = "PATH_ERROR"            # パス指定・ファイル不在
CONFLICT = "CONFLICT_ERROR"          # マージコンフリクト
UNKNOWN = "UNKNOWN_ERROR"            # 判定不能

# 各カテゴリの再試行ポリシー: (盲目再試行するか, 推奨アクション)
POLICY = {
    REPO_STATE: (False, "git status で状態確認後、コミット/ブランチ操作を修正して再実行"),
    AUTH_ERROR: (False, "トークン/SSH 鍵/credential helper を確認（再試行しても直らない）"),
    NETWORK_ERROR: (True, "接続確認後に待機して再実行"),
    PATH_ERROR: (False, "パス・リポジトリの存在確認（cwd や .git の有無）を修正"),
    CONFLICT: (False, "コンフリクト解決（merge/rebase）を先に行う"),
    UNKNOWN: (False, "原因不明: 盲目再試行せずログ確認"),
}

# ---------------------------------------------------------------------------
# パターン定義: (カテゴリ, 正規表現)。上から順に最初にマッチしたものを採用。
# 認証系は「リポジトリ状態」より優先度が高い（push 失敗が認証起因のことがある）。
# ---------------------------------------------------------------------------
PATTERNS: List[Tuple[str, str]] = [
    # --- 認証・認可 ---
    (AUTH_ERROR, r"authentication failed"),
    (AUTH_ERROR, r"permission denied \(publickey\)"),
    (AUTH_ERROR, r"invalid username or password|bad credentials"),
    (AUTH_ERROR, r"could not read (username|password) for"),
    (AUTH_ERROR, r"terminal prompts disabled"),
    (AUTH_ERROR, r"401\b|403\b|bad credentials|http 40[13]"),
    (AUTH_ERROR, r"invalid (personal access )?token|token.*(expired|invalid)"),
    (AUTH_ERROR, r"ssh_key|no such identity|host key verification failed"),
    (AUTH_ERROR, r"access denied|unauthorized|forbidden"),
    (AUTH_ERROR, r"credential helper.*(not found|failed)|gh: Authentication"),
    (AUTH_ERROR, r"\bauth(orization)? (error|failure|failed)\b"),

    # --- マージコンフリクト（リポジトリ状態の一種だが個別に扱う） ---
    (CONFLICT, r"merge conflict|conflict\(content\)|automatic merge failed"),
    (CONFLICT, r"you have unmerged files|fix conflicts and then"),
    (CONFLICT, r"cannot (merge|pull) with dirty working tree"),
    (CONFLICT, r"CONFLICT \("),

    # --- ネットワーク ---
    (NETWORK_ERROR, r"could not resolve host|unable to access|failed to connect"),
    (NETWORK_ERROR, r"connection (timed out|reset|refused)"),
    (NETWORK_ERROR, r"rpc failed|early eof|index-pack failed"),
    (NETWORK_ERROR, r"timeout|timed out"),

    # --- リポジトリの状態（未コミット・作業ツリー等） ---
    (REPO_STATE, r"not a git repository"),
    (REPO_STATE, r"nothing to commit|no changes added to commit"),
    (REPO_STATE, r"uncommitted changes|changes .* would be overwritten"),
    (REPO_STATE, r"cannot lock ref|unable to create.*lock"),
    (REPO_STATE, r"you are not currently on a branch|detached head"),
    (REPO_STATE, r"no local ref (matches|was found)|does not match any"),
    (REPO_STATE, r"current branch .* is not associated|no upstream branch"),
    (REPO_STATE, r"rejected.*non-fast-forward|failed to push some refs"),
    (REPO_STATE, r"cannot pull with rebase: you have unstaged changes"),
    (REPO_STATE, r"local changes would be overwritten by"),
    (REPO_STATE, r"empty commit message|passing the -m option"),
    (REPO_STATE, r"unknown revision or path not in the working tree"),

    # --- パス指定・ファイル不在 ---
    (PATH_ERROR, r"pathspec .* did not match any file"),
    (PATH_ERROR, r"no such file or directory"),
    (PATH_ERROR, r"fatal: .*: no such path"),
    (PATH_ERROR, r"unrecognized remote|'origin' does not appear to be a git repository"),
]


def classify_git_error(message: str) -> str:
    """git コマンドのエラーメッセージを照合してカテゴリコードを返す。"""
    if not message or not message.strip():
        return UNKNOWN
    text = message.lower()
    for category, pattern in PATTERNS:
        if re.search(pattern, text):
            return category
    return UNKNOWN


def policy_for(category: str) -> Tuple[bool, str]:
    """カテゴリに応じた再試行ポリシー (盲目再試行するか, 推奨アクション) を返す。"""
    return POLICY.get(category, POLICY[UNKNOWN])


# ---------------------------------------------------------------------------
# 組み込みサンプル: 実運用でよく出る git エラーメッセージ
# ---------------------------------------------------------------------------
SAMPLE_MESSAGES = [
    ("fatal: Authentication failed for 'https://github.com/owner/repo.git/'", AUTH_ERROR),
    ("git@github.com: Permission denied (publickey).", AUTH_ERROR),
    ("remote: HTTP Basic: Access denied", AUTH_ERROR),
    ("error: invalid personal access token", AUTH_ERROR),
    ("fatal: not a git repository (or any of the parent directories): .git", REPO_STATE),
    ("nothing to commit, working tree clean", REPO_STATE),
    ("error: cannot pull with rebase: You have unstaged changes.", REPO_STATE),
    ("To github.com:owner/repo.git\n ! [rejected] main -> main (non-fast-forward)", REPO_STATE),
    ("Auto-merging src/app.py\nCONFLICT (content): Merge conflict in src/app.py", CONFLICT),
    ("fatal: unable to access 'https://github.com/owner/repo.git/': "
     "Could not resolve host: github.com", NETWORK_ERROR),
    ("error: pathspec 'feature/nope' did not match any file(s) known to git", PATH_ERROR),
    ("fatal: 'origin' does not appear to be a git repository", PATH_ERROR),
    ("Something completely unexpected happened", UNKNOWN),
]


def main(argv: List[str]) -> int:
    if len(argv) > 1:
        # 引数で渡された 1 件を判定
        message = argv[1]
        category = classify_git_error(message)
        retry, action = policy_for(category)
        print(f"Error type: {category}")
        print(f"  message: {message}")
        print(f"  retry blindly: {retry}")
        print(f"  action: {action}")
        return 0

    # サンプル一斉判定
    failed = 0
    for message, expected in SAMPLE_MESSAGES:
        actual = classify_git_error(message)
        mark = "OK" if actual == expected else "NG"
        if actual != expected:
            failed += 1
        print(f"Error type: {actual} [{mark} expected={expected}] :: {message}")

    print()
    print(f"Samples: {len(SAMPLE_MESSAGES)}, mismatches: {failed}")
    print("判定基準: リポジトリ状態=REPO_STATE_ERROR / 認証=AUTH_ERROR / "
          "コンフリクト=CONFLICT_ERROR / ネットワーク=NETWORK_ERROR / "
          "パス=PATH_ERROR / 不明=UNKNOWN_ERROR")
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
