"""パス実在確認の小道具。

引数で受け取ったパスのリストについて、存在する／しないを1行ずつ標準出力に
print する。標準ライブラリの os.path のみ使用。
"""

import os.path


def check_path(path):
    """1つのパスの実在判定結果を1行の文字列で返す。"""
    if os.path.exists(path):
        return "存在する: " + path
    return "しない: " + path


def check_paths(paths):
    """パスのリストを判定し、結果行（str）のリストで返す。"""
    return [check_path(p) for p in paths]


def main(argv=None):
    import sys

    if argv is None:
        argv = sys.argv[1:]
    for line in check_paths(argv):
        print(line)


if __name__ == "__main__":
    main()
