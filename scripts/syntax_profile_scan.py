# 役割: self/ 内の主要な .py ファイルを ast で統計解析し syntax_profile_report.txt を生成するスクリプト
import ast
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SELF_DIR = os.path.join(ROOT, "self")
OUT_PATH = os.path.join(ROOT, "syntax_profile_report.txt")

# 「主要な .py」として解析対象にするディレクトリ（サンプル/テストデータは除外）
SKIP_DIRS = {"__pycache__", ".git"}
# 解析から外すファイル名（before/after サンプル・テスト対象スタブ）
SKIP_FILES = {"sample_before.py", "sample_after.py", "case1_before.py",
              "case1_after.py", "case2_before.py", "case2_after.py",
              "case3_before.py", "case3_after.py"}


def collect_files():
    files = []
    for base, dirs, names in os.walk(SELF_DIR):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        for n in sorted(names):
            if n.endswith(".py") and n not in SKIP_FILES:
                files.append(os.path.join(base, n))
    return sorted(files)


def profile_file(path):
    with open(path, "r", encoding="utf-8") as f:
        src = f.read()
    try:
        tree = ast.parse(src)
    except SyntaxError as e:
        return {"path": path, "error": str(e)}

    stats = {
        "path": path,
        "lines": src.count("\n") + 1,
        "bytes": len(src.encode("utf-8")),
        "classes": 0,
        "functions": 0,
        "async_functions": 0,
        "decorators": 0,
        "decorated_functions": 0,
        "type_annotated_args": 0,
        "total_args": 0,
        "returns_annotated": 0,
        "with_blocks": 0,
        "try_blocks": 0,
        "except_handlers": 0,
        "comprehensions": 0,
        "fstrings": 0,
        "lambdas": 0,
        "global_stmts": 0,
        "imports": 0,
        "import_from": 0,
        "top_level_defs": 0,
        "nested_functions": 0,
        "dataclasses": 0,
        "properties": 0,
    }

    class V(ast.NodeVisitor):
        def visit_ClassDef(self, node):
            stats["classes"] += 1
            for d in node.decorator_list:
                stats["decorators"] += 1
                name = ast.unparse(d.func) if isinstance(d, ast.Call) else ast.unparse(d)
                if name in ("dataclass", "dataclasses.dataclass"):
                    stats["dataclasses"] += 1
            self.generic_visit(node)

        def visit_FunctionDef(self, node):
            stats["functions"] += 1
            if node.decorator_list:
                stats["decorated_functions"] += 1
                stats["decorators"] += len(node.decorator_list)
            if stats.get("_depth", 0) > 0:
                stats["nested_functions"] += 1
            for a in list(node.args.args) + list(node.args.kwonlyargs):
                stats["total_args"] += 1
                if a.annotation is not None:
                    stats["type_annotated_args"] += 1
            if node.returns is not None:
                stats["returns_annotated"] += 1
            for d in node.decorator_list:
                name = ast.unparse(d.func) if isinstance(d, ast.Call) else ast.unparse(d)
                if name in ("property",):
                    stats["properties"] += 1
            stats["_depth"] = stats.get("_depth", 0) + 1
            self.generic_visit(node)
            stats["_depth"] -= 1

        def visit_AsyncFunctionDef(self, node):
            stats["async_functions"] += 1
            stats["functions"] += 1
            self.generic_visit(node)

        def visit_With(self, node):
            stats["with_blocks"] += 1
            self.generic_visit(node)

        def visit_Try(self, node):
            stats["try_blocks"] += 1
            self.generic_visit(node)

        def visit_ExceptHandler(self, node):
            stats["except_handlers"] += 1
            self.generic_visit(node)

        def visit_ListComp(self, node):
            stats["comprehensions"] += 1
            self.generic_visit(node)

        def visit_DictComp(self, node):
            stats["comprehensions"] += 1
            self.generic_visit(node)

        def visit_SetComp(self, node):
            stats["comprehensions"] += 1
            self.generic_visit(node)

        def visit_GeneratorExp(self, node):
            stats["comprehensions"] += 1
            self.generic_visit(node)

        def visit_JoinedStr(self, node):
            stats["fstrings"] += 1
            self.generic_visit(node)

        def visit_Lambda(self, node):
            stats["lambdas"] += 1
            self.generic_visit(node)

        def visit_Global(self, node):
            stats["global_stmts"] += 1
            self.generic_visit(node)

        def visit_Import(self, node):
            stats["imports"] += len(node.names)
            self.generic_visit(node)

        def visit_ImportFrom(self, node):
            stats["import_from"] += 1
            self.generic_visit(node)

    v = V()
    v.visit(tree)
    for node in tree.body:
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)):
            stats["top_level_defs"] += 1
    return stats


def rel(p):
    return os.path.relpath(p, ROOT)


def main():
    files = collect_files()
    results = []
    errors = []
    for f in files:
        s = profile_file(f)
        if "error" in s:
            errors.append((rel(f), s["error"]))
        else:
            results.append(s)

    total = {k: sum(r[k] for r in results) for k in results[0] if k != "path"} if results else {}
    n = len(results)

    lines = []
    lines.append("self/ Python 構文プロファイル調査レポート")
    lines.append("=" * 60)
    lines.append(f"対象: self/ 直下・サブディレクトリの .py（before/after サンプルは除外）")
    lines.append(f"解析ファイル数: {n} / 収集 {len(files)}（構文エラー {len(errors)}）")
    lines.append("")

    if errors:
        lines.append("[構文エラーファイル]")
        for p, e in errors:
            lines.append(f"  - {p}: {e}")
        lines.append("")

    lines.append("[全体サマリ（ファイルあたり平均）]")
    if n:
        for k in ["lines", "bytes", "classes", "functions", "async_functions",
                  "decorators", "decorated_functions", "with_blocks", "try_blocks",
                  "comprehensions", "fstrings", "lambdas", "global_stmts", "imports"]:
            lines.append(f"  {k:22s}: 合計 {total[k]:5d} / 平均 {total[k]/n:7.2f}")
        if total["functions"]:
            pct_args = 100.0 * total["type_annotated_args"] / max(total["total_args"], 1)
            pct_ret = 100.0 * total["returns_annotated"] / total["functions"]
            pct_dec = 100.0 * total["decorated_functions"] / total["functions"]
            lines.append(f"  型ヒント付き引数比率      : {total['type_annotated_args']}/{total['total_args']} ({pct_args:.1f}%)")
            lines.append(f"  戻り値アノテーション率    : {total['returns_annotated']}/{total['functions']} ({pct_ret:.1f}%)")
            lines.append(f"  デコレータ付き関数比率    : {total['decorated_functions']}/{total['functions']} ({pct_dec:.1f}%)")
        lines.append(f"  dataclass 使用数        : {total['dataclasses']}")
        lines.append(f"  @property 使用数        : {total['properties']}")
        lines.append(f"  ネスト関数数             : {total['nested_functions']}")
        lines.append(f"  except ハンドラ数        : {total['except_handlers']}")
    lines.append("")

    lines.append("[デコレータ多用度ランキング（デコレータ数/ファイル, 上位15）]")
    ranked = sorted(results, key=lambda r: -r["decorators"])
    for r in ranked[:15]:
        lines.append(f"  {r['decorators']:3d}  {rel(r['path'])}")
    lines.append("")

    lines.append("[クラス定義数ランキング（上位15）]")
    for r in sorted(results, key=lambda r: -r["classes"])[:15]:
        lines.append(f"  {r['classes']:3d}  {rel(r['path'])}")
    lines.append("")

    lines.append("[ファイル行数ランキング（上位15）]")
    for r in sorted(results, key=lambda r: -r["lines"])[:15]:
        lines.append(f"  {r['lines']:5d}  {rel(r['path'])}")
    lines.append("")

    lines.append("[型ヒント密度が高いファイル（アノテーション比率, 上位10）]")
    ann = [r for r in results if r["total_args"] > 0]
    for r in sorted(ann, key=lambda r: -(r["type_annotated_args"]/r["total_args"]))[:10]:
        ratio = r["type_annotated_args"] / r["total_args"] * 100
        lines.append(f"  {ratio:5.1f}%  ({r['type_annotated_args']}/{r['total_args']})  {rel(r['path'])}")
    lines.append("")

    lines.append("[差分生成エンジン設計への含意（メモ）]")
    lines.append("  - クラス中心のコードは行単位の diff より AST 単位（クラス/関数ノイズ）")
    lines.append("    の置換の方が安全。クラス数が多いファイルはメソッド単位のマージを検討。")
    lines.append("  - デコレータ/非同期関数が存在するファイルは、挿入位置の判定に")
    lines.append("    デコレータ行をまたぐ必要があり、行ベースパッチの誤判定リスクが高い。")
    lines.append("  - try/except・with が多用されている箇所はインデント変更を伴う")
    lines.append("    編集になりやすく、コンテキスト行の一致検証（diff_guard 系）が必要。")
    lines.append("  - 型ヒントの付与率は低く、引数アノテーションの自動挿入は")
    lines.append("    hint_filter スキャナとの連携が有効。")
    lines.append("")
    lines.append("[ファイル別詳細]")
    for r in results:
        lines.append(f"  {rel(r['path'])}: lines={r['lines']} classes={r['classes']} "
                     f"funcs={r['functions']} async={r['async_functions']} "
                     f"dec={r['decorators']} annotated_args={r['type_annotated_args']}/{r['total_args']}")

    with open(OUT_PATH, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(f"written: {rel(OUT_PATH)} ({n} files, {len(errors)} errors)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
