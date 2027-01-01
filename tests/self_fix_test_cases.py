"""役割: 自己修正検証用テストケース群（型ヒントを意図的に誤った/欠落させた状態。修正前は FAIL するのが正常）。"""

import inspect
import typing
from typing import Optional


# ---- 故意に誤った型ヒントを付けたテスト対象関数群 ----

def add_numbers(a: str, b: str) -> str:
    # 故意の誤り1: 実際は数値加算だが全て str と誤記
    return a + b


def multiply_values(a, b):
    # 故意の誤り2: 引数・戻り値の型ヒントが完全に欠落
    return a * b


def greet_user(name: int) -> str:
    # 故意の誤り3: 引数の型が逆（実際は str、戻り値 str は正しい）
    return "Hello, " + str(name)


def find_first(items: list, target: str) -> str:
    # 故意の誤り4: 見つからない時に None を返すのに Optional ではない
    for item in items:
        if item == target:
            return item
    return None


def count_words(text: str) -> str:
    # 故意の誤り5: 戻り値を str と誤記（実際は int）
    return len(text.split())


def first_letter(word: str) -> int:
    # 故意の誤り6: 戻り値を int と誤記（実際は str）
    return word[0]


# ---- 検証用サンプル実行設定 ----

CASES = [
    {
        "name": "add_numbers",
        "func": add_numbers,
        "args": (1, 2),
        "expected_params": {"a": "int", "b": "int"},
        "expected_return": "int",
        "note": "params/return hints are str but body is numeric",
    },
    {
        "name": "multiply_values",
        "func": multiply_values,
        "args": (3, 4),
        "expected_params": {"a": "int", "b": "int"},
        "expected_return": "int",
        "note": "missing all annotations",
    },
    {
        "name": "greet_user",
        "func": greet_user,
        "args": ("Taro",),
        "expected_params": {"name": "str"},
        "expected_return": "str",
        "note": "param annotated int but receives str",
    },
    {
        "name": "find_first",
        "func": find_first,
        "args": (["alpha", "beta"], "gamma"),
        "expected_params": {"items": "list", "target": "str"},
        "expected_return": "Optional[str]",
        "note": "can return None but annotated str",
    },
    {
        "name": "count_words",
        "func": count_words,
        "args": ("one two three",),
        "expected_params": {"text": "str"},
        "expected_return": "int",
        "note": "return hint str but body returns int",
    },
    {
        "name": "first_letter",
        "func": first_letter,
        "args": ("hello",),
        "expected_params": {"word": "str"},
        "expected_return": "str",
        "note": "return hint int but body returns str",
    },
]


def _type_name(annotation) -> str:
    if annotation is None:
        return ""
    if annotation is type(None):
        return "NoneType"
    origin = typing.get_origin(annotation)
    if origin is typing.Union:
        args = typing.get_args(annotation)
        return "Optional[" + "]".join([_type_name(a) for a in args if a is not type(None)]) + "]" if type(None) in args else "Union[" + ", ".join(_type_name(a) for a in args) + "]"
    if origin is not None:
        return origin.__name__
    return getattr(annotation, "__name__", str(annotation))


def _hint_matches(annotation, expected: str) -> bool:
    """型ヒントが期待値（例: 'str', 'Optional[str]'）と一致するかを判定する。"""
    if expected == "":
        return False
    actual = _type_name(annotation)
    if expected.startswith("Optional["):
        inner_expected = expected[len("Optional["):-1]
        args = typing.get_args(annotation) if typing.get_origin(annotation) is typing.Union else ()
        if type(None) in args and _type_name(args[0] if len(args) == 2 else args[0]) == inner_expected:
            return True
        return False
    return actual == expected


def _check_case(case) -> list:
    """1 つのケースを検査し、見つかった問題のリストを返す（空なら OK）。"""
    problems = []
    func = case["func"]
    try:
        hints = typing.get_type_hints(func)
    except Exception as e:
        return [f"cannot resolve type hints: {e}"]
    sig = inspect.signature(func)

    for param_name, param in sig.parameters.items():
        expected = case["expected_params"].get(param_name, "")
        hint = hints.get(param_name)
        if param_name in hints:
            if _type_name(hints[param_name]) != expected and not _hint_matches(hints[param_name], expected):
                problems.append(f"param '{param_name}': hint {_type_name(hints[param_name])!r} != expected {expected!r}")
        else:
            problems.append(f"param '{param_name}': missing annotation (expected {expected!r})")

    expected_return = case["expected_return"]
    if "return" not in hints:
        problems.append(f"return: missing annotation (expected {expected_return!r})")
    else:
        actual = _type_name(hints["return"])
        if expected_return.startswith("Optional["):
            args = typing.get_args(hints["return"]) if typing.get_origin(hints["return"]) is typing.Union else ()
            if type(None) not in args:
                problems.append(f"return: hint {actual!r} should be Optional (missing None)")
        else:
            if actual != expected_return:
                problems.append(f"return: hint {actual!r} != expected {expected_return!r}")

    # 実行確認: 実行して戻り値の型が戻り値ヒントと整合するか
    try:
        result = func(*case["args"])
    except Exception as e:
        problems.append(f"runtime error with sample args: {e!r}")
        return problems
    if expected_return != "" and result is not None:
        actual_type = type(result).__name__
        if expected_return.startswith("Optional["):
            inner = expected_return[len("Optional["):-1]
            if actual_type != inner:
                problems.append(f"runtime result type {actual_type!r} incompatible with expected {expected_return!r}")
        elif expected_return != "" and actual_type != expected_return:
            problems.append(f"runtime result type {actual_type!r} != expected {expected_return!r}")

    return problems


def run_checks() -> list:
    results = []
    for case in CASES:
        problems = _check_case(case)
        results.append((case["name"], problems))
    return results


def main() -> int:
    print("=== 自己修正用テストケース: 型ヒント検査 ===")
    all_ok = True
    for name, problems in run_checks():
        if problems:
            all_ok = False
            print(f"[FAIL] {name}")
            for p in problems:
                print(f"       - {p}")
        else:
            print(f"[PASS] {name}")
    print("=== 結果:", "PASS" if all_ok else "FAIL（型ヒントの誤り/欠落が残っている）")
    return 0 if all_ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
