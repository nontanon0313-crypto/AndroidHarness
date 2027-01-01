# サンプル自己リポジトリの生成: 型ヒントなし関数入り .py を2ファイル書き出し、差分生成の試作対象を作る。
SAMPLE_FILES = ["alpha_module.py", "beta_module.py"]

_TEMPLATES = {
    "alpha_module.py": '''\
def clamp(value, low, high):
    if value < low:
        return low
    if value > high:
        return high
    return value


def scale_ratio(part, total):
    if total == 0:
        return 0.0
    return part / total
''',
    "beta_module.py": '''\
def join_words(words):
    result = ""
    for word in words:
        if result:
            result += " "
        result += word
    return result


def is_even(number):
    return number % 2 == 0
''',
}


def write_sample_repo(base_dir):
    """base_dir 配下に SAMPLE_FILES の2ファイルを書き出し、パスのリストを返す。"""
    import os
    os.makedirs(base_dir, exist_ok=True)
    paths = []
    for name in SAMPLE_FILES:
        path = os.path.join(base_dir, name)
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(_TEMPLATES[name])
        paths.append(path)
    return paths
