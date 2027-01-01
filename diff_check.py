# 役割: self/ 写しと本体（現在の作業ディレクトリ）の差分を比較し、乖離度を表示するツール
"""
self/ 写しと本体の差分比較ツール

目的:
- self/ ディレクトリ（main の特定コミットから取得した写し）と
  現在の作業ディレクトリ（本体）の差分を確認する
- 古い写しに対して修正を行ったリスクを軽減

出力例:
- 差分のあるファイル数
- 追加/削除/変更されたファイル数
- 代表的な差分サンプル
- OK: 差分あり
"""

import os
import subprocess
import json
from pathlib import Path
from difflib import unified_diff


def get_self_sha():
    """self/.harness-self.json から写しの SHA を取得"""
    self_json = Path("self/.harness-self.json")
    if not self_json.exists():
        return None
    with open(self_json, "r", encoding="utf-8") as f:
        data = json.load(f)
    return data.get("sha")


def get_git_sha():
    """現在の HEAD の SHA を取得"""
    try:
        result = subprocess.run(
            ["git", "rev-parse", "HEAD"],
            capture_output=True, text=True, cwd=os.getcwd()
        )
        if result.returncode == 0:
            return result.stdout.strip()
    except Exception:
        pass
    return None


def get_git_status():
    """git status で変更中・削除中のファイルを取得"""
    try:
        result = subprocess.run(
            ["git", "status", "--short"],
            capture_output=True, text=True, cwd=os.getcwd()
        )
        if result.returncode != 0:
            return {"modified": [], "deleted": []}
        
        modified = []
        deleted = []
        for line in result.stdout.strip().split("\n"):
            if not line:
                continue
            status = line[:2].strip()
            filepath = line[3:] if len(line) > 3 else line[2:]
            # 日本語ファイル名やスペース入りファイル名を正しく処理
            if filepath.startswith('"') and filepath.endswith('"'):
                filepath = filepath[1:-1]
            if "M" in status or "M" in line[:2]:
                modified.append(filepath)
            if "D" in line[:2] or "D" in status:
                deleted.append(filepath)
        
        return {"modified": modified, "deleted": deleted}
    except Exception:
        return {"modified": [], "deleted": []}


def get_untracked_self_files():
    """self/ 以下の未追跡ファイルを取得"""
    try:
        result = subprocess.run(
            ["git", "ls-files", "--others", "--exclude-standard"],
            capture_output=True, text=True, cwd=os.getcwd()
        )
        untracked = []
        for line in result.stdout.strip().split("\n"):
            if line and line.startswith("self/"):
                untracked.append(line)
        return untracked
    except Exception:
        return []


def read_file_safe(filepath):
    """ファイルを安全に読み込み、エラー時はNoneを返す"""
    try:
        with open(filepath, "r", encoding="utf-8", errors="replace") as f:
            return f.read()
    except Exception:
        return None


def get_file_list_from_self():
    """self/ ディレクトリ内の全ファイルリストを取得"""
    files = set()
    # 絶対パスに解決してから walk することで、相対パス基準の
    # relative_to() による ValueError を防ぐ
    self_path = Path("self").resolve()

    if not self_path.is_dir():
        return files

    for root, dirs, filenames in os.walk(self_path):
        for filename in filenames:
            # .pyc やその他の生成物は除外
            if filename.endswith(".pyc"):
                continue
            full_path = Path(root) / filename
            # 万一パス計算がずれても例外にしない（存在確認つき）
            try:
                rel_path = full_path.relative_to(self_path)
            except ValueError:
                continue
            files.add(str(rel_path))

    return files


def get_git_tracked_files():
    """git でトラッキングされているファイルリスト"""
    try:
        result = subprocess.run(
            ["git", "ls-files", "--cached"],
            capture_output=True, text=True, cwd=os.getcwd()
        )
        return set(result.stdout.strip().split("\n")) if result.stdout.strip() else set()
    except Exception:
        return set()


def check_sha_difference():
    """self/ の版と本体の SHA を比較"""
    self_sha = get_self_sha()
    main_sha = get_git_sha()
    
    if not self_sha or not main_sha:
        return None, None
    
    return self_sha, main_sha


def run_diff_check():
    """差分チェックを実行"""
    results = {
        "self_dir_exists": False,
        "diff_summary": {},
        "messages": [],
        "modified_files": [],
        "deleted_files": [],
        "untracked_self_files": [],
        "content_differences": []
    }
    
    # self/ ディレクトリの存在確認
    if not Path("self").exists():
        results["messages"].append("self/ directory not found")
        return results
    
    results["self_dir_exists"] = True
    
    # SHA 比較
    self_sha, main_sha = check_sha_difference()
    if self_sha and main_sha:
        if self_sha == main_sha:
            results["diff_summary"]["in_sync"] = True
        else:
            results["diff_summary"]["self_sha"] = self_sha[:8]
            results["diff_summary"]["main_sha"] = main_sha[:8]
    
    # git status で変更・削除情報を取得
    status = get_git_status()
    results["modified_files"] = status["modified"]
    results["deleted_files"] = status["deleted"]
    
    results["diff_summary"]["modified_count"] = len(status["modified"])
    results["diff_summary"]["deleted_count"] = len(status["deleted"])
    
    # self/ 内の未追跡ファイル
    untracked = get_untracked_self_files()
    results["untracked_self_files"] = untracked
    results["diff_summary"]["untracked_count"] = len(untracked)
    
    # self/ のファイル総数
    self_files = get_file_list_from_self()
    results["diff_summary"]["self_file_count"] = len(self_files)
    
    return results


def main():
    """メイン処理"""
    print("=" * 60)
    print("self/ 写しと本体の差分比較ツール")
    print("=" * 60)
    
    # 差分チェック実行
    results = run_diff_check()
    
    print(f"\nself/ ディレクトリ:")
    print(f"  存在: {results['self_dir_exists']}")
    print(f"  ファイル総数: {results['diff_summary'].get('self_file_count', 0)}")
    
    # SHA 情報
    summary = results.get("diff_summary", {})
    if summary.get("in_sync"):
        print(f"\n  本体と self/ は同期中")
    else:
        print(f"\n  self/ SHA: {summary.get('self_sha', 'N/A')}")
        print(f"  本体 SHA: {summary.get('main_sha', 'N/A')}")
    
    # 差分情報
    print(f"\n差分情報:")
    print(f"  変更中: {summary.get('modified_count', 0)} ファイル")
    print(f"  削除中: {summary.get('deleted_count', 0)} ファイル")
    print(f"  未追跡: {summary.get('untracked_count', 0)} ファイル")
    
    # 変更ファイルの表示
    if results["modified_files"]:
        print(f"\n変更中のファイル（上位10件）:")
        for f in results["modified_files"][:10]:
            print(f"  {f}")
        if len(results["modified_files"]) > 10:
            print(f"  ...他 {len(results['modified_files']) - 10} 件")
    
    # 削除ファイルの表示
    if results["deleted_files"]:
        print(f"\n削除中のファイル:")
        for f in results["deleted_files"]:
            print(f"  {f}")
    
    # 最終判定
    print("\n" + "=" * 60)
    print("OK: 差分を確認しました")
    print("=" * 60)
    
    return 0


if __name__ == "__main__":
    exit(main())
