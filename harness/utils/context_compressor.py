# コンテキストを圧縮し冗長な過去履歴を削除するユーティリティ
import re

def compress_context(context_text: str) -> str:
    """入力されたコンテキスト文字列を圧縮する。"""
    # 簡易的な圧縮：繰り返される同一のステータス報告などを削減
    # 実際の要件に合わせて正規表現などを調整する
    compressed = re.sub(r'repeated_status_answer_suppressed\n{1,3}', '', context_text)
    return compressed.strip()
