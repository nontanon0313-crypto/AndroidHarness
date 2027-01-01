"""self/ 配下を再帰走査して対象 .py ファイルのリストを返すディレクトリ走査器。"""

import os

# 走査対象の拡張子（将来の選定ロジックの基盤: ここに追加する）
TARGET_EXTENSIONS = {".py"}

# 除外するディレクトリ名（不要・巨大な領域）
EXCLUDED_DIRS = {
    ".git",
    "__pycache__",
    ".harness-scratch",
    ".harness-probe",
    "node_modules",
    ".venv",
    "venv",
}

# scan_self が探索する基準ディレクトリ（このファイルの位置基準）
SELF_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "self")


def _is_target(path: str) -> bool:
    """パスが対象拡張子を持つかを返す。"""
    return os.path.splitext(path)[1].lower() in TARGET_EXTENSIONS


def scan_dir(root: str = SELF_DIR) -> list:
    """root 配下を再帰的に走査し、対象拡張子のファイルパスのリストを返す。"""
    results = []
    if not os.path.isdir(root):
        return results
    for dirpath, dirnames, filenames in os.walk(root):
        # 除外ディレクトリを走査対象から外す（os.walk がさらに進まないようにする）
        dirnames[:] = [d for d in dirnames if d not in EXCLUDED_DIRS]
        for name in sorted(filenames):
            full = os.path.join(dirpath, name)
            if _is_target(full):
                results.append(full)
    return sorted(results)


def scan_self(root: str = SELF_DIR) -> list:
    """self/ 配下から対象ファイルのリストを返す（公開エントリポイント）。"""
    return scan_dir(root)


if __name__ == "__main__":
    files = scan_self()
    print(f"found {len(files)} target files")
    for f in files[:10]:
        print(f)
