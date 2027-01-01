# 役割: self/ 内 .py の関数引数・戻り値の型ヒント不足を ast で走査し result/type_hint_report.txt に一覧出力する
import importlib.util
import sys
import sysconfig
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parents[2]  # ワークスペースルート（self/tools/ の二段上）
SCAN_DIR = BASE_DIR / "self"
REPORT_PATH = BASE_DIR / "result" / "type_hint_report.txt"
SKIP_DIR_NAMES = {"__pycache__", ".harness-scratch", ".git"}


def _load_stdlib_ast():
    """self/ast.py シムを回避し、標準ライブラリの ast を明示ロードして返す。"""
    stdlib = sysconfig.get_paths()["stdlib"]
    spec = importlib.util.spec_from_file_location("_stdlib_ast", str(Path(stdlib) / "ast.py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


ast = _load_stdlib_ast()


def scan_file(path, rel, findings):
    """1 ファイルをパースし、型ヒント欠損の検出を findings に追加する。戻り値は検出数。"""
    try:
        source = path.read_text(encoding="utf-8")
        tree = ast.parse(source, filename=str(path))
    except (OSError, UnicodeDecodeError, SyntaxError, ValueError, RecursionError) as exc:
        message = getattr(exc, "msg", None) or str(exc)
        findings.append((rel, 1, "parse_error", message[:200]))
        return -1  # -1 は parse_error を表す（件数に含めない）
    count = 0
    for node in ast.walk(tree):
        if not isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            continue
        for arg_name, missing in _missing_params(node):
            findings.append((rel, node.lineno, "missing_type_hint",
                             f"{node.name}() の引数 {arg_name} に注釈なし"))
            count += 1
        if node.returns is None:
            findings.append((rel, node.lineno, "missing_type_hint",
                             f"{node.name}() の戻り値に注釈なし"))
            count += 1
    return count


def _missing_params(func_node):
    """self/cls 以外の注釈なし引数名を (引数名, True) のリストで返す。"""
    args = func_node.args
    positional = list(getattr(args, "posonlyargs", [])) + list(args.args)
    candidates = positional + list(args.kwonlyargs)
    if args.vararg is not None:
        candidates.append(args.vararg)
    if args.kwarg is not None:
        candidates.append(args.kwarg)
    missing = []
    for arg in candidates:
        if arg.arg in ("self", "cls"):
            continue
        if arg.annotation is None:
            missing.append((arg.arg, True))
    return missing


def collect_py_files():
    """SCAN_DIR 配下の走査対象 .py をソート済みのリストで返す。"""
    if not SCAN_DIR.is_dir():
        return []
    return sorted(
        path for path in SCAN_DIR.rglob("*.py")
        if not any(part in SKIP_DIR_NAMES for part in path.relative_to(SCAN_DIR).parts)
    )


def write_report(findings, scanned, total_missing, parse_errors):
    """result/type_hint_report.txt に一覧と集計を書き出す。"""
    lines = []
    lines.append("# 型ヒント不足レポート (missing_type_hint)")
    lines.append(f"走査ファイル数: {scanned}")
    lines.append(f"parse_error: {parse_errors}")
    lines.append(f"missing_type_hint 検出件数: {total_missing}")
    lines.append("")
    for rel, line_no, kind, detail in findings:
        lines.append(f"{kind}\t{rel}:{line_no}\t{detail}")
    REPORT_PATH.parent.mkdir(parents=True, exist_ok=True)
    REPORT_PATH.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main():
    py_files = collect_py_files()
    if not py_files:
        print(f"スキャン対象が存在しません: {SCAN_DIR}")
        return 1
    findings = []
    total_missing = 0
    parse_errors = 0
    for path in py_files:
        rel = path.relative_to(BASE_DIR).as_posix()
        result = scan_file(path, rel, findings)
        if result < 0:
            parse_errors += 1
        else:
            total_missing += result
    write_report(findings, len(py_files), total_missing, parse_errors)
    print(f"走査ファイル数: {len(py_files)}")
    print(f"missing_type_hint 検出件数: {total_missing}")
    print(f"出力: {REPORT_PATH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
