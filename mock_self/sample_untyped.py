# 役割: 差分生成エンジンテスト用の「意図的に型ヒント欠落」サンプルモジュール（mock_self/）
"""型ヒントが一切ないコード。型ヒント候補検出ロジックのテスト対象にする。"""


def add(a, b):
    """整数2つを足す（型ヒントなし）。"""
    return a + b


def multiply(a, b):
    """2つの値を掛ける（型ヒントなし）。"""
    return a * b


def describe(value):
    """値の型名を返す（型ヒントなし）。"""
    return "<" + type(value).__name__ + ">"


class Counter:
    """シンプルなカウンター（型ヒントなし）。"""

    def __init__(self, start=0):
        self._count = start

    def increment(self, step=1):
        self._count += step
        return self._count

    def value(self):
        return self._count
