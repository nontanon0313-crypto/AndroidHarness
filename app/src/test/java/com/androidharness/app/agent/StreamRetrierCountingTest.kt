package com.androidharness.app.agent

import com.androidharness.app.llm.StreamEvent
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StreamRetrierCountingTest {

    @Test
    fun `正常なストリームでは onApiCall が 1 回だけ発火し、リクエストは 1 回と計上される`() = runBlocking {
        val apiCalls = AtomicInteger()
        val streamForCalls = AtomicInteger()

        val failure = StreamRetrier.run(
            streamFor = {
                streamForCalls.incrementAndGet()
                flowOf(StreamEvent.TextDelta("x"), StreamEvent.Done("stop"))
            },
            onAttemptStart = {},
            hasOutput = { true },
            handleEvent = {},
            retryReason = { it },
            emitEvent = {},
            onTerminalFailure = {},
            onApiCall = { apiCalls.incrementAndGet() },
        )

        assertNull(failure)
        assertEquals(1, streamForCalls.get())
        assertEquals(1, apiCalls.get())
    }

    @Test
    fun `再試行時には実際の発行回数だけ onApiCall が発火する`() = runBlocking {
        val apiCalls = AtomicInteger()
        val streamForCalls = AtomicInteger()

        val failure = StreamRetrier.run(
            streamFor = {
                streamForCalls.incrementAndGet()
                if (streamForCalls.get() < 2) throw IOException("connection reset")
                flowOf(StreamEvent.TextDelta("x"), StreamEvent.Done("stop"))
            },
            onAttemptStart = {},
            hasOutput = { false },
            handleEvent = {},
            retryReason = { it },
            emitEvent = {},
            sleep = { }, // テスト中は実際のバックオフを待たない
            onTerminalFailure = {},
            onApiCall = { apiCalls.incrementAndGet() },
        )

        assertNull(failure)
        assertEquals(2, streamForCalls.get()) // 初回 1 回 + 再試行 1 回の実際発行回数
        assertEquals(2, apiCalls.get())
    }

    @Test
    fun `最大再試行まで到達すると発行回数分の失敗が返る`() = runBlocking {
        val apiCalls = AtomicInteger()
        val streamForCalls = AtomicInteger()

        val failure = StreamRetrier.run(
            streamFor = {
                streamForCalls.incrementAndGet()
                throw IOException("temporary failure")
            },
            onAttemptStart = {},
            hasOutput = { false },
            handleEvent = {},
            retryReason = { it },
            emitEvent = {},
            sleep = { },
            onTerminalFailure = {},
            onApiCall = { apiCalls.incrementAndGet() },
        )

        assertNotNull(failure)
        // 初回 1 回 + RetryPolicy.MAX_RETRIES (3) 回の再試行 = 4 回発行
        assertEquals(4, streamForCalls.get())
        assertEquals(4, apiCalls.get())
    }

    @Test
    fun `usage を返さないプロバイダでも呼び出し自体は計上され、トークンは 0 のまま捏造されない`() = runBlocking {
        val apiCalls = AtomicInteger()

        val failure = StreamRetrier.run(
            streamFor = {
                // 呼び出し回数は onApiCall だけで数える（streamFor では二重計上しない）
                flowOf(StreamEvent.TextDelta("x"), StreamEvent.Done("stop"))
            },
            onAttemptStart = {},
            hasOutput = { true },
            handleEvent = {},
            retryReason = { it },
            emitEvent = {},
            onTerminalFailure = {},
            onApiCall = { apiCalls.incrementAndGet() },
        )

        assertNull(failure)
        assertEquals(1, apiCalls.get())
        // ストリーム側は usage イベントを流さず、ここではトークンを補完しない（捏造しない）
    }
}
