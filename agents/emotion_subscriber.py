"""感情イベントを購読し行動名を返す最小ハンドラ。

EventBus への登録手順（コメントでの説明）:
    from event_bus import EventBus
    from agents.emotion_subscriber import EmotionSubscriber

    bus = EventBus()
    sub = EmotionSubscriber()
    bus.subscribe("emotion_changed", sub.handler)  # これで購読開始
    # 登録解除する場合: bus.unsubscribe("emotion_changed", sub.handler)
"""

from emotions.emotion_actions import map_emotion_to_action


class EmotionSubscriber:
    """handler(event) を1つだけ持つ最小クラス。

    受け取った感情状態から emotion_actions のマッピング関数を呼び、
    対応する行動名を返す。
    """

    def handler(self, event):
        """感情状態 event から行動名を返す。

        dict なら "emotion" キーの値を、それ以外は文字列化した値を
        感情名として emotions.emotion_actions.map_emotion_to_action に渡す
        （joy→explore, fear→avoid, 未知→rest）。
        """
        if isinstance(event, dict):
            emotion = event.get("emotion", "neutral")
        else:
            emotion = str(event)
        return map_emotion_to_action(emotion)


# モジュールレベルでも handler(event) として使えるエイリアス
# （EventBus.subscribe に直接渡す際の簡易形）。
handler = EmotionSubscriber().handler
