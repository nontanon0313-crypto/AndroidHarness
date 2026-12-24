"""World連携の最小デモ: World.step() のたびに 'tick' イベントを発行し、
エージェント風の購読者がカウンタを増やす。実行すると最終値を print する。"""

from event_bus import EventBus


class World:
    """step() ごとに 'tick' を発行する World 風のクラス。"""

    def __init__(self, bus: EventBus) -> None:
        self._bus = bus
        self._tick_no = 0

    def step(self) -> int:
        self._tick_no += 1
        self._bus.publish("tick", self._tick_no)
        return self._tick_no


class TickAgent:
    """'tick' を購読してカウンタを増やすエージェント風のクラス。"""

    def __init__(self, bus: EventBus, name: str = "agent") -> None:
        self.name = name
        self.count = 0
        bus.subscribe("tick", self.on_tick)

    def on_tick(self, payload) -> None:
        self.count += 1


def main() -> None:
    bus = EventBus()
    agent = TickAgent(bus)
    world = World(bus)
    for _ in range(3):
        world.step()
    print(f"{agent.name} counter final value: {agent.count}")


if __name__ == "__main__":
    main()
