# ファイル整合性確認ツール: ファイルリスト(パス+サイズ+sha256)をベースラインと差分比較し、必須ファイル削除・重要設定ファイルの意図しない上書きを検出する
"""File integrity verification tool (file-list diff based).

目的: コード修正の適用後に、必要なファイルが削除されていないか、重要な
設定ファイルが意図せず上書きされていないかを、ファイルリストの差分比較で
確認する。

比較結果の分類:
- missing  : ベースラインにあったのに現れないファイル(必須ファイル削除) -> FAIL
- config   : 設定ファイル(*.json / *.yaml / *.toml ...)の内容変化(意図しない上書き) -> FAIL
- modified : その他の(通常コード)ファイルの内容変化 -> INFO(修正適用による変化は想定内)
- added    : ベースラインにない新規ファイル -> INFO

使い方:
  python3 verify_file_integrity.py                # 検証(ベースラインがなければ新規作成)
  python3 verify_file_integrity.py --refresh      # 承認済み修正後にベースラインを作り直す
  python3 verify_file_integrity.py --root DIR --manifest M.json \
          --require path/a.py,path/b.json --verbose

終了コード: 0 = Integrity OK / 1 = 問題検出 / 2 = 実行エラー。
Python 標準ライブラリのみ使用。
"""

import argparse
import hashlib
import json
import os
import sys
from datetime import datetime, timezone

# スキャンから除外するディレクトリ名(一時・生成物・バージョン管理の内部データ)
EXCLUDE_DIR_NAMES = {
    ".git", ".harness-scratch", ".harness-probe", "__pycache__", "node_modules",
}
# スキャンから除外するファイル拡張子(コンパイル済みキャッシュ)
EXCLUDE_FILE_EXTS = {".pyc", ".pyo"}
# 「重要な設定ファイル」とみなす拡張子・ファイル名
CONFIG_EXTS = {
    ".json", ".yaml", ".yml", ".toml", ".ini", ".cfg", ".conf",
    ".config", ".properties", ".env",
}
CONFIG_NAMES = {".gitignore", ".gitattributes", ".editorconfig"}

MANIFEST_VERSION = 1
DEFAULT_MANIFEST_NAME = "file_integrity_baseline.json"
MAX_HASH_BYTES = 8 * 1024 * 1024  # このsizeを超えるファイルは size だけで比較(性能対策)
CHUNK_SIZE = 65536


def is_config_path(rel_path):
    """rel_path(スラッシュ区切り)が設定ファイルとみなすか。"""
    name = rel_path.rsplit("/", 1)[-1]
    if name in CONFIG_NAMES:
        return True
    return os.path.splitext(name)[1].lower() in CONFIG_EXTS


def fingerprint(path):
    """1ファイルの指紋 {size, sha256} を返す。読めない場合は None になる。"""
    try:
        size = os.path.getsize(path)
    except OSError:
        return {"size": None, "sha256": None}
    if size > MAX_HASH_BYTES:
        return {"size": size, "sha256": None}
    digest = hashlib.sha256()
    try:
        with open(path, "rb") as fh:
            while True:
                chunk = fh.read(CHUNK_SIZE)
                if not chunk:
                    break
                digest.update(chunk)
    except OSError:
        return {"size": size, "sha256": None}
    return {"size": size, "sha256": digest.hexdigest()}


def scan_tree(root, exclude_path):
    """root 以下の全ファイルを走査し {rel_path: 指紋} を返す。

    除外: EXCLUDE_DIR_NAMES のディレクトリ、EXCLUDE_FILE_EXTS のファイル、
    ベースライン自体のファイル。symlink は辿らない。
    """
    files = {}
    try:
        exclude_real = os.path.realpath(exclude_path)
    except OSError:
        exclude_real = None
    for dirpath, dirnames, filenames in os.walk(root, followlinks=False):
        dirnames[:] = sorted(d for d in dirnames if d not in EXCLUDE_DIR_NAMES)
        for name in sorted(filenames):
            if os.path.splitext(name)[1].lower() in EXCLUDE_FILE_EXTS:
                continue
            full = os.path.join(dirpath, name)
            if exclude_real is not None:
                try:
                    if os.path.realpath(full) == exclude_real:
                        continue
                except OSError:
                    pass
            rel = os.path.relpath(full, root).replace(os.sep, "/")
            files[rel] = fingerprint(full)
    return files


def fingerprint_equal(a, b):
    """2つの指紋が一致するか(ハッシュがなければ size で比較)。"""
    if a.get("sha256") is not None or b.get("sha256") is not None:
        return a.get("size") == b.get("size") and a.get("sha256") == b.get("sha256")
    return a.get("size") == b.get("size")


def load_manifest(path):
    """ベースライン JSON を読み込む。壊れている場合は例外を投げる。"""
    with open(path, "r", encoding="utf-8") as fh:
        data = json.load(fh)  # 余計な文字列もここで例外になる
    if not isinstance(data, dict) or not isinstance(data.get("files"), dict):
        raise ValueError("manifest format error: 'files' object missing")
    return data


def save_manifest(path, root, files):
    """ベースライン JSON を書き出す(決定的な並び順)。"""
    data = {
        "version": MANIFEST_VERSION,
        "created_at": datetime.now(timezone.utc).isoformat(timespec="seconds"),
        "root": root,
        "file_count": len(files),
        "files": {p: files[p] for p in sorted(files)},
    }
    tmp_path = path + ".tmp"
    with open(tmp_path, "w", encoding="utf-8") as fh:
        json.dump(data, fh, ensure_ascii=False, indent=1, sort_keys=True)
        fh.write("\n")
    os.replace(tmp_path, path)
    return data


def compare(base_files, current_files, required):
    """ベースラインと現在リストを差分比較し結果分類を返す。"""
    missing = sorted(p for p in base_files if p not in current_files)
    added = sorted(p for p in current_files if p not in base_files)
    modified_config = []
    modified_other = []
    for rel in sorted(set(base_files) & set(current_files)):
        if fingerprint_equal(base_files[rel], current_files[rel]):
            continue
        if is_config_path(rel):
            modified_config.append(rel)
        else:
            modified_other.append(rel)
    # 必須ファイル(--require)のうち現れないものも削除として扱う
    required_missing = sorted(p for p in required if p not in current_files)
    return {
        "missing": missing,
        "added": added,
        "modified_config": modified_config,
        "modified_other": modified_other,
        "required_missing": required_missing,
    }


def fmt_size(fp):
    size = fp.get("size")
    return "?" if size is None else str(size)


def report(result, verbose):
    """問題と参考情報を出力する。問題がなければ False を返す。"""
    problems = bool(
        result["missing"] or result["modified_config"] or result["required_missing"]
    )
    print("\n[FAIL] 削除されたファイル(必須ファイル欠落): %d" % len(result["missing"]))
    for rel in result["missing"]:
        print("  - %s" % rel)
    print("[FAIL] 設定ファイルの上書き(意図しない変更): %d" % len(result["modified_config"]))
    for rel in result["modified_config"]:
        print("  * %s" % rel)
    extra_req = [p for p in result["required_missing"] if p not in result["missing"]]
    if extra_req:
        print("[FAIL] 必須ファイル(--require)が見つかりません: %s" % ", ".join(extra_req))
    print("[INFO] その他の変更(コード修正による変化は想定内): %d" % len(result["modified_other"]))
    limit = 20 if verbose else 5
    for rel in result["modified_other"][:limit]:
        print("  ~ %s" % rel)
    if len(result["modified_other"]) > limit:
        print("  ... ほか %d 件" % (len(result["modified_other"]) - limit))
    print("[INFO] 新規ファイル: %d" % len(result["added"]))
    for rel in result["added"][:limit]:
        print("  + %s" % rel)
    if len(result["added"]) > limit:
        print("  ... ほか %d 件" % (len(result["added"]) - limit))
    return problems


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="ファイルリストの差分比較によるファイル整合性確認ツール"
    )
    parser.add_argument("--root", default=None,
                        help="対象ディレクトリ(既定: このスクリプトの置かれているディレクトリ)")
    parser.add_argument("--manifest", default=None,
                        help="ベースライン JSON のパス(既定: <root>/%s)" % DEFAULT_MANIFEST_NAME)
    parser.add_argument("--refresh", action="store_true",
                        help="ベースラインを現在の状態で作り直す(承認済み修正の後)")
    parser.add_argument("--require", default="",
                        help="必須ファイル(相対パス, カンマ区切り)")
    parser.add_argument("--verbose", action="store_true",
                        help="INFO 項目を詳しく表示")
    args = parser.parse_args(argv)

    script_dir = os.path.dirname(os.path.abspath(__file__))
    root = os.path.abspath(args.root) if args.root else script_dir
    if not os.path.isdir(root):
        print("エラー: 対象ディレクトリが存在しません: %s" % root)
        return 2
    manifest_path = os.path.abspath(
        args.manifest if args.manifest
        else os.path.join(root, DEFAULT_MANIFEST_NAME)
    )
    required = [p.strip().replace(os.sep, "/").lstrip("./")
                for p in args.require.split(",") if p.strip()]

    print("=== ファイル整合性確認 (ファイルリスト差分比較) ===")
    print("対象ディレクトリ : %s" % root)
    print("ベースライン     : %s" % manifest_path)

    try:
        current = scan_tree(root, manifest_path)
    except OSError as exc:
        print("エラー: ディレクトリスキャンに失敗: %s" % exc)
        return 2
    print("スキャンファイル数: %d (除外: %s)"
          % (len(current), ", ".join(sorted(EXCLUDE_DIR_NAMES))))

    # ベースライン作成モード(指定あり、または未作成)
    if args.refresh or not os.path.exists(manifest_path):
        data = save_manifest(manifest_path, root, current)
        action = "更新" if args.refresh else "新規作成"
        print("\nベースラインを%sしました: %d ファイル (%s)"
              % (action, data["file_count"], data["created_at"]))
        if args.refresh:
            print("Integrity OK (ベースライン更新後: 差分なし)")
            return 0
        print("Integrity OK (ベースライン作成: 比較対象がまだ存在しない状態)")
        return 0

    # 検証モード: ベースラインと現在を比較
    try:
        manifest = load_manifest(manifest_path)
    except (OSError, ValueError, json.JSONDecodeError) as exc:
        print("エラー: ベースラインを読めません: %s" % exc)
        print("ヒント: 意図した修正の後に 'python3 %s --refresh' で作り直せます。"
              % os.path.basename(__file__))
        return 2
    base_files = manifest.get("files", {})
    print("ベースライン作成 : %s (%d ファイル)"
          % (manifest.get("created_at", "?"), len(base_files)))

    result = compare(base_files, current, required)
    problems = report(result, args.verbose)
    if problems:
        print("\nIntegrity FAILED (削除または設定ファイルの上書きを検出)")
        return 1
    print("\nIntegrity OK (削除 %d 件 / 設定上書き %d 件 / コード変更 %d 件 / 新規 %d 件)"
          % (len(result["missing"]), len(result["modified_config"]),
             len(result["modified_other"]), len(result["added"])))
    return 0


if __name__ == "__main__":
    sys.exit(main())
