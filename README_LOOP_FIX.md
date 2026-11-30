# Output loop fix (2026-11-30)

## Problem
Harness model output could flood with the same (or cycling) messages.
Example: stage-6 `git add` instruction text repeated dozens of times.
Root causes:
1. `OutputLoopDetector` missed longer cycles and low-uniqueness spam.
2. Stage 6 of `scripts/build_guard.sh` used absolute paths in `git add`, which could pull in `.gitignore` targets and trigger error → re-instruction loops.

## Changes

### `app/src/main/java/com/androidharness/app/agent/OutputLoopDetector.kt`
- `CYCLE_PERIODS` 3 → 8, `CYCLE_MIN_REPEATS` 3 → 2
- Density window/threshold relaxed (20 / 5)
- New `uniquenessRatio` detector: long text with few distinct lines is treated as a loop
- Goal: stop massive repetition for *any* message pattern, not one hardcoded phrase

### `app/src/main/java/com/androidharness/app/agent/AgentEngine.kt`
- Hard cap on answer text (24_000 chars) and thinking (16_000 chars) per round
- On detection or hard-cap: lock further deltas and emit Notice

### `scripts/build_guard.sh`
- Stage 6: always `cd` to `REPO_ROOT` and `git add` **relative** paths only
- Stage 7: `git push` also runs under `REPO_ROOT`

### Tests
- `app/src/test/java/com/androidharness/app/agent/OutputLoopDetectorTest.kt`
  - identical line spam
  - short and longer cycles (including stage-6 style instruction cycles)
  - low uniqueness / prefix density
  - normal varied text is not flagged
  - `strip()` keeps limited repeats

## How to apply
Unpack over the repository root (paths already match the project layout).
