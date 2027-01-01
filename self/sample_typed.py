# 型ヒント不一致検知スキャン用のサンプルファイル（意図的な不一致を含む）


def add(a: int, b: int) -> int:
    """正常な例: 戻り値は式なのでスキャナはスキップする。"""
    return a + b


def greet() -> int:
    # 不一致: 注釈は int だが str リテラルを返している
    return "hello"


count: int = "three"  # 不一致: 注釈 int に対してリテラルは str

name: str = "harness"  # 正常: 注釈 str と str リテラルが一致

ratio: float = 1.5  # 正常: 注釈 float と float リテラルが一致


def f(x: int = "default") -> str:
    # 不一致: デフォルト値が str だが注釈は int。return は呼び出し式なのでスキップ。
    return str(x)


def scale(value: float = 2) -> float:
    # 正常: デフォルト 2 は int リテラルだが float 注釈とは互換（int は float に widen 可）。
    return value * 2.0
