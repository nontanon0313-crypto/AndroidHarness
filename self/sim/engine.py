# 役割: 設計どおりの行動ループ（観測→評価→決定→実行→記録）でエージェントを動かすシミュレーションエンジン本体
"""self/sim/engine.py — 自律的な環境シミュレーション・エンジンの最小実装。

self/docs/virtualworld_design.md の設計（場所ノード・欲求・行動ループの 5 段）に
忠実な単一ファイル実装。実行するとエージェントが欲求に応じた行動を選択し、
環境状態の変化をログとして出力する。

使い方:
    python3 self/sim/engine.py --step 10   # 10 tick 動かしてログ出力
    python3 self/sim/engine.py --step 24 --seed 42 --quiet
"""

import argparse
import json
import random
import sys

SEED_DEFAULT = 20270102

# ---- 世界定義（設計書 2 節: 3 場所・3 欲求・tick ごとの減衰） ----

PLACES = {
    "home": {"edges": ("forest", "spring"), "desc": "家"},
    "forest": {"edges": ("home", "spring"), "desc": "森"},
    "spring": {"edges": ("home", "forest"), "desc": "泉"},
}

NEEDS = ("hunger", "energy", "curiosity")  # 0-100、高いほど充足
NEED_WEIGHTS = {"hunger": 1.0, "energy": 0.8, "curiosity": 0.5}

# tick ごとの自然減衰（段階 1: 欲求の自然減少）
DECAY = {"hunger": -3.0, "energy": -2.0, "curiosity": -1.0}


class World:
    """場所ノードとオブジェクト、tick を持つ世界。遷移則は純粋関数寄りに分離。"""

    def __init__(self):
        self.tick = 0
        self.place = "home"          # エージェントの現在地
        self.objects = {"home": [], "forest": ["berry", "mushroom"],
                        "spring": ["water"]}
        self.history = []            # (tick, place, hunger, energy, curiosity)

    def neighbors(self):
        return list(PLACES[self.place]["edges"])

    def advance_tick(self):
        for need, d in DECAY.items():
            pass  # 減衰はエージェント側で適用（Agent.apply_decay）
        self.tick += 1

    def snapshot(self, agent):
        return (self.tick, self.place, round(agent.hunger, 1),
                round(agent.energy, 1), round(agent.curiosity, 1))

    def record(self, agent):
        self.history.append(self.snapshot(agent))

    def render(self, agent):
        lines = [f"tick={self.tick} 場所={self.place}({PLACES[self.place]['desc']})"]
        for p in PLACES:
            mark = "@" if p == self.place else " "
            objs = ",".join(self.objects[p]) or "-"
            lines.append(f" {mark} {p:<7} objects=[{objs}]")
        lines.append(
            f" 欲求: 満腹={agent.hunger:.0f} 元気={agent.energy:.0f} "
            f"好奇心={agent.curiosity:.0f}")
        return "\n".join(lines)


class Agent:
    """欲求を持つエージェント。行動方針（policy）は差し替え可能。"""

    def __init__(self):
        self.hunger = 70.0
        self.energy = 60.0
        self.curiosity = 40.0
        self.log = []  # dicts: tick, action, before, after, ok

    def observe(self, world):
        return {
            "tick": world.tick,
            "place": world.place,
            "objects": list(world.objects.get(world.place, [])),
            "neighbors": world.neighbors(),
            "hunger": self.hunger,
            "energy": self.energy,
            "curiosity": self.curiosity,
        }

    def clamp(self):
        for name in NEEDS:
            setattr(self, name, max(0.0, min(100.0, getattr(self, name))))

    def apply_decay(self):
        for need, d in DECAY.items():
            setattr(self, need, getattr(self, need) + d)
        self.clamp()

    def reflect(self, tick, action, before, ok):
        self.log.append({"tick": tick, "action": action,
                         "before": before, "ok": ok})


# ---- 評価・決定（設計書 4 節: score(action) = Σ urgency * affinity + tiebreak） ----

ACTIONS = ("eat", "drink", "move", "rest", "explore")

# 行動と欲求の相性表（行動がどの欲求を充足させるか）
AFFINITY = {
    "eat": {"hunger": 1.0},
    "drink": {"energy": 0.7, "hunger": 0.2},
    "rest": {"energy": 1.0},
    "explore": {"curiosity": 1.0},
    "move": {"curiosity": 0.3},
}


def evaluate_needs(obs):
    """欲求ごとの深刻度 = (100 - value) * weight を返す。"""
    return {n: max(0.0, 100.0 - obs[n]) * NEED_WEIGHTS[n] for n in NEEDS}


def decide(obs, urgencies, rng):
    """行動候補を点数化して最高点を選ぶ（同点は乱数で決定）。"""
    scores = {}
    for action in ACTIONS:
        s = sum(urgencies[n] * aff for n, aff in AFFINITY[action].items())
        # 好奇心が低いときは探索・移動の点数を下げる
        if action in ("explore", "move"):
            s *= 0.3 + 0.7 * (obs["curiosity"] / 100.0)
        scores[action] = s + rng.random() * 2.0  # tiebreak 用の揺らぎ
    return max(scores, key=scores.get), scores


def action_available(action, obs):
    """実行条件を満たしているか（満たなければ実行失敗として観測に戻る）。"""
    if action == "eat":
        return "berry" in obs["objects"]
    if action == "drink":
        return "water" in obs["objects"]
    if action == "move" or action == "explore":
        return len(obs["neighbors"]) > 0
    return True  # rest はどこでも可


# ---- 実行（遷移則） ----

EFFECTS = {
    "eat": {"hunger": +40.0, "energy": +5.0},
    "drink": {"energy": +30.0},
    "rest": {"energy": +25.0, "hunger": -5.0},
    "explore": {"curiosity": +20.0, "energy": -10.0},
    "move": {"energy": -5.0},
}


def act(world, agent, action, rng):
    """選んだ行動を環境に適用し、次の状態を返す。成否を (ok, detail) で返す。"""
    before = {n: getattr(agent, n) for n in NEEDS}
    place = world.place
    if action == "eat":
        objs = world.objects[place]
        if "berry" in objs:
            objs.remove("berry")
        elif "mushroom" in objs:
            objs.remove("mushroom")
        else:
            return False, "食べ物が無い"
    elif action == "drink":
        pass  # 泉の水は無限
    elif action in ("move", "explore"):
        nxt = rng.choice(world.neighbors())
        world.place = nxt
    for need, delta in EFFECTS[action].items():
        setattr(agent, need, getattr(agent, need) + delta)
    agent.clamp()
    return True, f"{place} -> {world.place}" if world.place != place else "成功"


# ---- 行動ループ（設計書 3 節: 観測→評価→決定→実行→記録） ----

def action_loop(world, agent, rng, verbose=True):
    """1 tick 分の行動ループを実行し、ログ行を出力する。"""
    # 1. 観測
    obs = agent.observe(world)
    # 2. 評価
    urgencies = evaluate_needs(obs)
    # 3. 決定
    action, scores = decide(obs, urgencies, rng)
    # 4. 実行（条件を満たさなければ次の候補、全都だめなら rest にフォールバック）
    ok, detail = False, ""
    tried = 0
    while not ok and tried < len(ACTIONS):
        ok, detail = act(world, agent, action, rng)
        if not ok:
            action = "rest" if action == "rest" else \
                next((a for a in ACTIONS if action_available(a, obs)
                      and a != action), "rest")
            ok, detail = act(world, agent, action, rng)
        tried += 1
    # 5. 記録
    agent.reflect(world.tick, action, {n: round(v, 1) for n, v in
                                      zip(NEEDS, (agent.hunger, agent.energy,
                                                  agent.curiosity))}, ok)
    world.record(agent)
    if verbose:
        print(f"Simulation step {world.tick}: action={action} ok={ok} "
              f"detail={detail}")
        print(f"  scores=" + ", ".join(f"{k}:{v:.1f}" for k, v in
                                         sorted(scores.items())))
        print(world.render(agent))
    # tick 終了: 欲求の自然減衰と時刻を進める
    agent.apply_decay()
    world.advance_tick()


def run(steps, seed=SEED_DEFAULT, verbose=True):
    """steps TickCount だけシミュレーションを回す。"""
    rng = random.Random(seed)
    world = World()
    agent = Agent()
    for _ in range(steps):
        action_loop(world, agent, rng, verbose=verbose)
    # サマリー: 環境が変化した証拠（場所の移動・食べ物の消費・欲求変化）
    places = {h[1] for h in world.history}
    berries_left = len([o for o in world.objects["forest"] if o == "berry"])
    if verbose:
        print(f"\n=== summary ({steps} steps, seed={seed}) ===")
        print(f"訪問した場所: {sorted(places)}")
        print(f"森の残り食料: berry/mushroom 計 {len(world.objects['forest'])} 個"
              f" (berry {berries_left})")
        print(f"最終欲求: hunger={agent.hunger:.0f} energy={agent.energy:.0f} "
              f"curiosity={agent.curiosity:.0f}")
        print(f"ログ行数: {len(agent.log)}")
    return agent, world


def main(argv=None):
    parser = argparse.ArgumentParser(description="環境シミュレーションエンジン")
    parser.add_argument("--step", type=int, default=10,
                        help="実行する tick 数（デフォルト 10）")
    parser.add_argument("--seed", type=int, default=SEED_DEFAULT)
    parser.add_argument("--quiet", action="store_true", help="ログ出力を減らす")
    parser.add_argument("--json-log", metavar="PATH",
                        help="行動ログを JSON で保存する")
    args = parser.parse_args(argv)
    agent, world = run(args.step, seed=args.seed, verbose=not args.quiet)
    if args.json_log:
        with open(args.json_log, "w", encoding="utf-8") as f:
            json.dump(agent.log, f, ensure_ascii=False, indent=1)
        print(f"json log written: {args.json_log}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
