# API 呼び出し向け @retry デコレーター（指定例外を最大 N 回・指数バックオフで再試行）
from __future__ import annotations

import functools
import time
from typing import Callable, Optional, Tuple, Type, TypeVar

T = TypeVar("T")

# 既定の再試行上限（初回を含む最大試行回数）
DEFAULT_MAX_ATTEMPTS = 3
# 既定の初回待機秒数
DEFAULT_BASE_DELAY = 0.5
# 待機時間の上限秒数（これを超えない）
DEFAULT_MAX_DELAY = 30.0
# 捕捉する既定例外
DEFAULT_EXCEPTIONS: Tuple[Type[Exception], ...] = (Exception,)


class RetryError(RuntimeError):
    """全試行が失敗したことを表す例外。最後の実行で発生した例外を __cause__ に保持する。"""

    def __init__(self, attempts: int, last_exception: BaseException) -> None:
        super().__init__(
            f"{attempts} 回試行したが失敗: {type(last_exception).__name__}: {last_exception}"
        )
        self.attempts = attempts
        self.last_exception = last_exception


def compute_delay(attempt: int, base_delay: float, max_delay: float) -> float:
    """attempt 回目（0 始まり）の失敗直後の待機秒数を返す（指数バックオフ）。

    delay = min(base_delay * 2 ** attempt, max_delay)
    """
    if base_delay < 0:
        raise ValueError("base_delay は 0 以上でなければならない")
    return min(base_delay * (2 ** attempt), max_delay)


def retry(
    max_attempts: int = DEFAULT_MAX_ATTEMPTS,
    exceptions: Type[Exception] | Tuple[Type[Exception], ...] = DEFAULT_EXCEPTIONS,
    base_delay: float = DEFAULT_BASE_DELAY,
    max_delay: float = DEFAULT_MAX_DELAY,
    sleep: Callable[[float], None] = time.sleep,
    on_retry: Optional[Callable[[int, BaseException, float], None]] = None,
) -> Callable[[Callable[..., T]], Callable[..., T]]:
    """関数を最大 max_attempts 回まで再試行するデコレーターを返す。

    Args:
        max_attempts: 試行回数の上限（1 以上。1 なら再試行なし）。
        exceptions: 捕捉して再試行する例外クラス（またはタプル）。
            これ以外の例外は即座に送出される。
        base_delay: 初回失敗直後の待機秒数。
        max_delay: 待機時間の上限秒数。
        sleep: 待機に使う関数（テストでは差し替えてよい）。
        on_retry: 再試行前に呼ばれるフック。引数は (試行回数, 例外, 待機秒数)。

    Returns:
        デコレーター。装飾された関数は成功するまで、または指定回数
        試行して失敗するまで実行される。全失敗時は RetryError。
    """
    if max_attempts < 1:
        raise ValueError("max_attempts は 1 以上でなければならない")

    def decorator(func: Callable[..., T]) -> Callable[..., T]:
        @functools.wraps(func)
        def wrapper(*args, **kwargs) -> T:
            last_exc: Optional[BaseException] = None
            for attempt in range(1, max_attempts + 1):
                try:
                    return func(*args, **kwargs)
                except exceptions as exc:  # type: ignore[misc]
                    last_exc = exc
                    if attempt == max_attempts:
                        break
                    delay = compute_delay(attempt - 1, base_delay, max_delay)
                    if on_retry is not None:
                        on_retry(attempt, exc, delay)
                    sleep(delay)
            # ここまで来たら全試行失敗
            assert last_exc is not None
            raise RetryError(max_attempts, last_exc) from last_exc

        return wrapper

    return decorator
