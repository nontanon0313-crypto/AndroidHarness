# 役割: 差分生成エンジンテスト用の「型ヒント付き」サンプルモジュール（mock_self/）
"""型ヒントが揃った正常なサンプル。差分生成時の before/after 比較の基準に使う。"""


def add(a: int, b: int) -> int:
    """整数2つを足す。"""
    return a + b


def multiply(a: float, b: float) -> float:
    """浮動小数点数を掛ける。"""
    return a * b


def describe(value: object) -> str:
    """値の型名を返す簡易デスクリプタ。"""
    return f"<{type(value).__name__}>"


class Counter:
    """シンプルなカウンター。"""

    def __init__(self, start: int = 0) -> None:
        self._count: int = start

    def increment(self, step: int = 1) -> int:
        self._count += step
        return self._count

    def value(self) -> int:
        return self._count
