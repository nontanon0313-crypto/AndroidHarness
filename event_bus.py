"""Minimal pub/sub event bus with subscribe/publish/unsubscribe and tests."""

import logging
import unittest
from collections import defaultdict
from typing import Any, Callable

logger = logging.getLogger(__name__)


class EventBus:
    """Minimal pub/sub event bus with subscribe/publish/unsubscribe."""

    def __init__(self) -> None:
        self._handlers: dict[str, list[Callable[[Any], None]]] = defaultdict(list)

    def subscribe(self, event_name: str, handler: Callable[[Any], None]) -> None:
        """Register a handler for the given event name."""
        self._handlers[event_name].append(handler)

    def unsubscribe(self, event_name: str, handler: Callable[[Any], None]) -> bool:
        """Unregister a handler for the given event name.

        Returns True if the handler was found and removed, False otherwise.
        The event entry is removed when no handler remains.
        """
        handlers = self._handlers.get(event_name)
        if handlers is None:
            return False
        try:
            handlers.remove(handler)
        except ValueError:
            return False
        if not handlers:
            del self._handlers[event_name]
        return True

    def publish(self, event_name: str, payload: Any = None) -> None:
        """Fire an event to all registered handlers, in registration order.

        A handler that raises must not break the notification flow:
        the exception is logged and remaining handlers still run.
        """
        for handler in list(self._handlers.get(event_name, [])):
            try:
                handler(payload)
            except Exception as exc:
                logger.error(
                    "EventBus handler %r failed for event %r: %s",
                    getattr(handler, "__name__", handler),
                    event_name,
                    exc,
                    exc_info=True,
                )


class TestEventBusDeliver(unittest.TestCase):
    """登録→発行でハンドラに届くこと"""

    def test_delivers_to_subscribed_handler(self) -> None:
        bus = EventBus()
        received: list[Any] = []

        def handler(payload):
            received.append(payload)

        bus.subscribe("my_event", handler)
        bus.publish("my_event", {"value": 1})
        self.assertEqual(received, [{"value": 1}])


class TestEventBusUnsubscribe(unittest.TestCase):
    """解除後はハンドラに届かないこと"""

    def test_does_not_deliver_after_unsubscribe(self) -> None:
        bus = EventBus()
        received: list[Any] = []

        def handler(payload):
            received.append(payload)

        bus.subscribe("my_event", handler)
        bus.unsubscribe("my_event", handler)
        bus.publish("my_event", "payload")
        self.assertEqual(received, [])


class TestEventBusUnknownEvent(unittest.TestCase):
    """未登録イベントの発行でエラーにならないこと"""

    def test_publish_to_unknown_event_no_error(self) -> None:
        bus = EventBus()
        bus.publish("unknown_event", "payload")


if __name__ == "__main__":
    unittest.main()
