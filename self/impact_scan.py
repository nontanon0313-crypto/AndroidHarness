"""Python ソースを AST で読み、取り込み関係と名前の使われ方からファイル間の依存図を作り、修正したファイルの影響先と該当行を出す解析ツール。"""
# 読み込み方の注意: workspace 直下に同名の ast.py があると作業場所の一番上から実行した際に
# 標準 ast の代わりにそれを読み込み失敗する。そのため _load_ast_module() で真正の標準 ast を取り出す。
import argparse
import json
import os
import sys
import tempfile
from collections import defaultdict

# ---------- 標準 ast の堅い読み込み: 真正の ast に必ずある名前（3.8 以降共通、ツール使用分も含む） ----------
_AST_REQUIRED_NAMES = (
    "parse", "walk", "dump", "iter_child_nodes", "NodeVisitor", "Module",
    "FunctionDef", "AsyncFunctionDef", "ClassDef", "Import", "ImportFrom",
    "Name", "Load", "arg", "Constant", "Assign", "AnnAssign", "Expr")


def _is_stdlib_ast(mod):
    """真正の標準 ast モジュールか（名前が揃っているかで判定）。"""
    return mod is not None and all(hasattr(mod, n) for n in _AST_REQUIRED_NAMES)


def _load_ast_module():
    """作業場所直下の ast.py などに遮断されず、真正の標準 ast を返す。"""
    import glob
    import importlib.util as _ilu

    # 1) 素の import を試し、真正でなければ無視して候補探索へ進む
    try:
        import ast as candidate
        if _is_stdlib_ast(candidate):
            return candidate
    except Exception:
        pass  # shim が壊れている等: 例外は無視して候補から読み直す

    # 2) 候補パスを集める（sysconfig / os の居場所 / ハーネス既知の Termux 系標準ライブラリ / sys.path 各エントリ）
    candidates = []
    try:
        import sysconfig
        candidates.append(os.path.join(sysconfig.get_paths()["stdlib"], "ast.py"))
    except Exception:
        pass
    if getattr(os, "__file__", None):
        candidates.append(os.path.join(os.path.dirname(os.__file__), "ast.py"))
    for pat in ("/data/user/0/com.androidharness.*/files/linux/lib/python3*/ast.py",
                "/data/data/com.androidharness.*/files/linux/lib/python3*/ast.py"):
        candidates.extend(sorted(glob.glob(pat)))
    for entry in sys.path:
        if entry:
            candidates.append(os.path.join(entry, "ast.py"))

    seen = set()
    for path in candidates:
        if path in seen or not os.path.isfile(path):
            continue
        seen.add(path)
        try:
            spec = _ilu.spec_from_file_location("_stdlib_ast_real", path)
            if spec is None or spec.loader is None:
                continue
            mod = _ilu.module_from_spec(spec)
            spec.loader.exec_module(mod)
        except Exception:
            continue
        if _is_stdlib_ast(mod):
            sys.modules["ast"] = mod
            return mod
    raise ImportError("真正の標準 ast が見つかりません。確認済: " + ", ".join(sorted(seen) or ["(候補なし)"]))


ast = _load_ast_module()

SKIP_DIRS = {".git", "__pycache__", ".harness-scratch", "node_modules", ".sandbox-work", "snapshots"}


# ---------- ツリーの走査 ----------

def scan_tree(root):
    """root 以下の .py ファイルを構文木で読み、ファイルごとの情報を返す。"""
    files = {}
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        for fn in sorted(filenames):
            if not fn.endswith(".py"):
                continue
            path = os.path.normpath(os.path.join(dirpath, fn))
            info = parse_file(path, root)
            if info is not None:
                files[path] = info
    return files


def parse_file(path, root):
    """1 ファイルを読み、import・定義名・使用名（行付き）を抽出する。"""
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            src = f.read()
    except OSError:
        return None
    try:
        tree = ast.parse(src, filename=path)
    except SyntaxError:
        return None  # 壊れたファイルは依存図の対象外

    imports = []      # (モジュール名, from か, 行, バインドされた別名)
    defined = {}      # 定義名 -> 行
    used = defaultdict(list)  # 使用名 -> [行, ...]

    parents = {}
    for parent in ast.walk(tree):
        for child in ast.iter_child_nodes(parent):
            parents[child] = parent

    def module_level(node):
        """関数・クラスの本体の中でなく、モジュールの最上位階層にあるか。"""
        cur = parents.get(node)
        while cur is not None and not isinstance(cur, ast.Module):
            if isinstance(cur, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)):
                return False
            cur = parents.get(cur)
        return True

    for node in ast.walk(tree):
        if isinstance(node, ast.Import):
            for alias in node.names:
                bound = alias.asname or alias.name.split(".")[0]
                imports.append((alias.name, False, node.lineno, bound))
                used[bound].append(node.lineno)
        elif isinstance(node, ast.ImportFrom):
            mod = node.module or ""
            if node.level:  # 相対 import はパッケージ基準に直す
                mod = resolve_relative(path, root, node.level, mod)
            for alias in node.names:
                bound = alias.asname or alias.name
                imports.append((mod + ("." + alias.name if mod else ""), True, node.lineno, bound))
                used[bound].append(node.lineno)
        elif isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)):
            if module_level(node):
                defined.setdefault(node.name, node.lineno)
        elif isinstance(node, ast.Assign) and module_level(node):
            for t in node.targets:
                if isinstance(t, ast.Name):
                    defined.setdefault(t.id, node.lineno)
        elif isinstance(node, ast.AnnAssign) and module_level(node) and isinstance(node.target, ast.Name):
            defined.setdefault(node.target.id, node.lineno)

    for node in ast.walk(tree):
        if isinstance(node, ast.Name):
            used[node.id].append(node.lineno)

    return {
        "path": path,
        "module": module_name_for(path, root),
        "imports": imports,
        "defined": defined,
        "used": used,
    }


def resolve_relative(path, root, level, mod):
    """from . import x を絶対モジュール名に直す（best effort）。"""
    rel = os.path.relpath(path, root)
    pkg = os.path.dirname(rel).replace(os.sep, ".")
    if pkg.endswith(".__init__"):
        pkg = pkg[: -len(".__init__")]
    parts = [p for p in pkg.split(".") if p]
    if level > 1 and len(parts) >= level - 1:
        parts = parts[: -(level - 1)]
    base = ".".join(parts)
    return (base + "." + mod) if (base and mod) else (base or mod)


def module_name_for(path, root):
    """ファイルパスからモジュール名を作る（pkg.mod 形式、拡張子なし）。"""
    rel = os.path.relpath(path, root)
    parts = rel.split(os.sep)
    if parts[-1] == "__init__.py":
        parts = parts[:-1]
    mod = ".".join(parts)
    if mod.endswith(".py"):
        mod = mod[:-3]
    return mod


# ---------- 依存図 ----------

def build_graph(files):
    """モジュール名→ファイル索引を作り、依存辺 [(依存側, 依存先, 行, 理由)] を返す。"""
    by_module = {}
    for path, info in files.items():
        mod = info["module"]
        if mod and mod not in by_module:
            by_module[mod] = path

    # 定義名→ファイル索引
    defined_in = defaultdict(list)  # 名前 -> [(file, 行)]
    for path, info in files.items():
        for name, line in info["defined"].items():
            defined_in[name].append((path, line))

    edges = []
    for path, info in files.items():
        # 1) import による辺
        for mod, is_from, line, bound in info["imports"]:
            target = resolve_module(mod, by_module)
            if target and target != path:
                how = "from-import" if is_from else "import"
                edges.append((path, target, line, "%s %s" % (how, mod)))
        # 2) 名前の使用による辺（自分が定義していない名前）
        for name, lines in info["used"].items():
            for def_path, _ in defined_in.get(name, []):
                if def_path != path:
                    for ln in lines:
                        edges.append((path, def_path, ln, "name %r" % name))
    return by_module, edges


def resolve_module(mod, by_module):
    """モジュール名をファイルに解決する（完全一致→末尾一致の長い順）。"""
    if mod in by_module:
        return by_module[mod]
    parts = mod.split(".")
    while parts:
        key = ".".join(parts)
        if key in by_module:
            return by_module[key]
        parts.pop()
    return None


def impact_of(changed, edges):
    """changed に依存するファイルを逆辺で辿り、{ファイル: [(行, 理由)]} を返す。"""
    affected = {}
    frontier = [changed]
    seen = {changed}
    while frontier:
        nxt = []
        for cur in frontier:
            for src, dst, line, why in edges:
                if dst == cur:
                    # 該当する辺はすべて行として記録する
                    affected.setdefault(src, []).append((line, why))
                    if src not in seen:
                        seen.add(src)
                        nxt.append(src)
        frontier = nxt
    return affected


# ---------- 出力 ----------

def rel(path, root):
    try:
        return os.path.relpath(path, root)
    except ValueError:
        return path


def report(changed, root, files, as_json=False):
    """影響レポートを出力する。"""
    target = None
    if os.path.exists(changed):
        target = os.path.normpath(changed)
    else:
        want = changed.replace("/", os.sep)
        for path, info in files.items():
            if want in (info["module"], path):
                target = path
                break
    if target is None:
        print("影響元が見つかりません: %s" % changed)
        return False

    by_module, edges = build_graph(files)
    affected = impact_of(target, edges)

    if as_json:
        data = {
            "changed": rel(target, root),
            "affected": {
                rel(f, root): sorted({"%d:%s" % (ln, why) for ln, why in v})
                for f, v in affected.items()
            },
        }
        print(json.dumps(data, ensure_ascii=False, indent=2))
        return True

    print("修正ファイル: %s" % rel(target, root))
    if not affected:
        print("影響先はありません。")
        return True
    print("影響を受けるファイル: %d 件" % len(affected))
    for f in sorted(affected):
        print("  %s" % rel(f, root))
        for line, why in sorted({(ln, why) for ln, why in affected[f]}):
            print("    行 %d: %s" % (line, why))
    return True


# ---------- 自己テスト ----------

SELF_SAMPLE = {
    "pkg/__init__.py": "",
    "pkg/core.py": (
        "CONSTANT = 42\n"
        "def helper(x):\n"
        "    return x + CONSTANT\n"
    ),
    "pkg/util.py": (
        "from pkg.core import helper\n"
        "\n"
        "def wrap(v):\n"
        "    return helper(v) * 2\n"
    ),
    "main.py": (
        "from pkg.core import CONSTANT\n"
        "from pkg import util\n"
        "\n"
        "def run():\n"
        "    return util.wrap(CONSTANT)\n"
    ),
}


def self_test():
    """内蔵の見本ツリーで依存図と影響先を検査する。"""
    with tempfile.TemporaryDirectory(prefix="impact_scan_") as tmp:
        root = os.path.join(tmp, "sample")
        os.makedirs(root)
        for name, content in SELF_SAMPLE.items():
            full = os.path.join(root, name)
            os.makedirs(os.path.dirname(full), exist_ok=True)
            with open(full, "w", encoding="utf-8") as f:
                f.write(content)

        files = scan_tree(root)
        assert len(files) == 4, "見本のファイル数違い: %d" % len(files)

        core = [p for p in files if files[p]["module"] == "pkg.core"][0]
        by_module, edges = build_graph(files)

        # core を変えた場合の影響
        affected = impact_of(core, edges)
        names = {rel(p, root) for p in affected}
        assert "pkg/util.py" in names, "util.py が影響先にいるべき: %s" % names
        assert "main.py" in names, "main.py が影響先にいるべき: %s" % names

        # 該当行の検査: util.py は helper 使用行(4行目)、main.py は import/使用行
        util_path = [p for p in affected if rel(p, root) == "pkg/util.py"][0]
        util_lines = {ln for ln, _ in affected[util_path]}
        assert 4 in util_lines, "util.py の helper 使用行(4)が検出されない: %s" % util_lines
        main_path = [p for p in affected if rel(p, root) == "main.py"][0]
        main_lines = {ln for ln, _ in affected[main_path]}
        assert 1 in main_lines and 5 in main_lines, "main.py の該当行不足: %s" % main_lines

        # 逆方向: main.py を変えても core/util には影響しない
        main_file = [p for p in files if rel(p, root) == "main.py"][0]
        affected2 = impact_of(main_file, edges)
        assert all(rel(p, root) == "main.py" for p in affected2), \
            "余計な影響先: %s" % [rel(p, root) for p in affected2]

        # import 解決の検査
        assert resolve_module("pkg.core", by_module) == core
        assert resolve_module("pkg.core.helper", by_module) == core
        assert resolve_module("nonexistent.mod", by_module) is None

        # 報告出力も確認（stdout に出る）
        assert report(core, root, files)

    print("自己テスト: 4 ファイル・依存 3 種（import/from-import/名前使用）・逆方向 None を確認")
    print("SCAN_OK")


# ---------- エントリポイント ----------

def main(argv=None):
    ap = argparse.ArgumentParser(description="Python ソースの影響範囲スキャナ")
    ap.add_argument("changed", nargs="?", help="修正したファイルのパスまたはモジュール名")
    ap.add_argument("--root", default=".", help="走査対象のルート（既定: カレントディレクトリ）")
    ap.add_argument("--json", action="store_true", help="JSON で出力する")
    ap.add_argument("--self-test", action="store_true", help="内蔵見本で自己確認し SCAN_OK と印字する")
    args = ap.parse_args(argv)

    if args.self_test:
        self_test()
        return 0
    if not args.changed:
        ap.print_help()
        return 2

    root = os.path.normpath(args.root)
    files = scan_tree(root)
    if not report(args.changed, root, files, as_json=args.json):
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
