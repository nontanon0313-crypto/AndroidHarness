# consistency_check.py - 修正後のファイル整合性を検証する簡易テスト（構文エラー・インポートエラーを確認し、結果を出力する）
"""consistency_check.py — コード修正後の整合性確認テスト。

対象ファイル（デフォルト: ワークスペース内の全 .py、除外: .git / .harness-scratch / sandbox_repo）に対し
以下を検証する:
  1. 存在・読み込み可能性（OS エラーなし・UTF-8 デコード）
  2. 構文エラー（ast.parse。行・列・メッセージ付き）→ 常に致命エラー
  3. インポート検査（AST から import を収集し、find_spec とローカルファイル探索で
     解決可否を確認。コードは実行しない）
       - ローカルモジュール（同一ディレクトリまたはツリー内に .py あり）→ OK
       - 解決できないもの → 警告として報告
         （実行時 sys.path 注入・未インストールのサードパーティ依存のため、
          静的検査では誤検出し得る。--strict-imports で致命エラーに昇格可）
  4. 空ファイルの警告

使い方:
    python3 consistency_check.py                      # ワークスペース全体をスキャン
    python3 consistency_check.py FILE [FILE ...]      # 指定ファイルのみ検査
    python3 consistency_check.py --strict-imports ... # インポート解決不能も致命扱い
    python3 consistency_check.py --help               # ヘルプ表示

終了コード:
    0  整合性 OK（出力最後に "consistency_checked"）
    1  致命エラーあり（構文エラー、または --strict-imports 時のインポート問題）
    2  引数エラーなど使い方違反
"""

import argparse
import ast
import importlib.util
import os
import sys

EXCLUDE_DIRS = {".git", ".harness-scratch", "sandbox_repo", "__pycache__"}
MAX_REPORT = 40  # 1 種類あたりの最大表示件数


def collect_files(paths):
    """検査対象の .py ファイル一覧を返す。paths が空ならワークスペース全体。"""
    if paths:
        return [p for p in paths if p.endswith(".py")]
    found = []
    for root, dirs, files in os.walk("."):
        dirs[:] = sorted(d for d in dirs if d not in EXCLUDE_DIRS)
        for name in sorted(files):
            if name.endswith(".py"):
                found.append(os.path.join(root, name))
    return sorted(found)


def read_source(path):
    """(source, error) を返す。error は文字列または None。"""
    try:
        with open(path, "r", encoding="utf-8") as fh:
            return fh.read(), None
    except UnicodeDecodeError:
        return "", "非 UTF-8 エンコーディング（デコードエラー）"
    except OSError as e:
        return "", f"読み込みエラー: {e}"


def check_syntax(source, path):
    """構文チェック。エラーなしなら None、あれば (行, 列, メッセージ) を返す。"""
    if not source.strip():
        return None  # 空ファイルは呼び出し側で警告扱い
    try:
        ast.parse(source, filename=path)
        return None
    except SyntaxError as e:
        return (e.lineno or 1, e.offset or 0, e.msg)
    except ValueError as e:
        return (1, 0, f"パースエラー: {e}")


def collect_imports(source):
    """ソースから (トップレベルモジュール名リスト, 相対インポート数, sys.path 操作の有無) を返す。"""
    try:
        tree = ast.parse(source)
    except (SyntaxError, ValueError):
        return [], 0, False
    modules = set()
    relative = 0
    path_hack = "sys.path.insert" in source or "sys.path.append" in source
    for node in ast.walk(tree):
        if isinstance(node, ast.Import):
            for alias in node.names:
                modules.add(alias.name.split(".")[0])
        elif isinstance(node, ast.ImportFrom):
            if node.level and node.level > 0:
                relative += 1  # 相対インポートはローカル解決のみで判定
            elif node.module:
                modules.add(node.module.split(".")[0])
    return sorted(modules), relative, path_hack


def local_candidates():
    """ツリー全体からモジュール名 → .py パスの索引を作る（一度だけ走査）。"""
    index = {}
    for root, dirs, files in os.walk("."):
        dirs[:] = [d for d in dirs if d not in EXCLUDE_DIRS]
        for name in files:
            if name.endswith(".py"):
                index.setdefault(name[:-3], []).append(os.path.join(root, name))
    return index


def check_imports(path, source, index):
    """インポート解決検査。解決できない (モジュール名, 理由) のリストを返す。"""
    modules, _relative, path_hack = collect_imports(source)
    problems = []
    for mod in modules:
        if mod in index:
            continue  # ツリー内にローカルファイルあり → 解決可能とみなす
        try:
            if importlib.util.find_spec(mod) is not None:
                continue  # インストール済みモジュール（標準ライブラリ/サードパーティ）
        except (ImportError, ValueError, ModuleNotFoundError, AttributeError):
            pass
        if path_hack:
            problems.append((mod, "未解決（実行時 sys.path 注入の可能性）"))
        else:
            problems.append((mod, "未解決（サードパーティ依存か不足のローカルモジュール）"))
    return problems


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="修正後のファイル整合性確認テスト（構文・インポート）"
    )
    parser.add_argument("files", nargs="*", help="検査対象の .py ファイル（省略時は全スキャン）")
    parser.add_argument(
        "--strict-imports",
        action="store_true",
        help="インポート解決不能を致命エラーとして扱う（既定は警告）",
    )
    args = parser.parse_args(argv)

    files = collect_files(args.files)
    if not files:
        print("consistency_check: 検査対象の .py ファイルが見つかりません", file=sys.stderr)
        return 2

    index = local_candidates()
    syntax_errors = []  # (path, line, col, msg) — 致命
    import_problems = []  # (path, mod, reason) — 警告または致命
    warnings = []  # 表示用

    for path in files:
        source, rerr = read_source(path)
        if rerr is not None:
            syntax_errors.append((path, 1, 0, rerr))
            continue
        if not source.strip():
            warnings.append(f"{path}: 空ファイル")
            continue
        err = check_syntax(source, path)
        if err is not None:
            syntax_errors.append((path, err[0], err[1], err[2]))
            continue  # 構文エラーのファイルは import 検査をスキップ
        for mod, reason in check_imports(path, source, index):
            import_problems.append((path, mod, reason))

    print(f"consistency_check: {len(files)} ファイルを検査しました")
    for path, line, col, msg in syntax_errors[:MAX_REPORT]:
        print(f"  [SYNTAX] {path}:{line}:{col}: {msg}")
    if len(syntax_errors) > MAX_REPORT:
        print(f"  ... 他 {len(syntax_errors) - MAX_REPORT} 件")
    for path, mod, reason in import_problems[:MAX_REPORT]:
        print(f"  [IMPORT] {path}: '{mod}' {reason}")
    if len(import_problems) > MAX_REPORT:
        print(f"  ... 他 {len(import_problems) - MAX_REPORT} 件")
    for w in warnings[:MAX_REPORT]:
        print(f"  [WARN] {w}")

    fatal_imports = import_problems if args.strict_imports else []
    if syntax_errors or fatal_imports:
        print(
            f"consistency_check: 不合格 "
            f"(構文/読み込みエラー {len(syntax_errors)} 件"
            f" / インポート問題 {len(import_problems)} 件"
            f"{'（致命）' if args.strict_imports else '（警告）'})"
        )
        return 1

    print(
        f"consistency_check: 整合性 OK "
        f"(構文/読み込みエラー 0 件 / インポート問題 {len(import_problems)} 件"
        f"{'（致命）' if args.strict_imports else '（警告）'})"
    )
    print("consistency_checked")
    return 0


if __name__ == "__main__":
    sys.exit(main())
