"""型ヒント挿入演習用: 汎用ユーティリティ関数。"""


class Result:
    def __init__(self, value, ok):
        self.value = value
        self.ok = ok

    def unwrap(self):
        if not self.ok:
            raise ValueError("失敗した結果です")
        return self.value


def clamp(value, min_value, max_value):
    if value < min_value:
        return min_value
    if value > max_value:
        return max_value
    return value


def flatten(nested_list):
    result = []
    for item in nested_list:
        if isinstance(item, list):
            result.extend(flatten(item))
        else:
            result.append(item)
    return result


def chunk(items, size):
    chunks = []
    for i in range(0, len(items), size):
        chunks.append(items[i:i + size])
    return chunks


def unique(items):
    seen = set()
    result = []
    for item in items:
        if item not in seen:
            seen.add(item)
            result.append(item)
    return result
