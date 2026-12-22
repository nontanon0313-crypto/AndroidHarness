package com.androidharness.app.agent

import com.androidharness.app.data.db.OutcomeEventEntity

/** 評価基盤（12/22）：作業の確認の結果を outcome_events に残す（追加だけ。後から書き換えない）。 */
object OutcomeRecorder {
    suspend fun record(taskId: String, sessionId: String?, model: String?, spec: TaskVerificationSpec, result: TaskVerificationResult,
                       tampered: Boolean, now: Long = System.currentTimeMillis()) {
        val dao = com.androidharness.app.automation.KnowledgeBase.dao ?: return
        dao.insertOutcomeEvent(build(taskId, sessionId, model, spec, result, tampered, now))
    }

    /** 純粋な組み立て（試験用）。details は check と同じ順に「合格: …」「不合格: …」。 */
    fun build(taskId: String, sessionId: String?, model: String?, spec: TaskVerificationSpec, result: TaskVerificationResult,
              tampered: Boolean, now: Long): OutcomeEventEntity {
        val pass = result.details.map { it.startsWith("合格") }
        val fileIdx = spec.checks.indices.filter { spec.checks[it].type != CompletionVerifier.COMMAND }
        val impl = if (fileIdx.isEmpty()) null else fileIdx.all { pass.getOrElse(it) { false } }
        return OutcomeEventEntity(id = "o-$taskId-$now", taskId = taskId, sessionId = sessionId, at = now, model = model,
            selfReported = true, implConfirmed = impl, verified = result.passed, purposeConfirmed = null,
            checksTotal = spec.checks.size, checksPassed = pass.count { it }, tampered = tampered)
    }
}
