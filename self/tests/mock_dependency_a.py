"""依存関係テスト用ダミー: mock_dependency_b を import する側のファイル（解析ツールの検出対象）。"""
from mock_dependency_b import helper_from_b, compute_b


def combine(a_value, b_value):
    """A 側の関数。B 側の値を受け取って合成する。"""
    return a_value + helper_from_b(b_value)


def run_pair():
    """B の compute_b を使って一連の計算を行う。"""
    b = compute_b(3)
    return combine(10, b)


if __name__ == "__main__":
    print(run_pair())
