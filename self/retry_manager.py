# 修正適用（patch適用やファイル書き換え）失敗時のリトライ上限管理機構：カウンタ付きラッパー
import os
import json
import time
from contextlib import contextmanager

_DEFAULT_LOG_NAME = "retry_failures.jsonl"


class RetryManager:
    """連続失敗回数を数え、上限に達したら再試行を打ち切る単純カウンタ。

    使い方:
        m = RetryManager(max_retries=3)
        while m.should_retry():
            if ok:
                m.reset()
                break
            m.increment(error="patch apply failed")
    """

    def __init__(self, max_retries=2, log_dir=None, name=_DEFAULT_LOG_NAME):
        self.max_retries = max(1, int(max_retries))
        self.failures = 0
        self._log_dir = log_dir or os.path.join(os.path.dirname(os.path.abspath(__file__)), "logs")
        self._log_name = name

    # --- カウンタ操作 ---

    def increment(self, error=""):
        """失敗を1回記録する。失敗回数と現在の上限情報を返す。"""
        self.failures += 1
        self._append_log(error)
        return {"failures": self.failures, "max_retries": self.max_retries, "exhausted": not self.should_retry()}

    def should_retry(self):
        """上限に達していなければ True（再試行してよい）。"""
        return self.failures < self.max_retries

    def reset(self):
        """成功時などにカウンタを0へ戻す。"""
        self.failures = 0

    @property
    def remaining(self):
        return max(0, self.max_retries - self.failures)

    # --- ログ保存 ---

    def _append_log(self, error=""):
        try:
            os.makedirs(self._log_dir, exist_ok=True)
            entry = {
                "time": time.strftime("%Y-%m-%dT%H:%M:%S%z"),
                "failure_no": self.failures,
                "max_retries": self.max_retries,
                "error": str(error)[:2000],
            }
            with open(os.path.join(self._log_dir, self._log_name), "a", encoding="utf-8") as f:
                f.write(json.dumps(entry, ensure_ascii=False) + "\n")
        except OSError:
            # ログ書き込みに失敗してもリトライ管理自体は続行する
            pass

    # --- 便利ラッパー ---

    def run_with_retry(self, operation, *args, **kwargs):
        """operation(*args, **kwargs) を上限付きで実行する。

        operation が True/真値を返すか例外なしで成功するまで再試行する。
        全滅した場合は RuntimeError を送出する。
        """
        last_error = None
        while self.should_retry():
            try:
                result = operation(*args, **kwargs)
                if result is not False:
                    self.reset()
                    return result
                last_error = "operation returned False"
            except Exception as exc:  # noqa: BLE001
                last_error = f"{type(exc).__name__}: {exc}"
            self.increment(error=last_error)
        raise RuntimeError(
            f"retry exhausted after {self.failures} failures (max_retries={self.max_retries}): {last_error}"
        )

    @contextmanager
    def guarded(self, error=""):
        """コンテキストマネージャ版: exit 時に成功なら reset、失敗なら increment する。"""
        try:
            yield self
        except Exception:
            self.increment(error=error)
            raise
        else:
            self.reset()


if __name__ == "__main__":
    # 簡易自己確認
    m = RetryManager(max_retries=2)
    assert m.should_retry() is True
    m.increment(error="demo failure")
    assert m.should_retry() is True
    m.increment(error="demo failure 2")
    assert m.should_retry() is False
    m.reset()
    assert m.should_retry() is True
    print("retry_manager self-check OK")
