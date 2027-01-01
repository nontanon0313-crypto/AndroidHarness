# プロポーザル送信用 CLI 構造: ブランチ名・PR タイトル・説明を受け取る propose_self_patch の最小インターフェース
"""propose_self_patch を呼び出すための最小限の CLI インターフェース。

引数:
  --branch   : ブランチ名 (省略時 auto-<task>-<yyyymmddHHMM>)
  --title    : PR タイトル (必須)
  --description / --desc : PR 説明 (省略可、空でも可だが警告)

後続の自動化ステップの基盤とする。実通信は行わず、結果を
stdout に JSON で出力する (dry-run 前提のスタブ実装)。
"""

from __future__ import annotations

import argparse
import json
import os
import sys
from datetime import datetime
from typing import Any, Dict, Optional

# 自己リポジトリのベース確認ファイル (過去の失敗: ベース未確認で失敗した)
SELF_BASE_FILE = os.path.join("self", ".harness-self.json")


class ProposeInputError(Exception):
    """propose_self_patch の引数不正を運ぶ例外。"""


def _default_branch() -> str:
    """省略されたブランチ名の既定値を生成する。"""
    stamp = datetime.now().strftime("%Y%m%d%H%M")
    return f"auto-proposal-{stamp}"


def _check_self_base(repo_root: str = ".") -> Dict[str, Any]:
    """self/.harness-self.json のベース情報を確認する (未確認でも致命にしない)。"""
    path = os.path.join(repo_root, SELF_BASE_FILE)
    result: Dict[str, Any] = {"exists": False, "base": None, "warning": None}
    if not os.path.isfile(path):
        result["warning"] = (
            f"{SELF_BASE_FILE} が存在しないためベース未確認のまま進めます"
        )
        return result
    result["exists"] = True
    try:
        with open(path, "r", encoding="utf-8") as fh:
            data = json.load(fh)
        result["base"] = data.get("base") or data.get("branch") or "main"
    except (OSError, ValueError) as exc:
        result["warning"] = f"{SELF_BASE_FILE} の読み込みに失敗: {exc}"
    return result


def propose_self_patch(
    branch: Optional[str] = None,
    title: Optional[str] = None,
    description: str = "",
    repo_root: str = ".",
    dry_run: bool = True,
) -> Dict[str, Any]:
    """自己リポジトリへのパッチ提案 (プロポーザル送信) の最小インターフェース。

    引数:
      branch:      PR の送信先ブランチ名。None なら自動生成。
      title:       PR タイトル。None または空なら ProposeInputError。
      description: PR 説明 (任意)。
      repo_root:   自己リポジトリのルート (既定: カレント)。
      dry_run:     True の場合は実通信をせず提案内容のみ返す (既定)。

    戻り値:
      dict: {"ok": bool, "branch": str, "title": str,
             "description": str, "base": ..., "warnings": [str],
             "mode": "dry-run" | "stub"}
    """
    if title is None or not str(title).strip():
        raise ProposeInputError("PR タイトル (title) は必須です")

    warnings = []
    resolved_branch = (branch or "").strip() or _default_branch()

    # 簡易ブランチ名の検証: 空白文字は使用不可
    if any(ch.isspace() for ch in resolved_branch):
        raise ProposeInputError("ブランチ名に空白は使えません")

    base_info = _check_self_base(repo_root)
    if base_info["warning"]:
        warnings.append(base_info["warning"])
    if not (description or "").strip():
        warnings.append("説明 (description) が空です")

    return {
        "ok": True,
        "branch": resolved_branch,
        "title": str(title).strip(),
        "description": description or "",
        "base": base_info["base"],
        "warnings": warnings,
        "mode": "dry-run" if dry_run else "stub",
    }


def build_arg_parser() -> argparse.ArgumentParser:
    """CLI 引数パーサを構築する (最小限の構造定義)。"""
    parser = argparse.ArgumentParser(
        prog="propose_interface.py",
        description="propose_self_patch を呼び出す最小 CLI",
    )
    parser.add_argument("--branch", help="送信先ブランチ名 (省略時自動生成)")
    parser.add_argument("--title", required=True, help="PR タイトル")
    parser.add_argument(
        "--description",
        "--desc",
        dest="description",
        default="",
        help="PR 説明 (省略可)",
    )
    parser.add_argument(
        "--repo-root",
        default=".",
        help="自己リポジトリのルート (既定: カレント)",
    )
    parser.add_argument(
        "--execute",
        action="store_true",
        help="dry-run を解除する (現状はスタブ動作のみ)",
    )
    return parser


def main(argv: Optional[list] = None) -> int:
    """CLI エントリポイント。結果を JSON で stdout に出力する。"""
    parser = build_arg_parser()
    args = parser.parse_args(argv)
    try:
        result = propose_self_patch(
            branch=args.branch,
            title=args.title,
            description=args.description,
            repo_root=args.repo_root,
            dry_run=not args.execute,
        )
    except ProposeInputError as exc:
        print(json.dumps({"ok": False, "error": str(exc)}, ensure_ascii=False))
        return 1
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
