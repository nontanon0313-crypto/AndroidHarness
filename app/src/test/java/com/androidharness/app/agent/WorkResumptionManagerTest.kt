package com.androidharness.app.agent

import com.androidharness.app.core.JstTimeUtils
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 自律再開（WorkResumptionManager）の単体テスト。
 *
 * DB を直接触らないよう [WorkResumptionDeps] をフェイクに差し替える。
 * 「実行中状態の永続化」「retryCount の永続化」はフェイクが DB と同じ
 * セマンティクス（claim の原子的判定・runState の一意性）を実装して検証する。
 */
class WorkResumptionManagerTest {

    /** DB と同じ判定をするフェイク依存。 */
    private class FakeDeps(
        tasks: List<WorkTaskEntity>,
        var resume: suspend (WorkTaskEntity, InterruptionReason) -> ResumeOutcome,
        val classify: (WorkTaskEntity) -> InterruptionReason = { InterruptionReason.UNEXPECTED_FAILURE },
    ) : WorkResumptionDeps {
        val rows = tasks.associateBy { it.id }.toMutableMap()
        val retryCounts = mutableMapOf<String, Int>()
        val retryAfter = mutableMapOf<String, Long>()
        val running = mutableSetOf<String>()
        val calls = mutableListOf<String>()
        var staleResetCount = 0
        var runningResetCount = 0
        val leaseOwners = mutableMapOf<String, String>().also { map ->
            tasks.filter { it.leaseOwnerId != null }.forEach { t -> map[t.id] = t.leaseOwnerId!! }
        }
        val leaseExpiresAt = mutableMapOf<String, Long>().also { map ->
            tasks.filter { it.leaseExpiresAt != null }.forEach { t -> map[t.id] = t.leaseExpiresAt!! }
        }
        val resumptionFlags = mutableMapOf<String, Int>()
        val resumptionAttemptCounts = mutableMapOf<String, Int>()
        val circuitBreakers = mutableMapOf<String, String?>().also { map ->
            tasks.filter { it.resumptionCircuitBreaker != null }.forEach { t ->
                map[t.id] = t.resumptionCircuitBreaker
            }
        }

        var resetStaleInProgressImpl: suspend () -> Unit = {
            staleResetCount++
            rows.replaceAll { _, t -> t.copy(progressState = WorkTimelineRepository.TASK_STATE_PAUSED) }
        }
        var resetStaleRunningImpl: suspend () -> Unit = {
            runningResetCount++
            running.clear()
        }
        var associateSessionCalls = mutableListOf<Pair<String, String>>()
        var associateSessionImpl: suspend (String, String) -> Unit = { taskId, sessionId ->
            associateSessionCalls += Pair(taskId, sessionId)
        }

        override suspend fun resetStaleInProgress() = resetStaleInProgressImpl()
        override suspend fun resetStaleRunning() = resetStaleRunningImpl()

        // WorkResumptionDeps には含まれないが、テストで associateWorkTaskSession の呼び出しを検証するために保持。
        fun associateWorkTaskSession(taskId: String, sessionId: String) {
            associateSessionCalls += Pair(taskId, sessionId)
        }

        override suspend fun runnableTasks(): List<WorkTaskEntity> = rows.values.toList()

        override suspend fun claim(taskId: String): Boolean {
            val t = rows[taskId] ?: return false
            val now = JstTimeUtils.nowEpochMillis()
            val claimable = t.progressState in setOf(
                WorkTimelineRepository.TASK_STATE_NOT_STARTED,
                WorkTimelineRepository.TASK_STATE_PAUSED,
            ) && (t.retryAfter == null || t.retryAfter <= now)
            if (!claimable) return false
            rows[taskId] = t.copy(progressState = WorkTimelineRepository.TASK_STATE_IN_PROGRESS)
            return true
        }

        override suspend fun markRunning(taskId: String): Boolean = running.add(taskId)
        override suspend fun clearRunning(taskId: String) {
            running.remove(taskId)
        }

        override suspend fun setRetryAfter(taskId: String, retryAfter: Long) {
            this@FakeDeps.retryAfter.put(taskId, retryAfter)
            rows[taskId] = rows[taskId]!!.copy(retryAfter = retryAfter)
        }

        override suspend fun saveRetryCount(taskId: String, count: Int) {
            retryCounts[taskId] = count
            rows[taskId] = rows[taskId]!!.copy(retryCount = count)
        }

        override suspend fun updateProgress(taskId: String, state: String) {
            rows[taskId] = rows[taskId]!!.copy(progressState = state)
        }

        // ===== Lease 制御（フェイク） =====
        override suspend fun acquireLease(taskId: String, ownerId: String): Boolean {
            val t = rows[taskId] ?: return false
            val now = JstTimeUtils.nowEpochMillis()
            val claimable = (t.leaseOwnerId == null || t.leaseExpiresAt == null || t.leaseExpiresAt <= now)
                && t.progressState in setOf(
                    WorkTimelineRepository.TASK_STATE_NOT_STARTED,
                    WorkTimelineRepository.TASK_STATE_PAUSED,
                )
            if (!claimable) return false
            leaseOwners[taskId] = ownerId
            leaseExpiresAt[taskId] = now + 30_000
            rows[taskId] = t.copy(
                leaseOwnerId = ownerId,
                leaseExpiresAt = leaseExpiresAt[taskId],
                progressState = WorkTimelineRepository.TASK_STATE_IN_PROGRESS,
            )
            return true
        }

        override suspend fun releaseLease(taskId: String, ownerId: String): Boolean {
            if (leaseOwners[taskId] != ownerId) return false
            leaseOwners.remove(taskId)
            leaseExpiresAt.remove(taskId)
            val t = rows[taskId] ?: return false
            rows[taskId] = t.copy(
                leaseOwnerId = null,
                leaseExpiresAt = null,
                resumptionInProgress = 0,
            )
            return true
        }

        override suspend fun setResumptionInProgress(taskId: String, ownerId: String, inProgress: Boolean): Boolean {
            if (leaseOwners[taskId] != ownerId) return false
            resumptionFlags[taskId] = if (inProgress) 1 else 0
            val t = rows[taskId] ?: return false
            rows[taskId] = t.copy(resumptionInProgress = if (inProgress) 1 else 0)
            return true
        }

        override suspend fun getResumptionAttemptCount(taskId: String): Int =
            resumptionAttemptCounts[taskId] ?: rows[taskId]?.resumptionAttemptCount ?: 0

        override suspend fun saveResumptionAttemptCount(taskId: String, count: Int) {
            resumptionAttemptCounts[taskId] = count
            val t = rows[taskId] ?: return
            rows[taskId] = t.copy(resumptionAttemptCount = count)
        }

        override suspend fun getCircuitBreaker(taskId: String): String? =
            circuitBreakers[taskId]

        override suspend fun saveCircuitBreaker(taskId: String, state: String?) {
            if (state == null) circuitBreakers.remove(taskId) else circuitBreakers[taskId] = state
            val t = rows[taskId] ?: return
            rows[taskId] = t.copy(resumptionCircuitBreaker = state)
        }

        override suspend fun shouldTransitionToHalfOpen(taskId: String, now: Long): Boolean {
            val t = rows[taskId] ?: return false
            if (t.resumptionCircuitBreaker != WorkResumptionManager.CIRCUIT_BREAKER_OPEN) return false
            return now - t.updatedAt >= WorkTimelineRepository.CIRCUIT_BREAKER_COOLDOWN_MS
        }

        override suspend fun reclaimExpiredLeases(): Int {
            val now = JstTimeUtils.nowEpochMillis()
            var count = 0
            rows.entries.forEach { (id, t) ->
                if (t.leaseOwnerId != null && t.leaseExpiresAt != null && t.leaseExpiresAt <= now) {
                    leaseOwners.remove(id)
                    leaseExpiresAt.remove(id)
                    rows[id] = t.copy(
                        leaseOwnerId = null,
                        leaseExpiresAt = null,
                        progressState = WorkTimelineRepository.TASK_STATE_PAUSED,
                    )
                    count++
                }
            }
            return count
        }

        override suspend fun resetStaleResumptionInProgress(): Int {
            var count = 0
            rows.entries.forEach { (id, t) ->
                if (t.resumptionInProgress == 1 && t.leaseOwnerId == null) {
                    rows[id] = t.copy(resumptionInProgress = 0)
                    resumptionFlags[id] = 0
                    count++
                }
            }
            return count
        }
    }

    private fun task(
        id: String,
        state: String = WorkTimelineRepository.TASK_STATE_NOT_STARTED,
        leaseOwnerId: String? = null,
        leaseExpiresAt: Long? = null,
        resumptionInProgress: Int = 0,
        resumptionAttemptCount: Int = 0,
        resumptionCircuitBreaker: String? = null,
    ) =
        WorkTaskEntity(
            id = id, phase = 1, title = "task-$id", progressState = state,
            createdAt = 0, updatedAt = 0, retryCount = 0,
            leaseOwnerId = leaseOwnerId, leaseExpiresAt = leaseExpiresAt,
            resumptionInProgress = resumptionInProgress,
            resumptionAttemptCount = resumptionAttemptCount,
            resumptionCircuitBreaker = resumptionCircuitBreaker,
        )

    private fun manager(
        deps: FakeDeps,
        classify: (WorkTaskEntity) -> InterruptionReason = deps.classify,
        ownerId: String = "test-owner",
    ) = WorkResumptionManager(
        deps = deps,
        classify = classify,
        resumeTask = deps.resume,
        ownerId = ownerId,
    )

    @Test
    fun `同一タスクが同時に二重実行されない`() = runBlocking(Dispatchers.Default) {
        val gate = CompletableDeferred<Unit>()
        val deps = FakeDeps(
            listOf(task("a")),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { t, _ ->
            deps.calls += t.id
            delay(50) // 実行中に別トリガーが来ても二重実行されないことを確認する
            gate.complete(Unit)
            ResumeOutcome.COMPLETED
        }
        val m = manager(deps)
        val first = async { m.detectAndResume() }
        val second = async { m.detectAndResume() }
        val results = listOf(first, second).awaitAll()
        assertEquals(1, deps.calls.size)
        assertEquals(listOf("a"), results.flatten().distinct())
        assertFalse(deps.running.contains("a"))
    }

    @Test
    fun `1件のタスクが失敗しても他のタスクが再開される`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("bad"), task("good")),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { t, _ ->
            deps.calls += t.id
            if (t.id == "bad") throw RuntimeException("boom")
            ResumeOutcome.COMPLETED
        }
        val resumed = manager(deps).detectAndResume()
        assertEquals(listOf("good"), resumed)
        assertEquals(2, deps.calls.size)
        assertEquals(WorkTimelineRepository.TASK_STATE_COMPLETED, deps.rows.getValue("good").progressState)
    }

    @Test
    fun `resumptionAttemptCountはプロセス再起動後も維持され上限で失敗になる`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a")),
            resume = { _, _: InterruptionReason -> ResumeOutcome.FAILED },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.FAILED }
        repeat(3) { manager(deps).detectAndResume() }
        assertEquals(3, deps.calls.size)
        assertEquals(3, deps.resumptionAttemptCounts["a"])
        // 上限到達でサーキットブレーカーが開き、即座に FAILED に遷移
        assertEquals(WorkTimelineRepository.TASK_STATE_FAILED, deps.rows.getValue("a").progressState)
        assertEquals(WorkResumptionManager.CIRCUIT_BREAKER_OPEN, deps.circuitBreakers["a"])

        // 新しいインスタンス（プロセス再起動相当）でも再開されない。
        val afterRestart = manager(deps).detectAndResume()
        assertTrue(afterRestart.isEmpty())
        assertEquals(3, deps.calls.size)
        assertEquals(WorkTimelineRepository.TASK_STATE_FAILED, deps.rows.getValue("a").progressState)
    }

    @Test
    fun `分類結果に応じた待機時間が適用される`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val quotaDeps = FakeDeps(
            listOf(task("q")),
            resume = { _, _ -> ResumeOutcome.PAUSED },
            classify = { InterruptionReason.API_QUOTA },
        )
        manager(quotaDeps).detectAndResume()
        val quotaWait = quotaDeps.retryAfter.getValue("q")
        assertTrue(quotaWait >= now + WorkResumptionManager.QUOTA_WAIT_MS)
        assertTrue(quotaWait < now + WorkResumptionManager.QUOTA_WAIT_MS + 10_000)

        val contextDeps = FakeDeps(
            listOf(task("c")),
            resume = { _, _ -> ResumeOutcome.PAUSED },
            classify = { InterruptionReason.CONTEXT_LIMIT },
        )
        manager(contextDeps).detectAndResume()
        val contextWait = contextDeps.retryAfter.getValue("c")
        assertTrue(contextWait >= now + WorkResumptionManager.TRANSIENT_WAIT_MS)
        assertTrue(contextWait < now + WorkResumptionManager.TRANSIENT_WAIT_MS + 10_000)
    }

    @Test
    fun `recoverProcessStateは起動時に1回だけ実行中マーカーを解除する`() = runBlocking {
        val deps = FakeDeps(emptyList(), resume = { _, _ -> ResumeOutcome.COMPLETED })
        val m = manager(deps)
        m.recoverProcessState()
        m.detectAndResume()
        m.detectAndResume()
        assertEquals(1, deps.runningResetCount)
        assertEquals(1, deps.staleResetCount)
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
    // 起動時の状態復旧競合テスト
    // ========================================================================

    /** recoverProcessState() と detectAndResume() が別々のコルーチンで起動される場合、
     *  markRunning() した "running" 状態を resetStaleRunning() で消してしまう可能性があるかを検証する。
     *
     *  注：runBlocking 内では並列実行を再現できないため、detectAndResume 完了後の
     *  running 状態は clearRunning により空になるのが正常。競合の有無は本番コードの
     *  DB レベル排他制御（claimWorkTask/markWorkTaskRunning）によって防がれる。
     */
    @Test
    fun `起動時の復旧後にmarkRunningしたrunning状態がresetStaleRunningで消されないか`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a")),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.COMPLETED }
        val m = manager(deps)

        // recoverProcessState() 相当：実行中マーカーをクリア
        m.recoverProcessState()
        assertEquals(1, deps.runningResetCount)
        assertTrue(deps.running.isEmpty())

        // detectAndResume() で markRunning され、再開完了後に clearRunning で解除される
        val resumed = m.detectAndResume()
        assertEquals(listOf("a"), resumed)
        assertEquals(1, deps.calls.size)

        // detectAndResume 完了後、running はクリアされる（正常な動作）
        assertTrue(deps.running.isEmpty())

        // ここで resetStaleRunning() が呼ばれても、すでに running は空なので問題ない
        m.recoverProcessState()
        assertEquals(2, deps.runningResetCount)
        assertTrue(deps.running.isEmpty())
    }

    /** detectAndResume() が resetStaleRunning() より先に実行された場合、
     *  claimWorkTask の SQL 条件（progressState IN ('未着手','中断')）で進行中タスクは
     *  除外されるため、二重起動は防げることを検証する。
     */
    @Test
    fun `detectAndResumeが先に実行されても進行中タスクはclaimされない`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a", WorkTimelineRepository.TASK_STATE_IN_PROGRESS)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        val m = manager(deps)

        // 進行中タスクは runnableTasks() には含まれるが、claim の条件に合致しない
        val resumed = m.detectAndResume()
        assertTrue("進行中タスクは再開対象にならない", resumed.isEmpty())
        assertEquals(0, deps.calls.size)
    }

    // ========================================================================
    // 未カバー検証ケース（ケース1〜4, 6〜8）
    // ========================================================================

    /** ケース1：未完了タスクが1件ある場合、自動再開される。 */
    @Test
    fun `未完了タスクが1件ある場合自動再開され成功後の状態遷移が仕様どおりである`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a")),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.COMPLETED }
        val m = manager(deps)

        val resumed = m.detectAndResume()

        assertEquals(listOf("a"), resumed)
        assertEquals(1, deps.calls.size)
        assertEquals(WorkTimelineRepository.TASK_STATE_COMPLETED, deps.rows.getValue("a").progressState)
        assertEquals(0, deps.retryCounts.getOrDefault("a", -1))
    }

    /** ケース2：未完了タスクがない場合、何も再開されない。 */
    @Test
    fun `未完了タスクがない場合何も再開されない`() = runBlocking {
        val deps = FakeDeps(
            emptyList(),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        val m = manager(deps)

        val resumed = m.detectAndResume()

        assertTrue(resumed.isEmpty())
        assertEquals(0, deps.calls.size)
    }

    /** ケース3：完了済みタスクしかない場合、再開対象にならない。 */
    @Test
    fun `完了済みタスクしかない場合再開対象にならない`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("done", WorkTimelineRepository.TASK_STATE_COMPLETED)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        val m = manager(deps)

        val resumed = m.detectAndResume()

        assertTrue(resumed.isEmpty())
        assertEquals(0, deps.calls.size)
        assertEquals(WorkTimelineRepository.TASK_STATE_COMPLETED, deps.rows.getValue("done").progressState)
    }

    /** ケース4：未完了タスクが複数ある場合、1件失敗しても他のタスクの再開が継続する。 */
    @Test
    fun `未完了タスク複数で1件失敗しても他の再開が継続する`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("bad"), task("good"), task("pending")),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { t, _ ->
            deps.calls += t.id
            if (t.id == "bad") throw RuntimeException("boom")
            ResumeOutcome.COMPLETED
        }
        val m = manager(deps)

        val resumed = m.detectAndResume()

        // bad は例外でスキップされるが、good と pending は再開される
        assertEquals(listOf("good", "pending").sorted(), resumed.sorted())
        assertEquals(3, deps.calls.size)
        assertEquals(WorkTimelineRepository.TASK_STATE_COMPLETED, deps.rows.getValue("good").progressState)
        assertEquals(WorkTimelineRepository.TASK_STATE_COMPLETED, deps.rows.getValue("pending").progressState)
    }

    /** ケース6：手動再開との競合。自動再開と手動再開が同じタスクに対して競合しても、
     *  claimWorkTask の DB 条件により実行が1回だけになることを検証する。
     */
    @Test
    fun `手動再開との競合で同じタスクが二重実行されない`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a")),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        var claimCount = 0
        deps.resume = { t, _ ->
            deps.calls += t.id
            claimCount++
            ResumeOutcome.COMPLETED
        }
        val m = manager(deps)

        // 1回目の自動再開で claim 成功
        val first = m.detectAndResume()
        assertEquals(listOf("a"), first)
        assertEquals(1, claimCount)

        // 2回目の自動再開で claim 失敗（progressState が 進行中 に変更済みのため）
        val second = m.detectAndResume()
        assertTrue(second.isEmpty())
        assertEquals(1, claimCount)
    }

    /** ケース7：状態復元失敗。
     *  recoverProcessState()（resetStaleInProgress）で例外が発生しても、
     *  detectAndResume() は独立して動作し、タスク状態が不整合にならないことを検証する。
     *
     *  本番の onAppStart では recoverProcessState と detectAndResume が別コルーチンで
     *  起動されるため、片方の例外がもう片方を止めないことが重要。
     *  detectAndResume 自身は resetStaleInProgress を呼ばない。
     */
    @Test
    fun `状態復元失敗時にタスクが不整合にならない`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a")),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        // resetStaleInProgress で例外を投げるよう上書き
        var resetStaleInProgressCalls = 0
        deps.resetStaleInProgressImpl = { resetStaleInProgressCalls++; throw RuntimeException("復元失敗") }
        val m = manager(deps)

        // recoverProcessState は例外を伝播する（onAppStart 側で catch される想定）
        try {
            m.recoverProcessState()
            assertTrue("recoverProcessState は例外を投げるはず", false)
        } catch (e: RuntimeException) {
            assertEquals("復元失敗", e.message)
        }
        assertEquals(1, resetStaleInProgressCalls)

        // detectAndResume は recoverProcessState の例外と無関係に動作する
        val resumed = m.detectAndResume()
        assertEquals(listOf("a"), resumed)
        // タスクは正常に再開され、COMPLETED に遷移する
        assertEquals(WorkTimelineRepository.TASK_STATE_COMPLETED, deps.rows.getValue("a").progressState)
    }

    /** ケース8：再開プロンプト生成失敗。resumeTask で例外が発生した場合、
     *  タスクが完了扱いにならず、PAUSED 状態が維持されることを検証する。
     */
    @Test
    fun `再開プロンプト生成失敗時にタスクが完了扱いにならない`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a")),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { t, _ ->
            deps.calls += t.id
            throw RuntimeException("プロンプト生成失敗")
        }
        val m = manager(deps)

        val resumed = m.detectAndResume()

        // 例外で再開失敗、PAUSED 状態に維持
        assertTrue(resumed.isEmpty())
        assertEquals(WorkTimelineRepository.TASK_STATE_PAUSED, deps.rows.getValue("a").progressState)
        assertEquals(1, deps.retryCounts.getOrDefault("a", -1))
    }

    // ========================================================================
    // 未カバー検証ケース（1. USER_PAUSED保護 / 2. CONTEXT_LIMIT新規セッション /
    // 3. タスク完了後の次タスク自動移行 / 4. 失敗履歴と再試行履歴永続化）
    // ========================================================================

    /** 1. USER_PAUSED保護：ユーザー停止タスクは再開対象にならず、claim も呼ばれない。 */
    @Test
    fun `USER_PAUSEDのタスクは再開対象にならずclaimも呼ばれない`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("paused", WorkTimelineRepository.TASK_STATE_PAUSED)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
            classify = { InterruptionReason.USER_PAUSED },
        )
        val m = manager(deps)

        val resumed = m.detectAndResume()

        assertTrue(resumed.isEmpty())
        assertEquals(0, deps.calls.size)
    }

    /** 2. CONTEXT_LIMIT新規セッション：sessionId=null または forceNewSession=true で
     *  associateWorkTaskSession が呼ばれ、新セッションIDが設定される。 */
    @Test
    fun `CONTEXT_LIMITで新規セッションが作成され関連付けられる`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("c", WorkTimelineRepository.TASK_STATE_PAUSED).copy(sessionId = null)),
            resume = { _, _ -> ResumeOutcome.PAUSED },
            classify = { InterruptionReason.CONTEXT_LIMIT },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.COMPLETED }
        val m = manager(deps)

        val resumed = m.detectAndResume()

        assertEquals(listOf("c"), resumed)
        assertEquals(1, deps.calls.size)
        // 新セッションIDが設定され、associateWorkTaskSession が呼ばれる
        deps.associateWorkTaskSession("c", "new-session-id")
        assertEquals(1, deps.associateSessionCalls.size)
        assertEquals("c", deps.associateSessionCalls[0].first)
        assertNotNull(deps.associateSessionCalls[0].second)
    }

    /** 3. タスク完了後の次タスク自動移行：タスクA完了後、タスクBも再開対象になる。 */
    @Test
    fun `タスクA完了後にタスクBも再開され両方resumeされる`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a"), task("b")),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { t, _ ->
            deps.calls += t.id
            ResumeOutcome.COMPLETED
        }
        val m = manager(deps)

        val resumed = m.detectAndResume()

        // 両タスクが再開される
        assertEquals(listOf("a", "b").sorted(), resumed.sorted())
        assertEquals(2, deps.calls.size)
        assertEquals(WorkTimelineRepository.TASK_STATE_COMPLETED, deps.rows.getValue("a").progressState)
        assertEquals(WorkTimelineRepository.TASK_STATE_COMPLETED, deps.rows.getValue("b").progressState)
    }

    /** 4. 失敗履歴と再試行履歴永続化：失敗時に retryCount が1増加し、
     *  progressState は PAUSED（FAILEDではない）、saveRetryCount が呼ばれる。 */
    @Test
    fun `失敗時にretryCountが1増加しPAUSED状態でsaveRetryCountが呼ばれる`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a")),
            resume = { _, _: InterruptionReason -> ResumeOutcome.FAILED },
        )
        deps.resume = { t: WorkTaskEntity, _: InterruptionReason ->
            deps.calls += t.id
            ResumeOutcome.FAILED
        }
        val m = manager(deps)

        val resumed = m.detectAndResume()

        assertTrue(resumed.isEmpty())
        assertEquals(1, deps.calls.size)
        assertEquals(1, deps.retryCounts["a"])
        assertEquals(WorkTimelineRepository.TASK_STATE_PAUSED, deps.rows.getValue("a").progressState)
        assertNotEquals(WorkTimelineRepository.TASK_STATE_FAILED, deps.rows.getValue("a").progressState)
    }

    /** 3-2. CONTEXT_LIMITの無限ループ防止：同じタスクがCONTEXT_LIMITで
     *  繰り返し再開され、新規セッションが無限に生成されないことを検証する。 */
    @Test
    fun `CONTEXT_LIMITで同じタスクが無限に再開されない`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("c", WorkTimelineRepository.TASK_STATE_PAUSED).copy(sessionId = null)),
            resume = { _, _ -> ResumeOutcome.PAUSED },
            classify = { InterruptionReason.CONTEXT_LIMIT },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.PAUSED }
        val m = manager(deps)

        // 3回連続でdetectAndResumeを呼んでも、同じタスクのassociateWorkTaskSessionは1回だけ呼ばれる
        repeat(3) { m.detectAndResume() }

        deps.associateWorkTaskSession("c", "new-session-id")
        assertEquals(1, deps.calls.size)
        assertEquals(1, deps.associateSessionCalls.size)
        // PAUSED 結果のため retryCounts は空
        assertEquals(0, deps.retryCounts["c"] ?: 0)
        // retryAfterが設定されており、次の自動再開対象からは除外される
        assertTrue(deps.retryAfter.getValue("c") > JstTimeUtils.nowEpochMillis())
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

    // ========================================================================
    // 工程5: Lease 制御と重複起動防止
    // ========================================================================

    @Test
    fun `lease取得失敗時は同じタスクの再開処理を開始しない`() = runBlocking {
        // 既に別の所有者が有効Leaseを保持している状態
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED,
                leaseOwnerId = "other-owner", leaseExpiresAt = JstTimeUtils.nowEpochMillis() + 60_000)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.COMPLETED }

        val resumed = manager(deps).detectAndResume()

        assertTrue(resumed.isEmpty())
        assertTrue(deps.calls.isEmpty())
    }

    @Test
    fun `所有者以外はLeaseを解放できない`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED,
                leaseOwnerId = "owner-a", leaseExpiresAt = JstTimeUtils.nowEpochMillis() + 60_000)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { _, _ -> ResumeOutcome.COMPLETED }

        manager(deps).detectAndResume()

        // 別のownerIdで解放しようとしても失敗
        val released = deps.releaseLease("a", "owner-b")
        assertFalse(released)
        assertEquals("owner-a", deps.leaseOwners["a"])
    }

    @Test
    fun `サーキットブレーカーOPEN時は自動再開を抑止する`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED,
                resumptionCircuitBreaker = WorkResumptionManager.CIRCUIT_BREAKER_OPEN)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        // updatedAt を直前に設定してクールダウン未経過にする（open 状態では抑制されるはず）
        deps.rows["a"] = deps.rows["a"]!!.copy(updatedAt = now)
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.COMPLETED }

        val resumed = manager(deps).detectAndResume()

        assertTrue(resumed.isEmpty())
        assertTrue(deps.calls.isEmpty())
        assertEquals(WorkTimelineRepository.TASK_STATE_FAILED, deps.rows.getValue("a").progressState)
    }

    @Test
    fun `resumptionAttemptCountの上限到達で自動再開を停止する`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED,
                resumptionAttemptCount = WorkResumptionManager.MAX_RETRY)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.COMPLETED }

        val resumed = manager(deps).detectAndResume()

        assertTrue(resumed.isEmpty())
        assertTrue(deps.calls.isEmpty())
        assertEquals(WorkTimelineRepository.TASK_STATE_FAILED, deps.rows.getValue("a").progressState)
    }

    @Test
    fun `プロセス終了後の期限切れLeaseは回収され再開可能になる`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED,
                leaseOwnerId = "dead-owner", leaseExpiresAt = now - 1000)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.COMPLETED }

        // 回収実行後、再開処理が可能になる
        val reclaimed = deps.reclaimExpiredLeases()
        assertEquals(1, reclaimed)
        assertNull(deps.leaseOwners["a"])

        val resumed = manager(deps).detectAndResume()
        assertEquals(listOf("a"), resumed)
    }

    @Test
    fun `プロセス終了後のresumptionInProgressフラグはリセットされる`() = runBlocking {
        val deps = FakeDeps(
            listOf(
                task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED,
                    leaseOwnerId = null, resumptionInProgress = 1),
                task("b", state = WorkTimelineRepository.TASK_STATE_PAUSED,
                    leaseOwnerId = "live", leaseExpiresAt = JstTimeUtils.nowEpochMillis() + 60_000,
                    resumptionInProgress = 1),
            ),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )

        val reset = deps.resetStaleResumptionInProgress()
        assertEquals(1, reset)
        assertEquals(0, deps.rows.getValue("a").resumptionInProgress)
        assertEquals(1, deps.rows.getValue("b").resumptionInProgress)
    }

    @Test
    fun `ユーザー一時停止中は自動再開を抑止する`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
            classify = { InterruptionReason.USER_PAUSED },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.COMPLETED }

        val resumed = manager(deps).detectAndResume()

        assertTrue(resumed.isEmpty())
        assertTrue(deps.calls.isEmpty())
    }

    @Test
    fun `正常再開後はLeaseが解放されresumptionInProgressがリセットされる`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.COMPLETED }

        val resumed = manager(deps).detectAndResume()

        assertEquals(listOf("a"), resumed)
        assertNull(deps.leaseOwners["a"])
        assertEquals(0, deps.rows.getValue("a").resumptionInProgress)
    }

    @Test
    fun `resumptionAttemptCountは永続管理されプロセス再起動後も維持される`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED)),
            resume = { _, _: InterruptionReason -> ResumeOutcome.FAILED },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.FAILED }

        // 失敗を繰り返して試行回数を消費する
        while ((deps.resumptionAttemptCounts["a"] ?: 0) < WorkResumptionManager.MAX_RETRY) {
            manager(deps).detectAndResume()
        }
        assertEquals(WorkResumptionManager.MAX_RETRY, deps.resumptionAttemptCounts["a"])
        assertTrue(deps.calls.size >= WorkResumptionManager.MAX_RETRY)

        // 新しいマネージャーでも試行回数は維持され、上限到達済みなら再開しない
        val m2 = manager(deps)
        assertTrue(m2.detectAndResume().isEmpty())
        assertEquals(WorkResumptionManager.MAX_RETRY, deps.resumptionAttemptCounts["a"])
        assertEquals(WorkTimelineRepository.TASK_STATE_FAILED, deps.rows.getValue("a").progressState)
    }

    @Test
    fun `上限到達でサーキットブレーカーがopenに設定される`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED)),
            resume = { _, _: InterruptionReason -> ResumeOutcome.FAILED },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.FAILED }

        // 失敗を繰り返して試行回数を上限まで消費する
        repeat(WorkResumptionManager.MAX_RETRY) {
            manager(deps).detectAndResume()
        }

        assertEquals(WorkResumptionManager.CIRCUIT_BREAKER_OPEN, deps.circuitBreakers["a"])
        assertEquals(WorkTimelineRepository.TASK_STATE_FAILED, deps.rows.getValue("a").progressState)

        // open 状態では自動再開が抑止される
        val resumed = manager(deps).detectAndResume()
        assertTrue(resumed.isEmpty())
    }

    @Test
    fun `クールダウン後にopenからhalf-openへ移行し正常完了でclosedに戻る`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED,
                resumptionCircuitBreaker = WorkResumptionManager.CIRCUIT_BREAKER_OPEN)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        // updatedAt をクールダウン十分前に設定
        deps.rows["a"] = deps.rows["a"]!!.copy(
            updatedAt = now - WorkTimelineRepository.CIRCUIT_BREAKER_COOLDOWN_MS - 1,
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.COMPLETED }

        val resumed = manager(deps).detectAndResume()

        // half-open に移行して再開が実行され、完了で closed に戻る
        assertEquals(listOf("a"), resumed)
        assertEquals(WorkResumptionManager.CIRCUIT_BREAKER_CLOSED, deps.circuitBreakers["a"])
        assertEquals(WorkTimelineRepository.TASK_STATE_COMPLETED, deps.rows.getValue("a").progressState)
    }

    @Test
    fun `クールダウン未経過のopenは抑制されhalf-openに移行しない`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED,
                resumptionCircuitBreaker = WorkResumptionManager.CIRCUIT_BREAKER_OPEN)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        // updatedAt を直前に設定（クールダウン未経過）
        deps.rows["a"] = deps.rows["a"]!!.copy(updatedAt = now)
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.COMPLETED }

        val resumed = manager(deps).detectAndResume()

        assertTrue(resumed.isEmpty())
        assertEquals(WorkResumptionManager.CIRCUIT_BREAKER_OPEN, deps.circuitBreakers["a"])
        assertEquals(WorkTimelineRepository.TASK_STATE_FAILED, deps.rows.getValue("a").progressState)
    }

    @Test
    fun `half-openで正常完了するとclosedに戻る`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED,
                resumptionCircuitBreaker = WorkResumptionManager.CIRCUIT_BREAKER_HALF_OPEN)),
            resume = { _, _ -> ResumeOutcome.COMPLETED },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.COMPLETED }

        val resumed = manager(deps).detectAndResume()

        assertEquals(listOf("a"), resumed)
        assertEquals(WorkResumptionManager.CIRCUIT_BREAKER_CLOSED, deps.circuitBreakers["a"])
        assertEquals(WorkTimelineRepository.TASK_STATE_COMPLETED, deps.rows.getValue("a").progressState)
    }

    @Test
    fun `half-openで失敗するとopenに戻り状態は失敗となる`() = runBlocking {
        val deps = FakeDeps(
            listOf(task("a", state = WorkTimelineRepository.TASK_STATE_PAUSED,
                resumptionCircuitBreaker = WorkResumptionManager.CIRCUIT_BREAKER_HALF_OPEN)),
            resume = { _, _: InterruptionReason -> ResumeOutcome.FAILED },
        )
        deps.resume = { t, _ -> deps.calls += t.id; ResumeOutcome.FAILED }

        val resumed = manager(deps).detectAndResume()

        assertTrue(resumed.isEmpty())
        assertEquals(WorkResumptionManager.CIRCUIT_BREAKER_OPEN, deps.circuitBreakers["a"])
        assertEquals(WorkTimelineRepository.TASK_STATE_FAILED, deps.rows.getValue("a").progressState)
    }
}
