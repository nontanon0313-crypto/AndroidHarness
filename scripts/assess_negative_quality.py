#!/usr/bin/env python3
"""負例品質評価ロジック

生成された負例が正規表現の精度向上に本当に寄与しているかを評価し、
負例として適していないパターン（実際にマッチしてしまうなど）を検出します。

Usage:
    python3 self/scripts/assess_negative_quality.py <regex_pattern> <negatives_csv>

Example:
    python3 self/scripts/assess_negative_quality.py "a+b" "a,ab,b,bb"
"""
import sys
import re

from ai.regex_neg_eval import evaluate_coverage


def main():
    if len(sys.argv) < 3:
        print("Usage: python3 assess_negative_quality.py <regex_pattern> <negatives_csv>")
        sys.exit(1)

    pattern = sys.argv[1]
    negatives_str = sys.argv[2]
    negatives = [n.strip() for n in negatives_str.split(",") if n.strip()]

    if not negatives:
        print("Error: No negatives provided")
        sys.exit(1)

    # evaluate_coverage は (valid, distinct) の dict を返す
    result = evaluate_coverage(pattern, negatives)

    # 品質スコアの計算
    # valid: マッチしない負例の割合 (0-1)
    # distinct: 異なる種類の負例の種別数
    # スコアは valid * distinct で、1.0 が最高品質
    valid = result["valid"] / len(negatives) if negatives else 0
    distinct = result["distinct"] / len(set(negatives)) if negatives else 0
    quality_score = round(valid * distinct, 4)

    print(f"Pattern: {pattern}")
    print(f"Negatives: {negatives}")
    print(f"Evaluation result: {result}")
    print(f"Quality score: {quality_score}")
    print(f"  - valid ratio: {round(valid, 4)} ({result['valid']}/{len(negatives)})")
    print(f"  - distinct types: {result['distinct']}")


if __name__ == "__main__":
    main()
