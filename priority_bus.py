"""優先度付きイベントバス。

イベントは ``priority`` 属性を持つオブジェクトを受け付け、
publish 時に内部の優先度付きキューで保持し、
優先度の高い順にリスナーへ配信する。

リスナーは通常通り ``listener(event)`` として登録・呼び出しできる。
"""

import heapq
import logging
from typing import Any, Callable

logger = logging.getLogger(__name__)


class PriorityEventBus:
    """優先度付き publish-subscribe イベントバス。

    ``subscribe`` で登録したリスナーに対して、
    ``publish`` で受け取ったイベントを優先度の高い順に配信する。
    同一優先度のイベントは発行順（到着順）に配信される。
    """

    def __init__(self) -> None:
        self._subscribers: list[Callable[[Any], None]] = []
        self._queue: list[tuple[int, int, Any]] = []
        self._counter = 0

    def subscribe(self, listener: Callable[[Any], None]) -> None:
        """リスナーを登録する。重複登録は防ぐ。"""
        if listener not in self._subscribers:
            self._subscribers.append(listener)

    def unsubscribe(self, listener: Callable[[Any], None]) -> None:
        """登録済みリスナーを削除する。"""
        self._subscribers = [s for s in self._subscribers if s is not listener]

    def publish(self, event: Any) -> None:
        """イベントを優先度付きキューに入れ、優先度の高い順に配信する。

        イベントは ``priority`` 属性を持つ必要がある。
        属性がない場合は優先度 0 として扱う。
        """
        priority = getattr(event, "priority", 0)
        # heapq は最小ヒープなので、優先度の高い値を先に出すために符号を反転させる
        heapq.heappush(self._queue, (-priority, self._counter, event))
        self._counter += 1

        # キューに蓄積された全イベントを、優先度の高い順に配信する
        while self._queue:
            _, _, next_event = heapq.heappop(self._queue)
            for listener in list(self._subscribers):
                try:
                    listener(next_event)
                except Exception:
                    logger.exception(
                        "PriorityEventBus listener failed: %r",
                        getattr(listener, "__name__", listener),
                    )
