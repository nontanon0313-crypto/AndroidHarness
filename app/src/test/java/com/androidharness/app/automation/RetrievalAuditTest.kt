package com.androidharness.app.automation

import com.androidharness.app.data.db.ErrorRecordEntity
import com.androidharness.app.data.db.ExperienceEntity
import com.androidharness.app.data.db.KnowledgeEntity
import com.androidharness.app.data.db.RetrievalEntity
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class RetrievalAuditTest {
    private fun exp(id: String, task: String, at: Long) = ExperienceEntity(id, task, null, "CODE", "t", null, 1, 1, 0, "FAIL", false, null, null, null, at)
    private fun err(task: String, at: Long) = ErrorRecordEntity(id = "e-$task-$at", occurredAt = at, recordAt = at, taskId = task, stage = "x",
        errorClass = "VERIFICATION_FAILED", message = "確認の命令が失敗")
    private fun k(id: String, at: Long, text: String, cond: String, ev: String) = KnowledgeEntity(id, "PITFALL", text, cond, ev, "INFERRED",
        0.3, 0, 0, null, "ACTIVE", at, at)
    // 対照群（id の hash で 4 件に 1 件）に当たらない作業の id を選ぶ
    private fun treated(prefix: String) = (0..50).map { "$prefix$it" }.first { !Evaluation.isControl(it) }

    @Test fun missWhenWordsDoNotMatch() {
        val a = treated("a"); val b = treated("b")
        val know = listOf(k("k1", 200, "リースの期限切れで同じ処理が二重に動いた", "CODE lease", "x1"))
        val rets = listOf(RetrievalEntity("r1", b, "種類=CODE タスクの再開処理を直す", "k9:KEYWORD", "", "k9:KEYWORD", null, 300))
        val r = RetrievalAudit.analyze(know, listOf(exp("x1", a, 150)), listOf(err(a, 100), err(b, 400)), rets, 0.12, 1000)
        val n = r["needed"]!!
        assertEquals(1, n["cases"]!!.jsonPrimitive.int)
        assertEquals(1, n["classes"]!!.jsonObject["語が一致せず文も似ていない"]!!.jsonPrimitive.int)
    }

    @Test fun knowledgeCreatedAfterTheFailureIsNotCounted() {
        val a = treated("a"); val b = treated("b")
        val know = listOf(k("k1", 500, "x", "CODE", "x1"))
        val r = RetrievalAudit.analyze(know, listOf(exp("x1", a, 150)), listOf(err(a, 100), err(b, 400)), emptyList(), 0.12, 1000)
        assertEquals(0, r["needed"]!!["cases"]!!.jsonPrimitive.int)
        assertEquals(1, r["needed"]!!["notStored"]!!.jsonPrimitive.int)
    }

    @Test fun injectedButFailedAgain() {
        val a = treated("a"); val b = treated("b")
        val know = listOf(k("k1", 200, "x", "CODE", "x1"))
        val rets = listOf(RetrievalEntity("r1", b, "種類=CODE y", "k1:KEYWORD", "", "k1:KEYWORD", null, 300))
        val r = RetrievalAudit.analyze(know, listOf(exp("x1", a, 150)), listOf(err(a, 100), err(b, 400)), rets, 0.12, 1000)
        assertEquals(1, r["needed"]!!["classes"]!!.jsonObject["渡したのに同じ失敗"]!!.jsonPrimitive.int)
    }
}
