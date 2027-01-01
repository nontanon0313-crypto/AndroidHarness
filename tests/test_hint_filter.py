# hint_filter の unittest：安全でない候補が False になることと、安全な候補が通ることを検証する。
import os
import sys
import unittest

# 作業場所の一番上から読めるようにする: self/ は __init__.py 付きパッケージなので
# 「from self.hint_filter import ...」が基本形。念のため相対パスのフォールバックも残す。
_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if _ROOT not in sys.path:
    sys.path.insert(0, _ROOT)

try:
    from self.hint_filter import is_safe, filter_candidates, check_function  # noqa: E402
except ImportError:  # 作業場所の一番上でない場所から実行される場合の保険
    _SELF_DIR = os.path.join(_ROOT, "self")
    if _SELF_DIR not in sys.path:
        sys.path.insert(0, _SELF_DIR)
    from hint_filter import is_safe, filter_candidates, check_function  # noqa: E402,F811

SRC = '''
def simple(a, b):
    return a + b

def annotated(x: int) -> int:
    return x

def partial_arg(x, y: int = 0):
    return x, y

def return_annotated(x) -> int:
    return int(x)

def with_star_args(a, *args, **kwargs):
    return a

def complex_default(x=[]):
    return x

def complex_default2(x={}):
    return x

def complex_default3(x=os.getcwd()):
    return x

def simple_default(x=None, y=3, z="s"):
    return x, y, z

def deco(f):
    return f

@deco
def decorated(x):
    return x

class C:
    def method(self, n):
        return n

    async def amethod(self, n):
        return n

def kwdefault(x, *, y=[]):
    return x, y
'''


class TestIsSafe(unittest.TestCase):
    def test_safe_candidate(self):
        ok, reason = is_safe(SRC, "simple", "a")
        self.assertTrue(ok)
        self.assertEqual(reason, "ok")

    def test_arg_already_annotated(self):
        ok, reason = is_safe(SRC, "annotated", "x")
        self.assertFalse(ok)
        self.assertEqual(reason, "return-annotated")

    def test_partial_arg_annotated(self):
        ok, reason = is_safe(SRC, "partial_arg", "y")
        self.assertFalse(ok)
        self.assertEqual(reason, "arg-annotated")

    def test_return_annotated(self):
        ok, reason = is_safe(SRC, "return_annotated", "x")
        self.assertFalse(ok)
        self.assertEqual(reason, "return-annotated")

    def test_varargs_rejected(self):
        ok, reason = is_safe(SRC, "with_star_args", "a")
        self.assertFalse(ok)
        self.assertEqual(reason, "varargs")

    def test_complex_default_list(self):
        ok, reason = is_safe(SRC, "complex_default", "x")
        self.assertFalse(ok)
        self.assertEqual(reason, "complex-default")

    def test_complex_default_dict(self):
        ok, reason = is_safe(SRC, "complex_default2", "x")
        self.assertFalse(ok)
        self.assertEqual(reason, "complex-default")

    def test_complex_default_call(self):
        ok, reason = is_safe(SRC, "complex_default3", "x")
        self.assertFalse(ok)
        self.assertEqual(reason, "complex-default")

    def test_complex_kwonly_default(self):
        ok, reason = is_safe(SRC, "kwdefault", "y")
        self.assertFalse(ok)
        self.assertEqual(reason, "complex-default")

    def test_safe_simple_defaults(self):
        for name in ("x", "y", "z"):
            ok, _ = is_safe(SRC, "simple_default", name)
            self.assertTrue(ok, name)

    def test_decorated_rejected(self):
        ok, reason = is_safe(SRC, "decorated", "x")
        self.assertFalse(ok)
        self.assertEqual(reason, "decorated")

    def test_self_rejected(self):
        ok, reason = is_safe(SRC, "method", "self")
        self.assertFalse(ok)
        self.assertEqual(reason, "self")

    def test_method_param_ok(self):
        ok, reason = is_safe(SRC, "method", "n")
        self.assertTrue(ok)

    def test_async_method_param_ok(self):
        ok, reason = is_safe(SRC, "amethod", "n")
        self.assertTrue(ok)

    def test_unknown_function(self):
        ok, reason = is_safe(SRC, "no_such_func", "a")
        self.assertFalse(ok)
        self.assertEqual(reason, "not-found")

    def test_unknown_arg(self):
        ok, reason = is_safe(SRC, "simple", "zzz")
        self.assertFalse(ok)
        self.assertEqual(reason, "not-found")

    def test_parse_error(self):
        ok, reason = is_safe("def broken(:\n", "broken", "x")
        self.assertFalse(ok)
        self.assertEqual(reason, "parse-error")

    def test_no_argname_function_level(self):
        ok, _ = is_safe(SRC, "simple", None)
        self.assertTrue(ok)
        ok, reason = is_safe(SRC, "with_star_args", None)
        self.assertFalse(ok)
        self.assertEqual(reason, "varargs")


class TestFilterCandidates(unittest.TestCase):
    def test_filter_tuple_candidates(self):
        cands = [
            ("simple", "a"),          # 安全
            ("annotated", "x"),       # 除外（注釈済み）
            ("complex_default", "x"), # 除外（複雑なデフォルト）
            ("with_star_args", "a"),  # 除外（可変長引数）
            ("method", "self"),       # 除外
            ("missing", "x"),         # 除外（関数なし）
        ]
        allowed = filter_candidates(SRC, cands)
        self.assertEqual(allowed, [("simple", "a")])

    def test_filter_dict_candidates(self):
        cands = [
            {"function": "partial_arg", "argument": "x"},   # 安全
            {"function": "partial_arg", "argument": "y"},   # 除外
            {"function": "decorated", "argument": "x"},     # 除外
        ]
        allowed = filter_candidates(SRC, cands)
        self.assertEqual(allowed, [{"function": "partial_arg", "argument": "x"}])

    def test_filter_broken_source(self):
        self.assertEqual(filter_candidates("def (:", [("a", "b")]), [])

    def test_filter_empty(self):
        self.assertEqual(filter_candidates(SRC, []), [])


class TestCheckFunction(unittest.TestCase):
    def test_check_function_direct(self):
        import ast
        tree = ast.parse(SRC)
        func = next(n for n in ast.walk(tree)
                    if isinstance(n, ast.FunctionDef) and n.name == "complex_default")
        ok, reason = check_function(func, "x")
        self.assertFalse(ok)
        self.assertEqual(reason, "complex-default")


if __name__ == "__main__":
    unittest.main()
