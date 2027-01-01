"""期待差分（ゴールデン差分）と自動生成差分を比較し、一致か違いの行列表現を返すツール。"""

from collections import Counter


def parse_diff_lines(diff_text):
    """unified diff テキストから追加行・削除行のリストを取り出す。

    '+++' / '---' のヘッダ行と '@@' のハンは無視し、
    '+' で始まる行を追加行、'-' で始まる行を削除行として集める。
    """
    added = []
    removed = []
    for line in (diff_text or "").splitlines():
        if line.startswith("+++") or line.startswith("---"):
            continue
        if line.startswith("@@"):
            continue
        if line.startswith("+"):
            added.append(line[1:])
        elif line.startswith("-"):
            removed.append(line[1:])
    return added, removed


def compare_diffs(actual_diff, golden_diff):
    """自動差分 actual_diff と期待差分 golden_diff を比較する。

    増えた行（自動にのみ存在）と消えた行（期待にのみ存在・自動で欠落）を
    行列表現で返す。完全一致なら match が True。
    """
    a_added, a_removed = parse_diff_lines(actual_diff)
    g_added, g_removed = parse_diff_lines(golden_diff)

    a_add_c = Counter(a_added)
    g_add_c = Counter(g_added)
    a_rem_c = Counter(a_removed)
    g_rem_c = Counter(g_removed)

    # 期待より余計に増えた行（余計な変更）
    extra_added = []
    for line, count in a_add_c.items():
        diff_count = count - g_add_c.get(line, 0)
        extra_added.extend([line] * diff_count)

    # 期待にあるのに自動差分で足りない追加行（足りない変更）
    missing_added = []
    for line, count in g_add_c.items():
        diff_count = count - a_add_c.get(line, 0)
        missing_added.extend([line] * diff_count)

    extra_removed = []
    for line, count in a_rem_c.items():
        diff_count = count - g_rem_c.get(line, 0)
        extra_removed.extend([line] * diff_count)

    missing_removed = []
    for line, count in g_rem_c.items():
        diff_count = count - a_rem_c.get(line, 0)
        missing_removed.extend([line] * diff_count)

    match = not (extra_added or missing_added or extra_removed or missing_removed)

    result = {
        "match": match,
        "extra_added": sorted(extra_added),
        "missing_added": sorted(missing_added),
        "extra_removed": sorted(extra_removed),
        "missing_removed": sorted(missing_removed),
    }
    return result


def describe(result):
    """比較結果を人間が読める文字列にする。"""
    if result["match"]:
        return "一致"
    parts = ["相違"]
    if result["extra_added"]:
        parts.append("余計な追加行: " + repr(result["extra_added"]))
    if result["missing_added"]:
        parts.append("足りない追加行: " + repr(result["missing_added"]))
    if result["extra_removed"]:
        parts.append("余計な削除行: " + repr(result["extra_removed"]))
    if result["missing_removed"]:
        parts.append("足りない削除行: " + repr(result["missing_removed"]))
    return " / ".join(parts)


if __name__ == "__main__":
    import sys

    if len(sys.argv) != 3:
        print("使い方: python3 golden_diff_match.py <自動差分ファイル> <期待差分ファイル>")
        sys.exit(2)

    with open(sys.argv[1], encoding="utf-8") as f:
        actual_text = f.read()
    with open(sys.argv[2], encoding="utf-8") as f:
        golden_text = f.read()

    res = compare_diffs(actual_text, golden_text)
    print(describe(res))
    sys.exit(0 if res["match"] else 1)
