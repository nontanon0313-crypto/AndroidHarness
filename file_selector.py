"""差分生成エンジンの入力リスト確定用: self/ 配下から修正候補ファイルを選別するスクリプト。"""
import ast
import os
import sys

ROOT = os.path.dirname(os.path.abspath(__file__))
SELF_DIR = os.path.join(ROOT, "self")

# 除外するディレクトリ名（ノイズ・キャッシュ・git 内部）
EXCLUDE_DIRS = {"__pycache__", ".git", "logs", "diffs", ".harness-scratch"}

# 修正対象の優先ディレクトリ（この配下はヒント有無に関わらず候補にする）
PRIORITY_DIRS = ("self/tools", "self/utils", "self/core", "self/git")


def iter_py_files(base):
    """base 配下の .py ファイルを再帰的に列挙する。"""
    for dirpath, dirnames, filenames in os.walk(base):
        dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
        for name in sorted(filenames):
            if name.endswith(".py"):
                yield os.path.join(dirpath, name)


def rel_path(path):
    """絶対パスを self/ 起点の相対パス（self/ 始まり）にする。"""
    return os.path.relpath(path, ROOT).replace(os.sep, "/")


def missing_hint_count(path):
    """ファイル内の型ヒント欠落関数を数える。パース不能なら None を返す。"""
    try:
        with open(path, "r", encoding="utf-8") as f:
            tree = ast.parse(f.read(), filename=path)
    except (SyntaxError, ValueError, OSError):
        return None

    count = 0

    class _Visitor(ast.NodeVisitor):
        def visit_FunctionDef(self, node):
            nonlocal count
            if node.returns is None:
                count += 1
            for arg in list(node.args.args) + list(node.args.kwonlyargs):
                if arg.arg not in ("self", "cls") and arg.annotation is None:
                    count += 1
            self.generic_visit(node)

        visit_AsyncFunctionDef = visit_FunctionDef

    _Visitor().visit(tree)
    return count


def select_candidates(base):
    """修正候補を (relpath, reason, score) のリストで返す。"""
    candidates = []
    for path in iter_py_files(base):
        rp = rel_path(path)
        reasons = []

        # 条件1: 優先ディレクトリ配下
        if any(rp.startswith(d + "/") for d in PRIORITY_DIRS):
            reasons.append("priority_dir")

        # 条件2: 型ヒント欠落がある
        gap = missing_hint_count(path)
        if gap is None:
            reasons.append("parse_error")
        elif gap > 0:
            reasons.append("missing_type_hints(%d)" % gap)

        if reasons:
            # スコア: ヒント欠落数が多いほど、優先ディレクトリは加算
            score = gap if gap is not None else 0
            if "priority_dir" in reasons:
                score += 1
            candidates.append((rp, ",".join(reasons), score))

    # スコア降順、同点ならパス昇順
    candidates.sort(key=lambda c: (-c[2], c[0]))
    return candidates


def main():
    if not os.path.isdir(SELF_DIR):
        print("ERROR: self/ が見つかりません: %s" % SELF_DIR)
        return 1

    total = sum(1 for _ in iter_py_files(SELF_DIR))
    candidates = select_candidates(SELF_DIR)

    print("self/ 配下の .py ファイル数: %d" % total)
    print("修正候補ファイル数: %d" % len(candidates))
    print("--- candidates (path | reason | score) ---")
    for rp, reason, score in candidates:
        print("self_candidate\t%s\t%s\t%d" % (rp, reason, score))

    # 機械可読なファイルリスト（差分生成エンジンの入力として利用）
    out_path = os.path.join(ROOT, "out", "candidate_files.txt")
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        for rp, _reason, _score in candidates:
            f.write(rp + "\n")
    print("候補リストを %s に保存しました" % os.path.relpath(out_path, ROOT))

    if not candidates:
        # 候補が0でもスクリプトは成功扱い（self/ の存在を出力に含む）
        print("NOTE: 候補は0件でした（self/ スキャンは正常終了）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
