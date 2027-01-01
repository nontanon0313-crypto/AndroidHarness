# 差分の追加行から秘密情報風の内容（キー・パスワード・個人値）を検出し警告表にする道具
"""Scan a unified diff for secret-like additions and return warnings, never raising."""
import re
import sys

# --- 検出パターン -----------------------------------------------------------

# 20 字以上の英数字（数字と英字の両方を含む）= キー風
LONG_ALNUM_RE = re.compile(r'(?<![A-Za-z0-9])[A-Za-z0-9]{20,}(?![A-Za-z0-9])')

# パスワード／トークンを連想する語と値の組み合わせ
KEYWORD_ASSIGN_RE = re.compile(
    r'(?:password|passwd|pwd|token|secret|api[_-]?key|apikey|access[_-]?key|'
    r'private[_-]?key|credential|auth[_-]?token)'
    r'\s*[:=]\s*\S+',
    re.IGNORECASE,
)

# 個人に見える値: メールアドレスと電話番号風の数字
EMAIL_RE = re.compile(r'[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}')
PHONE_RE = re.compile(r'(?<!\d)(?:\d{2,4}[-.\s]?){2,3}\d{3,4}(?!\d)')

KIND_LABELS = {
    'long_key': 'キー風の高値',
    'password': 'パスワード/トークン風',
    'email': 'メールアドレス',
    'phone': '電話番号風',
}

HUNK_RE = re.compile(r'^@@ -\d+(?:,\d+)? \+(\d+)(?:,\d+)? @@')

# 長い英数字判定から外す無害な接尾辞・語（変数名やファイル名の一部）
BENIGN_TOKENS = {
    'self', 'tests', 'fixtures', 'harness', 'workspace',
}


def _line_kinds(text):
    """1 行のテキストに含まれる検出種類を返す。"""
    kinds = []
    if KEYWORD_ASSIGN_RE.search(text):
        kinds.append('password')
    for m in LONG_ALNUM_RE.finditer(text):
        tok = m.group(0)
        has_digit = any(c.isdigit() for c in tok)
        has_alpha = any(c.isalpha() for c in tok)
        lower = tok.lower()
        if has_digit and has_alpha and len(tok) >= 20 and lower not in BENIGN_TOKENS:
            kinds.append('long_key')
            break
    if EMAIL_RE.search(text):
        kinds.append('email')
    # 電話番号: 7 桁以上の連続数字、または区切り付きの 10 桁前後
    if re.search(r'(?<![\d])(?:0\d{1,4}[-.\s]?\d{1,4}[-.\s]?\d{3,4}|\d{3,4}[-]\d{3,4}[-]\d{4})(?![\d])', text):
        kinds.append('phone')
    return kinds


def scan_diff(diff_text):
    """unified diff を走査し、追加行の検出一覧 [{"line": 行番号, "kind": 種類, "text": 抜粋}] を返す。

    検出时有るだけで例外は投げない（警告として扱う）。
    """
    findings = []
    new_line = 0
    for raw in diff_text.splitlines():
        m = HUNK_RE.match(raw)
        if m:
            new_line = int(m.group(1)) - 1
            continue
        if raw.startswith('+++'):
            continue
        if raw.startswith('+'):
            new_line += 1
            text = raw[1:]
            for kind in _line_kinds(text):
                findings.append({
                    'line': new_line,
                    'kind': kind,
                    'label': KIND_LABELS.get(kind, kind),
                    'text': text.strip()[:80],
                })
        elif raw.startswith('-'):
            continue  # 削除行は追加内容ではないので走査しない
        elif raw.startswith('\\'):
            continue
        else:
            new_line += 1  # 文脈行・ヘッダ行は行计数器を進めるのみ
    return findings


def format_report(findings):
    """検出一覧を短い表（行番号と種類の行）にする。0 件なら空列を返す。"""
    if not findings:
        return '検出 0 件'
    lines = ['行番号  種類                抜粋']
    lines.append('-' * 60)
    for f in findings:
        lines.append(f"{f['line']:<7}  {f['label']:<18}  {f['text']}")
    return '\n'.join(lines)


def scan_file(path):
    """diff ファイルを読み込み検出一覧を返す。"""
    with open(path, 'r', encoding='utf-8') as fh:
        return scan_diff(fh.read())


def main(argv=None):
    argv = list(sys.argv[1:] if argv is None else argv)
    if not argv:
        print('使い方: python3 secret_scan.py <diffファイル> [...]')
        return 0
    total = 0
    for path in argv:
        findings = scan_file(path)
        total += len(findings)
        print(f'== {path}: {len(findings)} 件 ==')
        print(format_report(findings))
    if total:
        print(f'\n警告: 計 {total} 件の疑いのある追加行があります（差分は停止せず警告のみ）。')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
