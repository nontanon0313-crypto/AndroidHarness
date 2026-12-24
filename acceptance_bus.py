"""バス単体の受け入れ確認スクリプト。

World を使わず、バス単体の機能一式（登録・発行・削除・例外分離）を順に実行し、
各結果を print する。最後に「ALL PASS」を出力する。
"""
import logging

from event_bus import EventBus

# 例外分離テストでは意図的な例外がログに流れるため抑止
logging.disable(logging.ERROR)

RESULTS = []


def check(label: str, cond: bool) -> None:
    """結果を表示して記録する。失敗ならそこで中断する。"""
    status = "PASS" if cond else "FAIL"
    print(f"[{status}] {label}")
    RESULTS.append((label, cond))
    if not cond:
        raise SystemExit(f"FAILED: {label}")


def main() -> None:
    bus = EventBus()

    # --- 1. 登録 (subscribe) ---
    received = []
    handler = received.append
    bus.subscribe("tick", handler)
    check("登録: subscribe が例外なく完了する", "tick" in bus._handlers and handler in bus._handlers["tick"])

    # --- 2. 発行 (publish) ---
    bus.publish("tick", {"n": 1})
    check("発行: 登録済みリスナーに届く", received == [{"n": 1}])

    # 複数リスナーへ順に届く
    received_b = []
    bus.subscribe("tick", received_b.append)
    bus.publish("tick", {"n": 2})
    check("発行: 複数リスナー全員に届く", received == [{"n": 1}, {"n": 2}] and received_b == [{"n": 2}])

    # --- 3. 削除 (unsubscribe) ---
    bus.unsubscribe("tick", handler)
    bus.publish("tick", {"n": 3})
    check("削除: 解除済みリスナーには届かない", received == [{"n": 1}, {"n": 2}])
    check("削除: 解除されていないリスナーには届く", received_b == [{"n": 2}, {"n": 3}])
    bus.unsubscribe("tick", received_b.append)
    check("削除: リスナーが空になると登録が消える", "tick" not in bus._handlers)

    # --- 4. 例外分離 ---
    bus.subscribe("bad", handler)

    def bad_handler(_payload):
        raise RuntimeError("intentional failure")

    bus.subscribe("bad", bad_handler)
    isolated = []
    bus.subscribe("bad", isolated.append)
    bus.publish("bad", "payload")  # bad_handler が投げても残りが動くはず
    check("例外分離: 破綻リスナーが例外を投げても publish が止まらない", isolated == ["payload"])
    check("例外分離: 例外は握りつぶされ他リスナーに影響しない", received[-1] == "payload")

    # --- 5. 仕上げ: 空バスへの発行でもエラーにならない ---
    bus.publish("nobody", None)
    check("発行: 未登録トピックへの発行でもエラーにならない", True)

    print(f"結果: {len(RESULTS)} 項目すべて PASS")
    print("ALL PASS")


if __name__ == "__main__":
    main()
