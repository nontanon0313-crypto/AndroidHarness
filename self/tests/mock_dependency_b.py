"""依存関係テスト用ダミー: mock_dependency_a を参照する B 側ファイル（解析ツールの検出対象）。"""
from mock_dependency_a import combine  # A への参照（双方向の依存を確認するため）


def helper_from_b(x):
    """B 側の単純なヘルパー。"""
    return x * 2


def compute_b(n):
    """B の本体計算。A からの参照で影響範囲解析の対象になる。"""
    total = 0
    for i in range(n):
        total += helper_from_b(i)
    return total


if __name__ == "__main__":
    print(combine(compute_b(2), 1))
