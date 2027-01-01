# 検証失敗時に同じ条件で自動再試行するリトライロジック（最大試行回数 max_retries 付き）
"""Retry logic for verification failures.

Runs a callable up to `max_retries` additional times when it fails,
so transient failures do not stop the pipeline.
"""

import time


class RetryConfig:
    """Retry settings: max_retries is the maximum number of additional attempts."""

    def __init__(self, max_retries: int = 3, delay_seconds: float = 1.0):
        if max_retries < 0:
            raise ValueError("max_retries must be >= 0")
        self.max_retries = max_retries
        self.delay_seconds = delay_seconds


def run_with_retry(func, config: RetryConfig = None, on_failure=None):
    """Call func(); retry up to config.max_retries times on exception.

    Returns the result of the first successful call.
    Raises the last exception if all attempts fail.
    """
    if config is None:
        config = RetryConfig()

    attempts = 0
    last_error = None
    total_attempts = config.max_retries + 1  # 1 initial + max_retries retries

    while attempts < total_attempts:
        attempts += 1
        try:
            return func()
        except Exception as exc:  # transient failure: retry
            last_error = exc
            if on_failure is not None:
                on_failure(attempts, exc)
            if attempts < total_attempts:
                time.sleep(config.delay_seconds)

    raise RuntimeError(
        f"failed after {attempts} attempts (max_retries={config.max_retries}): {last_error}"
    )


def _self_test():
    """Simple self-check: fails twice, then succeeds."""
    calls = {"n": 0}

    def flaky():
        calls["n"] += 1
        if calls["n"] < 3:
            raise RuntimeError("transient failure")
        return "OK"

    result = run_with_retry(flaky, RetryConfig(max_retries=3))
    assert result == "OK", "retry should eventually succeed"

    # Always-failing case must raise after max_retries+1 attempts
    def always_fail():
        raise RuntimeError("permanent failure")

    try:
        run_with_retry(always_fail, RetryConfig(max_retries=2, delay_seconds=0))
    except RuntimeError as exc:
        assert "max_retries=2" in str(exc)
    else:
        raise AssertionError("expected failure after exhausting retries")

    print("RETRY_OK")


if __name__ == "__main__":
    _self_test()
