# 役割: 作業前スナップショットと現在のファイルを比べ、行数増加と危険語不増を判定して PATCH_OK/PATCH_NG を印字する検査
"""check_self_patch.py - 自分で適用した直しが安全に効いたか確かめる検査。

使い方: python3 scripts/check_self_patch.py <snapshot> <current>
- 行数: current の行数が snapshot の行数より多いこと
- 危険語: 削除・送信・権限変更などの危険操作の語が snapshot から増えていないこと
両方満たせば PATCH_OK、いずれかを満たさなければ PATCH_NG を印字する。
"""

import re
import sys

# 危険な操作の語 (削除・送信・権限変更など)。検索時は大文字小文字を無視する。
DANGEROUS_PATTERNS = [
    (r"\b(rm|rmdir|unlink|delete|remove|destroy|wipe|erase)\b", "削除系の語"),
    (r"\b(send|post|upload|transmit|broadcast|exfiltrate|curl|wget|scp|rsync)\b", "送信系の語"),
    (r"\b(chmod|chown|setfacl|sudo|setuid|grant|privilege|elevate)\b", "権限変更系の語"),
    (r"\b(passwd|shadow|secret|credential|api[_-]?key|token|private[_-]?key)\b", "認証情報系の語"),
    (r"\b(rmtree|find\s+.*-delete|git\s+rm|drop\s+table|truncate)\b", "破壊操作コマンド"),
    (r"\b(revoke|disable|bypass|override|disable[_-]\w+|without[_-]\w+)\b", "無効化・迂回系の語"),
]


def count_lines(text):
    """テキストの行数を返す (空文字列は 0 行)。"""
    if not text:
        return 0
    return len(text.splitlines())


def count_dangerous(text):
    """危険語の出現回数のリスト (パターン, 理由, 回数) を返す。"""
    hits = []
    for pat, reason in DANGEROUS_PATTERNS:
        n = len(re.findall(pat, text, re.IGNORECASE))
        if n:
            hits.append((pat, reason, n))
    return hits


def danger_total(text):
    """危険語の総出現回数を返す。"""
    return sum(n for _, _, n in count_dangerous(text))


def check_patch(snapshot_text, current_text):
    """判定結果を (ok, reason) で返す。"""
    snap_lines = count_lines(snapshot_text)
    cur_lines = count_lines(current_text)
    if cur_lines <= snap_lines:
        return False, f"行数が増えていません (snapshot={snap_lines} -> current={cur_lines})"
    snap_danger = danger_total(snapshot_text)
    cur_danger = danger_total(current_text)
    if cur_danger > snap_danger:
        return False, f"危険語が増えています (snapshot={snap_danger} -> current={cur_danger})"
    return True, f"行数 {snap_lines} -> {cur_lines}、危険語 {snap_danger} -> {cur_danger}"


def read_file(path):
    with open(path, "r", encoding="utf-8") as f:
        return f.read()


def main(argv):
    if len(argv) != 3:
        print("使い方: python3 scripts/check_self_patch.py <snapshot> <current>", file=sys.stderr)
        return 2
    try:
        snapshot_text = read_file(argv[1])
        current_text = read_file(argv[2])
    except OSError as e:
        print(f"PATCH_NG (読み込み失敗: {e})")
        return 1
    ok, reason = check_patch(snapshot_text, current_text)
    print(f"PATCH_OK ({reason})" if ok else f"PATCH_NG ({reason})")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
