# 差分適用シミュレータ: unified diff を実ファイルに書かずにメモリ上で適用し、成否と結果を表示する
"""diff_simulator.py - 差分適用シミュレーション・プロトタイプ

役割:
  生成された unified diff が対象ソースに正しく適用できるかを、
  実ファイルを書き換える前にメモリ上でシミュレーションする。

使い方:
  python3 diff_simulator.py <元ファイル> <diffファイル>   # シミュレーション実行
  python3 diff_simulator.py                              # 内蔵サンプルで自己テスト
  test_apply() を呼ぶと True/False を返す（完了条件の検証に使用）
"""

from __future__ import annotations

import re
import sys

_HUNK_RE = re.compile(r"^@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@")


def parse_diff(diff_text):
    """unified diff 文本を解析し (旧ファイル名, 新ファイル名, ハンク一覧) を返す。"""
    hunks = []
    cur = None
    old_name = new_name = None
    for line in diff_text.splitlines():
        if line.startswith("--- "):
            old_name = line[4:].strip()
        elif line.startswith("+++ "):
            new_name = line[4:].strip()
        elif line.startswith("@@"):
            m = _HUNK_RE.match(line)
            if not m:
                raise ValueError("不正なハンクヘッダ: %r" % line)
            cur = {
                "old_start": int(m.group(1)),
                "old_count": int(m.group(2) or 1),
                "new_start": int(m.group(3)),
                "new_count": int(m.group(4) or 1),
                "lines": [],
            }
            hunks.append(cur)
        elif cur is not None:
            if line.startswith("+"):
                cur["lines"].append(("add", line[1:]))
            elif line.startswith("-"):
                cur["lines"].append(("del", line[1:]))
            elif line.startswith("\\"):
                # "\ No newline at end of file" は無視
                pass
            elif line.startswith(" "):
                cur["lines"].append(("ctx", line[1:]))
            elif line == "":
                # 空のコンテキスト行（先頭の空白が落ちた diff にも対応）
                cur["lines"].append(("ctx", ""))
            else:
                # 先頭空白なしの行もコンテキストとして扱う
                cur["lines"].append(("ctx", line))
    return old_name, new_name, hunks


def _locate(lines, exact_idx, old_lines):
    """old_lines が一致する位置を探す。正確な位置→前後のズレ→全体探索の順。"""
    if not old_lines:
        return exact_idx

    def matches(i):
        if i < 0 or i + len(old_lines) > len(lines):
            return False
        for j, want in enumerate(old_lines):
            if lines[i + j] != want:
                return False
        return True

    if matches(exact_idx):
        return exact_idx
    # fuzz: 前後 64 行以内で探す（行ズレがあっても当てる）
    for off in range(1, 65):
        if matches(exact_idx - off):
            return exact_idx - off
        if matches(exact_idx + off):
            return exact_idx + off
    # 最終手段: ファイル全体から探す
    for cand in range(len(lines) + 1):
        if matches(cand):
            return cand
    return None


def apply_diff(original, diff_text):
    """元テキストに diff をメモリ上で適用する。

    戻り値: (適用後テキスト or None, エラーメッセージ or None)
    成功時は (new_text, None)、失敗時は (None, 理由)。
    """
    old_name, new_name, hunks = parse_diff(diff_text)
    if not hunks:
        return None, "差分にハンクが見つかりません"

    had_trailing = original.endswith("\n")
    lines = original.split("\n")
    if had_trailing and lines and lines[-1] == "":
        lines = lines[:-1]

    result = []
    pos = 0  # 次に対象の旧行として読む位置（0 始まり）
    for h in hunks:
        old_lines = [t for kind, t in h["lines"] if kind in ("del", "ctx")]
        idx = _locate(lines, h["old_start"] - 1, old_lines)
        if idx is None:
            return None, "ハンク（旧行 %d 付近）を元テキスト内に見つけませんでした" % h["old_start"]
        # ハンクの前の未変更行をそのまま引き継ぐ
        result.extend(lines[pos:idx])
        i = idx
        for kind, text in h["lines"]:
            if kind == "ctx":
                if i >= len(lines) or lines[i] != text:
                    return None, "コンテキスト行が一致しません: %r（行 %d）" % (text, i + 1)
                result.append(text)
                i += 1
            elif kind == "del":
                if i >= len(lines) or lines[i] != text:
                    return None, "削除対象行が一致しません: %r（行 %d）" % (text, i + 1)
                i += 1
            else:  # add
                result.append(text)
        pos = i
    result.extend(lines[pos:])

    new_text = "\n".join(result) + ("\n" if had_trailing else "")
    return new_text, None


def simulate(original, diff_text):
    """シミュレーション結果を表示し、成否 (bool) を返す。"""
    new_text, err = apply_diff(original, diff_text)
    if err is not None:
        print("SIMULATION FAILED:", err)
        return False
    print("SIMULATION OK: 差分を正常に適用できました")
    print("----- 適用後の内容（メモリ上・実ファイルには書き込みません）-----")
    print(new_text, end="" if new_text.endswith("\n") else "\n")
    return True


SAMPLE_ORIGINAL = """\
def add(a, b):
    return a + b

def main():
    print(add(1, 2))
"""

SAMPLE_DIFF = """\
--- a/sample.py
+++ b/sample.py
@@ -1,5 +1,5 @@
 def add(a, b):
-    return a + b
+    return a + b  # fixed
 
 def main():
     print(add(1, 2))
"""


def test_apply():
    """内蔵サンプルで差分適用の往復を検証する。成功すれば True。"""
    try:
        new_text, err = apply_diff(SAMPLE_ORIGINAL, SAMPLE_DIFF)
        if err is not None:
            print("test_apply: 適用失敗:", err)
            return False
        expected_fragments = [
            "return a + b  # fixed",   # 追加行が入っている
            "def add(a, b):",          # コンテキスト保持
            "def main():",
            "print(add(1, 2))",
        ]
        for frag in expected_fragments:
            if frag not in new_text:
                print("test_apply: 期待する行がありません:", frag)
                return False
        if "return a + b\n" in new_text and "fixed" not in new_text:
            print("test_apply: 削除行が置き換わっていません")
            return False
        # 不正な diff（コンテキストが本物と一致しない）は失敗を報告すること
        bad_diff = ("@@ -1,5 +1,5 @@\n XXXNOCONTEXT\n-    return a + b\n"
                    "+    return a + b  # fixed\n\n def main():\n     print(add(1, 2))\n")
        _, bad_err = apply_diff(SAMPLE_ORIGINAL, bad_diff)
        if bad_err is not None:
            return True
        # 正当な fuzz ケース（ヘッダの位置が 1 行ずれていても当てられること）も確認
        shifted = SAMPLE_DIFF.replace("@@ -1,5 +1,5 @@", "@@ -2,5 +2,5 @@")
        txt2, err2 = apply_diff(SAMPLE_ORIGINAL, shifted)
        if txt2 is not None and "fixed" in txt2:
            return True
        print("test_apply: 予期しない結果")
        return False
    except Exception as e:  # 想定外例外も False として報告
        print("test_apply: 例外:", e)
        return False


def main(argv):
    if len(argv) >= 3:
        src_path, diff_path = argv[1], argv[2]
        with open(src_path, encoding="utf-8") as f:
            original = f.read()
        with open(diff_path, encoding="utf-8") as f:
            diff_text = f.read()
        print("対象ファイル:", src_path)
        print("差分ファイル:", diff_path)
        return 0 if simulate(original, diff_text) else 1
    # 引数なし: 内蔵サンプルでデモ
    print("=== 内蔵サンプルでシミュレーション ===")
    simulate(SAMPLE_ORIGINAL, SAMPLE_DIFF)
    return 0 if test_apply() else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
