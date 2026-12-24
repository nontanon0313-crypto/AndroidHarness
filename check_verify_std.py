"""違反検出チェッカーの最小実装。

checks の JSON (list of dict) を受け取り、以下の違反を検出して一覧を返す。
- 未知の type
- command の text が空
- /tmp への出力
- discover への引数過多
"""

from typing import Any


def check_verify_std(checks: list[dict[str, Any]]) -> list[dict[str, Any]]:
    """checks リストから違反を検出し、違反一覧を返す。

    各違反は {"check": <元のdict>, "violation": <理由文字列>} の形で返す。
    """
    violations: list[dict[str, Any]] = []
    known_types = {"command", "text", "output"}

    for check in checks:
        ctype = check.get("type")

        # 未知の type
        if ctype not in known_types:
            violations.append({"check": check, "violation": f"unknown type: {ctype}"})
            continue

        text = check.get("text", "") or ""

        # command の text が空
        if ctype == "command" and not text.strip():
            violations.append({"check": check, "violation": "command text is empty"})

        # /tmp への出力
        if "/tmp" in text:
            violations.append({"check": check, "violation": "output to /tmp"})

        # discover への引数過多（discover に -v 等の余分な引数がある）
        if ctype == "command":
            tokens = text.split()
            if "discover" in tokens:
                extra = [t for t in tokens if t not in ("python3", "-m", "unittest", "discover")]
                if extra:
                    violations.append(
                        {"check": check, "violation": "discover takes extra args: " + " ".join(extra)}
                    )

    return violations


if __name__ == "__main__":
    import json
    import sys

    data = json.load(sys.stdin)
    for v in check_verify_std(data):
        print(v["violation"])
