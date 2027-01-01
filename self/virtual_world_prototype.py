# 役割: 簡易グリッド上でエージェントが移動・行動する仮想世界のプロトタイプ（1ファイル）
"""virtual_world_prototype: 仮想世界設計の最小実験場。

- World: 2D グリッド、オブジェクト（食料・泉）、tick カウント、JSON 化/復元
- Agent: 欲求（満腹度・元気）を持ち、観測→評価→決定→実行→記録のループで移動・行動
- 実行するとエージェントが何 tick かにわたって移動する様子を出力する

将来の自己改善実験の土台として、行動方針（policy）を差し替え可能にする。
"""

import json
import random

WORLD_W = 8
WORLD_H = 6
NUM_TICKS = 40
SEED = 20270102


class World:
    """2D グリッド世界。グリッド上には '.', 'F'(食料), 'W'(泉) が置かれる。"""

    def __init__(self, width=WORLD_W, height=WORLD_H):
        self.width = width
        self.height = height
        self.tick = 0
        self.grid = [["." for _ in range(width)] for _ in range(height)]
        # 固定オブジェクト: 食料と泉
        self.objects = {}
        for pos in [(2, 1), (5, 3), (6, 5)]:
            self._place("F", pos)
        for pos in [(0, 4), (7, 0)]:
            self._place("W", pos)

    def _place(self, kind, pos):
        x, y = pos
        self.grid[y][x] = kind
        self.objects[(x, y)] = kind

    def in_bounds(self, x, y):
        return 0 <= x < self.width and 0 <= y < self.height

    def cell(self, x, y):
        return self.grid[y][x] if self.in_bounds(x, y) else "?"

    def advance_tick(self):
        self.tick += 1

    def render(self, agent):
        """エージェント位置を '@' として描画した文字列を返す。"""
        lines = []
        for y in range(self.height):
            row = []
            for x in range(self.width):
                row.append("@" if (x, y) == (agent.x, agent.y) else self.grid[y][x])
            lines.append("".join(row))
        return "\n".join(lines)

    def to_json(self):
        return json.dumps({
            "width": self.width,
            "height": self.height,
            "tick": self.tick,
            "grid": self.grid,
        })

    @classmethod
    def load_from_json(cls, text):
        data = json.loads(text)
        w = cls(data["width"], data["height"])
        w.grid = data["grid"]
        w.tick = data["tick"]
        w.objects = {}
        for y, row in enumerate(w.grid):
            for x, kind in enumerate(row):
                if kind != ".":
                    w.objects[(x, y)] = kind
        return w


class Agent:
    """欲求を持つエージェント。行動方針は policy 関数で差し替え可能。"""

    def __init__(self, x, y, policy=None):
        self.x = x
        self.y = y
        self.hunger = 80.0   # 高いほど満腹
        self.energy = 70.0   # 高いほど元気
        self.policy = policy or default_policy
        self.log = []        # (tick, action, hunger, energy)

    def observe(self, world):
        # 見渡せる範囲（隣接 1 マス）の対象物と、自身の欲求を返す
        visible = []
        for dx, dy in [(-1, 0), (1, 0), (0, -1), (0, 1)]:
            kind = world.cell(self.x + dx, self.y + dy)
            if kind != "." and kind != "?":
                visible.append((self.x + dx, self.y + dy, kind))
        return {"pos": (self.x, self.y), "visible": visible,
                "hunger": self.hunger, "energy": self.energy, "tick": world.tick}

    def move(self, dx, dy):
        nx, ny = self.x + dx, self.y + dy
        if dx == 0 and dy == 0:
            return "stay"
        return "move"

    def apply_move(self, dx, dy):
        """移動を world の境界内にclampして実行。移動種別を返す。"""
        nx = max(0, min(self.x + dx, self._w - 1))
        ny = max(0, min(self.y + dy, self._h - 1))
        moved = (nx, ny) != (self.x, self.y)
        self.x, self.y = nx, ny
        self.energy -= 1.0 if moved else 0.0
        return "move" if moved else "blocked"

    # 補助: apply_move で使う世界サイズを世界から書き込む
    _w = WORLD_W
    _h = WORLD_H

    def update(self, world, action, target=None):
        """行動に応じた欲求变化を適用する（遷移則）。"""
        if action == "move":
            self.hunger -= 2.0
        elif action == "eat":
            self.hunger = min(100.0, self.hunger + 40.0)
            world.grid[target[1]][target[0]] = "."
            world.objects.pop(tuple(target), None)
        elif action == "drink":
            self.energy = min(100.0, self.energy + 30.0)
        elif action == "rest":
            self.energy = min(100.0, self.energy + 20.0)
            self.hunger -= 1.0
        self.hunger = max(0.0, self.hunger)
        self.energy = max(0.0, self.energy)

    def reflect(self, world, action, target=None):
        self.log.append((world.tick, action,
                         round(self.hunger, 1), round(self.energy, 1)))


def default_policy(obs):
    """欲求の深刻度に基づく最小決定関数。将来差し替えて自己改善する。"""
    urgency = {"eat": max(0.0, 80.0 - obs["hunger"]) * 1.5,
               "drink": max(0.0, 60.0 - obs["energy"]) * 1.2,
               "explore": 5.0 + random.random() * 5.0}
    for px, py, kind in obs["visible"]:
        if kind == "F":
            urgency["eat"] += 50.0
        elif kind == "W":
            urgency["drink"] += 50.0
    best = max(urgency, key=urgency.get)
    return best


def nearest_of(obs, kind):
    for px, py, k in obs["visible"]:
        if k == kind:
            return (px, py)
    return None


def step(world, agent, rng):
    """1 tick 分: 観測→評価→決定→実行→記録。"""
    obs = agent.observe(world)
    action = agent.policy(obs)

    # 隣接対象物への行動
    food = nearest_of(obs, "F")
    water = nearest_of(obs, "W")
    if action == "eat" and food:
        agent.update(world, "eat", food)
        agent.reflect(world, "eat", food)
        return "eat"
    if action == "drink" and water:
        agent.update(world, "drink")
        agent.reflect(world, "drink")
        return "drink"

    # 移動: 満腹度・元気が高い方向へランダムに歩く
    dx, dy = rng.choice([(1, 0), (-1, 0), (0, 1), (0, -1), (0, 0)])
    result = agent.apply_move(dx, dy)
    agent.update(world, "move" if result == "move" else "rest")
    agent.reflect(world, result)
    return result


def run(verbose=True):
    rng = random.Random(SEED)
    world = World()
    agent = Agent(4, 3)
    agent._w, agent._h = world.width, world.height
    world_obj_actions = []

    if verbose:
        print("=== virtual world prototype: agent 生活シミュレーション ===")
        print(f"world {world.width}x{world.height}, ticks={NUM_TICKS}, seed={SEED}")

    for _ in range(NUM_TICKS):
        action = step(world, agent, rng)
        world_obj_actions.append((world.tick, agent.x, agent.y, action))
        world.advance_tick()
        if verbose and world.tick % 5 == 0:
            print(f"\n-- tick {world.tick} --")
            print(world.render(agent))
            print(f"agent at ({agent.x},{agent.y}) hunger={agent.hunger:.0f} "
                  f"energy={agent.energy:.0f}")

    # 移動の証拠: 異なる位置に到達した回数と移動ログ
    positions = {p for _, p, _, a in world_obj_actions if a == "move"}
    moves = sum(1 for _, _, _, a in world_obj_actions if a == "move")
    print(f"\nagent は {NUM_TICKS} tick で {len(positions)} 箇所に移動した "
          f"(移動 {moves} 回)")
    print("action log (tick, action):",
          [(t, a) for t, _, _, a in world_obj_actions if a != "blocked"][:10])

    # JSON 化と復元の確認
    restored = World.load_from_json(world.to_json())
    assert restored.tick == world.tick and restored.grid == world.grid
    print("world JSON round-trip: OK")
    return agent, world


def self_test():
    """簡易テスト: 移動・JSON往復・決定関数の 3 ケース。"""
    agent, world = run(verbose=False)
    # 1) agent が実際に動いた（ログに move が含まれる）
    assert any(entry[1] == "move" for entry in agent.log), "agent did not move"
    # 2) JSON round-trip
    w2 = World.load_from_json(world.to_json())
    assert w2.grid == world.grid and w2.tick == world.tick
    # 3) policy は常に行動を返す
    obs = {"hunger": 10.0, "energy": 10.0, "visible": [(0, 0, "F")]}
    assert default_policy(obs) in {"eat", "drink", "explore"}
    print("self_test: OK (3 cases)")


if __name__ == "__main__":
    import sys
    if "--self-test" in sys.argv:
        self_test()
    else:
        run()
