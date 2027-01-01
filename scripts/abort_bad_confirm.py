#!/usr/bin/env python3
"""Abort a self-patch failure confirmation when an invalid command name like 'propo' appears in the input (exits 1)."""
import sys

BAD_PREFIXES = ("propo", "propo ", "propose_", "propose")


def main() -> int:
    data = sys.stdin.read() if not sys.stdin.isatty() else ""
    for arg in sys.argv[1:]:
        for line in arg.splitlines():
            s = line.strip()
            for p in BAD_PREFIXES:
                if s.startswith(p):
                    print(f"abort: bad command line detected: {s!r}", file=sys.stderr)
                    return 1
        for p in BAD_PREFIXES:
            if arg.strip().startswith(p):
                print(f"abort: bad command line detected: {arg.strip()!r}", file=sys.stderr)
                return 1
    for line in data.splitlines():
        s = line.strip()
        for p in BAD_PREFIXES:
            if s.startswith(p):
                print(f"abort: bad command line detected: {s!r}", file=sys.stderr)
                return 1
    print("ok")
    return 0


if __name__ == "__main__":
    sys.exit(main())
