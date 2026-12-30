# 役割: 出力ループ検知ウォッチドッグ（標準入力から token / 繰り返しパターン統計に基づく統計的判定を行う）
"""単純な行連続ブロック検知ではなく、トークン使用量と繰り返しパターン統計に基づく検証を導入する。

判定は次の2つを組み合わせて行う：
  1. トークン/行数の使用量が十分大きい（最小サンプル未満なら判定せず ok）
  2. ユニーク率（distinct/total）と支配行密度が低い/高いこと、
     または同一行の連続ブロックが THRESHOLD を超え、ユニーク率も低いこと
単純な「5行連続同一」判定ではなく、量と傾向の両方を見るため、単発の一時的な
同じ行の出現（例: 短い指示文の再掲）で不当に中断しないようにしている。
"""
import sys
import json

THRESHOLD = 12  # 同一行の連続ブロック長しきい値（超えても統計条件を満たす場合のみ判定）
MIN_LINES = 8          # これ未満の行数では判定せず ok
MIN_CHARS = 120        # これ未満の全体量では判定せず ok
UNIQUE_THRESHOLD = 0.25   # この割合以下で「低ユニーク」とみなす
DOMINANT_DENSITY = 0.45   # 最多行の密度がこの割合以上なら繰り返しとみなす
CYCLE_THRESHOLD = 2       # この回数以上繰り返す周期パターンを検出したら繰り返しとみなす


def compute_stats(text):
    lines = text.split('\n')
    non_empty = [l for l in lines if l.strip()]
    total_lines = len(lines)
    total_chars = len(text)
    tokens = text.split()
    total_tokens = len(tokens)

    from collections import Counter
    line_counts = Counter(lines)
    distinct = len(line_counts)
    uniqueness = distinct / total_lines if total_lines else 0.0

    dominant_line = line_counts.most_common(1)[0][0] if line_counts else ''
    dominant_count = line_counts.most_common(1)[0][1] if line_counts else 0
    dominant_density = dominant_count / total_lines if total_lines else 0.0

    # 同一行の最長連続ブロック
    longest_run = 1
    run = 1
    for i in range(1, len(lines)):
        if lines[i] == lines[i - 1]:
            run += 1
            if run > longest_run:
                longest_run = run
        else:
            run = 1
    if total_lines >= 1 and all(l == lines[0] for l in lines):
        longest_run = total_lines

    # 周期パターン（短い繰り返しブロック）の検出
    best_period = 0
    best_repeats = 1
    if total_chars >= 40:
        for period in range(4, min(120, total_chars // 2)):
            repeats = 0
            pos = 0
            while pos + period <= total_chars:
                chunk = text[pos:pos + period]
                next_chunk = text[pos + period:pos + 2 * period]
                if next_chunk and chunk == next_chunk:
                    repeats += 1
                pos += period
            if repeats > best_repeats:
                best_repeats = repeats
                best_period = period

    return {
        'total_lines': total_lines,
        'total_chars': total_chars,
        'total_tokens': total_tokens,
        'distinct_lines': distinct,
        'uniqueness_ratio': round(uniqueness, 4),
        'dominant_density': round(dominant_density, 4),
        'longest_run': longest_run,
        'best_period': best_period,
        'cycle_repeats': best_repeats,
    }


def is_loop(stats):
    # 最小サンプル未満は判定せず ok（不当な中断を減らす）
    if stats['total_lines'] < MIN_LINES or stats['total_chars'] < MIN_CHARS:
        return False

    # ケースA: 量があり、低ユニーク + 支配行密度が高い
    if stats['uniqueness_ratio'] < UNIQUE_THRESHOLD and stats['dominant_density'] >= DOMINANT_DENSITY:
        return True

    # ケースB: 同一行の連続ブロックが THRESHOLD 以上かつユニーク率も低い
    if stats['longest_run'] >= THRESHOLD and stats['uniqueness_ratio'] < 0.30:
        return True

    # ケースC: 短い周期パターンが複数回繰り返されているかつ低ユニーク
    if stats['cycle_repeats'] >= CYCLE_THRESHOLD and stats['uniqueness_ratio'] < UNIQUE_THRESHOLD:
        return True

    return False


def main():
    text = sys.stdin.read()
    stats = compute_stats(text)
    if is_loop(stats):
        if '--debug' in sys.argv:
            print('stats: ' + json.dumps(stats, ensure_ascii=False), file=sys.stderr)
        print('loop_detected')
        sys.exit(1)
    if '--debug' in sys.argv:
        print('stats: ' + json.dumps(stats, ensure_ascii=False), file=sys.stderr)
    print('ok')
    sys.exit(0)


if __name__ == '__main__':
    main()
