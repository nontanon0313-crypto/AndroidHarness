# 型ヒント不一致を ast で検出し self/failure_patterns.json に記録するスクリプト
import ast
import json
import sys
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parents[2]  # ワークスペースルート（self/tools/ の二段上）
SCAN_DIR = BASE_DIR / "self"
OUTPUT_PATH = SCAN_DIR / "failure_patterns.json"
SKIP_DIR_NAMES = {".git", "__pycache__", ".harness-scratch"}

# 認識する組み込み型名（注釈側・リテラル推論側の両方で使用）
KNOWN_TYPES = {"int", "float", "str", "bool", "list", "tuple", "dict", "set", "bytes", "NoneType"}

# (注釈型, リテラル推論型) の組で互換とみなすもの（Python の型変換による誤検知回避）
COMPATIBLE_PAIRS = {("int", "bool"), ("float", "int")}


def literal_type(node):
    """単純リテラルから組み込み型名を推論する。単純リテラルでなければ None を返す。"""
    if isinstance(node, ast.Constant):
        value = node.value
        if value is None:
            return "NoneType"
        if isinstance(value, bool):  # bool は int より先に判定する
            return "bool"
        if isinstance(value, int):
            return "int"
        if isinstance(value, float):
            return "float"
        if isinstance(value, str):
            return "str"
        if isinstance(value, bytes):
            return "bytes"
        if isinstance(value, list):
            return "list"
        if isinstance(value, tuple):
            return "tuple"
        if isinstance(value, dict):
            return "dict"
        if isinstance(value, (set, frozenset)):
            return "set"
        return None  # 複素数・Ellipsis などはスキップして誤検知を防ぐ
    if isinstance(node, ast.UnaryOp) and isinstance(node.op, (ast.USub, ast.UAdd)):
        inner = literal_type(node.operand)  # -1 や +1.5 のような単純な数値リテラルのみ許容
        return inner if inner in ("int", "float") else None
    return None


def annotation_type(node):
    """注釈から単純な型名を取り出す。complex な注釈は None を返してスキップする。"""
    if node is None:
        return None
    if isinstance(node, ast.Name):
        if node.id in KNOWN_TYPES:
            return node.id
        if node.id == "None":
            return "NoneType"
        return None
    if isinstance(node, ast.Constant):
        if node.value is None:
            return "NoneType"
        if isinstance(node.value, str):
            name = node.value.strip()  # 文字列注釈 "int" などにも対応
            if name in KNOWN_TYPES:
                return name
            if name == "None":
                return "NoneType"
        return None
    return None  # Optional[int] / list[int] 等の Subscript や Attribute はスキップ


def is_mismatch(annotated, inferred):
    """注釈型とリテラル推論型の不一致を判定する（昇格の互換ルールを含む）。"""
    if annotated is None or inferred is None:
        return False
    if (annotated, inferred) in COMPATIBLE_PAIRS:
        return False
    return annotated != inferred


def make_finding(rel, line, error_type, message):
    return {"file": rel, "line": line, "error_type": error_type, "message": message}


def assignment_target_name(node):
    if isinstance(node, ast.Name):
        return node.id
    return "target"


def check_annotated_assignment(node, rel, findings):
    """a) 注釈付き代入: x: <型> = <リテラル> の不一致を検出する。"""
    ann = annotation_type(node.annotation)
    lit = literal_type(node.value)
    if is_mismatch(ann, lit):
        name = assignment_target_name(node.target)
        findings.append(make_finding(
            rel, node.lineno, "annotation_mismatch",
            f"注釈付き代入の不一致: {name}: 注釈は {ann} だがリテラルは {lit}"))


def iter_direct_returns(func_node):
    """この関数に直接属する Return ノードを返す（ネストした関数/ラムダには入らない）。"""
    stack = list(func_node.body)
    while stack:
        cur = stack.pop()
        if isinstance(cur, (ast.FunctionDef, ast.AsyncFunctionDef, ast.Lambda)):
            continue
        if isinstance(cur, ast.Return):
            yield cur
        stack.extend(ast.iter_child_nodes(cur))


def check_parameter(arg, default, func_node, rel, findings):
    """c) パラメータ注釈 vs デフォルト値の不一致を検出する。"""
    if default is None:
        return
    ann = annotation_type(arg.annotation)
    lit = literal_type(default)
    if is_mismatch(ann, lit):
        line = getattr(arg, "lineno", None) or func_node.lineno
        findings.append(make_finding(
            rel, line, "default_mismatch",
            f"パラメータ既定値の不一致: {func_node.name}({arg.arg}): "
            f"注釈は {ann} だが既定値リテラルは {lit}"))


def check_function(func_node, rel, findings):
    """b) 戻り値注釈 vs リテラル return、c) パラメータ注釈 vs デフォルト値を検出する。"""
    ret_ann = annotation_type(func_node.returns)
    for ret_node in iter_direct_returns(func_node):
        if ret_node.value is None:
            continue
        lit = literal_type(ret_node.value)
        if is_mismatch(ret_ann, lit):
            findings.append(make_finding(
                rel, ret_node.lineno, "return_mismatch",
                f"戻り値注釈の不一致: {func_node.name}() は {ret_ann} と注釈されているが "
                f"{lit} リテラルを返している"))
    args = func_node.args
    positional = list(getattr(args, "posonlyargs", [])) + list(args.args)
    defaults = list(args.defaults)
    offset = len(positional) - len(defaults)  # defaults は末尾から対応付く
    for index, arg in enumerate(positional):
        default = defaults[index - offset] if index >= offset else None
        check_parameter(arg, default, func_node, rel, findings)
    for arg, default in zip(args.kwonlyargs, args.kw_defaults):
        check_parameter(arg, default, func_node, rel, findings)


def scan_file(path, rel, findings):
    try:
        source = path.read_text(encoding="utf-8")
    except (OSError, UnicodeDecodeError) as exc:
        findings.append(make_finding(rel, 1, "parse_error", f"ファイル読み取り失敗: {exc}"))
        return
    try:
        tree = ast.parse(source, filename=str(path))
    except (SyntaxError, ValueError, RecursionError) as exc:
        line = getattr(exc, "lineno", None) or 1
        message = getattr(exc, "msg", None) or str(exc)
        findings.append(make_finding(rel, line, "parse_error", f"構文解析失敗: {message}"))
        return
    for node in ast.walk(tree):
        if isinstance(node, ast.AnnAssign):
            if node.value is not None:
                check_annotated_assignment(node, rel, findings)
        elif isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            check_function(node, rel, findings)


def load_existing(path):
    """既存の JSON 配列を読み込む。壊れていれば空配列からやり直す。"""
    if not path.exists():
        return []
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return []
    return data if isinstance(data, list) else []


def main():
    if not SCAN_DIR.is_dir():
        print(f"スキャン対象が存在しません: {SCAN_DIR}")
        return 1
    py_files = sorted(
        path for path in SCAN_DIR.rglob("*.py")
        if not any(part in SKIP_DIR_NAMES for part in path.relative_to(SCAN_DIR).parts)
    )
    findings = []
    for path in py_files:
        rel = path.relative_to(BASE_DIR).as_posix()
        scan_file(path, rel, findings)

    existing = load_existing(OUTPUT_PATH)
    seen = {(item.get("file"), item.get("line"), item.get("error_type"))
            for item in existing if isinstance(item, dict)}
    added = 0
    for finding in findings:
        key = (finding["file"], finding["line"], finding["error_type"])
        if key in seen:  # 同じ file+line+error_type は重複追加しない
            continue
        seen.add(key)
        existing.append(finding)
        added += 1

    OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT_PATH.write_text(
        json.dumps(existing, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    print(f"スキャンしたファイル数: {len(py_files)}")
    print(f"新規検出数: {added}")
    print(f"検出件数（総記録数）: {len(existing)}")
    print(f"出力パス: {OUTPUT_PATH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
