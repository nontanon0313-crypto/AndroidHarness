import logging

class SafeBus:
    def __init__(self):
        self._subscribers = {} # topic -> list[callable]
        self.logger = logging.getLogger(__name__)
        self.errors = []

    def register(self, topic, listener):
        if topic not in self._subscribers:
            self._subscribers[topic] = []
        if listener not in self._subscribers[topic]:
            self._subscribers[topic].append(listener)
    
    # 既存テスト用
    def subscribe(self, topic, listener):
        self.register(topic, listener)

    def unregister(self, topic, listener):
        if topic in self._subscribers:
            self._subscribers[topic] = [s for s in self._subscribers[topic] if s is not listener]
            
    # 既存テスト用
    def unsubscribe(self, topic, listener):
        self.unregister(topic, listener)

    def publish(self, topic, event):
        if topic in self._subscribers:
            for listener in self._subscribers[topic]:
                try:
                    listener(event)
                except Exception as e:
                    self.logger.error(f"Error in listener {listener}: {e}", exc_info=True)
                    self.errors.append((topic, e))
