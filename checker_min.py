"""違反検出チェッカーの最小実装（checker_min.py）。
"""

from typing import Any


def check_verify_std(checks: list[dict[str, Any]]) -> list[dict[str, Any]]:
    violations: list[dict[str, Any]] = []
    known_types = {"command", "text", "output"}

    for check in checks:
        ctype = check.get("type")
        if ctype not in known_types:
            violations.append({"check": check, "violation": f"unknown type: {ctype}"})
            continue

        text = check.get("text", "") or ""
        if ctype == "command" and not text.strip():
            violations.append({"check": check, "violation": "command text is empty"})

        if "/tmp" in text:
            violations.append({"check": check, "violation": "output to /tmp"})

        if ctype == "command":
            tokens = text.split()
            if "discover" in tokens:
                extra = [t for t in tokens if t not in ("python3", "-m", "unittest", "discover")]
                if extra:
                    violations.append(
                        {"check": check, "violation": "discover takes extra args: " + " ".join(extra)}
                    )

    return violations
