"""difflib.unified_diff の練習スクリプト（固定スニペット + 実ファイル検証）"""
import difflib
import os

# 固定の短い Python スニペット 2 つ
SNIPPET_A = ["def add(a, b):\n", "    return a + b\n"]
SNIPPET_B = ["def add(a, b):\n", "    return a + b + 1\n"]


def make_diff(a_lines, b_lines):
    """unified diff テキストを返す。"""
    return "".join(
        difflib.unified_diff(a_lines, b_lines, fromfile="a.py", tofile="b.py", lineterm="")
    )


def main():
    # 1. 固定スニペットで出力を確認
    out1 = make_diff(SNIPPET_A, SNIPPET_B)
    print("=== 固定スニペット ===")
    print(out1)
    assert "@@" in out1, "ヘッダ行 @ が見つからない"
    assert "+" in out1 and "-" in out1, "+/- 行が見つからない"

    # 2. 実ファイルを読んで同じ出力が得られるかを確かめる
    src_path = os.path.join(os.path.dirname(__file__) or ".", "unified_diff_practice.py")
    with open(src_path, "r", encoding="utf-8") as f:
        real_lines = f.readlines()
    # 先頭 10 行だけを取り出して、それと 1 行追加した版で比較
    head = real_lines[:10]
    modified = head + ["# test\n"]
    out2 = make_diff(head, modified)
    print("=== 実ファイル（先頭 10 行 vs 1 行追加） ===")
    print(out2)
    assert "@@" in out2, "実ファイル差分に @ が見つからない"

    # 完了判定用の固定入力でも確認
    out3 = "".join(
        difflib.unified_diff(["a\n", "b\n"], ["a\n", "c\n"], lineterm="")
    )
    print("=== 固定入力（a/b → a/c） ===")
    print(out3)
    assert "@@ -1,2 +1,2 @@" in out3, "期待するヘッダが見つからない"
    print("OK")


if __name__ == "__main__":
    main()
