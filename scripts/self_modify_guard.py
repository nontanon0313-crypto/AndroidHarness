# 自己修正提案生成時の出力ループ検出とトークン上限監視で安全に打ち切る安全弁モジュール
"""self_modify_guard: 自己修正スクリプト実行時の安全弁（トークン監視＋繰り返し検出）。

目的:
  自己修正スクリプト（propose_self_patch など）の実行中に
  「output_loop_aborted」や「Token limit reached」で中断する事故を減らすため、
  生成テキスト/生成ストリームのトークン数と同一パターンの繰り返しを検知し、
  規定値を超えたら安全に打ち切る判断を返す。

主な関数:
  check_token_and_loop(text, limit=None, ...) -> dict
      判定結果（continue / abort / reason / token_count / repetition）を返す。
  estimate_tokens(text) -> int
      おおよそのトークン数（4文字≒1トークンの簡易見積り）。
  detect_repetition(text) -> (bool, str)
      同一パターン（短い部分列）の繰り返しを検出する。
  OutputGuard
      ストリーミング生成向け。feed(chunk) を順に呼ぶ状態保持型の安全弁。

使い方:
  from self_modify_guard import check_token_and_loop  # scripts/ 置き
  verdict = check_token_and_loop(generated_text)
  if not verdict["ok"]:
      stop()   # 無限ループまたはトークン超過の疑い。安全に打ち切る

  guard = OutputGuard()
  for chunk in stream():
      v = guard.feed(chunk)
      if not v["ok"]:
          break   # ここで生成を打ち切る
"""

from __future__ import annotations

import sys
from typing import Any, Dict, Optional, Tuple

# ---------------------------------------------------------------------------
# 既定値（過去の失敗記録ベース）
#   - 「Token limit reached 1 回目」の事故 → 上限超過を早期に検出する
#   - 「返答の繰り返しで打ち切り: output_loop_aborted」→ 同一パターンの繰り返しを検出
# ---------------------------------------------------------------------------
DEFAULT_TOKEN_LIMIT = 100_000        # 1回の生成で許可するトークン数の上限
WARN_RATIO = 0.8                     # 上限の80%で警告（打ち切りはしない）
REP_MIN_UNIT = 12                    # この長さ未満の単位は繰り返しとみなさない
REP_MAX_UNIT = 400                   # これより長い単位は検査しない（性能対策）
REP_MIN_REPEATS = 4                  # 同一単位がこれ以上続いたら繰り返しとみなす
REP_DENSE_RATIO = 0.5                # 直近ウインドウのREP_DENSE_RATIO以上が同一単位なら検出

__all__ = [
    "DEFAULT_TOKEN_LIMIT",
    "estimate_tokens",
    "detect_repetition",
    "check_token_and_loop",
    "OutputGuard",
]


# ---------------------------------------------------------------------------
# トークン見積り
# ---------------------------------------------------------------------------
def estimate_tokens(text: str) -> int:
    """文字列のおおよそのトークン数（4文字≒1トークン、最低1）。"""
    if not text:
        return 0
    # 日本語も視野に入れた 4文字/トークン近似の見積り
    return max(1, len(text) // 4)


# ---------------------------------------------------------------------------
# 同一パターンの繰り返し検出
# ---------------------------------------------------------------------------
def detect_repetition(
    text: str,
    min_unit: int = REP_MIN_UNIT,
    max_unit: int = REP_MAX_UNIT,
    min_repeats: int = REP_MIN_REPEATS,
) -> Tuple[bool, str]:
    """同一部分列の繰り返しを検出する。

    検査方法: 末尾から最大 window 文字を取り、長さ L の単位が
    連続で min_repeats 回以上現れるかを見る（全長ではなく末尾中心の
    サンプル検査なので高性能）。加えて全長に対する最頻单位の占有率で
    過剰な繰り返しを補足する。

    Returns:
        (has_issue, detail) has_issue が True なら繰り返し検出。
    """
    if not text or len(text) < min_unit * min_repeats:
        return False, ""

    # --- 末尾ウインドウの連続繰り返し検査 ---
    window = text[-max_unit * min_repeats * 2:]
    n = len(window)
    for unit_len in range(min_unit, min(max_unit, n // min_repeats) + 1):
        tail = window[-unit_len * min_repeats:]
        unit = tail[-unit_len:]
        repeats = 0
        i = len(tail) - unit_len
        while i >= 0 and tail[i:i + unit_len] == unit:
            repeats += 1
            i -= unit_len
        if repeats >= min_repeats:
            return True, (
                f"tail repetition: unit(len={unit_len}) x{repeats} at end"
            )

    # --- 全長の占有率検査（ゆっくり変化するループの補足） ---
    sample = text[-2000:]
    if len(sample) >= min_unit * 2:
        counts: Dict[str, int] = {}
        step = min_unit
        for i in range(0, len(sample) - min_unit + 1, step):
            chunk = sample[i:i + min_unit]
            counts[chunk] = counts.get(chunk, 0) + 1
        if counts:
            top_chunk, top_count = max(counts.items(), key=lambda kv: kv[1])
            total = sum(counts.values())
            if total >= 3 and top_count >= min_repeats and (
                top_count / total >= REP_DENSE_RATIO
            ):
                return True, (
                    f"dense repetition: '{top_chunk[:20]}...' "
                    f"{top_count}/{total} of sampled units"
                )

    return False, ""


# ---------------------------------------------------------------------------
# 中核関数: トークン数とループをまとめて判定
# ---------------------------------------------------------------------------
def check_token_and_loop(
    text: str,
    limit: Optional[int] = None,
    *,
    check_repetition: bool = True,
) -> Dict[str, Any]:
    """生成テキストのトークン数と繰り返しを検査し、打ち切るべきかを返す。

    Args:
        text: 検査する生成テキスト。
        limit: トークン上限（省略時 DEFAULT_TOKEN_LIMIT）。
        check_repetition: 繰り返し検出を行うか。

    Returns:
        dict:
          ok (bool):        True なら継続して安全
          abort (bool):     True なら打ち切るべき
          reason (str):     "" / "token_limit" / "repetition"
          token_count (int): 見積りトークン数
          limit (int):       使った上限
          warning (bool):   上限の80%超過（打ち切りはまだ）
          detail (str):     繰り返し検出時の詳細
    """
    if limit is None:
        limit = DEFAULT_TOKEN_LIMIT
    token_count = estimate_tokens(text)
    warning = token_count >= int(limit * WARN_RATIO)

    if token_count >= limit:
        return {
            "ok": False,
            "abort": True,
            "reason": "token_limit",
            "token_count": token_count,
            "limit": limit,
            "warning": warning,
            "detail": f"token limit reached ({token_count} >= {limit})",
        }

    if check_repetition:
        has_issue, detail = detect_repetition(text)
        if has_issue:
            return {
                "ok": False,
                "abort": True,
                "reason": "repetition",
                "token_count": token_count,
                "limit": limit,
                "warning": warning,
                "detail": detail,
            }

    return {
        "ok": True,
        "abort": False,
        "reason": "",
        "token_count": token_count,
        "limit": limit,
        "warning": warning,
        "detail": "",
    }


# ---------------------------------------------------------------------------
# ストリーミング生成向けの状態保持型安全弁
# ---------------------------------------------------------------------------
class OutputGuard:
    """feed(chunk) を順に呼ぶ状態保持型の安全弁。

    蓄積テキストのトークン数が limit に達した、または直近の出力に
    同一パターンの繰り返しが現れたら abort となる。
    """

    def __init__(self, limit: Optional[int] = None) -> None:
        self.limit = limit if limit is not None else DEFAULT_TOKEN_LIMIT
        self._text = ""
        self._verdict = check_token_and_loop("", self.limit)

    @property
    def text(self) -> str:
        return self._text

    @property
    def token_count(self) -> int:
        return estimate_tokens(self._text)

    def feed(self, chunk: str) -> Dict[str, Any]:
        """チャンクを取り込み、現在の判定を返す。

        検査コストは末尾ウインドウ限定で有界なので、チャンクごとに
        必ず判定する（短いストリームでも最終状態まで検査される）。
        """
        if not chunk:
            return self._verdict
        self._text += chunk
        self._verdict = check_token_and_loop(self._text, self.limit)
        return self._verdict

    def final(self) -> Dict[str, Any]:
        """ストリーム終了時の確定判定を返す。"""
        return self._verdict

    @property
    def ok(self) -> bool:
        return self._verdict["ok"]

    @property
    def abort(self) -> bool:
        return self._verdict["abort"]


# ---------------------------------------------------------------------------
# CLI: python3 scripts/self_modify_guard.py <file> でファイルを検査できる
# ---------------------------------------------------------------------------
def _main(argv: list) -> int:
    if len(argv) < 2:
        print("usage: python3 scripts/self_modify_guard.py <file>")
        return 2
    try:
        with open(argv[1], "r", encoding="utf-8") as fh:
            data = fh.read()
    except OSError as exc:
        print(f"read error: {exc}")
        return 2
    verdict = check_token_and_loop(data)
    print(verdict)
    return 0 if verdict["ok"] else 1


if __name__ == "__main__":
    raise SystemExit(_main(sys.argv))
