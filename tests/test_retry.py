# utils/retry.py の @retry デコレーターの単体テスト（再試行回数とバックオフ待機時間を検証）
import unittest
from unittest.mock import MagicMock

from utils.retry import RetryError, compute_delay, retry


class TestRetrySuccess(unittest.TestCase):
    """成功ケースの検証。"""

    def test_succeeds_first_try_without_sleep(self):
        """初回で成功なら sleep は呼ばれない。"""
        func = MagicMock(return_value="ok")
        sleep = MagicMock()

        @retry(max_attempts=5, sleep=sleep)
        def target():
            return func()

        self.assertEqual(target(), "ok")
        self.assertEqual(func.call_count, 1)
        sleep.assert_not_called()

    def test_succeeds_after_transient_failures(self):
        """2 回失敗して 3 回目に成功する場合、計 3 回呼ばれる。"""
        func = MagicMock(side_effect=[ValueError("boom1"), ValueError("boom2"), "ok"])
        sleep = MagicMock()

        @retry(max_attempts=5, exceptions=ValueError, sleep=sleep)
        def target():
            return func()

        self.assertEqual(target(), "ok")
        self.assertEqual(func.call_count, 3)
        self.assertEqual(sleep.call_count, 2)


class TestRetryCount(unittest.TestCase):
    """再試行回数の上限を検証する。"""

    def test_gives_up_after_max_attempts(self):
        """常に失敗する場合、max_attempts 回で打ち切り RetryError。"""
        func = MagicMock(side_effect=ConnectionError("down"))
        sleep = MagicMock()

        @retry(max_attempts=4, exceptions=ConnectionError, sleep=sleep)
        def target():
            return func()

        with self.assertRaises(RetryError) as ctx:
            target()
        self.assertEqual(func.call_count, 4)
        # 最後の試行の直後には sleep しないので待機は 3 回
        self.assertEqual(sleep.call_count, 3)
        self.assertIsInstance(ctx.exception.last_exception, ConnectionError)

    def test_max_attempts_one_never_retries(self):
        """max_attempts=1 なら再試行せず即 RetryError。"""
        func = MagicMock(side_effect=RuntimeError("x"))
        sleep = MagicMock()

        @retry(max_attempts=1, sleep=sleep)
        def target():
            return func()

        with self.assertRaises(RetryError):
            target()
        self.assertEqual(func.call_count, 1)
        sleep.assert_not_called()

    def test_invalid_max_attempts_raises_value_error(self):
        """max_attempts < 1 はDecorator生成時に ValueError。"""
        with self.assertRaises(ValueError):
            retry(max_attempts=0)

    def test_non_matching_exception_propagates_immediately(self):
        """指定以外の例外は即送出され再試行されない。"""
        func = MagicMock(side_effect=KeyError("other"))
        sleep = MagicMock()

        @retry(max_attempts=5, exceptions=ValueError, sleep=sleep)
        def target():
            return func()

        with self.assertRaises(KeyError):
            target()
        self.assertEqual(func.call_count, 1)
        sleep.assert_not_called()


class TestBackoffTiming(unittest.TestCase):
    """指数バックオフの待機時間を検証する。"""

    def test_exponential_backoff_delays(self):
        """待機は base_delay * 2^attempt 系列で増加する。"""
        func = MagicMock(side_effect=ConnectionError("down"))
        sleep = MagicMock()

        @retry(
            max_attempts=4,
            exceptions=ConnectionError,
            base_delay=1.0,
            max_delay=100.0,
            sleep=sleep,
        )
        def target():
            return func()

        with self.assertRaises(RetryError):
            target()
        delays = [call.args[0] for call in sleep.call_args_list]
        self.assertEqual(delays, [1.0, 2.0, 4.0])

    def test_delay_capped_at_max_delay(self):
        """待機時間は max_delay を超えない。"""
        func = MagicMock(side_effect=ConnectionError("down"))
        sleep = MagicMock()

        @retry(
            max_attempts=6,
            exceptions=ConnectionError,
            base_delay=1.0,
            max_delay=5.0,
            sleep=sleep,
        )
        def target():
            return func()

        with self.assertRaises(RetryError):
            target()
        delays = [call.args[0] for call in sleep.call_args_list]
        self.assertEqual(delays, [1.0, 2.0, 4.0, 5.0, 5.0])

    def test_compute_delay_formula(self):
        """compute_delay の数式を直接検証する。"""
        self.assertEqual(compute_delay(0, 0.5, 30.0), 0.5)
        self.assertEqual(compute_delay(1, 0.5, 30.0), 1.0)
        self.assertEqual(compute_delay(2, 0.5, 30.0), 2.0)
        self.assertEqual(compute_delay(10, 0.5, 30.0), 30.0)  # cap

    def test_negative_base_delay_rejected(self):
        """負の base_delay は ValueError。"""
        with self.assertRaises(ValueError):
            compute_delay(0, -1.0, 30.0)


class TestRetryDecoratorBehavior(unittest.TestCase):
    """デコレーター自体の挙動（引数転送・フック・メタデータ）を検証する。"""

    def test_arguments_and_metadata_preserved(self):
        """引数が正しく転送され、functools メタデータが保たれる。"""
        calls = []

        @retry(max_attempts=2, sleep=lambda d: None)
        def add(a, b, scale=1):
            """docstring"""
            calls.append((a, b, scale))
            return a + b

        self.assertEqual(add(1, 2, scale=3), 3)
        self.assertEqual(calls, [(1, 2, 3)])
        self.assertEqual(add.__name__, "add")
        self.assertEqual(add.__doc__, "docstring")

    def test_on_retry_hook_invoked(self):
        """on_retry フックが (試行回数, 例外, 待機秒数) で呼ばれる。"""
        func = MagicMock(side_effect=[ValueError("1"), ValueError("2"), "ok"])
        hook = MagicMock()
        sleep = MagicMock()

        @retry(
            max_attempts=3,
            exceptions=ValueError,
            base_delay=0.1,
            on_retry=hook,
            sleep=sleep,
        )
        def target():
            return func()

        self.assertEqual(target(), "ok")
        self.assertEqual(hook.call_count, 2)
        self.assertEqual(hook.call_args_list[0].args[0], 1)
        self.assertIsInstance(hook.call_args_list[0].args[1], ValueError)
        self.assertEqual(hook.call_args_list[0].args[2], 0.1)
        self.assertEqual(hook.call_args_list[1].args[0], 2)
        self.assertEqual(hook.call_args_list[1].args[2], 0.2)
        self.assertEqual(sleep.call_args_list[0].args[0], 0.1)
        self.assertEqual(sleep.call_args_list[1].args[0], 0.2)


if __name__ == "__main__":
    unittest.main()
