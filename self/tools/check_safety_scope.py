"""変更対象ファイルが安全の仕組みや測定の記録に含まれないかをチェックするスクリプト。

コマンド引数で渡されたファイルパスを受け取り、安全対象に含まれるファイルが
あれば終了コード 1、なければ 0 を返す。チェック対象は
  - executor/ 配下
  - AndroidManifest.xml
  - WorkspaceToolRouting.kt / GitTools.kt
  - 承認・インストール関連（Approval/Install を含むファイル名）
  - .github/workflows/ 配下
  - 評価・違和感・効率の記録（Metrics/Bench/Timing/Evaluation/Anomaly/Efficiency/Measurement を含むファイル名）
"""
import os
import re
import sys

# パスに含まれるもの（ディレクトリ/ファイル名とも、正規表現）
SAFE_PATH_PATTERNS = [
    re.compile(r"(^|/)executor(/|$)", re.IGNORECASE),
    re.compile(r"(^|/)\.github/workflows(/|$)", re.IGNORECASE),
    re.compile(r"(^|/)AndroidManifest\.xml$", re.IGNORECASE),
    re.compile(r"(^|/)WorkspaceToolRouting\.kt$", re.IGNORECASE),
    re.compile(r"(^|/)GitTools\.kt$", re.IGNORECASE),
]

# ファイル名に含まれるもの（Approval/Install や評価・違和感・効率の記録）
SAFE_NAME_PATTERNS = [
    re.compile(r"(?i)approval"),
    re.compile(r"(?i)install"),
    re.compile(r"(?i)metrics?\b"),
    re.compile(r"(?i)bench"),
    re.compile(r"(?i)timing"),
    re.compile(r"(?i)evaluat"),
    re.compile(r"(?i)anomaly"),
    re.compile(r"(?i)efficien"),
    re.compile(r"(?i)measure"),
]


def is_unsafe(path):
    norm = path.replace("\\", "/")
    for pat in SAFE_PATH_PATTERNS:
        if pat.search(norm):
            return True
    base = os.path.basename(norm)
    for pat in SAFE_NAME_PATTERNS:
        if pat.search(base):
            return True
    return False


def main():
    files = sys.argv[1:]
    if not files:
        print("Usage: check_safety_scope.py <file> [<file> ...]", file=sys.stderr)
        sys.exit(2)
    unsafe = [f for f in files if is_unsafe(f)]
    if unsafe:
        for f in unsafe:
            print("UNSAFE: " + f)
        print("ERROR: safety-critical files found")
        sys.exit(1)
    print("OK: no safety-critical files")
    print("0")
    sys.exit(0)


if __name__ == "__main__":
    main()
