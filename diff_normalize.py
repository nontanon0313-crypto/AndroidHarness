"""差分テキストの改行と空白を正規化する（CRLF/CR→LF 統一、行末空白除去、末尾改行保証、行数不変検証）。"""
from __future__ import annotations

import sys
from pathlib import Path

__all__ = [
    "count_lines",
    "normalize_diff_text",
    "normalize_and_verify",
    "normalize_file",
    "main",
]


def count_lines(text: str) -> int:
    """LF ベースの行数を数える。

    空文字列は 0 行。末尾に改行があるか否かは行数に影響しない
    （"a\\nb\\n" も "a\\nb" も 2 行）。splitlines() と違い、
    \\x0b や \\u2028 など特殊な区切りで行数が増えないよう、
    明示的に \\n 数から数える。
    """
    if not text:
        return 0
    lines = text.count("\n")
    if not text.endswith("\n"):
        lines += 1
    return lines


def normalize_diff_text(text: str) -> str:
    """差分テキストの改行と空白を正規化する。

    行うこと:
    - 改行コードの統一: CRLF (\\r\\n) と単独 CR (\\r) を LF (\\n) に置き換える。
    - 行末空白の除去: 各行の末尾の空白（半角・全角スペース、タブ）を取る。
      行頭の空白（diff の内容としてのインデント）は保持する。
    - 末尾改行の保証: 空でない場合、テキストの最後に必ず改行を 1 つ入れる。

    行数は変わらない: 正規化前后で count_lines() の値が一致する。
    """
    if not text:
        return ""
    # 1) 改行コードを LF に統一（CRLF を先に処理して単独 CR と区別する）。
    unified = text.replace("\r\n", "\n").replace("\r", "\n")
    # 2) 各行の末尾空白を除去。split("\n") の結果をそのまま join するため、
    #    末尾に改行がある場合の空要素もそのまま残り、行数は変わらない。
    stripped = "\n".join(line.rstrip() for line in unified.split("\n"))
    # 3) 末尾改行を保証（欠けていれば 1 つ足す。行数は変わらない）。
    if not stripped.endswith("\n"):
        stripped += "\n"
    return stripped


def normalize_and_verify(text: str) -> tuple[str, bool]:
    """正規化し、行数が保たれたかを一緒に検証する。

    戻り値: (正規化済みテキスト, 行数が一致したか)。
    一致しない場合は呼び出し側が失敗として扱える。
    """
    normalized = normalize_diff_text(text)
    preserved = count_lines(normalized) == count_lines(text)
    return normalized, preserved


def normalize_file(path: str | Path) -> bool:
    """ファイルを読み込み、正規化して上書きする。

    UTF-8 として読み、正規化結果を同じエンコーディングで書き戻す。
    行数が変わってしまった場合は書き戻さず False を返す。
    """
    p = Path(path)
    original = p.read_text(encoding="utf-8")
    normalized, preserved = normalize_and_verify(original)
    if not preserved:
        return False
    p.write_text(normalized, encoding="utf-8", newline="")
    return True


def _run_cli(argv: list[str]) -> int:
    """CLI: 引数がファイルならそのファイルを、なければ標準入力を読む。

    ファイルは正規化してその場に書き戻す（--check は行数検証のみ）。
    標準入力は正規化結果を標準出力へ出す。
    """
    check_only = False
    targets: list[str] = []
    for arg in argv:
        if arg == "--check":
            check_only = True
        else:
            targets.append(arg)

    if targets:
        failed = False
        for name in targets:
            if check_only:
                text = Path(name).read_text(encoding="utf-8")
                _, preserved = normalize_and_verify(text)
                if not preserved:
                    failed = True
                    print(f"行数不一致: {name}", file=sys.stderr)
                else:
                    print(f"OK: {name}")
            else:
                if normalize_file(name):
                    print(f"正規化済み: {name}")
                else:
                    failed = True
                    print(f"失敗（行数が変わった、または読み書き不可）: {name}",
                          file=sys.stderr)
        return 1 if failed else 0

    data = sys.stdin.read()
    normalized, _ = normalize_and_verify(data)
    sys.stdout.write(normalized)
    return 0


def main() -> None:
    """CLI エントリポイント。"""
    raise SystemExit(_run_cli(sys.argv[1:]))


if __name__ == "__main__":
    main()
