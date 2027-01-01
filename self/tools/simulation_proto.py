# 役割: 仮想環境内で「行動」を選ぶ仕組みを小さく試作するスクリプト（自己改善練習の土台）
"""simulation_proto: 自律的环境シミュレーション基礎試作。

小さな部屋 world で、エージェントが状態（満腹度・元気・喉の渇き）を見て
利用値（utility）を計算し、行動（食べる/飲む/休む/調べる）を選ぶ仕組みを含む。

- observe(): 環境の状態を観測する
- choose_action(): 各行動の利用値を計算して最优の行動を選ぶ
- act(): 選んだ行動を実行し、世界状態を更新する
- run(): 上記のループを N ステップ回してログを出す

実行: python3 self/tools/simulation_proto.py
"""

from __future__ import annotations

import random

SEED = 20270102
STEPS = 12


class Room:
    """シンプルな部屋環境。状態は数値のディクショナリで表現する。"""

    def __init__(self):
        self.state = {
            "hunger": 80.0,    # 満腹度（低いほど空腹）
            "energy": 90.0,    # 元気
            "thirst": 85.0,    # 喉の渇き（低いほど渇いている）
            "curiosity": 0,    # 調べた回数（learning progress）
        }

    def observe(self) -> dict:
        """現在の状態を返す（観測）。"""
        return dict(self.state)

    def apply(self, action: str) -> str:
        """行動を適用して状態を更新し、結果の説明を返す。"""
        s = self.state
        if action == "食べる":
            s["hunger"] = min(100.0, s["hunger"] + 30.0)
            s["energy"] = min(100.0, s["energy"] + 5.0)
            return "食料を食べた（満腹度 +%）"
        if action == "飲む":
            s["thirst"] = min(100.0, s["thirst"] + 35.0)
            return "水を飲んだ（渇き解消）"
        if action == "休む":
            s["energy"] = min(100.0, s["energy"] + 25.0)
            s["hunger"] = max(0.0, s["hunger"] - 5.0)
            return "仮眠をとった（元気回復）"
        if action == "調べる":
            s["curiosity"] += 1
            s["energy"] = max(0.0, s["energy"] - 10.0)
            s["hunger"] = max(0.0, s["hunger"] - 8.0)
            return "部屋を調べた（知見 +%d）" % s["curiosity"]
        # 何もする
        s["energy"] = max(0.0, s["energy"] - 2.0)
        s["hunger"] = max(0.0, s["hunger"] - 4.0)
        s["thirst"] = max(0.0, s["thirst"] - 4.0)
        return "何もせず待機した（状態が徐々に低下）"


# --- 行動選択の仕組み（ポリシー） ---

def utility(action: str, s: dict) -> float:
    """状態 s のとき行動 action の利用値を返す。値が高いほど望ましい。

    単純な線形スコア。必要なら later に学習付きポリシーへ差し替えられる。
    """
    if action == "食べる":
        return (100.0 - s["hunger"]) * 1.0 - 2.0  # 空腹が強いほど高値
    if action == "飲む":
        return (100.0 - s["thirst"]) * 1.1        # 渇きは優先度高め
    if action == "休む":
        return (100.0 - s["energy"]) * 0.9
    if action == "調べる":
        # 元気があるときだけ exploratory 行動の価値が上がる
        return s["energy"] * 0.3 + s["curiosity"] * 1.0 - 5.0
    return 0.0


def choose_action(observation: dict, rng: random.Random) -> str:
    """観測から行動を選ぶ。同点はランダムで決める（決定論の崩し）。"""
    actions = ["食べる", "飲む", "休む", "調べる"]
    scores = [(utility(a, observation), a) for a in actions]
    best = max(scores, key=lambda t: t[0])
    ties = [a for sc, a in scores if abs(sc - best[0]) < 1e-9]
    return rng.choice(ties) if ties else best[1]


def run(steps: int = STEPS, seed: int = SEED) -> None:
    rng = random.Random(seed)
    room = Room()
    print("=== simulation_proto: 行動選択シミュレーション開始 ===")
    for t in range(1, steps + 1):
        obs = room.observe()
        action = choose_action(obs, rng)
        result = room.apply(action)
        print(
            "step %02d |  Hunger=%5.1f Energy=%5.1f Thirst=%5.1f Curiosity=%2d"
            " | 選んだ行動: %s -> %s"
            % (t, obs["hunger"], obs["energy"], obs["thirst"], obs["curiosity"],
               action, result)
        )
    print("=== 完了: 行動を選ぶ仕組みを含む試作のシミュレーション終了 ===")


if __name__ == "__main__":
    run()
