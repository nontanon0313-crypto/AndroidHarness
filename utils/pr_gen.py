"""自動生成 PR 用 Markdown 本文ジェネレーター（差分情報と修正理由から定型文の PR 本文を作る）。"""

from __future__ import annotations

import re
from dataclasses import dataclass, field
from typing import Iterable, List, Optional

DEFAULT_CHECKLIST: List[str] = [
    "コードに変更が適切か確認した",
    "テストを実行して問題ないことを確認した",
    "ドキュメント（あれば）を更新した",
]


@dataclass
class DiffInfo:
    """差分から抽出・指定した情報。"""

    files_added: List[str] = field(default_factory=list)
    files_modified: List[str] = field(default_factory=list)
    files_deleted: List[str] = field(default_factory=list)
    insertions: int = 0
    deletions: int = 0
    commit_message: str = ""


@dataclass
class Verification:
    """検証結果の要約。"""

    passed: bool = True
    commands: List[str] = field(default_factory=list)
    notes: List[str] = field(default_factory=list)


def parse_diffstat(diff_text: str) -> DiffInfo:
    """unified diff / diffstat 風のテキストからファイル変更と追加・削除行数を抽出する。"""
    info = DiffInfo()
    if not diff_text:
        return info

    for line in diff_text.splitlines():
        if line.startswith("+++ b/") or line.startswith("+++ "):
            path = line[4:].strip()
            if path != "/dev/null" and path not in info.files_modified:
                info.files_modified.append(path)
        elif line.startswith("new file mode"):
            continue
        elif line.startswith("--- /dev/null"):
            # 直後の +++ b/... が新ファイル
            continue

    # diffstat 行（例: " 3 files changed, 10 insertions(+), 2 deletions(-)"）
    m = re.search(r"(\d+) insertion", diff_text)
    if m:
        info.insertions = int(m.group(1))
    m = re.search(r"(\d+) deletion", diff_text)
    if m:
        info.deletions = int(m.group(1))

    # hunk 内の + / - 行を数える（diffstat がない場合のフォールバック）
    if info.insertions == 0 and info.deletions == 0:
        for line in diff_text.splitlines():
            if line.startswith("+") and not line.startswith("+++"):
                info.insertions += 1
            elif line.startswith("-") and not line.startswith("---"):
                info.deletions += 1
    return info


def classify_files_from_patch(patch_text: str) -> DiffInfo:
    """パッチ本文から new/deleted/modified を分類する。"""
    info = DiffInfo()
    current_path: Optional[str] = None
    is_new = False
    is_deleted = False

    def flush() -> None:
        nonlocal current_path, is_new, is_deleted
        if current_path is None:
            return
        if is_deleted:
            if current_path not in info.files_deleted:
                info.files_deleted.append(current_path)
        elif is_new:
            if current_path not in info.files_added:
                info.files_added.append(current_path)
        elif current_path not in info.files_modified:
            info.files_modified.append(current_path)
        current_path = None
        is_new = False
        is_deleted = False

    for line in patch_text.splitlines():
        if line.startswith("diff --git"):
            flush()  # 前のファイルをフラグをリセット前に分類する
            parts = line.split(" b/")
            current_path = parts[-1].strip() if len(parts) > 1 else None
        elif line.startswith("new file mode"):
            is_new = True
        elif line.startswith("deleted file mode") or line.startswith("--- /dev/null"):
            is_deleted = True

    flush()
    return info


def summarize_diff(info: DiffInfo) -> str:
    """DiffInfo の要約を 1 行テキストにする。"""
    parts: List[str] = []
    total = len(info.files_added) + len(info.files_modified) + len(info.files_deleted)
    parts.append(f"{total} ファイル変更")
    if info.insertions or info.deletions:
        parts.append(f"+{info.insertions} / -{info.deletions} 行")
    return "（" + "、".join(parts) + "）"


def generate_pr_body(
    title: str,
    reason: str,
    diff: Optional[DiffInfo] = None,
    verification: Optional[Verification] = None,
    diff_text: str = "",
    checklist: Optional[Iterable[str]] = None,
) -> str:
    """差分情報と修正理由から定型文の PR 本文（Markdown）を生成して返す。

    Parameters
    ----------
    title: PR タイトル。
    reason: 修正理由（変更内容の概要もここを含める想定）。
    diff: すでに構造化済みの差分情報。省略可。
    verification: 検証結果の要約。
    diff_text: unified diff テキスト。diff が省略されるときに parse_diffstat で解析する。
    checklist: チェックリスト項目。省略時は DEFAULT_CHECKLIST。
    """
    if diff is None:
        diff = classify_files_from_patch(diff_text) if diff_text else DiffInfo()
        if not (diff.files_added or diff.files_modified or diff.files_deleted):
            diff = parse_diffstat(diff_text)
    if verification is None:
        verification = Verification()
    if checklist is None:
        checklist = DEFAULT_CHECKLIST

    lines: List[str] = []
    lines.append(f"# {title.strip()}")
    lines.append("")
    lines.append("## 変更内容の概要")
    lines.append(reason.strip())
    lines.append("")
    lines.append(f"差分規模: {summarize_diff(diff)}")
    lines.append("")

    lines.append("### 変更ファイル")
    lines.append(f"- 追加: {', '.join(diff.files_added) if diff.files_added else '（なし）'}")
    lines.append(f"- 変更: {', '.join(diff.files_modified) if diff.files_modified else '（なし）'}")
    lines.append(f"- 削除: {', '.join(diff.files_deleted) if diff.files_deleted else '（なし）'}")
    lines.append("")

    lines.append("## 修正理由")
    lines.append(reason.strip())
    lines.append("")

    lines.append("## 検証結果")
    status = "✅ 合格" if verification.passed else "❌ 不合格"
    lines.append(f"- 総合判定: {status}")
    if verification.commands:
        lines.append("- 実行した検証:")
        for cmd in verification.commands:
            lines.append(f"  - `{cmd}`")
    if verification.notes:
        lines.append("- 備考:")
        for note in verification.notes:
            lines.append(f"  - {note}")
    if not verification.commands and not verification.notes:
        lines.append("- （検証記録なし）")
    lines.append("")

    lines.append("## チェックリスト")
    for item in checklist:
        lines.append(f"- [ ] {item}")
    lines.append("")

    return "\n".join(lines)


def generate_from_patch(
    title: str,
    reason: str,
    patch_text: str,
    verification: Optional[Verification] = None,
    checklist: Optional[Iterable[str]] = None,
) -> str:
    """パッチ（unified diff）本文のみから PR 本文を生成する便捷関数。"""
    return generate_pr_body(
        title=title,
        reason=reason,
        diff_text=patch_text,
        verification=verification,
        checklist=checklist,
    )


if __name__ == "__main__":
    demo_diff = DiffInfo(
        files_added=["utils/pr_gen.py"],
        files_modified=["self/harness/patcher.py"],
        insertions=42,
        deletions=7,
    )
    demo = generate_pr_body(
        title="[自動] pr_gen の追加",
        reason="PR 本文の自動生成のため、定型文ジェネレーターを追加した。",
        diff=demo_diff,
        verification=Verification(
            passed=True,
            commands=["python3 -c \"import utils.pr_gen\""],
            notes=["単体テストは未実行"],
        ),
    )
    print(demo)
