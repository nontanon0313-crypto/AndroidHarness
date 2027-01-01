# 構文チェック器の検証用サンプル: 正常な Python コード（check_syntax は True を返すべき）
def sample(a, b):
    """2 つの値の和を返す。"""
    return a + b


if __name__ == "__main__":
    print(sample(1, 2))
