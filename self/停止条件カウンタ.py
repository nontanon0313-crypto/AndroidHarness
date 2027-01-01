# 停止条件カウンタ: 出力ループ防止の停止条件（停止シグナル）が発生した回数を数えて記録する
import json
import os

COUNTER_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "停止条件カウンタ記録.json")


def _read_count():
    if not os.path.exists(COUNTER_FILE):
        return 0
    try:
        with open(COUNTER_FILE, "r", encoding="utf-8") as f:
            data = json.load(f)
        return int(data.get("count", 0))
    except (json.JSONDecodeError, OSError, ValueError):
        return 0


def _save_count(count):
    with open(COUNTER_FILE, "w", encoding="utf-8") as f:
        json.dump({"count": count, "unit": "回"}, f, ensure_ascii=False)


def record_stop_condition():
    """停止条件が1回発生したとして、カウントを増やして保存する。"""
    count = _read_count() + 1
    _save_count(count)
    return count


def get_count():
    """現在の停止条件の発生回数を返す（0以上）。"""
    return max(0, _read_count())


if __name__ == "__main__":
    # 実行すると現在の発生回数（0以上の数字）を出力する
    print(get_count())
