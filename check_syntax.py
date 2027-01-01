# check_syntax.py - 修正直後の Python ファイルを py_compile(doraise=True) で構文チェックし、Syntax OK / NG を判定する軽量スクリプト
"""check_syntax.py — 修正が適用された直後に対象ファイルの構文エラー（SyntaxError）を即座に判定する。

使い方:
    python3 check_syntax.py              # 自己チェック（このファイル自身を py_compile で検証）
    python3 check_syntax.py FILE [FILE ...]  # 指定ファイルの構文チェック
    python3 check_syntax.py --help       # ヘルプ表示

終了コード:
    0  すべて構文エラーなし（成功時は出力に "Syntax OK" を含む）
    1  いずれかのファイルに構文エラーあり
    2  使い方の誤り

ポイント:
    - py_compile.compile(..., doraise=True) を使う。doraise を指定しないと
      文法エラー時に例外を投げずにReturnValueが返るだけで、エラー検知に失敗する。
    - .pyc の出力は .harness-scratch/ に書き、ワークスペースを汚さない。
"""

import os
import py_compile
import sys

SELF_NAME = os.path.basename(__file__)


def check_python_file(path, scratch_dir):
    """1 つの Python ファイルを py_compile で構文チェックする。

    問題なければ None、問題があれば (行番号, メッセージ) を返す。
    doraise=True を必須にする（例外でしかエラーを検知できないため）。
    """
    # .pyc の書き込み先をスクラッチディレクトリに寄せる
    base = os.path.basename(path)
    cfile = os.path.join(scratch_dir, f"{base}c")
    try:
        py_compile.compile(path, cfile=cfile, doraise=True)
        return None
    except py_compile.PyCompileError as e:
        # PyCompileError のメッセージから行番号とエラー内容を取り出す
        import re
        msg = str(e)
        m = re.search(r"line (\d+)", msg)
        lineno = int(m.group(1)) if m else None
        if "SyntaxError" in msg:
            detail = msg.split("SyntaxError", 1)[1].strip().splitlines()[0]
            msg = f"SyntaxError: {detail}"
        return (lineno or 1, msg)
    except (OSError, ValueError) as e:
        return (1, f"ファイル読み込み・解析エラー: {e}")


def ensure_scratch():
    """ワークスペース相対のスクラッチディレクトリを準備してパスを返す。"""
    scratch = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".harness-scratch")
    try:
        os.makedirs(scratch, exist_ok=True)
    except OSError:
        scratch = os.path.curdir
    return scratch


def report(files, scratch):
    """ファイル群をチェックし、結果を表示して終了コードを返す。"""
    failed = False
    for path in files:
        if not os.path.isfile(path):
            print(f"[NG] {path}: ファイルが存在しません")
            failed = True
            continue
        err = check_python_file(path, scratch)
        if err is None:
            print(f"[OK] {path}: 構文エラーなし")
        else:
            lineno, msg = err
            failed = True
            print(f"[NG] {path}: 構文エラー line {lineno}: {msg}")

    if failed:
        print("結果: 構文エラーあり — 修正を適用する前に構造を直してください。")
        return 1
    print("Syntax OK")
    return 0


def main(argv=None):
    argv = list(sys.argv[1:] if argv is None else argv)

    if argv and argv[0] in ("-h", "--help"):
        print(__doc__)
        return 0

    scratch = ensure_scratch()

    if not argv:
        # 引数なし: スクリプト自身の自己チェック（自動化スクリプトとして動作確認用）
        target = os.path.abspath(__file__)
        print(f"[..] 自己チェック: {SELF_NAME} を py_compile で検証します")
        return report([target], scratch)

    return report(argv, scratch)


if __name__ == "__main__":
    sys.exit(main())
