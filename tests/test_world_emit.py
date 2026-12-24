"""Unit test: World.step() emits tick event to subscribed listener."""

import unittest
import sys
sys.path.insert(0, sys.path[0] + '/..' if '/tests' in sys.path[0] else '..')
from world_emit import World
from event_bus import EventBus


class TestWorldEmit(unittest.TestCase):
    def test_tick_delivered_once(self) -> None:
        bus = EventBus()
        w = World(bus)
        r = []
        bus.subscribe("tick", lambda p: r.append(p))
        w.step()
        self.assertEqual(len(r), 1)
        self.assertEqual(r[0], {"step": 1})

    def test_tick_delivered_twice(self) -> None:
        bus = EventBus()
        w = World(bus)
        r = []
        bus.subscribe("tick", lambda p: r.append(p))
        w.step(); w.step()
        self.assertEqual(len(r), 2)
        self.assertEqual(r[0], {"step": 1})
        self.assertEqual(r[1], {"step": 2})


if __name__ == "__main__":
    unittest.main()
