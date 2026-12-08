package com.androidharness.app.data

import com.androidharness.app.data.db.ErrorRecordEntity
import com.androidharness.app.data.db.HarnessDao
import kotlinx.coroutines.runBlocking
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test

/** T4: 過去の失敗の取り出しと、完了時の解決済み化。 */
class ErrorRecordLessonsTest {

    private fun record(id: String, cls: ErrorClass, taskId: String? = null, resolvedAt: Long? = null) =
        ErrorRecordEntity(id = id, occurredAt = 0, recordAt = 0, taskId = taskId, stage = "実行",
            errorClass = cls.name, message = "msg-$id", resolvedAt = resolvedAt)

    private fun dao(rows: List<ErrorRecordEntity>, resolved: MutableList<String>): HarnessDao =
        Proxy.newProxyInstance(HarnessDao::class.java.classLoader, arrayOf(HarnessDao::class.java)) { _, m, args ->
            when (m.name) {
                "getErrorRecords" -> rows.take(args!![0] as Int)
                "getErrorRecordsByTask" -> rows.filter { it.taskId == args!![0] }
                "markErrorRecordResolved" -> { resolved += args!![0] as String; Unit }
                else -> throw AssertionError("想定外の DAO 呼び出し: ${m.name}")
            }
        } as HarnessDao

    @Test
    fun lessonsAreOnlyOutcomeFailuresNewestFirstAndLimited() = runBlocking {
        val rows = listOf(
            record("v1", ErrorClass.VERIFICATION_FAILED),
            record("rl", ErrorClass.RATE_LIMIT),
            record("net", ErrorClass.NETWORK_ERROR),
            record("api", ErrorClass.API_ERROR),
            record("t1", ErrorClass.TASK_FAILED),
            record("b1", ErrorClass.BUILD_FAILED),
            record("v2", ErrorClass.VERIFICATION_FAILED),
        )
        val repo = ErrorRecordRepository(dao(rows, mutableListOf()))
        assertEquals(listOf("v1", "t1", "b1", "v2"), repo.recentLessons(5).map { it.id })
        assertEquals(listOf("v1", "t1"), repo.recentLessons(2).map { it.id })
    }

    @Test
    fun completingATaskResolvesOnlyItsUnresolvedErrors() = runBlocking {
        val rows = listOf(
            record("a1", ErrorClass.VERIFICATION_FAILED, taskId = "a"),
            record("a2", ErrorClass.VERIFICATION_FAILED, taskId = "a", resolvedAt = 5),
            record("b1", ErrorClass.VERIFICATION_FAILED, taskId = "b"),
        )
        val resolved = mutableListOf<String>()
        ErrorRecordRepository(dao(rows, resolved)).resolveTaskErrors("a", "検証に合格して完了")
        assertEquals(listOf("a1"), resolved)
    }
}
