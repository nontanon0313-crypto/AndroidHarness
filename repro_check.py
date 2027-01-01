# 差分生成の再現性確認ツール: 2つの差分ファイルを読み、一致なら「一致」、違えば相違行を短く出す。
import difflib
import sys


def read_text(path):
    with open(path, "r", encoding="utf-8") as f:
        return f.read()


def compare_texts(text_a, text_b):
    """2つのテキスト（差分内容）を比較する。

    戻り値: (一致なら True, 相違説明の行リスト)
    相違が空でなければ不一致。説明は行番号付きで最大10件まで。
    """
    if text_a == text_b:
        return True, []

    lines_a = text_a.splitlines()
    lines_b = text_b.splitlines()
    notes = []
    sm = difflib.SequenceMatcher(a=lines_a, b=lines_b, autojunk=False)
    for tag, i1, i2, j1, j2 in sm.get_opcodes():
        if tag == "equal":
            continue
        if tag == "replace":
            notes.append(f"行{i1 + 1}付近: 内容違い ({i2 - i1}行 -> {j2 - j1}行)")
        elif tag == "delete":
            notes.append(f"行{i1 + 1}-{i2}: Aにのみ存在する行 ({i2 - i1}行)")
        elif tag == "insert":
            notes.append(f"Bの行{j1 + 1}付近: Bにのみ存在する行 ({j2 - j1}行)")
        if len(notes) >= 10:
            break

    # 行番号がずれていないか、行数差も示す
    if len(lines_a) != len(lines_b):
        notes.append(f"総行数: A={len(lines_a)}, B={len(lines_b)}")

    return False, notes


def compare_files(path_a, path_b):
    """2つのファイルパスを比較する。compare_texts の結果を返す。"""
    return compare_texts(read_text(path_a), read_text(path_b))


def format_report(match, notes):
    """比較結果を表示用の文字列にする。"""
    if match:
        return "一致"
    out = ["不一致"]
    out.extend(f"  - {n}" for n in notes)
    return "\n".join(out)


def main(argv):
    if len(argv) != 3:
        print("使い方: python3 repro_check.py <差分A> <差分B>", file=sys.stderr)
        return 2
    match, notes = compare_files(argv[1], argv[2])
    print(format_report(match, notes))
    return 0 if match else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
