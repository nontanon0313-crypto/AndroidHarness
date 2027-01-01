# error_finder.py: 実行ログから 'error'/'exception' を含む行を抽出し、ファイル名と行番号を特定するスクリプト

import re
import sys
from pathlib import Path

# 'error' / 'exception' を含む行を検出（大文字小文字を区別しない）
KEYWORD_PATTERN = re.compile(r'(error|exception)', re.IGNORECASE)

# ログ行からファイル名と行番号を抽出するパターン例:
#   File "src/main.py", line 42
#   src/main.py:42: ...
#   at com.example.App.onCreate(App.java:15)
FILE_LINE_PATTERNS = [
    re.compile(r'File "(?P<file>[^"]+)", line (?P<line>\d+)'),
    re.compile(r'(?P<file>[\w./\\-]+\.\w+):(?P<line>\d+):'),
    re.compile(r'\((?P<file>[\w./\\-]+\.\w+):(?P<line>\d+)\)'),
]


def find_location(text: str):
    """行テキストから (ファイル名, 行番号) を取り出す。見つからなければ None。"""
    for pattern in FILE_LINE_PATTERNS:
        m = pattern.search(text)
        if m:
            return m.group('file'), int(m.group('line'))
    return None


def scan_file(path: Path):
    """1ファイル各行を走査し、一致行を (行番号, 内容, 位置) で返す。"""
    results = []
    with path.open(encoding='utf-8', errors='replace') as f:
        for lineno, line in enumerate(f, start=1):
            line = line.rstrip('\n')
            if KEYWORD_PATTERN.search(line):
                results.append((lineno, line, find_location(line)))
    return results


def main(argv):
    if len(argv) < 2:
        print('使い方: python3 error_finder.py <ログファイル> [...]')
        return 1

    total = 0
    for arg in argv[1:]:
        path = Path(arg)
        if not path.is_file():
            print(f'[スキップ] ファイルが見つかりません: {arg}', file=sys.stderr)
            continue
        print(f'=== {arg} ===')
        for lineno, line, location in scan_file(path):
            if location:
                fname, fline = location
                print(f'{lineno}: [{fname}:{fline}] {line}')
            else:
                print(f'{lineno}: {line}')
            total += 1
    print(f'--- 合計 {total} 行を抽出しました ---')
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
