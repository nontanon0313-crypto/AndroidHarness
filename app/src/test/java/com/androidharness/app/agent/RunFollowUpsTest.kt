package com.androidharness.app.agent

import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.lang.reflect.Proxy

class RunFollowUpsTest {
    @get:Rule val folder = TemporaryFolder()
    private val store by lazy { TaskControlStore(folder.root) }
    private val followUps by lazy { RunFollowUps(store) }

    // ---- timeline mock（DB の work_tasks.retryCount 同期を検証するため） ----
    private val timelineTasks = mutableMapOf<String, WorkTaskEntity>()
    private val timelineSaveCalls = mutableListOf<Pair<String, Int>>()
    private val timeline by lazy {
        val dao = Proxy.newProxyInstance(HarnessDao::class.java.classLoader, arrayOf(HarnessDao::class.java)) { _, method, args ->
            when (method.name) {
                "getWorkTaskBySessionId" -> {
                    val sessionId = args!![0] as String
                    timelineTasks.values.find { it.sessionId == sessionId }
                }
                "getWorkTask" -> {
                    val id = args!![0] as String
                    timelineTasks[id]
                }
                "saveWorkTaskRetryCount" -> {
                    val taskId = args!![0] as String
                    val count = args!![1] as Int
                    timelineSaveCalls += Pair(taskId, count)
                    timelineTasks[taskId]?.copy(retryCount = count)?.let { timelineTasks[taskId] = it }
                    Unit
                }
                else -> null
            }
        } as HarnessDao
        object : WorkTimelineRepository(dao) {
            var throwOnSave = false
            override suspend fun getWorkTaskBySessionId(sessionId: String): WorkTaskEntity? =
                timelineTasks.values.find { it.sessionId == sessionId }
            override suspend fun getWorkTask(taskId: String): WorkTaskEntity? =
                timelineTasks[taskId]
            override suspend fun saveWorkTaskRetryCount(taskId: String, retryCount: Int) {
                if (throwOnSave) throw RuntimeException("simulated DB failure")
                timelineSaveCalls += Pair(taskId, retryCount)
                timelineTasks[taskId]?.copy(retryCount = retryCount)?.let { timelineTasks[taskId] = it }
            }
            override suspend fun saveWorkTaskRetryCountIfExpected(
                taskId: String,
                expectedCount: Int,
                newCount: Int,
            ): Boolean {
                if (throwOnSave) throw RuntimeException("simulated DB failure")
                val current = timelineTasks[taskId]?.retryCount
                if (current != null && current != expectedCount) return false
                timelineSaveCalls += Pair(taskId, newCount)
                timelineTasks[taskId]?.copy(retryCount = newCount)?.let { timelineTasks[taskId] = it }
                return true
            }
        }
    }

    private fun end(
        session: String = "a",
        finishedNotification: Boolean = true,
        recoverableInterruption: Boolean = false,
    ) = RunFollowUps.End(
        session,
        followUps.begin(session),
        finishedNotification = finishedNotification,
        recoverableInterruption = recoverableInterruption,
    )

    @Test fun `stream pauses and tool round gaps cannot drain queue`() = runBlocking {
        val queued = QueuedPrompt(text = "next command")
        store.update("a") { it.copy(status = "running", queue = listOf(queued)) }
        val event = end(finishedNotification = false)
        assertNull(followUps.next(event))
        assertEquals(listOf(queued), store.flow("a").value.queue)
    }

    @Test fun `successful notification advances one prompt from only its chat`() = runBlocking {
        val a = QueuedPrompt(text = "chat A")
        val b = QueuedPrompt(text = "chat B")
        store.update("a") { it.copy(queue = listOf(a, QueuedPrompt(text = "second"))) }
        store.update("b") { it.copy(status = "running", queue = listOf(b)) }
        val eventA = end("a")
        val eventB = end("b")
        assertEquals(RunFollowUps.Action.Send(a), followUps.next(eventA))
        assertEquals(listOf(b), store.flow("b").value.queue)
        assertNull(followUps.next(eventA))
        store.update("b") { it.copy(status = "idle") }
        assertEquals(RunFollowUps.Action.Send(b), followUps.next(eventB))
    }

    @Test fun `wrong chat or old run notification cannot advance queue`() = runBlocking {
        store.update("a") { it.copy(queue = listOf(QueuedPrompt(text = "wait"))) }
        val old = end()
        assertNull(followUps.next(old.copy(sessionId = "b")))
        val current = end()
        assertNull(followUps.next(old))
        assertNotNull(followUps.next(current))
    }

    @Test fun `stopping after completion suppresses pending queue or continue`() = runBlocking {
        for (continueTask in listOf(false, true)) {
            store.update("a") { it.copy(status = if (continueTask) "paused" else "idle",
                autoContinue = true, queue = listOf(QueuedPrompt(text = "wait"))) }
            val event = end(finishedNotification = !continueTask, recoverableInterruption = continueTask)
            followUps.stop("a")
            assertNull(followUps.next(event))
        }
        assertEquals(0, store.flow("a").value.autoContinueAttempts)
    }

    @Test fun `stop between selecting follow up and starting it prevents successor`() = runBlocking {
        store.update("a") { it.copy(queue = listOf(QueuedPrompt(text = "wait"))) }
        val event = end()
        assertNotNull(followUps.next(event))
        followUps.stop("a")
        assertNull(followUps.advance("a", event.runId))
    }

    @Test fun `manual replacement between selection and start prevents old successor`() = runBlocking {
        store.update("a") { it.copy(queue = listOf(QueuedPrompt(text = "wait"))) }
        val event = end()
        assertNotNull(followUps.next(event))
        val manualRun = followUps.begin("a")
        assertNull(followUps.advance("a", event.runId))
        assertTrue(followUps.isCurrent("a", manualRun))
    }

    @Test fun `stop all invalidates completed and interrupted chats`() = runBlocking {
        store.update("a") { it.copy(queue = listOf(QueuedPrompt(text = "A"))) }
        store.update("b") { it.copy(status = "paused", autoContinue = true) }
        val a = end()
        val b = end("b", finishedNotification = false, recoverableInterruption = true)
        followUps.stopAll()
        assertNull(followUps.next(a))
        assertNull(followUps.next(b))
    }

    @Test fun `edits reordering and removal during cleanup are respected`() = runBlocking {
        val a = QueuedPrompt(text = "first")
        val b = QueuedPrompt(text = "second")
        store.update("a") { it.copy(queue = listOf(a, b)) }
        val event = end()
        val edited = b.copy(text = "edited")
        store.update("a") { it.copy(queue = listOf(edited, a)) }
        assertEquals(RunFollowUps.Action.Send(edited), followUps.next(event))
        val next = end()
        store.update("a") { it.copy(queue = emptyList()) }
        assertNull(followUps.next(next))
    }

    @Test fun `server interruption continues saved task without consuming queue`() = runBlocking {
        val queued = QueuedPrompt(text = "after finish")
        store.update("a") { it.copy(status = "paused", autoContinue = true, queue = listOf(queued),
            turnId = "original-turn", initialPrompt = "original task", usedTokens = 100, elapsedMs = 3000) }
        val event = end(finishedNotification = false, recoverableInterruption = true)
        assertEquals(RunFollowUps.Action.Continue, followUps.next(event))
        assertNull(followUps.next(event))
        val saved = store.flow("a").value
        assertEquals(listOf(queued), saved.queue)
        assertEquals("original-turn", saved.turnId)
        assertEquals("original task", saved.initialPrompt)
        assertEquals(100L, saved.usedTokens)
        assertEquals(3000L, saved.elapsedMs)
        assertEquals(1, saved.autoContinueAttempts)
    }

    @Test fun `continue retry cap persists across restart and cannot loop indefinitely`() = runBlocking {
        store.update("a") { it.copy(status = "paused", autoContinue = true, autoContinueLimit = 2) }
        repeat(2) { assertEquals(RunFollowUps.Action.Continue,
            followUps.next(end(finishedNotification = false, recoverableInterruption = true))) }
        assertNull(followUps.next(end(finishedNotification = false, recoverableInterruption = true)))
        val restored = TaskControlStore(folder.root)
        val restoredFollowUps = RunFollowUps(restored)
        val event = RunFollowUps.End("a", restoredFollowUps.begin("a"), false, true)
        assertNull(restoredFollowUps.next(event))
        assertEquals(2, restored.flow("a").value.autoContinueAttempts)
    }

    @Test fun `corrupt or legacy excessive limit is bounded to five`() = runBlocking {
        store.update("a") { it.copy(status = "paused", autoContinue = true, autoContinueLimit = 100, autoContinueAttempts = 0) }
        var continues = 0
        repeat(10) {
            val r = followUps.next(end(finishedNotification = false, recoverableInterruption = true))
            if (r == RunFollowUps.Action.Continue) continues++ else return@repeat
        }
        // 上限は 5 にクランプされる
        assertEquals(5, continues)
        assertEquals(5, store.flow("a").value.autoContinueAttempts)
        assertNull(followUps.next(end(finishedNotification = false, recoverableInterruption = true)))
    }

    @Test fun `continue is opt in and ignores permanent errors limits and user pauses`() = runBlocking {
        store.update("a") { it.copy(status = "paused", queue = listOf(QueuedPrompt(text = "wait"))) }
        assertNull(followUps.next(end(finishedNotification = false, recoverableInterruption = true)))
        store.update("a") { it.copy(autoContinue = true) }
        assertNull(followUps.next(end(finishedNotification = false, recoverableInterruption = false)))
        assertEquals(0, store.flow("a").value.autoContinueAttempts)
        assertEquals(1, store.flow("a").value.queue.size)
    }

    @Test fun `disabling continue during backoff cancels pending recovery`() = runBlocking {
        store.update("a") { it.copy(status = "paused", autoContinue = true) }
        val event = end(finishedNotification = false, recoverableInterruption = true)
        store.update("a") { it.copy(autoContinue = false) }
        assertNull(followUps.next(event))
    }

    @Test fun `simultaneous duplicate events send only once`() = runBlocking {
        store.update("a") { it.copy(queue = listOf(QueuedPrompt(text = "once"))) }
        val event = end()
        val actions = coroutineScope { (1..20).map { async(Dispatchers.Default) {
            followUps.next(event)
        } }.awaitAll() }
        assertEquals(1, actions.count { it != null })
    }

    @Test fun `legacy settings default to disabled recovery with a small limit`() {
        folder.root.resolve("a.json").writeText("""{"status":"paused","queue":[{"id":"q","text":"wait"}]}""")
        val saved = store.flow("a").value
        assertFalse(saved.autoContinue)
        assertEquals(3, saved.autoContinueLimit)
        assertEquals(0, saved.autoContinueAttempts)
    }

    // ========================================================================
    // 工程6: DB retryCount と autoContinueAttempts の同期
    // ========================================================================

    @Test fun `autoContinueAttempts は DB retryCount と同期され二重加算しない`() = runBlocking {
        timelineTasks["task-a"] = WorkTaskEntity(
            id = "task-a", sessionId = "a", title = "task-a", progressState = WorkTimelineRepository.TASK_STATE_PAUSED,
            createdAt = 1000, updatedAt = 1000, retryCount = 1,
        )
        val fu = RunFollowUps(store, timeline)
        store.update("a") { it.copy(status = "paused", autoContinue = true, autoContinueAttempts = 0) }
        val event = RunFollowUps.End("a", fu.begin("a"), finishedNotification = false, recoverableInterruption = true)

        val result = fu.next(event)

        assertEquals(RunFollowUps.Action.Continue, result)
        assertEquals(2, store.flow("a").value.autoContinueAttempts)
        assertEquals(listOf(Pair("task-a", 2)), timelineSaveCalls)
        assertEquals(2, timelineTasks["task-a"]!!.retryCount)
    }

    @Test fun `autoContinueAttempts と DB retryCount の最大値を基準に次の回数を決定する`() = runBlocking {
        timelineTasks["task-a"] = WorkTaskEntity(
            id = "task-a", sessionId = "a", title = "task-a", progressState = WorkTimelineRepository.TASK_STATE_PAUSED,
            createdAt = 1000, updatedAt = 1000, retryCount = 3,
        )
        val fu = RunFollowUps(store, timeline)
        // limit は coerceIn(1,5)。UI attempts=1 < DB=3 のとき max を採り next=4
        store.update("a") { it.copy(status = "paused", autoContinue = true, autoContinueAttempts = 1, autoContinueLimit = 5) }
        val event = RunFollowUps.End("a", fu.begin("a"), finishedNotification = false, recoverableInterruption = true)

        val result = fu.next(event)

        assertEquals(RunFollowUps.Action.Continue, result)
        assertEquals(4, store.flow("a").value.autoContinueAttempts)
        assertEquals(4, timelineTasks["task-a"]!!.retryCount)
    }

    @Test fun `上限到達後に自動継続を停止し DB retryCount も更新しない`() = runBlocking {
        timelineTasks["task-a"] = WorkTaskEntity(
            id = "task-a", sessionId = "a", title = "task-a", progressState = WorkTimelineRepository.TASK_STATE_PAUSED,
            createdAt = 1000, updatedAt = 1000, retryCount = 3,
        )
        val fu = RunFollowUps(store, timeline)
        store.update("a") { it.copy(status = "paused", autoContinue = true, autoContinueLimit = 3, autoContinueAttempts = 3) }
        val event = RunFollowUps.End("a", fu.begin("a"), finishedNotification = false, recoverableInterruption = true)

        val result = fu.next(event)

        assertNull(result)
        assertEquals(0, timelineSaveCalls.size)
        assertEquals(3, timelineTasks["task-a"]!!.retryCount)
    }

    @Test fun `タスクIDが存在しない通常会話は副作用なしで動作する`() = runBlocking {
        val fu = RunFollowUps(store, timeline)
        store.update("a") { it.copy(status = "paused", autoContinue = true, queue = listOf(QueuedPrompt(text = "wait"))) }
        val event = RunFollowUps.End("a", fu.begin("a"), finishedNotification = false, recoverableInterruption = true)

        val result = fu.next(event)

        // タスクが紐付いていないため DB 更新は行わず、Continue を返す
        assertEquals(RunFollowUps.Action.Continue, result)
        assertEquals(0, timelineSaveCalls.size)
        assertEquals(1, store.flow("a").value.autoContinueAttempts)
    }

    // ========================================================================
    // RunFollowUps.next() 同期方式の検証（synchronized(this) 統一）
    // ========================================================================

    @Test fun `DBアクセス中に同一セッションで新しいRunが登録されても新しいRunは削除されない`() = runBlocking {
        val fu = RunFollowUps(store, timeline)
        store.update("a") { it.copy(status = "paused", autoContinue = true) }
        val end1 = RunFollowUps.End("a", fu.begin("a"), false, true)
        val end2 = RunFollowUps.End("a", fu.begin("a"), false, true) // 新しいRunが登録される

        // end1 の targetRunId と runs["a"]?.id（= end2.runId）が不一致なので、runs.remove は実行されない
        val result1 = fu.next(end1)
        // 新しいRun（end2）は保持されている
        assertTrue(fu.isCurrent("a", end2.runId))

        // end2 の next() は正常に実行され、runs から削除される
        val result2 = fu.next(end2)
        assertNotNull(result2)
        assertFalse(fu.isCurrent("a", end2.runId))
    }

    @Test fun `DBアクセスが例外になってもhandledはリセットされ後続のnext()が実行可能`() = runBlocking {
        timeline.throwOnSave = true
        val fu = RunFollowUps(store, timeline)
        store.update("a") { it.copy(status = "paused", autoContinue = true) }
        timelineTasks["task-a"] = WorkTaskEntity(
            id = "task-a", sessionId = "a", title = "task-a",
            progressState = WorkTimelineRepository.TASK_STATE_PAUSED,
            createdAt = 1000, updatedAt = 1000, retryCount = 0,
        )
        val end = RunFollowUps.End("a", fu.begin("a"), false, true)

        // 1回目: DBアクセスで例外
        var threw = false
        try {
            fu.next(end)
        } catch (e: RuntimeException) {
            threw = true
        }
        assertTrue(threw)

        // handledがリセットされているため2回目も実行可能
        timeline.throwOnSave = false
        val result = fu.next(end)
        assertEquals(RunFollowUps.Action.Continue, result)
    }

    @Test fun `同一Runに対するnext()の重複実行で二重継続しない`() = runBlocking {
        val fu = RunFollowUps(store, timeline)
        store.update("a") { it.copy(status = "paused", autoContinue = true) }
        val end = RunFollowUps.End("a", fu.begin("a"), false, true)

        val result1 = fu.next(end)
        val result2 = fu.next(end) // 同じend、同じrunId → 2回目はhandled=trueでスキップ

        assertEquals(1, listOf(result1, result2).filter { it != null }.size)
    }

    @Test fun `stop()とnext()が競合しても停止状態が維持される`() = runBlocking {
        val fu = RunFollowUps(store, timeline)
        store.update("a") { it.copy(status = "paused", autoContinue = true) }
        val end = RunFollowUps.End("a", fu.begin("a"), false, true)

        fu.stop("a") // runs から削除
        val result = fu.next(end) // runs["a"] は null なので null を返す

        assertNull(result)
    }

}
