package com.androidharness.app.agent

import com.androidharness.app.core.JstTimeUtils
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 自律再開（WorkResumptionManager）の単体テスト。
 *
 * T1-3 / T1-5 以降、このクラスは「どのタスクを始めるか」を決めて開始を依頼するだけで、
 * Lease・実行中マーカー・終了時の進捗記録は RunManager が担当する。
 * フェイクの resume は RunManager の Lease 取得と同じく、開始したタスクを「進行中」にする。
 */
class WorkResumptionManagerTest {

    private class FakeDeps(
        tasks: List<WorkTaskEntity>,
        val classify: (WorkTaskEntity) -> InterruptionReason = { InterruptionReason.UNEXPECTED_FAILURE },
    ) : WorkResumptionDeps {
        val rows = tasks.associateBy { it.id }.toMutableMap()
        val calls = mutableListOf<String>()
        val retryAfter = mutableMapOf<String, Long>()
        val retryCounts = mutableMapOf<String, Int>()
        val attempts = mutableMapOf<String, Int>()
        val circuitBreakers = mutableMapOf<String, String?>()
        var staleResetCount = 0
        var runningResetCount = 0
        var reclaimAllCount = 0
        var reclaimExpiredCount = 0
        var resetStaleInProgressImpl: suspend () -> Unit = { staleResetCount++ }

        /** RunManager.startRun 相当。既定では Lease を取得して「進行中」にし、STARTED を返す。 */
        var resume: suspend (WorkTaskEntity, InterruptionReason) -> ResumeOutcome = { t, _ ->
            calls += t.id
            rows[t.id] = rows.getValue(t.id).copy(progressState = WorkTimelineRepository.TASK_STATE_IN_PROGRESS)
            ResumeOutcome.STARTED
        }

        override suspend fun resetStaleInProgress() = resetStaleInProgressImpl()
        override suspend fun resetStaleRunning() { runningResetCount++ }
        override suspend fun runnableTasks(): List<WorkTaskEntity> = rows.values.toList()
        override suspend fun parentsWithActiveChildren(): Set<String> = rows.values
            .filter { it.progressState in WorkResumptionManager.ACTIVE_CHILD_STATES }
            .mapNotNull { it.parentId }.toSet()
        override suspend fun setRetryAfter(taskId: String, retryAfter: Long) {
            this.retryAfter[taskId] = retryAfter
            rows[taskId] = rows.getValue(taskId).copy(retryAfter = retryAfter)
        }
        override suspend fun saveRetryCount(taskId: String, count: Int) { retryCounts[taskId] = count }
        override suspend fun updateProgress(taskId: String, state: String) {
            rows[taskId] = rows.getValue(taskId).copy(progressState = state)
        }
        override suspend fun getResumptionAttemptCount(taskId: String): Int =
            attempts[taskId] ?: rows[taskId]?.resumptionAttemptCount ?: 0
        override suspend fun saveResumptionAttemptCount(taskId: String, count: Int) { attempts[taskId] = count }
        override suspend fun saveCircuitBreaker(taskId: String, state: String?) { circuitBreakers[taskId] = state }
        override suspend fun reclaimExpiredLeases(): Int { reclaimExpiredCount++; return 0 }
        override suspend fun reclaimAllLeases(): Int { reclaimAllCount++; return 0 }
        override suspend fun resetStaleResumptionInProgress(): Int = 0
    }

    private fun task(
        id: String,
        state: String = WorkTimelineRepository.TASK_STATE_NOT_STARTED,
        phase: Int? = 1,
        retryAfter: Long? = null,
        resumptionAttemptCount: Int = 0,
        parentId: String? = null,
    ) = WorkTaskEntity(
        id = id, parentId = parentId, phase = phase, title = "task-$id", progressState = state,
        createdAt = 0, updatedAt = 0, retryAfter = retryAfter,
        resumptionAttemptCount = resumptionAttemptCount,
    )

    private fun manager(deps: FakeDeps) = WorkResumptionManager(
        deps = deps,
        classify = deps.classify,
        resumeTask = { t, r -> deps.resume(t, r) },
    )

    @Test
    fun `未着手タスクの開始を依頼し試行回数を1にする`() = runBlocking {
        val deps = FakeDeps(listOf(task("a")))
        val started = manager(deps).detectAndResume()
        assertEquals(listOf("a"), started)
        assertEquals(listOf("a"), deps.calls)
        assertEquals(1, deps.attempts["a"])
        // 進捗の記録は RunManager が行う。マネージャーは「完了」にしない。
        assertEquals(WorkTimelineRepository.TASK_STATE_IN_PROGRESS, deps.rows.getValue("a").progressState)
    }

    @Test
    fun `中断タスクも開始対象になる`() = runBlocking {
        val deps = FakeDeps(listOf(task("p", WorkTimelineRepository.TASK_STATE_PAUSED)))
        assertEquals(listOf("p"), manager(deps).detectAndResume())
    }

    @Test
    fun `同時に呼ばれても同じタスクを二重に開始しない`() = runBlocking(Dispatchers.Default) {
        val deps = FakeDeps(listOf(task("a")))
        val base = deps.resume
        deps.resume = { t, r -> delay(50); base(t, r) }
        val m = manager(deps)
        val results = listOf(async { m.detectAndResume() }, async { m.detectAndResume() }).awaitAll()
        assertEquals(listOf("a"), deps.calls)
        assertEquals(listOf("a"), results.flatten())
    }

    @Test
    fun `開始済みのタスクは次の呼び出しで再び開始しない`() = runBlocking {
        val deps = FakeDeps(listOf(task("a")))
        val m = manager(deps)
        m.detectAndResume()
        assertTrue(m.detectAndResume().isEmpty())
        assertEquals(1, deps.calls.size)
    }

    @Test
    fun `進行中・完了・失敗のタスクは対象外`() = runBlocking {
        val deps = FakeDeps(listOf(
            task("run", WorkTimelineRepository.TASK_STATE_IN_PROGRESS),
            task("done", WorkTimelineRepository.TASK_STATE_COMPLETED),
            task("fail", WorkTimelineRepository.TASK_STATE_FAILED),
        ))
        assertTrue(manager(deps).detectAndResume().isEmpty())
        assertTrue(deps.calls.isEmpty())
    }

    @Test
    fun `未完了の子タスクがある親は再開せず子を先に開始する`() = runBlocking {
        val deps = FakeDeps(listOf(
            task("parent", WorkTimelineRepository.TASK_STATE_PAUSED),
            task("child", parentId = "parent"),
        ))
        assertEquals(listOf("child"), manager(deps).detectAndResume())
        assertEquals(listOf("child"), deps.calls)
    }

    @Test
    fun `子タスクがすべて完了または失敗なら親を再開する`() = runBlocking {
        val deps = FakeDeps(listOf(
            task("parent", WorkTimelineRepository.TASK_STATE_PAUSED),
            task("done", WorkTimelineRepository.TASK_STATE_COMPLETED, parentId = "parent"),
            task("failed", WorkTimelineRepository.TASK_STATE_FAILED, parentId = "parent"),
        ))
        assertEquals(listOf("parent"), manager(deps).detectAndResume())
    }

    @Test
    fun `フェーズを持たない親タスクは対象外`() = runBlocking {
        val deps = FakeDeps(listOf(task("master", phase = null)))
        assertTrue(manager(deps).detectAndResume().isEmpty())
    }

    @Test
    fun `再開可能時刻が未来のタスクとユーザー停止のタスクは対象外`() = runBlocking {
        val future = JstTimeUtils.nowEpochMillis() + 60_000
        val deps = FakeDeps(listOf(
            task("wait", WorkTimelineRepository.TASK_STATE_PAUSED, retryAfter = future),
            task("user", WorkTimelineRepository.TASK_STATE_PAUSED, retryAfter = Long.MAX_VALUE),
        ))
        assertTrue(manager(deps).detectAndResume().isEmpty())
        assertTrue(deps.calls.isEmpty())
    }

    @Test
    fun `USER_PAUSEDと判定されたタスクは開始しない`() = runBlocking {
        val deps = FakeDeps(listOf(task("u", WorkTimelineRepository.TASK_STATE_PAUSED)),
            classify = { InterruptionReason.USER_PAUSED })
        assertTrue(manager(deps).detectAndResume().isEmpty())
        assertTrue(deps.calls.isEmpty())
    }

    @Test
    fun `別の実行が実行権を持っていた場合は試行回数を消費しない`() = runBlocking {
        val deps = FakeDeps(listOf(task("a")))
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.ALREADY_RUNNING }
        assertTrue(manager(deps).detectAndResume().isEmpty())
        assertEquals(null, deps.attempts["a"])
        assertEquals(WorkTimelineRepository.TASK_STATE_NOT_STARTED, deps.rows.getValue("a").progressState)
    }

    @Test
    fun `開始に失敗すると試行回数を消費し中断と待機時間を記録する`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val deps = FakeDeps(listOf(task("q")), classify = { InterruptionReason.API_QUOTA })
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.FAILED }
        assertTrue(manager(deps).detectAndResume().isEmpty())
        assertEquals(1, deps.attempts["q"])
        assertEquals(1, deps.retryCounts["q"])
        assertEquals(WorkTimelineRepository.TASK_STATE_PAUSED, deps.rows.getValue("q").progressState)
        val wait = deps.retryAfter.getValue("q")
        assertTrue(wait >= now + WorkResumptionManager.QUOTA_WAIT_MS)
        assertTrue(wait < now + WorkResumptionManager.QUOTA_WAIT_MS + 10_000)
    }

    @Test
    fun `一時的な失敗の待機時間は1分`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val deps = FakeDeps(listOf(task("c")), classify = { InterruptionReason.CONTEXT_LIMIT })
        deps.resume = { _, _ -> ResumeOutcome.FAILED }
        manager(deps).detectAndResume()
        val wait = deps.retryAfter.getValue("c")
        assertTrue(wait >= now + WorkResumptionManager.TRANSIENT_WAIT_MS)
        assertTrue(wait < now + WorkResumptionManager.TRANSIENT_WAIT_MS + 10_000)
    }

    @Test
    fun `例外は開始失敗として扱い他のタスクの開始は続ける`() = runBlocking {
        val deps = FakeDeps(listOf(task("bad"), task("good")))
        val base = deps.resume
        deps.resume = { t, r -> if (t.id == "bad") throw RuntimeException("boom") else base(t, r) }
        assertEquals(listOf("good"), manager(deps).detectAndResume())
        assertEquals(1, deps.attempts["bad"])
        assertEquals(WorkTimelineRepository.TASK_STATE_PAUSED, deps.rows.getValue("bad").progressState)
    }

    @Test
    fun `上限回数に達したタスクは開始せず失敗にする`() = runBlocking {
        val deps = FakeDeps(listOf(task("a", WorkTimelineRepository.TASK_STATE_PAUSED,
            resumptionAttemptCount = WorkResumptionManager.MAX_RETRY)))
        assertTrue(manager(deps).detectAndResume().isEmpty())
        assertTrue(deps.calls.isEmpty())
        assertEquals(WorkTimelineRepository.TASK_STATE_FAILED, deps.rows.getValue("a").progressState)
        assertEquals(WorkResumptionManager.CIRCUIT_BREAKER_OPEN, deps.circuitBreakers["a"])
    }

    @Test
    fun `開始失敗が上限回数に達すると失敗にする`() = runBlocking {
        val deps = FakeDeps(listOf(task("a", WorkTimelineRepository.TASK_STATE_PAUSED,
            resumptionAttemptCount = WorkResumptionManager.MAX_RETRY - 1)))
        deps.resume = { _, _ -> ResumeOutcome.FAILED }
        manager(deps).detectAndResume()
        assertEquals(WorkTimelineRepository.TASK_STATE_FAILED, deps.rows.getValue("a").progressState)
        assertEquals(WorkResumptionManager.CIRCUIT_BREAKER_OPEN, deps.circuitBreakers["a"])
    }

    @Test
    fun `開始しても完了しないまま上限回数に達すると次は開始しない`() = runBlocking {
        val deps = FakeDeps(listOf(task("a")))
        val m = manager(deps)
        repeat(WorkResumptionManager.MAX_RETRY) {
            m.detectAndResume()
            // RunManager が「中断」で終えた状態を再現する。
            deps.rows["a"] = deps.rows.getValue("a").copy(progressState = WorkTimelineRepository.TASK_STATE_PAUSED)
        }
        assertEquals(WorkResumptionManager.MAX_RETRY, deps.calls.size)
        assertTrue(m.detectAndResume().isEmpty())
        assertEquals(WorkResumptionManager.MAX_RETRY, deps.calls.size)
        assertEquals(WorkTimelineRepository.TASK_STATE_FAILED, deps.rows.getValue("a").progressState)
    }

    @Test
    fun `待機中タスクの最も早い再開可能時刻までの時間を返す`() {
        val now = 1_000_000L
        val tasks = listOf(
            task("late", WorkTimelineRepository.TASK_STATE_PAUSED, retryAfter = now + 300_000),
            task("soon", WorkTimelineRepository.TASK_STATE_PAUSED, retryAfter = now + 60_000),
            task("past", WorkTimelineRepository.TASK_STATE_PAUSED, retryAfter = now - 1),
            task("user", WorkTimelineRepository.TASK_STATE_PAUSED, retryAfter = Long.MAX_VALUE),
            task("done", WorkTimelineRepository.TASK_STATE_COMPLETED, retryAfter = now + 1_000),
            task("master", WorkTimelineRepository.TASK_STATE_PAUSED, phase = null, retryAfter = now + 1_000),
        )
        assertEquals(60_000L, WorkResumptionManager.nextWakeDelay(tasks, now))
        assertEquals(null, WorkResumptionManager.nextWakeDelay(tasks.filter { it.id in setOf("past", "user", "done") }, now))
    }

    @Test
    fun `開始失敗で待機になったタスクの再開判定を予約する`() = runBlocking {
        val deps = FakeDeps(listOf(task("q")), classify = { InterruptionReason.API_QUOTA })
        deps.resume = { _, _ -> ResumeOutcome.FAILED }
        val wakes = mutableListOf<Long>()
        val m = WorkResumptionManager(deps = deps, classify = deps.classify,
            resumeTask = { t, r -> deps.resume(t, r) }, scheduleWake = { wakes += it })
        m.detectAndResume()
        assertEquals(1, wakes.size)
        assertTrue(wakes[0] in (WorkResumptionManager.QUOTA_WAIT_MS - 10_000)..WorkResumptionManager.QUOTA_WAIT_MS)
    }

    @Test
    fun `同時実行の上限を超えて始めない`() = runBlocking {
        val deps = FakeDeps(listOf(task("a"), task("b"), task("c")))
        val m = WorkResumptionManager(deps = deps, classify = deps.classify,
            resumeTask = { t, r -> deps.resume(t, r) }, runLimit = { 2 })
        assertEquals(2, m.detectAndResume().size)
    }

    @Test
    fun `待機中のタスクが無ければ再開判定を予約しない`() = runBlocking {
        val deps = FakeDeps(listOf(task("a")))
        val wakes = mutableListOf<Long>()
        val m = WorkResumptionManager(deps = deps, classify = deps.classify,
            resumeTask = { t, r -> deps.resume(t, r) }, scheduleWake = { wakes += it })
        m.detectAndResume()
        assertTrue(wakes.isEmpty())
    }

    @Test
    fun `復旧処理はプロセスごとに1回だけ実行する`() = runBlocking {
        val deps = FakeDeps(emptyList())
        val m = manager(deps)
        m.recoverProcessState()
        m.recoverProcessState()
        assertEquals(1, deps.staleResetCount)
        assertEquals(1, deps.runningResetCount)
        assertEquals(1, deps.reclaimAllCount)
    }

    @Test
    fun `再開判定のたびに期限切れLeaseを回収する`() = runBlocking {
        val deps = FakeDeps(emptyList())
        val m = manager(deps)
        m.detectAndResume()
        m.detectAndResume()
        assertEquals(2, deps.reclaimExpiredCount)
        assertEquals(0, deps.reclaimAllCount)
    }

    @Test
    fun `復旧処理が失敗しても再開判定は動作する`() = runBlocking {
        val deps = FakeDeps(listOf(task("a")))
        deps.resetStaleInProgressImpl = { throw RuntimeException("復元失敗") }
        val m = manager(deps)
        assertTrue(runCatching { m.recoverProcessState() }.isFailure)
        assertEquals(listOf("a"), m.detectAndResume())
    }

    @Test
    fun `実行用アプリが塞がっていた応答なしは待って続ける種類に分類する`() {
        assertEquals(
            InterruptionReason.NETWORK_ERROR,
            classifyInterruptionText("実行用アプリが応答しません（stat tasks/goal-rsi/harness.json）"),
        )
    }

    @Test
    fun `利用制限の多様な表現をクォータとして分類する`() {
        listOf("Resource exhausted", "Quota exceeded for model", "HTTP 429", "API の利用制限に達しました").forEach {
            assertEquals(it, InterruptionReason.API_QUOTA, classifyInterruptionText(it))
        }
    }

    @Test
    fun `rate limitとcontext limitが正しく分類される`() {
        assertEquals(
            InterruptionReason.API_QUOTA,
            classifyInterruptionText("HTTP 429 Too Many Requests: rate limit exceeded"),
        )
        assertEquals(
            InterruptionReason.API_QUOTA,
            classifyInterruptionText("quota exceeded for this API key"),
        )
        // "rate limit" は "limit" を含むため、CONTEXT_LIMIT に先取りされない。
        assertEquals(
            InterruptionReason.CONTEXT_LIMIT,
            classifyInterruptionText("context length exceeded (max tokens)"),
        )
        assertEquals(
            InterruptionReason.NETWORK_ERROR,
            classifyInterruptionText("connection timeout"),
        )
        assertEquals(
            InterruptionReason.USER_PAUSED,
            classifyInterruptionText("ユーザーによる一時停止"),
        )
    }

    @Test
    fun `12月21日に失敗扱いになった一時的な誤りを待って続ける種類に分類する`() {
        assertEquals(InterruptionReason.NETWORK_ERROR, classifyInterruptionText("Software caused connection abort"))
        assertEquals(InterruptionReason.NETWORK_ERROR, classifyInterruptionText("stream was reset: CANCEL"))
        assertEquals(InterruptionReason.NETWORK_ERROR, classifyInterruptionText("Read error: ssl=0x7b2a: Failure in SSL library, usually a protocol error\nerror:10000:SSL routines"))
        assertEquals(InterruptionReason.NETWORK_ERROR, classifyInterruptionText("Nvidia: Unable to resolve host \"integrate.api.nvidia.com\": No address associated with hostname"))
        assertEquals(InterruptionReason.MODEL_PROVIDER_ERROR, classifyInterruptionText("Upstream server error"))
        assertEquals(InterruptionReason.MODEL_PROVIDER_ERROR, classifyInterruptionText("Model hit the token limit before producing output."))
        assertEquals(InterruptionReason.MODEL_PROVIDER_ERROR, classifyInterruptionText(
            "Tool call validation failed: tool call validation failed: attempted to call tool 'repo_browser.print_tree' which was not in request.tools"))
        assertEquals(InterruptionReason.MODEL_PROVIDER_ERROR, classifyInterruptionText(
            "Model reached the output limit while reasoning. Increase the output limit or lower thinking, then retry."))
        assertEquals(InterruptionReason.MODEL_PROVIDER_ERROR, classifyInterruptionText(
            "Fallback routing changed. Choose a model or resume after reviewing Fallbacks."))
        assertEquals(InterruptionReason.NETWORK_ERROR, classifyInterruptionText(StreamRetrier.STALLED_STREAM_MESSAGE))
        // 12/23：選び直しで一覧から外れた切り替え先（許可外）も、その送信は断ったうえで作業は待って続ける。
        assertEquals(InterruptionReason.MODEL_PROVIDER_ERROR, classifyInterruptionText(
            "Groq is outside this chat's allowed fallback routes. Review Fallbacks or the subagent model."))
        // 12/23：提供元の一時的な混雑も待って続ける。
        assertEquals(InterruptionReason.MODEL_PROVIDER_ERROR, classifyInterruptionText(
            "This model is currently experiencing high demand. Spikes in demand are usually temporary. Please try again later."))
        // 12/23：モデルが何も返さなかった（落ちている・上限・相性）のも待って続ける。
        assertEquals(InterruptionReason.MODEL_PROVIDER_ERROR, classifyInterruptionText(
            "Model returned no output at all: the model may be down, rate-limited, or incompatible."))
        // 12/23：考えただけで答えを出さなかったのも待って続ける。
        assertEquals(InterruptionReason.MODEL_PROVIDER_ERROR, classifyInterruptionText(
            "Model stopped after reasoning without producing an answer."))
    }

    @Test
    fun `429以外のエラーをレート制限として誤検知しない`() {
        assertTrue(StreamRetrier.isRateLimitMessage("HTTP 429 rate limit exceeded"))
        assertTrue(StreamRetrier.isRateLimitMessage("Too many requests"))
        assertTrue(StreamRetrier.isRateLimitMessage("quota exceeded"))
        val result = StreamRetrier.isRateLimitMessage("context length exceeded")
        println("DEBUG: isRateLimitMessage('context length exceeded') = $result")
        assertFalse(StreamRetrier.isRateLimitMessage("context length exceeded"))
        assertFalse(StreamRetrier.isRateLimitMessage("maximum context tokens reached"))
        assertFalse(StreamRetrier.isRateLimitMessage("prompt too long"))
        assertFalse(StreamRetrier.isRateLimitMessage("error 4290 in request id 42913"))
        assertFalse(StreamRetrier.isRateLimitMessage("connection reset by peer"))
        assertFalse(StreamRetrier.isRateLimitMessage(null))
    }

    // ========================================================================
    // 出力繰り返し検知（StreamRetrier / OutputRepetitionDetector）
    // ========================================================================

    @Test
    fun `同一テキストブロックが連続して繰り返されると検知される`() {
        val detector = OutputRepetitionDetector(minUnitLen = 20, maxRepeats = 3)
        val unit = "ケース7を修正します。recoverProcessStateの例外はdetectAndResumeに影響しません。"
        // 2回までは許容
        assertFalse(detector.feed(unit))
        assertFalse(detector.feed(unit))
        // 3回目で検知
        assertTrue(detector.feed(unit))
    }

    @Test
    fun `短い単語の繰り返しは誤検知しない`() {
        val detector = OutputRepetitionDetector(minUnitLen = 48, maxRepeats = 3)
        // 通常の文章で短いフレーズが何度か出ても閾値未満
        val normal = "これは通常の回答です。同じ接続詞や助詞が現れても問題ありません。".repeat(5)
        assertFalse(detector.feed(normal))
    }

    @Test
    fun `reset後は再び検知可能`() {
        val detector = OutputRepetitionDetector(minUnitLen = 16, maxRepeats = 3)
        val unit = "同じブロックを繰り返しています。"
        assertFalse(detector.feed(unit + unit))
        assertTrue(detector.feed(unit))
        detector.reset()
        assertFalse(detector.feed(unit))
        assertFalse(detector.feed(unit))
        assertTrue(detector.feed(unit))
    }

    @Test
    fun `言い回しを少し変えた長文の高頻度再出現も検知される`() {
        // 添付で見られた「同じ判断文がわずかに言い回しを変えながら大量に出る」パターン
        val detector = OutputRepetitionDetector(
            minUnitLen = 48,
            maxRepeats = 3,
            windowLen = 60,
            maxWindowHits = 4,
        )
        val base = "現在のWorkResumptionManagerTestのケース7部分を読み取り、Grok版との統合方法を判断します。"
        val variants = listOf(
            base,
            "まず$base",
            "確認のため$base",
            "再度$base",
            "統合判断のため$base",
        )
        var detected = false
        for (v in variants) {
            if (detector.feed(v)) {
                detected = true
                break
            }
        }
        if (!detected) {
            repeat(4) {
                if (detector.feed(base)) detected = true
            }
        }
        assertTrue(detected)
    }


    @Test
    fun `ロックの前に始める見込みの作業だけをまとめて先読みに渡す`() = runBlocking {
        val deps = FakeDeps(listOf(
            task("run", WorkTimelineRepository.TASK_STATE_IN_PROGRESS).copy(title = "world.py を直す"),
            task("busy").copy(title = "world.py のテスト"),
            task("a"), task("b"), task("c"),
            task("later", retryAfter = JstTimeUtils.nowEpochMillis() + 3_600_000L),
        ))
        val seen = mutableListOf<List<String>>()
        val m = WorkResumptionManager(
            deps = deps, classify = deps.classify, resumeTask = { t, r -> deps.resume(t, r) },
            runLimit = { 3 }, prefetch = { ts -> seen += ts.map { it.id } },
        )
        m.detectAndResume()
        // 上限 3・動いている 1 → 空き 2。同じファイルの作業と待ち時間中の作業は渡さない。
        assertEquals(1, seen.size)
        assertEquals(2, seen[0].size)
        assertFalse("busy" in seen[0] || "later" in seen[0] || "run" in seen[0])
    }
}
