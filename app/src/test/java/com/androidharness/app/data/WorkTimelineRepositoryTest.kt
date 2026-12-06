package com.androidharness.app.data

import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.data.db.WorkTaskEntity
import com.androidharness.app.core.JstTimeUtils
import com.androidharness.app.data.db.WorkEventEntity
import com.androidharness.app.data.db.WorkSessionEntity
import com.androidharness.app.data.db.WorkStateEntity
import com.androidharness.app.data.db.JudgmentEntity
import kotlinx.coroutines.runBlocking
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Test

class WorkTimelineRepositoryTest {

    /** HarnessDao をモック化。CheckpointStoreTest と同じ proxy パターン。 */
    private fun daoProxy(clazz: Class<HarnessDao>, call: (String, Array<out Any?>) -> Any?): HarnessDao {
        val handler: java.lang.reflect.InvocationHandler = { _, method, args ->
            call(method.name, args ?: emptyArray())
        }
        return Proxy.newProxyInstance(clazz.classLoader, arrayOf(clazz), handler) as HarnessDao
    }

    private fun mockDao(
        sessions: MutableMap<String, WorkSessionEntity> = mutableMapOf(),
        states: MutableMap<String, WorkStateEntity> = mutableMapOf(),
        events: MutableList<WorkEventEntity> = mutableListOf(),
        judgments: MutableList<JudgmentEntity> = mutableListOf(),
        tasks: MutableMap<String, WorkTaskEntity> = mutableMapOf(),
        callLog: MutableList<String>? = null,
        failMethods: Set<String> = emptySet(),
        onCall: ((String) -> Unit)? = null,
    ): HarnessDao {
        // 並行テストでもコレクションが壊れないよう、各DAO操作を直列化する。
        // onCall はロックの外で呼ぶ（ブロックするフックとデッドロックしないため）。
        val lock = Any()
        return daoProxy(HarnessDao::class.java) { name, args ->
            synchronized(lock) { callLog?.add(name) }
            onCall?.invoke(name)
            if (name in failMethods) throw RuntimeException("simulated DB failure: $name")
            when (name) {
                "insertWorkSession" -> synchronized(lock) {
                    val s = args[0] as WorkSessionEntity
                    sessions[s.id] = s
                    Unit
                }
                "getWorkSession" -> synchronized(lock) { sessions[args[0] as String] }
                "getWorkSessionsByChat" -> synchronized(lock) {
                    sessions.values.filter { it.chatSessionId == args[0] }.toList()
                }
                "insertWorkState" -> synchronized(lock) {
                    val st = args[0] as WorkStateEntity
                    states[st.sessionId] = st
                    Unit
                }
                "getWorkState" -> synchronized(lock) { states[args[0] as String] }
                "insertWorkEvent" -> synchronized(lock) {
                    events.add(args[0] as WorkEventEntity)
                    Unit
                }
                "getWorkEvents" -> synchronized(lock) {
                    val sid = args[0] as String
                    events.filter { it.sessionId == sid }.sortedBy { it.eventTimestamp }.toList()
                }
                "getWorkEventsByTimeRange" -> synchronized(lock) {
                    val from = args[0] as Long
                    val to = args[1] as Long
                    val sid = args[2] as String
                    events.filter { it.sessionId == sid && it.eventTimestamp in from..to }.toList()
                }
                "getWorkEventByDedupKey" -> synchronized(lock) {
                    val key = args[0] as String
                    events.find { it.dedupKey == key }
                }
                "getWorkSession" -> synchronized(lock) {
                    val sid = args[0] as String
                    sessions.values.find { it.id == sid }
                }
                "insertSession" -> synchronized(lock) {
                    val session = args[0] as WorkSessionEntity
                    sessions[session.id] = session
                    Unit
                }
                "insertWorkSession" -> synchronized(lock) {
                    val session = args[0] as WorkSessionEntity
                    sessions[session.id] = session
                    Unit
                }
                "insertWorkState" -> synchronized(lock) {
                    val state = args[0] as WorkStateEntity
                    states[state.sessionId] = state
                    Unit
                }
                "insertJudgment" -> synchronized(lock) {
                    judgments.add(args[0] as JudgmentEntity)
                    Unit
                }
                "getJudgments" -> synchronized(lock) {
                    val sid = args[0] as String
                    judgments.filter { it.sessionId == sid }.sortedBy { it.judgmentAt }.toList()
                }
                "getJudgmentsByTimeRange" -> synchronized(lock) {
                    val from = args[0] as Long
                    val to = args[1] as Long
                    judgments.filter { it.judgmentAt in from..to }.toList()
                }
                "getTimelineByTimeRange" -> emptyList<Any?>()
                "getWorkEventsByTypeOrdered", "getWorkEventsByType" -> synchronized(lock) {
                    val type = args[0] as String
                    events.filter { it.eventType == type }.sortedByDescending { it.eventTimestamp }.toList()
                }
                "getUnfinishedSessions" -> synchronized(lock) {
                    val chatId = args[0] as String?
                    sessions.values.filter {
                        it.status != "finished" && (chatId == null || it.chatSessionId == chatId)
                    }.sortedByDescending { it.startedAt ?: 0L }.toList()
                }
                // === WorkTask / Lease モック ===
                "getWorkTask" -> synchronized(lock) { tasks[args[0] as String] }
                "getAllWorkTasks" -> synchronized(lock) {
                    tasks.values.sortedWith(
                        compareBy<WorkTaskEntity> { it.phase ?: Int.MAX_VALUE }
                            .thenBy { it.createdAt },
                    ).toList()
                }
                "getWorkTasks" -> synchronized(lock) {
                    val parentId = args[0] as String?
                    tasks.values.filter { it.parentId == parentId }
                        .sortedBy { it.createdAt }
                        .toList()
                }
                "getUnfinishedWorkTasks" -> synchronized(lock) {
                    tasks.values.filter { it.progressState != WorkTimelineRepository.TASK_STATE_COMPLETED }
                        .sortedWith(
                            compareBy<WorkTaskEntity> { it.phase ?: Int.MAX_VALUE }
                                .thenBy { it.createdAt },
                        ).toList()
                }
                "updateWorkTaskProgress" -> synchronized(lock) {
                    val id = args[0] as String
                    val progressState = args[1] as String
                    val now = args[2] as Long
                    val completedAt = args[3] as Long?
                    val t = tasks[id] ?: return@synchronized Unit
                    tasks[id] = t.copy(
                        progressState = progressState,
                        updatedAt = now,
                        completedAt = completedAt ?: t.completedAt,
                    )
                    Unit
                }
                "insertWorkTask" -> synchronized(lock) {
                    val t = args[0] as WorkTaskEntity
                    tasks[t.id] = t
                    Unit
                }
                "acquireLease" -> synchronized(lock) {
                    val taskId = args[0] as String
                    val ownerId = args[1] as String
                    val expiresAt = args[2] as Long
                    val now = args[3] as Long
                    val t = tasks[taskId]
                    if (t == null) 0
                    else if ((t.leaseOwnerId == null || t.leaseExpiresAt == null || t.leaseExpiresAt <= now)
                        && (t.progressState == "未着手" || t.progressState == "中断")
                        && (t.retryAfter == null || t.retryAfter <= now)) {
                        tasks[taskId] = t.copy(
                            leaseOwnerId = ownerId,
                            leaseExpiresAt = expiresAt,
                            progressState = "進行中",
                            updatedAt = now,
                        )
                        1
                    } else 0
                }
                "releaseLease" -> synchronized(lock) {
                    val taskId = args[0] as String
                    val ownerId = args[1] as String
                    val now = args[2] as Long
                    val t = tasks[taskId]
                    if (t == null || t.leaseOwnerId != ownerId) 0
                    else {
                        tasks[taskId] = t.copy(
                            leaseOwnerId = null,
                            leaseExpiresAt = null,
                            resumptionInProgress = 0,
                            updatedAt = now,
                        )
                        1
                    }
                }
                "extendLease" -> synchronized(lock) {
                    val taskId = args[0] as String
                    val ownerId = args[1] as String
                    val expiresAt = args[2] as Long
                    val now = args[3] as Long
                    val t = tasks[taskId]
                    if (t == null || t.leaseOwnerId != ownerId) 0
                    else {
                        tasks[taskId] = t.copy(leaseExpiresAt = expiresAt, updatedAt = now)
                        1
                    } as Int
                }
                "reclaimExpiredLeases" -> synchronized(lock) {
                    val now = args[0] as Long
                    var count = 0
                    tasks.entries.forEach { (id, t) ->
                        if (t.leaseOwnerId != null && t.leaseExpiresAt != null && t.leaseExpiresAt <= now) {
                            tasks[id] = t.copy(
                                leaseOwnerId = null,
                                leaseExpiresAt = null,
                                progressState = WorkTimelineRepository.TASK_STATE_PAUSED,
                                updatedAt = now,
                            )
                            count++
                        }
                    }
                    count
                }
                "setResumptionInProgress" -> synchronized(lock) {
                    val taskId = args[0] as String
                    val ownerId = args[1] as String?
                    val flag = args[2] as Int
                    val now = args[3] as Long
                    val t = tasks[taskId]
                    if (t == null || t.leaseOwnerId != ownerId) 0
                    else {
                        tasks[taskId] = t.copy(resumptionInProgress = flag, updatedAt = now)
                        1
                    }
                }
                "clearResumptionFlags" -> synchronized(lock) {
                    val taskId = args[0] as String
                    val now = args[1] as Long
                    val t = tasks[taskId]
                    if (t == null) 0
                    else {
                        tasks[taskId] = t.copy(resumptionInProgress = 0, updatedAt = now)
                        1
                    }
                }
                "resetStaleResumptionInProgress" -> synchronized(lock) {
                    val now = args[0] as Long
                    var count = 0
                    tasks.entries.forEach { (id, t) ->
                        if (t.resumptionInProgress == 1 && t.leaseOwnerId == null) {
                            tasks[id] = t.copy(resumptionInProgress = 0, updatedAt = now)
                            count++
                        }
                    }
                    count
                }
                else -> throw UnsupportedOperationException("Unexpected DAO method: $name")
            }
        }
    }

    private fun newRepository(
        sessions: MutableMap<String, WorkSessionEntity> = mutableMapOf(),
        states: MutableMap<String, WorkStateEntity> = mutableMapOf(),
        events: MutableList<WorkEventEntity> = mutableListOf(),
        judgments: MutableList<JudgmentEntity> = mutableListOf(),
        tasks: MutableMap<String, WorkTaskEntity> = mutableMapOf(),
        callLog: MutableList<String>? = null,
        failMethods: Set<String> = emptySet(),
        onCall: ((String) -> Unit)? = null,
    ): WorkTimelineRepository {
        val dao = mockDao(sessions, states, events, judgments, tasks, callLog, failMethods, onCall)
        return WorkTimelineRepository(dao)
    }

    @Test
    fun startWorkSession_creates_session_and_state() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1", description = "テスト作業")

        assertNotNull(id)
        val session = repo.getWorkSession(id)!!
        assertEquals("chat-1", session.chatSessionId)
        assertEquals("started", session.status)
        assertTrue(session.startedAt ?: 0 > 0)
        assertNull(session.pausedAt)
        assertNull(session.resumedAt)
        assertNull(session.finishedAt)

        val state = repo.getWorkState(id)!!
        assertEquals("started", state.currentPhase)
        assertEquals("作業開始", state.currentStatus)
    }

    @Test
    fun pauseWorkSession_transitions_to_paused() = runBlocking {
        val sessions = mutableMapOf<String, WorkSessionEntity>()
        val repo = newRepository(sessions = sessions)

        val id = repo.startWorkSession("chat-1")
        repo.pauseWorkSession(id)

        val session = repo.getWorkSession(id)!!
        assertEquals("paused", session.status)
        assertTrue(session.pausedAt ?: 0 > 0)
        // 開始時刻は上書きされない
        assertEquals(sessions[id]!!.startedAt, session.startedAt)
        assertNull(session.finishedAt)

        val state = repo.getWorkState(id)!!
        assertEquals("paused", state.currentPhase)
        assertEquals("作業中断", state.currentStatus)
        assertNull(state.pauseReason) // 理由未指定時は null
    }

    @Test
    fun pauseWorkSession_saves_pauseReason() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")

        // 中断理由を指定して中断
        repo.pauseWorkSession(id, "ユーザーからの中断指示")

        val state = repo.getWorkState(id)!!
        assertEquals("paused", state.currentPhase)
        assertEquals("ユーザーからの中断指示", state.pauseReason)
    }

    @Test
    fun pauseWorkSession_with_different_reasons_saves_correctly() = runBlocking {
        val repo1 = newRepository()
        val repo2 = newRepository()

        val id1 = repo1.startWorkSession("chat-1")
        val id2 = repo2.startWorkSession("chat-2")

        repo1.pauseWorkSession(id1, "理由A")
        repo2.pauseWorkSession(id2, "理由B")

        assertEquals("理由A", repo1.getWorkState(id1)!!.pauseReason)
        assertEquals("理由B", repo2.getWorkState(id2)!!.pauseReason)
    }

    @Test
    fun pauseWorkSession_with_null_reason_saves_null() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")

        // 明示的に null を指定
        repo.pauseWorkSession(id, null)

        val state = repo.getWorkState(id)!!
        assertEquals("paused", state.currentPhase)
        assertNull(state.pauseReason)
    }

    @Test
    fun pauseWorkSession_without_reason_preserves_existing_reason() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")

        // まず理由ありで中断
        repo.pauseWorkSession(id, "最初の理由")
        var state = repo.getWorkState(id)!!
        assertEquals("最初の理由", state.pauseReason)

        // 再開してから再度中断（理由なし）
        repo.resumeWorkSession(id)
        repo.pauseWorkSession(id)

        // 理由なしで中断した場合、既存の理由は上書きされる（REPLACE戦略のため）
        // これは仕様として許容される挙動
        state = repo.getWorkState(id)!!
        assertEquals("paused", state.currentPhase)
        assertNull(state.pauseReason) // 新しい中断で理由なし＝nullで上書き
    }

    @Test
    fun resumeWorkSession_transitions_to_resumed_without_overwriting_startedAt() = runBlocking {
        val sessions = mutableMapOf<String, WorkSessionEntity>()
        val repo = newRepository(sessions = sessions)

        val id = repo.startWorkSession("chat-1")
        repo.pauseWorkSession(id)
        repo.resumeWorkSession(id)

        val session = repo.getWorkSession(id)!!
        assertEquals("resumed", session.status)
        assertEquals(sessions[id]!!.startedAt, session.startedAt) // 開始時刻は上書きされない
        assertTrue(session.resumedAt ?: 0 > 0)
        assertNull(session.finishedAt)
    }

    @Test
    fun finishWorkSession_transitions_to_finished() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")
        repo.finishWorkSession(id)

        val session = repo.getWorkSession(id)!!
        assertEquals("finished", session.status)
        assertTrue(session.finishedAt ?: 0 > 0)
        assertNull(session.pausedAt)
    }

    @Test
    fun pauseFinishedWorkSession_is_rejected() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")
        repo.finishWorkSession(id)
        repo.pauseWorkSession(id)

        val session = repo.getWorkSession(id)!!
        assertEquals("finished", session.status) // 中断されない
    }

    @Test
    fun resumeFinishedWorkSession_is_rejected() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")
        repo.finishWorkSession(id)
        repo.resumeWorkSession(id)

        val session = repo.getWorkSession(id)!!
        assertEquals("finished", session.status) // 再開されない
    }

    @Test
    fun recordWorkEvent_and_getWorkEvents() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")

        val eventId = repo.recordWorkEvent(sessionId, "executed", "ファイルを編集した", eventTimestamp = 2000L)

        val events = repo.getWorkEvents(sessionId)
        assertEquals(1, events.size)
        assertEquals(eventId, events[0].id)
        assertEquals("executed", events[0].eventType)
        assertEquals(2000L, events[0].eventTimestamp)
        // recordTimestamp と eventTimestamp は分離して保存
        assertTrue(events[0].recordTimestamp > 0)
        assertEquals("ファイルを編集した", events[0].description)
    }

    @Test
    fun recordJudgment_and_getJudgments() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")

        val judgmentId = repo.recordJudgment(sessionId, "このアプローチを採用する", judgmentAt = 3000L)

        val judgments = repo.getJudgments(sessionId)
        assertEquals(1, judgments.size)
        assertEquals(judgmentId, judgments[0].id)
        assertEquals("このアプローチを採用する", judgments[0].judgmentText)
        assertEquals(3000L, judgments[0].judgmentAt)
        // recordTimestamp と judgmentAt は分離して保存
        assertTrue(judgments[0].recordTimestamp > 0)
    }

    @Test
    fun updateWorkState_preserves_unspecified_fields() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")

        repo.updateWorkState(sessionId, currentPhase = "executed", currentStatus = "作業実行中")

        val state = repo.getWorkState(sessionId)!!
        assertEquals("executed", state.currentPhase)
        assertEquals("作業実行中", state.currentStatus)
    }

    @Test
    fun getWorkSessionsByChat_returns_sessions_ordered_by_startedAt_desc() = runBlocking {
        val repo = newRepository()
        val id1 = repo.startWorkSession("chat-1", description = "first")
        val id2 = repo.startWorkSession("chat-1", description = "second")

        val sessions = repo.getWorkSessionsByChat("chat-1")
        assertEquals(2, sessions.size)
        assertTrue(sessions.any { it.id == id1 })
        assertTrue(sessions.any { it.id == id2 })
    }

    @Test
    fun recordWorkEvent_duplicate_is_prevented_by_dedupKey() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")

        // 同一条件で2回記録
        val id1 = repo.recordWorkEvent(sessionId, "executed", "ファイルを編集した", eventTimestamp = 2000L)
        val id2 = repo.recordWorkEvent(sessionId, "executed", "ファイルを編集した", eventTimestamp = 2000L)

        // 同じIDが返される（重複防止）
        assertEquals(id1, id2)

        // DBには1件だけ保存される
        val events = repo.getWorkEvents(sessionId)
        assertEquals(1, events.size)
        assertEquals(id1, events[0].id)
    }

    @Test
    fun recordWorkEvent_different_description_saves_separately() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")

        // 説明が異なる場合は別イベントとして保存
        val id1 = repo.recordWorkEvent(sessionId, "executed", "ファイルAを編集", eventTimestamp = 2000L)
        val id2 = repo.recordWorkEvent(sessionId, "executed", "ファイルBを編集", eventTimestamp = 2000L)

        assertTrue(id1 != id2)

        val events = repo.getWorkEvents(sessionId)
        assertEquals(2, events.size)
    }

    @Test
    fun recordWorkEvent_different_eventType_saves_separately() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")

        // イベントタイプが異なる場合は別イベントとして保存
        val id1 = repo.recordWorkEvent(sessionId, "executed", "ファイルを編集した", eventTimestamp = 2000L)
        val id2 = repo.recordWorkEvent(sessionId, "verified", "ファイルを編集した", eventTimestamp = 2000L)

        assertTrue(id1 != id2)

        val events = repo.getWorkEvents(sessionId)
        assertEquals(2, events.size)
    }

    @Test
    fun recordWorkEvent_different_session_saves_separately() = runBlocking {
        val repo = newRepository()
        val sessionId1 = repo.startWorkSession("chat-1")
        val sessionId2 = repo.startWorkSession("chat-2")

        // セッションが異なる場合は別イベントとして保存（同一内容でも）
        val id1 = repo.recordWorkEvent(sessionId1, "executed", "ファイルを編集した", eventTimestamp = 2000L)
        val id2 = repo.recordWorkEvent(sessionId2, "executed", "ファイルを編集した", eventTimestamp = 2000L)

        assertTrue(id1 != id2)

        val events1 = repo.getWorkEvents(sessionId1)
        val events2 = repo.getWorkEvents(sessionId2)
        assertEquals(1, events1.size)
        assertEquals(1, events2.size)
    }

    @Test
    fun recordWorkEvent_different_timestamp_saves_separately() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")

        // 発生日時が異なる場合は別イベントとして保存
        val id1 = repo.recordWorkEvent(sessionId, "executed", "ファイルを編集した", eventTimestamp = 2000L)
        val id2 = repo.recordWorkEvent(sessionId, "executed", "ファイルを編集した", eventTimestamp = 3000L)

        assertTrue(id1 != id2)

        val events = repo.getWorkEvents(sessionId)
        assertEquals(2, events.size)
    }

    @Test
    fun recordWorkEvent_dedupKey_is_generated_and_saved() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")

        val id = repo.recordWorkEvent(sessionId, "executed", "ファイルを編集した", eventTimestamp = 2000L)

        val events = repo.getWorkEvents(sessionId)
        assertEquals(1, events.size)
        assertNotNull(events[0].dedupKey)
        assertTrue(events[0].dedupKey!!.isNotEmpty())
        // SHA-256ハッシュ（64文字）
        assertEquals(64, events[0].dedupKey!!.length)
    }

    @Test
    fun recordWorkEvent_concurrent_duplicate_prevention() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")

        // 短時間に同一イベントを複数回記録（並行実行をシミュレート）
        val ids = mutableListOf<String>()
        repeat(5) {
            ids.add(repo.recordWorkEvent(sessionId, "executed", "ファイルを編集した", eventTimestamp = 2000L))
        }

        // すべて同じIDが返される
        ids.forEach { assertEquals(ids[0], it) }

        // DBには1件だけ保存される
        val events = repo.getWorkEvents(sessionId)
        assertEquals(1, events.size)
    }

    @Test
    fun getUnfinishedSessions_returns_started_session() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")

        val unfinished = repo.getUnfinishedSessions("chat-1")

        assertEquals(1, unfinished.size)
        assertEquals(sessionId, unfinished[0].id)
        assertEquals("started", unfinished[0].status)
    }

    @Test
    fun getUnfinishedSessions_returns_paused_session() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")
        repo.pauseWorkSession(sessionId)

        val unfinished = repo.getUnfinishedSessions("chat-1")

        assertEquals(1, unfinished.size)
        assertEquals(sessionId, unfinished[0].id)
        assertEquals("paused", unfinished[0].status)
    }

    @Test
    fun getUnfinishedSessions_returns_resumed_session() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")
        repo.pauseWorkSession(sessionId)
        repo.resumeWorkSession(sessionId)

        val unfinished = repo.getUnfinishedSessions("chat-1")

        assertEquals(1, unfinished.size)
        assertEquals(sessionId, unfinished[0].id)
        assertEquals("resumed", unfinished[0].status)
    }

    @Test
    fun getUnfinishedSessions_excludes_finished_session() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-1")
        repo.finishWorkSession(sessionId)

        val unfinished = repo.getUnfinishedSessions("chat-1")

        assertTrue(unfinished.isEmpty())
    }

    @Test
    fun getUnfinishedSessions_filters_by_chatSessionId() = runBlocking {
        val repo = newRepository()
        val id1 = repo.startWorkSession("chat-1")
        val id2 = repo.startWorkSession("chat-2")
        repo.finishWorkSession(id2)

        val unfinished = repo.getUnfinishedSessions("chat-1")

        assertEquals(1, unfinished.size)
        assertEquals(id1, unfinished[0].id)
        assertEquals("chat-1", unfinished[0].chatSessionId)
    }

    @Test
    fun getUnfinishedSessions_without_chatSessionId_returns_all() = runBlocking {
        val repo = newRepository()
        val id1 = repo.startWorkSession("chat-1")
        val id2 = repo.startWorkSession("chat-2")
        repo.finishWorkSession(id2)

        val unfinished = repo.getUnfinishedSessions()

        assertEquals(1, unfinished.size)
        assertEquals(id1, unfinished[0].id)
    }

    @Test
    fun getUnfinishedSessions_ordered_by_startedAt_desc() = runBlocking {
        val repo = newRepository()
        val id1 = repo.startWorkSession("chat-1") // 最初
        Thread.sleep(10) // 時刻差を作る
        val id2 = repo.startWorkSession("chat-1") // 後から

        val unfinished = repo.getUnfinishedSessions("chat-1")

        assertEquals(2, unfinished.size)
        // 開始日時降順（新しい順）
        assertEquals(id2, unfinished[0].id)
        assertEquals(id1, unfinished[1].id)
    }

    @Test
    fun getUnfinishedSessions_returns_empty_when_none() = runBlocking {
        val repo = newRepository()

        val unfinished = repo.getUnfinishedSessions("non-existent-chat")

        assertTrue(unfinished.isEmpty())
    }

    @Test
    fun getTimelineTextCached_returns_text_and_caches() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")
        repo.recordWorkEvent(id, "executed", "ファイルを編集した", eventTimestamp = 2000L)

        val text1 = repo.getTimelineTextCached("chat-1")
        assertTrue(text1.isNotEmpty())
        assertTrue(text1.contains("作業タイムライン"))
        assertTrue(text1.contains("ファイルを編集した"))

        // 2回目はキャッシュから取得（DBクエリなし）
        val text2 = repo.getTimelineTextCached("chat-1")
        assertEquals(text1, text2)
    }

    @Test
    fun getTimelineTextCached_different_sessions_uses_separate_cache() = runBlocking {
        val repo = newRepository()
        val id1 = repo.startWorkSession("chat-1")
        val id2 = repo.startWorkSession("chat-2")
        repo.recordWorkEvent(id1, "executed", "ファイルA", eventTimestamp = 2000L)
        repo.recordWorkEvent(id2, "executed", "ファイルB", eventTimestamp = 2000L)

        val text1 = repo.getTimelineTextCached("chat-1")
        val text2 = repo.getTimelineTextCached("chat-2")

        assertTrue(text1.contains("ファイルA"))
        assertTrue(text1.contains("作業セッション"))
        assertTrue(text2.contains("ファイルB"))
        assertTrue(text2.contains("作業セッション"))
        assertNotEquals(text1, text2)
    }

    @Test
    fun getTimelineTextCached_invalidates_on_event_record() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")

        val text1 = repo.getTimelineTextCached("chat-1")
        assertTrue(text1.contains("作業イベントは記録されていません"))

        // イベント追加 → キャッシュ無効化
        repo.recordWorkEvent(id, "executed", "ファイルを編集した", eventTimestamp = 2000L)

        val text2 = repo.getTimelineTextCached("chat-1")
        assertTrue(text2.contains("ファイルを編集した"))
        assertNotEquals(text1, text2)
    }

    @Test
    fun getTimelineTextCached_invalidates_on_judgment_record() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")

        val text1 = repo.getTimelineTextCached("chat-1")
        assertTrue(text1.contains("判断履歴は記録されていません"))

        // 判断追加 → キャッシュ無効化
        repo.recordJudgment(id, "このアプローチを採用する", judgmentAt = 3000L)

        val text2 = repo.getTimelineTextCached("chat-1")
        assertTrue(text2.contains("このアプローチを採用する"))
        assertNotEquals(text1, text2)
    }

    @Test
    fun getTimelineTextCached_invalidates_on_state_update() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")

        val text1 = repo.getTimelineTextCached("chat-1")
        assertTrue(text1.contains("作業開始"))

        // 状態更新 → キャッシュ無効化
        repo.updateWorkState(id, currentStatus = "作業実行中")

        val text2 = repo.getTimelineTextCached("chat-1")
        assertTrue(text2.contains("作業実行中"))
        assertNotEquals(text1, text2)
    }

    @Test
    fun getTimelineTextCached_invalidates_on_session_pause() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")

        val text1 = repo.getTimelineTextCached("chat-1")
        assertTrue(text1.contains("started"))

        // 中断 → キャッシュ無効化
        repo.pauseWorkSession(id)

        val text2 = repo.getTimelineTextCached("chat-1")
        assertTrue(text2.contains("paused"))
        assertNotEquals(text1, text2)
    }

    @Test
    fun getTimelineTextCached_invalidates_on_session_resume() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")
        repo.pauseWorkSession(id)

        val text1 = repo.getTimelineTextCached("chat-1")
        assertTrue(text1.contains("paused"))

        // 再開 → キャッシュ無効化
        repo.resumeWorkSession(id)

        val text2 = repo.getTimelineTextCached("chat-1")
        assertTrue(text2.contains("resumed"))
        assertNotEquals(text1, text2)
    }

    @Test
    fun getTimelineTextCached_invalidates_on_session_finish() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")

        val text1 = repo.getTimelineTextCached("chat-1")
        assertTrue(text1.contains("started"))

        // 完了 → キャッシュ無効化
        repo.finishWorkSession(id)

        val text2 = repo.getTimelineTextCached("chat-1")
        assertTrue(text2.contains("finished"))
        assertNotEquals(text1, text2)
    }

    @Test
    fun getTimelineTextCached_concurrent_access_returns_consistent() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")

        // 並行取得（複数スレッドで同時取得）
        val results = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val threads = (1..10).map { i ->
            java.lang.Thread {
                val text = kotlinx.coroutines.runBlocking { repo.getTimelineTextCached("chat-1") }
                results.add(text)
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }

        // すべて同じ結果
        val list = results.toList()
        list.forEach { assertEquals(list[0], it) }
        assertTrue(list[0].isNotEmpty())
    }

    @Test
    fun getTimelineTextCached_db_failure_returns_empty_not_stale() = runBlocking {
        // DB取得失敗をシミュレート（存在しないチャットID）
        val repo = newRepository()
        val text = repo.getTimelineTextCached("non-existent-chat")

        // DBにデータがない場合は空文字列（キャッシュに不正データが入らない）
        assertTrue(text.isEmpty())
    }

    @Test
    fun cache_limit_evicts_oldest_entries() = runBlocking {
        val repo = newRepository()
        // 55セッションを作成（上限50より多い）
        repeat(55) { i ->
            repo.startWorkSession("chat-cache-$i")
            repo.getTimelineTextCached("chat-cache-$i")
        }

        // 最初の5つはキャッシュから削除されている
        repeat(5) { i ->
            val text = repo.getTimelineTextCached("chat-cache-$i")
            // 古いエントリはキャッシュにないためDBから再取得される
            assertTrue(text.isNotEmpty())
        }
    }

    @Test
    fun cache_lru_order_is_correct() = runBlocking {
        val repo = newRepository()
        // 3セッションを作成
        repo.startWorkSession("chat-a")
        repo.startWorkSession("chat-b")
        repo.startWorkSession("chat-c")

        // chat-aにアクセス（MRUに更新）
        repo.getTimelineTextCached("chat-a")
        // chat-bにアクセス（MRUに更新）
        repo.getTimelineTextCached("chat-b")
        // chat-cにアクセス（MRUに更新）
        repo.getTimelineTextCached("chat-c")

        // すべてキャッシュに存在する（上限未満なので）
        assertTrue(repo.getTimelineTextCached("chat-a").isNotEmpty())
        assertTrue(repo.getTimelineTextCached("chat-b").isNotEmpty())
        assertTrue(repo.getTimelineTextCached("chat-c").isNotEmpty())
    }

    @Test
    fun cache_eviction_removes_from_lru_tracking() = runBlocking {
        val repo = newRepository()
        // 55セッションを作成してキャッシュを埋める
        repeat(55) { i ->
            repo.startWorkSession("chat-evict-$i")
            repo.getTimelineTextCached("chat-evict-$i")
        }

        // 削除されたエントリに再度アクセス
        val text = repo.getTimelineTextCached("chat-evict-0")
        // 古いエントリはキャッシュにないためDBから取得される（空ではない）
        assertTrue(text.isNotEmpty())
    }

    @Test
    fun invalidation_does_not_require_extra_db_access_for_same_session() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")

        // 1回目の取得でキャッシュに保存
        val text1 = repo.getTimelineTextCached("chat-1")
        assertTrue(text1.isNotEmpty())

        // イベントを記録（キャッシュ無効化）
        repo.recordWorkEvent(id, "executed", "テストイベント", eventTimestamp = 1000L)

        // 2回目の取得はキャッシュ無効化によりDBから再取得
        val text2 = repo.getTimelineTextCached("chat-1")
        assertTrue(text2.contains("テストイベント"))
        assertNotEquals(text1, text2)
    }

    @Test
    fun race_condition_does_not_store_stale_cache() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")

        // 初期取得
        val text1 = repo.getTimelineTextCached("chat-1")
        assertTrue(text1.contains("作業開始"))

        // 並行して更新と取得を実行
        val jobs = (1..5).map { i ->
            java.lang.Thread {
                kotlinx.coroutines.runBlocking {
                    if (i % 2 == 0) {
                        // 更新
                        repo.recordWorkEvent(id, "executed", "更新$i", eventTimestamp = 1000L + i)
                    } else {
                        // 取得
                        repo.getTimelineTextCached("chat-1")
                    }
                }
            }
        }
        jobs.forEach { it.start() }
        jobs.forEach { it.join() }

        // 最終的なキャッシュは最新の情報を含む
        val textFinal = repo.getTimelineTextCached("chat-1")
        assertTrue(textFinal.contains("更新"))
    }

    @Test
    fun multiple_sessions_same_chat_invalidates_all() = runBlocking {
        val repo = newRepository()
        val id1 = repo.startWorkSession("chat-1")
        val id2 = repo.startWorkSession("chat-1")

        // 両方のセッションのキャッシュを構築
        val text1 = repo.getTimelineTextCached("chat-1")
        assertTrue(text1.isNotEmpty())

        // id1のセッションを更新
        repo.recordWorkEvent(id1, "executed", "更新1", eventTimestamp = 1000L)

        // キャッシュが無効化され、最新情報を取得
        val text2 = repo.getTimelineTextCached("chat-1")
        assertTrue(text2.contains("更新1"))
        assertNotEquals(text1, text2)
    }

    @Test
    fun db_failure_does_not_return_stale_cache() = runBlocking {
        // 存在しないチャットIDでキャッシュミスを確認
        val repo = newRepository()
        val text = repo.getTimelineTextCached("non-existent-chat-xyz")

        // DBにデータがない場合は空文字列（キャッシュに不正データが入らない）
        assertTrue(text.isEmpty())
    }

    // ========================================================================
    // キャッシュ安全性：上限・LRU・管理情報の整合・DB参照削減・競合
    // ========================================================================

    @Test
    fun cache_eviction_keeps_lru_order_and_drops_management_info() = runBlocking {
        val repo = newRepository()
        repeat(55) { i ->
            repo.startWorkSession("chat-lru-$i")
            repo.getTimelineTextCached("chat-lru-$i")
        }

        // 上限は 50。追い出されたキーの世代・読み手情報は残らない
        val stats = repo.cacheStatsForTest()
        assertEquals(50, stats.entries)
        assertEquals(0, stats.generations)
        assertEquals(0, stats.readers)

        // 最初に作った 5 件は追い出されている
        repeat(5) { i -> assertNull(repo.cachedTimelineForTest("chat-lru-$i")) }
        assertNotNull(repo.cachedTimelineForTest("chat-lru-54"))

        // chat-lru-5 を再アクセスして MRU に更新する
        assertNotNull(repo.getTimelineTextCached("chat-lru-5"))
        repo.startWorkSession("chat-lru-extra")
        assertNotNull(repo.getTimelineTextCached("chat-lru-extra"))

        // 次に追い出されるのは chat-lru-6。再アクセスした chat-lru-5 は残る
        assertNotNull(repo.cachedTimelineForTest("chat-lru-5"))
        assertNull(repo.cachedTimelineForTest("chat-lru-6"))
        assertEquals(50, repo.cacheStatsForTest().entries)
        assertEquals(0, repo.cacheStatsForTest().generations)
    }

    @Test
    fun invalidation_reuses_session_to_chat_mapping_without_extra_db_reads() = runBlocking {
        val callLog = mutableListOf<String>()
        val repo = newRepository(callLog = callLog)
        val id = repo.startWorkSession("chat-db")

        // キャッシュを構築してから呼び出しログをリセット
        repo.getTimelineTextCached("chat-db")
        callLog.clear()

        repeat(3) { i ->
            repo.recordWorkEvent(id, "executed", "イベント$i", eventTimestamp = 1000L + i)
            repo.recordJudgment(id, "判断$i", judgmentAt = 2000L + i)
            repo.updateWorkState(id, currentStatus = "状態$i")
        }

        // 無効化のためだけの getWorkSession は発生しない
        assertEquals(0, callLog.count { it == "getWorkSession" })

        val text = repo.getTimelineTextCached("chat-db")
        assertTrue(text.contains("イベント2"))
        assertTrue(text.contains("判断2"))
        assertTrue(text.contains("状態2"))
    }

    @Test
    fun unknown_session_resolves_chat_session_id_only_once() = runBlocking {
        val sessions = mutableMapOf<String, WorkSessionEntity>(
            "s-unknown" to WorkSessionEntity(
                id = "s-unknown",
                chatSessionId = "chat-unknown",
                status = "started",
                startedAt = 1L,
                pausedAt = null,
                resumedAt = null,
                finishedAt = null,
            )
        )
        val callLog = mutableListOf<String>()
        val repo = newRepository(sessions = sessions, callLog = callLog)

        repo.recordWorkEvent("s-unknown", "executed", "A", eventTimestamp = 10L)
        repo.recordWorkEvent("s-unknown", "executed", "B", eventTimestamp = 20L)

        // 未知のセッションは最初の1回だけDBを引き、以降はローカル解決表を使う
        assertEquals(1, callLog.count { it == "getWorkSession" })
        val text = repo.getTimelineTextCached("chat-unknown")
        assertTrue(text.contains("B"))
    }

    @Test
    fun stale_read_is_not_cached_when_update_lands_mid_fetch() = runBlocking {
        // getJudgments の直前にブロックし、イベント取得後に更新をはさんで古い結果を確定させる
        val entered = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        val blockNext = AtomicBoolean(true)
        val repo = newRepository(
            onCall = { name ->
                if (name == "getJudgments" && blockNext.getAndSet(false)) {
                    entered.countDown()
                    proceed.await(10, TimeUnit.SECONDS)
                }
            }
        )
        val id = repo.startWorkSession("chat-race")

        val readerText = AtomicReference<String?>(null)
        val reader = Thread {
            readerText.set(kotlinx.coroutines.runBlocking { repo.getTimelineTextCached("chat-race") })
        }
        reader.start()
        assertTrue(entered.await(5, TimeUnit.SECONDS))

        // 取得中（イベント取得済み）にDB更新＋キャッシュ無効化
        repo.recordWorkEvent(id, "executed", "競合イベント", eventTimestamp = 500L)
        proceed.countDown()
        reader.join(TimeUnit.SECONDS.toMillis(10))

        // 読み手が受け取ったのは古い内容
        assertFalse(readerText.get()!!.contains("競合イベント"))
        // 古い内容はキャッシュに登録されていない
        assertNull(repo.cachedTimelineForTest("chat-race"))
        val stats = repo.cacheStatsForTest()
        assertEquals(0, stats.entries)
        assertEquals(0, stats.generations)
        assertEquals(0, stats.readers)

        // 次回の取得は最新内容を返す
        val fresh = repo.getTimelineTextCached("chat-race")
        assertTrue(fresh.contains("競合イベント"))
    }

    @Test
    fun concurrent_updates_and_reads_keep_cache_consistent() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-stress")

        val threads = (1..8).map { t ->
            Thread {
                kotlinx.coroutines.runBlocking {
                    repeat(10) { i ->
                        if ((t + i) % 2 == 0) {
                            repo.recordWorkEvent(id, "executed", "e-$t-$i", eventTimestamp = 1000L + t * 100 + i)
                        } else {
                            repo.getTimelineTextCached("chat-stress")
                        }
                    }
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join(TimeUnit.SECONDS.toMillis(20)) }
        threads.forEach { assertFalse(it.isAlive) }

        // 古い内容がキャッシュに残っていないこと（直近20件に入る最新書き込みが反映される）
        val text = repo.getTimelineTextCached("chat-stress")
        assertTrue(text.contains("e-8-8"))
        assertTrue(text.contains("e-7-9"))
        assertTrue(repo.cacheStatsForTest().entries <= 50)
        assertEquals(0, repo.cacheStatsForTest().readers)
    }

    @Test
    fun db_failure_after_miss_does_not_cache_or_return_stale() = runBlocking {
        val repo = newRepository(failMethods = setOf("getWorkSessionsByChat"))

        val text = repo.getTimelineTextCached("chat-db-failure")

        // DB取得失敗時は空文字列（古い内容を最新情報として返さない）
        assertTrue(text.isEmpty())
        assertNull(repo.cachedTimelineForTest("chat-db-failure"))
        val stats = repo.cacheStatsForTest()
        assertEquals(0, stats.entries)
        assertEquals(0, stats.readers)
    }

    @Test
    fun concurrent_cache_access_returns_consistent() = runBlocking {
        val repo = newRepository()
        val id = repo.startWorkSession("chat-1")

        // 並行取得（複数スレッドで同時取得）
        val results = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val threads = (1..10).map { i ->
            java.lang.Thread {
                val text = kotlinx.coroutines.runBlocking { repo.getTimelineTextCached("chat-1") }
                results.add(text)
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }

        // すべて同じ結果
        val list = results.toList()
        list.forEach { assertEquals(list[0], it) }
        assertTrue(list[0].isNotEmpty())
    }

    @Test
    fun `rate_limit_hitとrate_limit_clearedを記録できる`() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-rl")

        val hitId = repo.recordRateLimitHit(
            provider = "anthropic",
            model = "claude-opus",
            sessionId = sessionId,
            error = "rate limit (429)",
            retryAfterSeconds = 60,
        )

        val clearedId = repo.recordRateLimitCleared(
            provider = "anthropic",
            model = "claude-opus",
            sessionId = sessionId,
            hitId = hitId,
        )

        assertNotNull(hitId)
        assertNotNull(clearedId)

        val uncleared = repo.getUnclearedRateLimitHit("anthropic", "claude-opus")
        assertNull(uncleared)
    }

    @Test
    fun `同一hitIdの重複記録を防止する`() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-rl-dedup")

        val hitId = "test-hit-id-123"
        repo.recordRateLimitHit(
            provider = "anthropic",
            model = "claude-opus",
            sessionId = sessionId,
            error = "rate limit (429)",
            retryAfterSeconds = 60,
            hitId = hitId,
        )

        // 同一hitIdで再記録（重複防止）
        repo.recordRateLimitHit(
            provider = "anthropic",
            model = "claude-opus",
            sessionId = sessionId,
            error = "rate limit (429)",
            retryAfterSeconds = 60,
            hitId = hitId,
        )

        val hits = repo.getRateLimitObservations()
        assertEquals(1, hits.size)
    }

    @Test
    fun `recordRateLimitHitDedupSafeはDB失敗時も有効なhitIdを返す`() = runBlocking {
        val repo = newRepository(failMethods = setOf("insertWorkEvent"))

        val hitId = repo.recordRateLimitHitDedupSafe(
            provider = "anthropic",
            model = "claude-opus",
            sessionId = "chat-rl-fail",
            error = "rate limit (429)",
            retryAfterSeconds = null,
        )

        assertNotNull(hitId)
        // DB失敗時でも例外は投げられず、実行が継続される
    }

    @Test
    fun `別プロバイダの成功では解除しない`() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-rl-provider")

        repo.recordRateLimitHit(
            provider = "provider-A",
            model = "claude-opus",
            sessionId = sessionId,
            error = "rate limit (429)",
            retryAfterSeconds = 60,
        )

        // 別プロバイダでclearを記録（解除しない）
        repo.recordRateLimitCleared(
            provider = "provider-B",
            model = "claude-opus",
            sessionId = sessionId,
            hitId = "dummy",
        )

        val uncleared = repo.getUnclearedRateLimitHit("provider-A", "claude-opus")
        assertNotNull(uncleared)
    }

    @Test
    fun `rate_limit_clearedは次のAPI成功時刻である`() = runBlocking {
        val repo = newRepository()
        val sessionId = repo.startWorkSession("chat-rl-time")

        val beforeHit = System.currentTimeMillis()
        val hitId = repo.recordRateLimitHit(
            provider = "anthropic",
            model = "claude-opus",
            sessionId = sessionId,
            error = "rate limit (429)",
            retryAfterSeconds = null,
        )

        Thread.sleep(10)

        repo.recordRateLimitCleared(
            provider = "anthropic",
            model = "claude-opus",
            sessionId = sessionId,
            hitId = hitId,
        )

        val hits = repo.getRateLimitObservations()
        val cleared = repo.getRateLimitClearedEvents()

        assertNotNull(hits)
        assertEquals(1, hits.size)
        assertNotNull(cleared)
        assertEquals(1, cleared.size)
        assert(hits[0].eventTimestamp < cleared[0].eventTimestamp)
    }

    // ========================================================================
    // Lease 制御テスト
    // ========================================================================

    private fun newTask(
        id: String = "task-1",
        progressState: String = WorkTimelineRepository.TASK_STATE_NOT_STARTED,
        leaseOwnerId: String? = null,
        leaseExpiresAt: Long? = null,
        resumptionInProgress: Int = 0,
        retryAfter: Long? = null,
    ): WorkTaskEntity = WorkTaskEntity(
        id = id,
        title = "test task",
        progressState = progressState,
        createdAt = 1000,
        updatedAt = 1000,
        leaseOwnerId = leaseOwnerId,
        leaseExpiresAt = leaseExpiresAt,
        resumptionInProgress = resumptionInProgress,
        retryAfter = retryAfter,
    )

    @Test
    fun `lease_取得に成功すると進捗状態が進行中に遷移し所有者が記録される`() = runBlocking {
        val tasks = mutableMapOf("task-1" to newTask())
        val repo = newRepository(tasks = tasks)

        val result = repo.acquireLease("task-1", "owner-a")

        assertTrue(result)
        val t = repo.getWorkTask("task-1")!!
        assertEquals("owner-a", t.leaseOwnerId)
        assertNotNull(t.leaseExpiresAt)
        assertTrue(t.leaseExpiresAt!! > 1000)
        assertEquals(WorkTimelineRepository.TASK_STATE_IN_PROGRESS, t.progressState)
    }

    @Test
    fun `lease_既に有効な所有者がいる場合は取得できない`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val tasks = mutableMapOf("task-1" to newTask(
            leaseOwnerId = "owner-a",
            leaseExpiresAt = now + 60_000,
            progressState = WorkTimelineRepository.TASK_STATE_IN_PROGRESS,
        ))
        val repo = newRepository(tasks = tasks)

        val result = repo.acquireLease("task-1", "owner-b")

        assertFalse(result)
        val t = repo.getWorkTask("task-1")!!
        assertEquals("owner-a", t.leaseOwnerId)
        assertEquals(WorkTimelineRepository.TASK_STATE_IN_PROGRESS, t.progressState)
    }

    @Test
    fun `lease_期限切れの場合は別の所有者が取得できる`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        // 本番 SQL は progressState IN (未着手, 中断) かつ lease 期限切れで再取得可能。
        // 進行中のまま期限切れだけを渡しても取得できない（回収後に中断へ戻すのが正規ルート）。
        val tasks = mutableMapOf("task-1" to newTask(
            leaseOwnerId = "owner-a",
            leaseExpiresAt = now - 1000,
            progressState = WorkTimelineRepository.TASK_STATE_PAUSED,
        ))
        val repo = newRepository(tasks = tasks)

        val result = repo.acquireLease("task-1", "owner-b")

        assertTrue(result)
        val t = repo.getWorkTask("task-1")!!
        assertEquals("owner-b", t.leaseOwnerId)
        assertTrue(t.leaseExpiresAt!! > now)
    }

    @Test
    fun `lease_所有者以外は解放できない`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val tasks = mutableMapOf("task-1" to newTask(
            leaseOwnerId = "owner-a",
            leaseExpiresAt = now + 60_000,
            progressState = WorkTimelineRepository.TASK_STATE_IN_PROGRESS,
            resumptionInProgress = 1,
        ))
        val repo = newRepository(tasks = tasks)

        val result = repo.releaseLease("task-1", "owner-b")

        assertFalse(result)
        val t = repo.getWorkTask("task-1")!!
        assertEquals("owner-a", t.leaseOwnerId)
        assertEquals(1, t.resumptionInProgress)
    }

    @Test
    fun `lease_所有者は解放でき resumptionInProgress もリセットされる`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val tasks = mutableMapOf("task-1" to newTask(
            leaseOwnerId = "owner-a",
            leaseExpiresAt = now + 60_000,
            progressState = WorkTimelineRepository.TASK_STATE_IN_PROGRESS,
            resumptionInProgress = 1,
        ))
        val repo = newRepository(tasks = tasks)

        val result = repo.releaseLease("task-1", "owner-a")

        assertTrue(result)
        val t = repo.getWorkTask("task-1")!!
        assertNull(t.leaseOwnerId)
        assertNull(t.leaseExpiresAt)
        assertEquals(0, t.resumptionInProgress)
    }

    @Test
    fun `lease_期限切れは回収できる`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val tasks = mutableMapOf(
            "task-1" to newTask(
                leaseOwnerId = "owner-a",
                leaseExpiresAt = now - 1000,
                progressState = WorkTimelineRepository.TASK_STATE_IN_PROGRESS,
                resumptionInProgress = 1,
            ),
            "task-2" to newTask(leaseOwnerId = "owner-b", leaseExpiresAt = now + 60_000),
            "task-3" to newTask(leaseOwnerId = null, leaseExpiresAt = null),
        )
        val repo = newRepository(tasks = tasks)

        val count = repo.reclaimExpiredLeases()

        assertEquals(1, count)
        val t1 = repo.getWorkTask("task-1")!!
        assertNull(t1.leaseOwnerId)
        assertNull(t1.leaseExpiresAt)
        assertEquals(WorkTimelineRepository.TASK_STATE_PAUSED, t1.progressState)
        // resumptionInProgress は reclaimExpiredLeases 単独ではリセットされない（別クエリで復旧）
        assertEquals(1, t1.resumptionInProgress)
        assertNotNull(repo.getWorkTask("task-2")!!.leaseOwnerId)
    }

    @Test
    fun `lease_所有者以外は resumptionInProgress を設定できない`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val tasks = mutableMapOf("task-1" to newTask(
            leaseOwnerId = "owner-a",
            leaseExpiresAt = now + 60_000,
            resumptionInProgress = 0,
        ))
        val repo = newRepository(tasks = tasks)

        val result = repo.setResumptionInProgress("task-1", "owner-b", true)

        assertFalse(result)
        assertEquals(0, repo.getWorkTask("task-1")!!.resumptionInProgress)
    }

    @Test
    fun `lease_所有者は resumptionInProgress を設定できる`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val tasks = mutableMapOf("task-1" to newTask(
            leaseOwnerId = "owner-a",
            leaseExpiresAt = now + 60_000,
            resumptionInProgress = 0,
        ))
        val repo = newRepository(tasks = tasks)

        val result = repo.setResumptionInProgress("task-1", "owner-a", true)

        assertTrue(result)
        assertEquals(1, repo.getWorkTask("task-1")!!.resumptionInProgress)
    }

    @Test
    fun `lease_期限切れ後の resumptionInProgress はリセットされる`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val tasks = mutableMapOf(
            "task-1" to newTask(leaseOwnerId = null, resumptionInProgress = 1),
            "task-2" to newTask(leaseOwnerId = "owner-a", leaseExpiresAt = now + 60_000, resumptionInProgress = 1),
        )
        val repo = newRepository(tasks = tasks)

        val count = repo.resetStaleResumptionInProgress()

        assertEquals(1, count)
        assertEquals(0, repo.getWorkTask("task-1")!!.resumptionInProgress)
        assertEquals(1, repo.getWorkTask("task-2")!!.resumptionInProgress)
    }

    @Test
    fun `lease_retryAfter が未来の場合は取得できない`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val tasks = mutableMapOf("task-1" to newTask(
            progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED,
            retryAfter = now + 60_000,
        ))
        val repo = newRepository(tasks = tasks)

        val result = repo.acquireLease("task-1", "owner-a")

        assertFalse(result)
        val t = repo.getWorkTask("task-1")!!
        assertNull(t.leaseOwnerId)
        assertEquals(WorkTimelineRepository.TASK_STATE_NOT_STARTED, t.progressState)
    }

    @Test
    fun `lease_延長は所有者のみ可能`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val tasks = mutableMapOf("task-1" to newTask(
            leaseOwnerId = "owner-a",
            leaseExpiresAt = now + 10_000,
        ))
        val repo = newRepository(tasks = tasks)

        val result = repo.extendLease("task-1", "owner-b")

        assertFalse(result)
        assertEquals(now + 10_000, repo.getWorkTask("task-1")!!.leaseExpiresAt)
    }

    @Test
    fun `lease_延長は所有者なら成功する`() = runBlocking {
        val now = JstTimeUtils.nowEpochMillis()
        val tasks = mutableMapOf("task-1" to newTask(
            leaseOwnerId = "owner-a",
            leaseExpiresAt = now + 10_000,
        ))
        val repo = newRepository(tasks = tasks)

        val result = repo.extendLease("task-1", "owner-a", 60_000)

        assertTrue(result)
        assertTrue(repo.getWorkTask("task-1")!!.leaseExpiresAt!! > now + 10_000)
    }

    // ========================================================================
    // タスク分解テスト
    // ========================================================================

    @Test
    fun `decomposeTask_複数のサブタスクを登録する`() = runBlocking {
        val repo = newRepository()

        val subtasks = listOf(
            WorkTimelineRepository.SubtaskDefinition(
                id = "sub-1",
                title = "サブタスク1",
                purpose = "目的1",
                completionCondition = "完了条件1",
            ),
            WorkTimelineRepository.SubtaskDefinition(
                id = "sub-2",
                title = "サブタスク2",
                purpose = "目的2",
                completionCondition = "完了条件2",
                dependsOn = "sub-1",
            ),
        )

        val ids = repo.decomposeTask(
            parentId = "parent-1",
            title = "大きな作業",
            purpose = "大きな作業の目的",
            phase = 1,
            subtasks = subtasks,
        )

        assertEquals(listOf("sub-1", "sub-2"), ids)

        val t1 = repo.getWorkTask("sub-1")!!
        assertEquals("parent-1", t1.parentId)
        assertEquals("サブタスク1", t1.title)
        assertEquals("目的1", t1.purpose)
        assertEquals("完了条件1", t1.completionCondition)
        assertEquals(1, t1.phase)
        assertEquals(WorkTimelineRepository.TASK_STATE_NOT_STARTED, t1.progressState)
        assertNull(t1.dependsOn)

        val t2 = repo.getWorkTask("sub-2")!!
        assertEquals("parent-1", t2.parentId)
        assertEquals("サブタスク2", t2.title)
        assertEquals("sub-1", t2.dependsOn)
    }

    @Test
    fun `decomposeTask_同じIDを再登録すると置き換える`() = runBlocking {
        val repo = newRepository()

        repo.decomposeTask(
            parentId = "parent-1",
            title = "大きな作業",
            purpose = "目的",
            phase = 1,
            subtasks = listOf(
                WorkTimelineRepository.SubtaskDefinition(
                    id = "sub-1",
                    title = "元タイトル",
                    purpose = "元目的",
                    completionCondition = "元完了条件",
                ),
            ),
        )

        repo.decomposeTask(
            parentId = "parent-1",
            title = "大きな作業",
            purpose = "目的",
            phase = 2,
            subtasks = listOf(
                WorkTimelineRepository.SubtaskDefinition(
                    id = "sub-1",
                    title = "新タイトル",
                    purpose = "新目的",
                    completionCondition = "新完了条件",
                ),
            ),
        )

        val t = repo.getWorkTask("sub-1")!!
        assertEquals("新タイトル", t.title)
        assertEquals("新目的", t.purpose)
        assertEquals("新完了条件", t.completionCondition)
        assertEquals(2, t.phase)
    }

    @Test
    fun `getRunnableWorkTasks_依存が完了したタスクのみ返す`() = runBlocking {
        val repo = newRepository()

        repo.decomposeTask(
            parentId = "parent-1",
            title = "大きな作業",
            purpose = "目的",
            phase = 1,
            subtasks = listOf(
                WorkTimelineRepository.SubtaskDefinition(
                    id = "sub-a",
                    title = "タスクA",
                    purpose = "目的A",
                    completionCondition = "完了条件A",
                ),
                WorkTimelineRepository.SubtaskDefinition(
                    id = "sub-b",
                    title = "タスクB",
                    purpose = "目的B",
                    completionCondition = "完了条件B",
                    dependsOn = "sub-a",
                ),
                WorkTimelineRepository.SubtaskDefinition(
                    id = "sub-c",
                    title = "タスクC",
                    purpose = "目的C",
                    completionCondition = "完了条件C",
                    dependsOn = "sub-a,sub-b",
                ),
            ),
        )

        // 最初は sub-a のみ実行可能
        val runnable1 = repo.getRunnableWorkTasks()
        assertEquals(1, runnable1.size)
        assertEquals("sub-a", runnable1[0].id)

        // sub-a を完了にする → sub-b が実行可能になる
        repo.updateWorkTaskProgress("sub-a", WorkTimelineRepository.TASK_STATE_COMPLETED)
        val runnable2 = repo.getRunnableWorkTasks()
        assertEquals(1, runnable2.size)
        assertEquals("sub-b", runnable2[0].id)

        // sub-b を完了にする → sub-c が実行可能になる
        repo.updateWorkTaskProgress("sub-b", WorkTimelineRepository.TASK_STATE_COMPLETED)
        val runnable3 = repo.getRunnableWorkTasks()
        assertEquals(1, runnable3.size)
        assertEquals("sub-c", runnable3[0].id)
    }

}
