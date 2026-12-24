"""全変種バス互換性スモークテスト。

各バスで「登録→発行→受け取り」の最小動作を 1 行ずつ確かめる。
"""

import unittest
from typing import Any


class Event:
    """共通のテスト用イベント。priority 属性も持てる。"""

    def __init__(self, value: str = "test", name: str = "test", priority: int = 0):
        self.value = value
        self.name = name
        self.priority = priority

    def __eq__(self, other):
        return isinstance(other, Event) and self.value == other.value

    def __repr__(self):
        return f"Event({self.value!r})"


class TestVariantsSmoke(unittest.TestCase):
    """各バスで登録→発行→受け取りが機能すること"""

    def test_safe_bus(self):
        from safe_bus import SafeBus
        bus = SafeBus()
        received: list[Event] = []

        def listener(e):
            received.append(e)

        bus.subscribe("evt", listener)
        bus.publish("evt", Event("hello"))
        self.assertEqual(received, [Event("hello")])

    def test_priority_bus(self):
        from priority_bus import PriorityEventBus
        bus = PriorityEventBus()
        seen: list[str] = []

        def listener(e):
            seen.append(e.name)

        bus.subscribe(listener)
        bus.publish(Event(name="test", priority=5))
        self.assertEqual(seen, ["test"])

    def test_bounded_bus(self):
        from bounded_bus import BoundedEventBus
        bus = BoundedEventBus(max_events=10)
        received: list[Any] = []

        def listener(e):
            received.append(e)

        bus.subscribe(listener)
        bus.publish(Event("test"), priority=1)
        self.assertEqual(received, [Event("test")])

    def test_pause_bus(self):
        from pause_bus import PauseEventBus
        bus = PauseEventBus()
        received: list[Any] = []

        def listener(e):
            received.append(e)

        bus.subscribe(listener)
        bus.publish(Event("test"))
        self.assertEqual(received, [Event("test")])

    def test_bus_log(self):
        from bus_log import LogEventBus
        bus = LogEventBus()
        received: list[Any] = []

        def listener(e):
            received.append(e)

        bus.subscribe(listener)
        bus.publish(Event("test"))
        self.assertEqual(received, [Event("test")])
        self.assertEqual(len(bus.history), 1)

    def test_bus_metrics(self):
        from bus_metrics import MetricsEventBus
        bus = MetricsEventBus()
        received: list[Any] = []

        def listener(e):
            received.append(e)

        bus.subscribe(listener)
        bus.publish(Event("test"))
        self.assertEqual(received, [Event("test")])
        metrics = bus.get_metrics()
        self.assertEqual(metrics["events_published"], 1)
