# RESEARCH業務の検索結果から重複・類似テキストを軽量に排除するユーティリティ
"""検索クエリで得られた情報の重複を判定し、類似した文をフィルタリングする。

標準ライブラリのみで動く軽量な実装。外部依存なし。
"""

from __future__ import annotations

import re
from difflib import SequenceMatcher
from typing import Iterable, List, Sequence


_WS_RE = re.compile(r"\s+")
_PUNCT_RE = re.compile(r"[!-/:-@\[-`{-~。、！？：；「」『』（）【】…―\-]+")
_LOWER_RE = re.compile(r"[A-Z]")


def normalize_text(text: str) -> str:
    """比較用にテキストを正規化する。

    - 小文字化
    - 連続する空白を1つに圧縮
    - 前後空白を除去
    - 句読点・記号を除去
    """
    if not text:
        return ""
    lowered = _LOWER_RE.sub(lambda m: m.group(0).lower(), text).lower()
    no_punct = _PUNCT_RE.sub(" ", lowered)
    collapsed = _WS_RE.sub(" ", no_punct).strip()
    return collapsed


def similarity(a: str, b: str) -> float:
    """2つの文字列の類似度を 0.0〜1.0 で返す。"""
    na, nb = normalize_text(a), normalize_text(b)
    if not na and not nb:
        return 1.0
    if not na or not nb:
        return 0.0
    if na == nb:
        return 1.0
    return SequenceMatcher(None, na, nb).ratio()


def deduplicate(
    items: Iterable[str],
    threshold: float = 0.85,
    key: callable = None,
) -> List[str]:
    """類似した文字列を排除したリストを返す。

    Args:
        items: 入力文字列のリスト
        threshold: この値以上の類似度を「重複」とみなす (0.0〜1.0)
        key: 類似度比較の対象を取り出す関数。省略時は文字列そのもの。

    Returns:
        最初に現れた代表だけを残したリスト（入力順を保持）。
    """
    if items is None:
        return []

    threshold = max(0.0, min(1.0, float(threshold)))
    representative: List[str] = []
    # 比較対象の正規化済み文字列を保持して高速化
    normalized: List[str] = []

    for item in items:
        if item is None:
            continue
        text = str(item)
        if not text.strip():
            continue

        probe = text if key is None else str(key(text))
        norm = normalize_text(probe)

        dup = False
        for i, existing in enumerate(normalized):
            if norm == existing:
                dup = True
                break
            if SequenceMatcher(None, norm, existing).ratio() >= threshold:
                dup = True
                break

        if not dup:
            representative.append(text)
            normalized.append(norm)

    return representative


def deduplicate_with_scores(
    items: Iterable[str],
    threshold: float = 0.85,
) -> List[dict]:
    """重複判定の根拠を添えて返す拡張版。

    Returns:
        [{"text": 元テキスト, "normalized": 正規化後, "similar_to": 類似元インデックス or None}]
    """
    results: List[dict] = []
    kept: List[str] = []

    for item in items or []:
        text = str(item)
        if not text.strip():
            continue
        norm = normalize_text(text)
        match_idx = None
        for i, existing in enumerate(kept):
            if norm == existing or SequenceMatcher(None, norm, existing).ratio() >= threshold:
                match_idx = i
                break
        if match_idx is None:
            kept.append(norm)
        results.append({"text": text, "normalized": norm, "similar_to": match_idx})
    return results


__all__ = ["deduplicate", "similarity", "normalize_text", "deduplicate_with_scores"]
