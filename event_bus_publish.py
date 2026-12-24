"""Minimal event bus with subscribe/publish using topic matching.

Usage:
    import event_bus_publish as b
    got = []
    b.subscribe('t', lambda e: got.append(e))
    b.publish({'topic': 't', 'data': 1})
    # got == [{"topic": "t", "data": 1}]
"""

_listeners: dict[str, list] = {}


def subscribe(topic: str, callback) -> None:
    """Register a callback for the given topic."""
    _listeners.setdefault(topic, []).append(callback)


def publish(event: dict) -> None:
    """Deliver event to all callbacks subscribed to the event's topic.

    If the topic has no subscribers, the event is silently ignored.
    """
    topic = event.get("topic")
    for cb in _listeners.get(topic, []):
        cb(event)

