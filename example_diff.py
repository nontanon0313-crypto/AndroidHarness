# 役割: Python 標準ライブラリ difflib で Unified Diff を生成する最小実装例
import difflib

old_text = [
    "line 1: unchanged\n",
    "line 2: old version\n",
    "line 3: unchanged\n",
]

new_text = [
    "line 1: unchanged\n",
    "line 2: new version\n",
    "line 3: unchanged\n",
    "line 4: added line\n",
]

diff = difflib.unified_diff(
    old_text,
    new_text,
    fromfile="a/example.txt",
    tofile="b/example.txt",
    lineterm="\n",
)

for line in diff:
    print(line, end="")
