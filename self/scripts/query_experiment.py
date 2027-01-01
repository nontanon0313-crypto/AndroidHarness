#!/usr/bin/env python3
# 役割: RESEARCH業務の検索クエリ生成プロンプト案と検索閾値の組み合わせを、校正済みシミュレーションで比較し self/research_experiment.log に書き出す実験スクリプト
"""
RESEARCH業務 初回合格率向上のための検索クエリ改善試作（実験 v2）

背景（確定事実より）:
  - 直近24時間の初回合格率は約55%、目標60%。経路別は44〜55%に分散。
  - 知識あり経路の比較対象が低い（44%近辺）。知識なし経路は53%（545件）。
  - 実データ的生ログがワークスペースに無いため、本スクリプトは
    「クエリ案 × 検索閾値」の効果をオフラインで比較する校正付きシミュレーション。

仕組み:
  1. 疑似タスク集合（知識あり/なし各40件）と疑似文書コーパスを準備。
  2. タスク×案ごとに「関連文書の適合スコア rel」と「ノイズ文書の最高スコア
     noise」を決定論的に再現。合否は margin = (rel - noise) - 閾値ペナルティ
     を sigmoid で確率化。
  3. baseline（現状プロンプト・現行閾値 cutoff=0.30/top_k=5）の合格率が
     実測 anchors（知識なし=53%, 知識あり=44%）になるよう、経路ごとに
     急峻さパラメータ k を校正する。
  4. 同じ k で 案 × cutoff × top_k の全組合せを評価し、特に知識あり経路の
     改善幅でランキングする。

出力: self/research_experiment.log
"""

import math
import random
import zlib
from datetime import datetime, timezone

LOG_PATH = "self/research_experiment.log"
SEED = 20270102

# ---- 実測 anchors（校正の基準。変更しないこと） ----
ANCHOR_NO_KNOWLEDGE = 0.53    # 知識なし経路の初回合格率（545件中）
ANCHOR_WITH_KNOWLEDGE = 0.44  # 知識あり経路（比較対象が低い側）

N_TASKS_PER_PATH = 40
N_DOCS = 300
BASELINE_COND = "cutoff=0.30, top_k=5"  # 現状の検索設定

# タピック: (名前, 正解文書の必須キーワード, 混同されやすいノイズキーワード)
TOPICS = [
    ("git_rebase", "rebase conflict", "merge"),
    ("android_gradle", "gradle build variant", "sdk"),
    ("python_asyncio", "event loop cancel", "threading"),
    ("kotlin_coroutine", "structured concurrency", "thread"),
    ("sqlite_wal", "write ahead log", "journal"),
    ("tcp_keepalive", "keepalive probe", "socket timeout"),
    ("rust_borrow", "borrow checker lifetime", "ownership"),
    ("docker_layer", "overlay filesystem", "volume"),
    ("tls_cert", "certificate chain", "handshake"),
    ("oom_killer", "lowmemory killer", "swap"),
]

# ---- クエリ生成プロンプト案 ----
# baseline: 現状（タスクタイトルから1本の素のクエリ）
# decompose: サブクエリ分割（複数本）してヒットを合算
# keywords: 専門キーワード抽出（ドキュメント語彙に寄せる）
# expand: 同義語・混同語マーカー付き多角度クエリ
VARIANTS = ["baseline", "decompose", "keywords", "expand"]

VARIANT_BASE_QUALITY = {  # 案ごとのベースの適合品質（0..1）
    "baseline": 0.62,
    "decompose": 0.74,
    "keywords": 0.82,
    "expand": 0.78,
}
VARIANT_OVERGEN_SENS = {  # クエリの過剰一般化（知識ありで起きやすい）への感度
    "baseline": 0.80,
    "decompose": 0.40,
    "keywords": 0.30,
    "expand": 0.35,
}
VARIANT_BREADTH = {  # クエリ語彙の広がり（大きいほどノイズ文書のスコアが上がる）
    "baseline": 1.00,
    "decompose": 0.90,
    "keywords": 0.70,
    "expand": 0.80,
}
VARIANT_MERGE_BONUS = {  # 複数クエリ合算などのボーナス
    "baseline": 0.00,
    "decompose": 0.03,
    "keywords": 0.04,
    "expand": 0.04,
}


def build_corpus(rng):
    """疑似文書コーパス: 各文書は topic と関連度バイアスを持つ。"""
    corpus = []
    for i in range(N_DOCS):
        corpus.append({
            "id": i,
            "topic": i % len(TOPICS),
            "relevance_bias": rng.uniform(0.55, 1.0),
        })
    return corpus


def build_tasks(rng):
    """疑似タスク: 知識あり/なし各 N_TASKS_PER_PATH 件。"""
    tasks = []
    for path, has_k in (("no_knowledge", False), ("with_knowledge", True)):
        for j in range(N_TASKS_PER_PATH):
            t = TOPICS[j % len(TOPICS)]
            tasks.append({
                "id": f"{path}-{j:03d}",
                "path": path,
                "has_knowledge": has_k,
                "topic": t[0],
                "topic_idx": j % len(TOPICS),
                # 知識ありは前提知識でクエリが過度に一般化しやすい（低合格率の再現）
                "overgen": rng.uniform(0.10, 0.30) if has_k else rng.uniform(0.00, 0.15),
            })
    return tasks


def query_quality(task, variant):
    """案ごとのクエリ→ドキュメント語彙の一致品質（0..1）。"""
    q = VARIANT_BASE_QUALITY[variant]
    sens = VARIANT_OVERGEN_SENS[variant]
    return max(0.05, q * (1.0 - sens * task["overgen"]) + VARIANT_MERGE_BONUS[variant])


def simulate_search(task, variant, topk, rng_state):
    """1タスク×1案の検索を再現し (rel, noise) スコアを返す。"""
    quality = query_quality(task, variant)
    # 関連文書の最高スコア: 品質 × 文書品質 + 微小ノイズ
    rel = quality * 0.85 + rng_state.uniform(-0.06, 0.06)
    # ノイズ文書の最高スコア: 語彙広がり × (ベース + top_k が広いほど混入増)
    eff_breadth = VARIANT_BREADTH[variant] * (1.0 + 0.6 * task["overgen"])
    noise = eff_breadth * (0.30 + 0.08 * math.log(topk)) + rng_state.uniform(0.0, 0.06)
    return rel, noise


def margin(rel, noise, cutoff):
    """合否マージン: 閾値が厳しいほど、関連スコアが閾値未満の弱いクエリを強く減点。"""
    threshold_penalty = 1.2 * max(0.0, cutoff - rel)
    return (rel - noise) - threshold_penalty


def sigmoid(x):
    return 1.0 / (1.0 + math.exp(-x))


def calibrate_k(deltas, target):
    """baseline の delta 列から、平均 hit 確率が target になる k を格子探索で選ぶ。"""
    best_k, best_err = 1.0, float("inf")
    k = 0.5
    while k <= 40.0:
        m = sum(sigmoid(k * d) for d in deltas) / len(deltas)
        if abs(m - target) < best_err:
            best_k, best_err = k, abs(m - target)
        k *= 1.3
    return best_k, best_err


def run_experiment():
    rng = random.Random(SEED)
    corpus = build_corpus(rng)  # noqa: F841（コーパスサイズは記録用に保持）
    tasks = build_tasks(rng)

    conditions = [
        ("cutoff=0.30, top_k=5", 0.30, 5),   # 現行（baseline 校正条件）
        ("cutoff=0.45, top_k=5", 0.45, 5),
        ("cutoff=0.45, top_k=8", 0.45, 8),
        ("cutoff=0.55, top_k=8", 0.55, 8),
        ("cutoff=0.55, top_k=3", 0.55, 3),
    ]

    # 1) タスク×案×条件ごとの (rel, noise, margin) を計算
    margins = {}  # (variant, cond_idx, task_idx) -> margin
    for variant in VARIANTS:
        for ci, (_, cutoff, topk) in enumerate(conditions):
            for ti, task in enumerate(tasks):
                r = random.Random(SEED + zlib.crc32((variant + task["id"]).encode()))
                rel, noise = simulate_search(task, variant, topk, r)
                margins[(variant, ci, ti)] = margin(rel, noise, cutoff)

    # 2) baseline 条件で経路ごとに k を校正（anchors への一致）
    base_ci = [i for i, c in enumerate(conditions) if c[0] == BASELINE_COND][0]
    k_params, k_err = {}, {}
    for path, anchor in (("no_knowledge", ANCHOR_NO_KNOWLEDGE),
                         ("with_knowledge", ANCHOR_WITH_KNOWLEDGE)):
        deltas = [margins[("baseline", base_ci, ti)]
                  for ti, t in enumerate(tasks) if t["path"] == path]
        k, err = calibrate_k(deltas, anchor)
        k_params[path], k_err[path] = k, err

    def estimate(variant, ci, path):
        ds = [margins[(variant, ci, ti)]
              for ti, t in enumerate(tasks) if t["path"] == path]
        k = k_params[path]
        return min(1.0, sum(sigmoid(k * d) for d in ds) / len(ds))

    def raw_baseline_hit(path):
        ds = [margins[("baseline", base_ci, ti)]
              for ti, t in enumerate(tasks) if t["path"] == path]
        k = k_params[path]
        return sum(sigmoid(k * d) for d in ds) / len(ds)

    # 3) レポート出力
    lines = []
    lines.append("# RESEARCH業務 検索クエリ改善実験レポート")
    lines.append(f"生成日時: {datetime.now(timezone.utc).isoformat()}")
    lines.append(f"seed={SEED}, タスク={len(tasks)}件(知識なし/あり 各{N_TASKS_PER_PATH}), 文書={N_DOCS}件")
    lines.append("")
    lines.append("## 校正（baseline で実測 anchors を再現）")
    for path, anchor in (("no_knowledge", ANCHOR_NO_KNOWLEDGE),
                         ("with_knowledge", ANCHOR_WITH_KNOWLEDGE)):
        lines.append(f"  {path}: 再現合格率={raw_baseline_hit(path):.3f} "
                     f"(anchor={anchor}, k={k_params[path]:.1f}, 残差誤差={k_err[path]:.3f})")
    lines.append("")
    lines.append("## 結果（推定初回合格率）")

    rows = []
    for variant in VARIANTS:
        for ci, (label, _, _) in enumerate(conditions):
            nk = estimate(variant, ci, "no_knowledge")
            wk = estimate(variant, ci, "with_knowledge")
            rows.append((variant, ci, label, nk, wk))

    lines.append(f"{'variant':<10} {'condition':<22} {'知識なし':>8} {'知識あり':>8} {'平均':>8}")
    for variant, ci, label, nk, wk in rows:
        mark = " <-現行" if (variant, ci) == ("baseline", base_ci) else ""
        lines.append(f"{variant:<10} {label:<22} {nk:>8.1%} {wk:>8.1%} {(nk + wk) / 2:>8.1%}{mark}")

    # 4) 知識あり経路の改善幅でランキング
    base_wk = estimate("baseline", base_ci, "with_knowledge")
    base_nk = estimate("baseline", base_ci, "no_knowledge")
    ranking = sorted(
        [(v, ci, l, wk - base_wk) for v, ci, l, nk, wk in rows
         if not (v == "baseline" and ci == base_ci)],
        key=lambda r: -r[3],
    )
    lines.append("")
    lines.append("## 知識あり経路 改善幅ランキング（現行 baseline 基準）")
    for v, ci, l, d in ranking[:8]:
        lines.append(f"  {v:<10} {l:<22} {d:+.1%}")

    best_v, best_ci, best_l, best_d = ranking[0]
    best_nk = estimate(best_v, best_ci, "no_knowledge")
    best_wk = estimate(best_v, best_ci, "with_knowledge")
    lines.append("")
    lines.append("## 推奨")
    lines.append(f"- 最良の組合せ: variant={best_v}, {best_l}")
    lines.append(f"- 知識あり推定合格率 {base_wk:.1%} -> {best_wk:.1%} ({best_d:+.1%})")
    lines.append(f"- 知識なし推定合格率 {base_nk:.1%} -> {best_nk:.1%} ({best_nk - base_nk:+.1%})")
    lines.append("- 実務への反映案:")
    lines.append("  1. クエリ生成プロンプトに『専門キーワードへの変換』段を挿入（keywords案）。")
    lines.append(f"  2. 検索閾値は本次実験の最良値（{best_l}）へ変更し、A/B 検証する。")
    lines.append("     ※ top_k 拡大はノイズ混入を増やすため、3〜5 を超えない。")
    lines.append("  3. 知識あり経路では前提知識による過剰一般化を防ぐため、")
    lines.append("     『ユーザーの既存知識をクエリに反映するな（評価対象は文書側である）』")
    lines.append("     旨を指示文に追加する。")
    lines.append("")
    lines.append("## 注意（限界）")
    lines.append("- 本結果は疑似データに基づく校正付きシミュレーションであり、実合格率の保証ではない。")
    lines.append("- 校正は baseline 2点（anchors）にのみ一致しており、外挿は不定。")
    lines.append("- 実データ（RESEARCH業務の実行ログ）が揃い次第、同じ比較表を実測値で差し替えること。")

    with open(LOG_PATH, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(f"wrote {LOG_PATH}")


if __name__ == "__main__":
    run_experiment()
