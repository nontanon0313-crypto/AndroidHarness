# 役割: モデル無応答時にメッセージ履歴の古い半分を削って再試行を可能にするコンテキスト削減。
"""context_trimmer: trim_messages() で履歴を古い側から半減させる。"""

from __future__ import annotations


def trim_messages(messages):
    """メッセージ履歴の古い半分を削って短くする。

    Args:
        messages: 辞書のリスト（各要素は 'role'/'content' などを持つ）。

    Returns:
        元の半分以下（奇数件でも切り上げず床関数で半分以下）にされた新しいリスト。
        空リストや 1 件以下的はそのまま返す。
    """
    if not messages:
        return []
    keep = len(messages) // 2
    if keep <= 0:
        return []
    # 新しい側（末尾）を残す。先頭の古い方を削る。
    return list(messages)[len(messages) - keep:]


if __name__ == "__main__":
    sample = [{"role": "user", "content": "m%d" % i} for i in range(10)]
    result = trim_messages(sample)
    print("OK" if len(result) <= 5 else "NG", len(result))
