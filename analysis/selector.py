# analysis/selector.py: ASTで型ヒント欠けの関数定義を検索し、修正候補を論理的に選別する
"""Select functions missing type hints via AST, deterministically (not randomly)."""
import ast
from typing import List, Optional


def _annotation_to_str(annotation):
    if annotation is None:
        return None
    try:
        return ast.unparse(annotation)
    except Exception:
        return None


def _collect_all_params(args):
    params = []
    params.extend(getattr(args, "posonlyargs", []) or [])
    params.extend(args.args or [])
    if args.vararg is not None:
        params.append(args.vararg)
    params.extend(args.kwonlyargs or [])
    if args.kwarg is not None:
        params.append(args.kwarg)
    return params


def _function_has_full_hints(fn_node):
    if getattr(fn_node, "args", None) is None:
        return False
    for param in _collect_all_params(fn_node.args):
        if param.annotation is None:
            return False
    if getattr(fn_node, "returns", None) is None:
        return False
    return True


def find_untyped_functions(path):
    with open(path, "r", encoding="utf-8") as fh:
        source = fh.read()
    tree = ast.parse(source, filename=path)
    results = []
    for node in ast.walk(tree):
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            if _function_has_full_hints(node):
                continue
            missing = [p.arg for p in _collect_all_params(node.args) if p.annotation is None]
            if getattr(node, "returns", None) is None:
                missing.append("returns")
            results.append({
                "name": node.name,
                "lineno": node.lineno,
                "end_lineno": getattr(node, "end_lineno", node.lineno),
                "kind": "async" if isinstance(node, ast.AsyncFunctionDef) else "function",
                "missing": missing,
            })
    results.sort(key=lambda r: r["lineno"])
    return results


def select_fix_targets(path, limit=None):
    untyped = find_untyped_functions(path)
    return untyped[:limit] if limit is not None else untyped
