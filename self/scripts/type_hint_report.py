#!/usr/bin/env python3
"""役割: self/ 内の型ヒント不一致を検知し、結果を self/reports/type_hint_results.json に書き出す。"""
import json
import os
import shutil
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))  # self/
REPORT = os.path.join(ROOT, "reports", "type_hint_results.json")


def _real_ast():
    """self/ast.py シム対策で標準 ast を取得する。"""
    import sysconfig
    path = os.path.join(sysconfig.get_paths()["stdlib"], "ast.py")
    if os.path.isfile(path):
        import importlib.util
        spec = importlib.util.spec_from_file_location("_ast_stdlib_real", path)
        mod = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(mod)
        return mod
    import ast as fallback
    return fallback


def run_mypy():
    """mypy があれば実行し [(file, line, message)] を返す。無ければ None。"""
    import importlib.util
    exe = shutil.which("mypy")
    if exe is None and importlib.util.find_spec("mypy") is None:
        return None
    cmd = [exe, "--no-error-summary", "--no-color-output", ROOT] if exe else [
        sys.executable, "-m", "mypy", "--no-error-summary", "--no-color-output", ROOT]
    try:
        proc = subprocess.run(cmd, capture_output=True, text=True, timeout=300)
    except (OSError, subprocess.TimeoutExpired):
        return None
    if proc.returncode not in (0, 1):
        # mypy 自体が失敗（未インストール含む）→ 代替手段へ
        return None
    errors = []
    for line in proc.stdout.splitlines():
        # 形式: self/foo.py:12: error: message
        parts = line.split(":", 2)
        if len(parts) == 3 and "error:" in parts[2]:
            try:
                lineno = int(parts[1])
            except ValueError:
                continue
            msg = parts[2].split("error:", 1)[1].strip()
            errors.append((os.path.relpath(parts[0], ROOT), lineno, msg))
    return errors


def ast_scan():
    """mypy 代替: AST で型ヒントの不足/不一致を検出する。"""
    real_ast = _real_ast()
    errors = []
    for dirpath, dirnames, filenames in os.walk(ROOT):
        dirnames[:] = [d for d in dirnames
                       if d not in ("__pycache__", "reports", "node_modules")]
        for name in sorted(filenames):
            if not name.endswith(".py"):
                continue
            path = os.path.join(dirpath, name)
            rel = os.path.relpath(path, ROOT)
            try:
                with open(path, "r", encoding="utf-8", errors="replace") as fh:
                    tree = real_ast.parse(fh.read())
            except (SyntaxError, ValueError, OSError):
                continue
            for node in real_ast.walk(tree):
                if not isinstance(node, (real_ast.FunctionDef, real_ast.AsyncFunctionDef)):
                    continue
                args = node.args
                all_args = list(args.args) + list(args.kwonlyargs)
                for extra in (args.vararg, args.kwarg):
                    if extra is not None:
                        all_args.append(extra)
                hinted = any(getattr(a, "annotation", None) is not None for a in all_args)
                if node.returns is None and hinted:
                    errors.append((rel, node.lineno,
                                   "%s() missing return type hint (parameters are annotated)"
                                   % node.name))
                elif node.returns is not None and not hinted:
                    errors.append((rel, node.lineno,
                                   "%s() has return hint but no annotated parameters"
                                   % node.name))
                elif node.returns is None and not hinted:
                    # 引数・戻り値ともにヒントなしの関数（型ヒント不一致の候補）
                    errors.append((rel, node.lineno,
                                   "%s() missing return type hint (no hints at all)"
                                   % node.name))
    return errors


def main():
    mypy_result = run_mypy()
    if mypy_result is not None:
        raw = mypy_result
        tool = "mypy"
    else:
        raw = ast_scan()
        tool = "ast-fallback (mypy unavailable)"

    type_hint_errors = [
        {"file": f, "line": ln, "error": msg} for f, ln, msg in sorted(raw)
    ]
    result = {
        "tool": tool,
        "scanned": "self/",
        "generated_at": "2027-01-02",
        "count": len(type_hint_errors),
        "type_hint_errors": type_hint_errors,
    }
    os.makedirs(os.path.dirname(REPORT), exist_ok=True)
    with open(REPORT, "w", encoding="utf-8") as fh:
        json.dump(result, fh, ensure_ascii=False, indent=2)
    print("tool=%s errors=%d -> %s" % (tool, len(type_hint_errors), REPORT))
    for e in type_hint_errors[:10]:
        print("  %s:%s: %s" % (e["file"], e["line"], e["error"]))


if __name__ == "__main__":
    main()
