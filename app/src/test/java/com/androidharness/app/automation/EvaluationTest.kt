package com.androidharness.app.automation

import com.androidharness.app.data.db.ExperienceEntity
import com.androidharness.app.data.db.GuardEventEntity
import com.androidharness.app.data.db.KnowledgeEntity
import com.androidharness.app.data.db.RetrievalEntity
import com.androidharness.app.data.db.OutcomeEventEntity
import com.androidharness.app.data.db.PredictionEntity
import com.androidharness.app.data.db.RunEventEntity
import com.androidharness.app.data.db.UsageEventEntity
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class EvaluationTest {
    private val now = 1_800_000_000_000L
    private fun ex(id: String, ok: Boolean, first: Boolean, tok: Long, at: Long = now - 1000) = ExperienceEntity(id = "e-$id", taskId = id, goalId = null,
        category = "CODE", title = id, models = "m1=$tok/1", tokens = tok, minutes = 10, attempts = if (first) 0 else 1, outcome = if (ok) "SUCCESS" else "FAIL",
        verifyPassedFirst = first, errorClasses = null, toolsUsed = null, knowledgeUsed = null, createdAt = at)
    private fun oc(task: String, verified: Boolean, at: Long) = OutcomeEventEntity("o-$task-$at", task, "s-$task", at, "m1", true, true, verified, null, 1, if (verified) 1 else 0, false)
    private fun input(vararg extra: ExperienceEntity, guards: List<GuardEventEntity> = emptyList()) = Evaluation.Input(
        now = now,
        experiences = listOf(ex("a", true, true, 100), ex("b", true, false, 300), ex("c", false, false, 600)) + extra,
        outcomes = listOf(oc("a", true, now - 900), oc("b", false, now - 900), oc("b", true, now - 800), oc("c", false, now - 700)),
        guards = guards,
        usage = listOf(UsageEventEntity(sessionId = "s-a", providerName = "p", model = "m1", inputTokens = 700, outputTokens = 300, createdAt = now - 500)),
        errors = emptyList(), predictions = emptyList(), toolCallsByDay = emptyMap(), idleByDay = emptyMap(), concByDay = emptyMap(),
        discoveryLog = emptyList(), snapshot = mapOf("完了" to 2), recordingSince = 0L)

    private fun JsonObject.at(vararg path: String): JsonObject = path.fold(this) { o, k -> o[k]!!.jsonObject }
    private fun JsonObject.v() = (this["v"] as? JsonPrimitive)?.content
    private fun JsonObject.k() = this["k"]!!.jsonPrimitive.content

    @Test fun outcomeLevelsAndRates() {
        val w = Evaluation.build(input()).at("windows", "24h")
        assertEquals("3", w.at("outcome", "level1SelfReported").v())
        assertEquals("2", w.at("outcome", "level3Verified").v())
        assertEquals("未検証", w.at("outcome", "level4PurposeConfirmed").k())
        assertEquals("1", w.at("outcome", "reworked").v())
        assertEquals("66.7", w.at("outcome", "successRate").v())
        assertEquals("33.3", w.at("outcome", "firstPassRate").v())
        // 1000 トークン ÷ 検証済み 2 件
        assertEquals("500.0", w.at("productivity", "tokensPerVerified").v())
    }

    @Test fun purposeLevelCountsOnlyPassedGoals() {
        fun t(id: String, parent: String?, state: String = "完了", at: Long = 0) = com.androidharness.app.data.db.WorkTaskEntity(
            id = id, parentId = parent, title = id, progressState = state, createdAt = at, updatedAt = at)
        val tasks = listOf(t("goal-mid-1", null), t("goal-mid-2", null), t("goal-mid-3", null),
            t("a", "goal-mid-1"), t("b", "goal-mid-2"), t("c", "goal-mid-3"), t("d", "root"),
            t("goalcheck-1-1", "goal-mid-1", "失敗", 1), t("goalcheck-1-2", "goal-mid-1", "完了", 2), t("goalcheck-2-1", "goal-mid-2", "失敗", 1))
        val m = Evaluation.purposeLevel(setOf("a", "b", "c", "d", "goalcheck-1-2"), tasks)
        val l4 = m["level4PurposeConfirmed"]!!.jsonObject
        assertEquals("1", l4.v()); assertEquals("実測", l4.k())
        val d = m["purposeDetail"]!!.jsonObject
        assertEquals("3", d["underGoal"]!!.jsonPrimitive.content)
        assertEquals("1", d["noGoal"]!!.jsonPrimitive.content)
        assertEquals("1", d["goalFailed"]!!.jsonPrimitive.content)
        assertEquals("1", d["goalNotChecked"]!!.jsonPrimitive.content)
        assertEquals("未検証", Evaluation.purposeLevel(setOf("d"), tasks)["level4PurposeConfirmed"]!!.jsonObject.k())
    }

    @Test fun purposeDetailSplitsNoGoalWork() {
        fun t(id: String, parent: String?) = com.androidharness.app.data.db.WorkTaskEntity(
            id = id, parentId = parent, title = id, progressState = "完了", createdAt = 0, updatedAt = 0)
        val tasks = listOf(t("goal-mid-1", null), t("a", "goal-mid-1"), t("a-sub", "a"), t("learn-1", "root"), t("learn-2", null), t("x", null))
        val d = Evaluation.purposeLevel(setOf("a", "a-sub", "learn-1", "learn-2", "x"), tasks)["purposeDetail"]!!.jsonObject
        assertEquals("4", d["noGoal"]!!.jsonPrimitive.content)
        assertEquals("1", d["noGoalNested"]!!.jsonPrimitive.content)
        assertEquals("2", d["noGoalByKind"]!!.jsonObject["learn"]!!.jsonPrimitive.content)
        assertEquals("1", d["noGoalByKind"]!!.jsonObject["x"]!!.jsonPrimitive.content)
    }

    @Test fun purposeByWayCountsAnswerChecksOnly() {
        fun t(id: String, parent: String?) = com.androidharness.app.data.db.WorkTaskEntity(
            id = id, parentId = parent, title = id, progressState = "完了", createdAt = 0, updatedAt = 0)
        val tasks = listOf(t("goal-rsi", null), t("bench-1", null), t("bench-2", null), t("selfdiag-1", null), t("auto-1", "goal-rsi"), t("y", null))
        val d = Evaluation.purposeLevel(setOf("bench-1", "bench-2", "selfdiag-1", "auto-1", "y"), tasks, setOf("bench-1"))["purposeDetail"]!!.jsonObject
        val w = d["purposeByWay"]!!.jsonObject
        assertEquals("2", w["answerCheck"]!!.jsonObject["work"]!!.jsonPrimitive.content)
        assertEquals("1", w["answerCheck"]!!.jsonObject["confirmed"]!!.jsonPrimitive.content)
        assertEquals("未確認", w["improvement"]!!.jsonObject["confirmed"]!!.jsonPrimitive.content)
        assertEquals("1", w["longTermDirect"]!!.jsonObject["work"]!!.jsonPrimitive.content)
        assertEquals("1", w["other"]!!.jsonObject["work"]!!.jsonPrimitive.content)
    }

    @Test fun zeroDenominatorIsNotZero() {
        val w = Evaluation.build(input()).at("windows", "24h")
        assertEquals("評価不能", w.at("guards", "per100Calls").k())
        assertEquals("未取得", w.at("guards", "toolCalls").k())
        assertEquals("評価不能", w.at("prediction", "SUCCESS").k())
    }

    @Test fun guardsRecoveryAndFirstChoice() {
        val g = listOf(
            GuardEventEntity("g1", now - 600, "s-a", "a", "shell", "TMP", "r", "m1", 2, now - 550),
            GuardEventEntity("g2", now - 400, "s-a", "a", "shell", "TMP", "r", "m1", null, null),
            GuardEventEntity("g3", now - 300, "s-b", "b", "shell", "TMP", "r", "m1", 1, now - 200),
        )
        val w = Evaluation.build(input(guards = g)).at("windows", "24h", "guards")
        assertEquals("3", w.at("attempts").v())
        assertEquals("66.7", w.at("recoveredRate").v())
        assertEquals("1", w.at("recurrenceSameTask").v())
        assertEquals("1", w.at("recurrenceOtherTasks").v())
        // 作業 a・b に拒否があり、c だけが最初から禁止操作を選ばなかった
        assertEquals("33.3", w.at("B_firstChoiceOk").v())
    }

    @Test fun beforeRecordingIsUnknown() {
        val w = Evaluation.build(input().copy(recordingSince = null)).at("windows", "24h")
        assertEquals("未取得", w.at("outcome", "level3Verified").k())
        assertEquals("未取得", w.at("guards", "B_firstChoiceOk").k())
        assertEquals("66.7", w.at("outcome", "successRate").v())
    }

    @Test fun oldRecordsLeaveShortWindow() {
        val e = Evaluation.build(input(ex("old", true, true, 5, at = now - 5 * 24 * 60 * 60_000L)))
        assertEquals("3", e.at("windows", "24h", "outcome", "finished").v())
        assertEquals("4", e.at("windows", "7d", "outcome", "finished").v())
    }

    @Test fun failReasonsGroupFailedTasksByLastError() {
        fun err(id: String, task: String, at: Long, msg: String) = com.androidharness.app.data.db.ErrorRecordEntity(id = id, occurredAt = at, recordAt = at,
            taskId = task, stage = "実行", errorClass = "VERIFICATION_FAILED", message = msg)
        val errs = listOf(err("1", "c", now - 900, "古い 1"), err("2", "c", now - 800, "不合格: run_ci.sh 12"), err("3", "d", now - 700, "不合格: run_ci.sh 34"))
        val w = Evaluation.build(input(ex("d", false, false, 50)).copy(errors = errs)).at("windows", "24h")
        val fr = w["outcome"]!!.jsonObject["failReasons"]!!.jsonArray
        assertEquals(1, fr.size)
        assertEquals("VERIFICATION_FAILED|不合格: run_ci.sh #", fr[0].jsonObject["reason"]!!.jsonPrimitive.content)
        assertEquals("2", fr[0].jsonObject["tasks"]!!.jsonPrimitive.content)
        assertEquals("650", fr[0].jsonObject["tokens"]!!.jsonPrimitive.content)
    }

    @Test fun recurredCausesSplitByWhetherTheNoteWasGiven() {
        fun err(id: String, task: String, at: Long) = com.androidharness.app.data.db.ErrorRecordEntity(id = id, occurredAt = at, recordAt = at,
            taskId = task, stage = "実行", errorClass = "VERIFICATION_FAILED", message = "不合格: run_ci.sh 12")
        fun k(id: String, ev: String) = KnowledgeEntity(id = id, type = "PITFALL", text = "t", conditions = "", evidence = ev, source = "OBSERVED",
            confidence = 0.5, uses = 0, successesWhenUsed = 0, lastUsedAt = null, status = "ACTIVE", createdAt = now, updatedAt = now)
        fun ret(task: String, kid: String) = RetrievalEntity(id = "r-$task", taskId = task, query = "q", candidates = "", excluded = "",
            injected = "$kid:語", outcome = null, createdAt = now - 2000)
        val errs = listOf(err("1", "p", now - 3_000_000), err("2", "x", now - 900), err("3", "y", now - 900), err("4", "z", now - 900))
        val i = input(ex("p", false, false, 10, now - 2_900_000), ex("x", false, false, 10), ex("y", false, false, 10), ex("z", false, false, 10)).copy(
            errors = errs, retrievals = listOf(ret("x", "k1"), ret("y", "k2")), knowledge = listOf(k("k1", "e-p"), k("k2", "e-other")))
        val rc = Evaluation.build(i).at("windows", "24h", "learning")["recurredCauses"]!!.jsonArray
        assertEquals(1, rc.size)
        val c = rc[0].jsonObject
        assertEquals("3", c["tasks"]!!.jsonPrimitive.content)
        assertEquals("2", c["withMemory"]!!.jsonPrimitive.content)
        assertEquals("1", c["withoutMemory"]!!.jsonPrimitive.content)
        assertEquals("1", c["withMemoryNoteGiven"]!!.jsonPrimitive.content)
        assertEquals("1", c["withMemoryNoteMissing"]!!.jsonPrimitive.content)
        // y に渡したのは k2 だが、元の作業 p からの知識 k1 は取り消されずにある（取り出せていない）
        assertEquals("1", c["noteMissingKnowledgeExists"]!!.jsonPrimitive.content)
        assertEquals("0", c["noteMissingNoKnowledge"]!!.jsonPrimitive.content)
        // y の検索の候補は空なので、k1 は候補にも入っていない（探し方の問題）
        assertEquals("0", c["noteMissingWasCandidate"]!!.jsonPrimitive.content)
        assertEquals("1", c["noteMissingNotCandidate"]!!.jsonPrimitive.content)
    }

    @Test fun retriesCountAllRunsEvenAfterCompletion() {
        val runs = listOf(
            RunEventEntity("r1", "a", "s-a", now - 900, now - 800, "paused", null, "m1"),
            RunEventEntity("r2", "a", "s-a", now - 700, now - 600, "completed", null, "m1"),
            RunEventEntity("r3", "b", "s-b", now - 750, now - 650, "completed", null, "m1"),
        )
        val w = Evaluation.build(input().copy(runs = runs)).at("windows", "24h")
        assertEquals("3", w.at("retries", "runs").v())
        assertEquals("1", w.at("retries", "retryRuns").v())
        assertEquals("100.0", w.at("retries", "autonomousRecovery").v())
        // 重なり：a の 700〜600 と b の 750〜650 が重なり、経過は 900〜800＋750〜600
        assertEquals("1.2", w.at("parallel", "parallelFactor").v())
    }

    @Test fun riskWarningsArePenalized() {
        fun p(id: String, pr: Double, a: Double) = PredictionEntity("p$id", id, "RISK_OUTPUT_LOOP", pr, null, null, "b", "m", now - 100, a, now - 10)
        val ps = listOf(p("1", 0.9, 0.0), p("2", 0.9, 0.0), p("3", 0.9, 1.0), p("4", 0.1, 1.0))
        val r = Evaluation.risk(ps)["OUTPUT_LOOP"]!!.jsonObject
        assertEquals("2", r.at("falseAlarms").v()); assertEquals("1", r.at("missed").v()); assertEquals("33.3", r.at("precision").v())
    }

    @Test fun riskBandsAndTopLift() {
        fun p(id: String, pr: Double, a: Double) = PredictionEntity("p$id", id, "RISK_OUTPUT_LOOP", pr, null, null, "b", "m", now - 100, a, now - 10)
        val ps = (1..8).map { p("l$it", 0.05, if (it == 1) 1.0 else 0.0) } + listOf(p("h1", 0.3, 1.0), p("h2", 0.2, 0.0))
        val r = Evaluation.risk(ps)["OUTPUT_LOOP"]!!.jsonObject
        assertEquals("12.5", r.at("bands", "0-10").v()); assertEquals("0.0", r.at("bands", "10-25").v()); assertEquals("100.0", r.at("bands", "25-100").v())
        // 上位 20%（2 件）の発生 1/2＝50%、全体 2/10＝20% → 2.5 倍
        assertEquals("50.0", r.at("top20Rate").v()); assertEquals("2.5", r.at("top20Lift").v())
    }

    @Test fun riskByMethodSplitsOldAndNew() {
        fun p(id: String, pr: Double, a: Double, m: String) = PredictionEntity("p$id", id, "RISK_OUTPUT_LOOP", pr, null, null, "b", m, now - 100, a, now - 10)
        val ps = (1..5).map { p("o$it", 0.1, if (it == 1) 1.0 else 0.0, "v1") } + (1..5).map { p("n$it", if (it == 1) 0.4 else 0.05, if (it == 1) 1.0 else 0.0, "v3") }
        val r = Evaluation.risk(ps)["OUTPUT_LOOP"]!!.jsonObject
        assertEquals("1", r.at("byMethod", "v1", "occurred").v()); assertEquals("1", r.at("byMethod", "v3", "occurred").v())
        // v3 は上位 1 件が起きた作業：上位の発生 100%・全体 20% → 5 倍
        assertEquals("5.0", r.at("byMethod", "v3", "top20Lift").v())
    }

    @Test fun riskFeaturesShowLiftByModel() {
        fun e(id: String, model: String, loop: Boolean) = ex(id, !loop, !loop, 100).copy(models = "$model=100/1", errorClasses = if (loop) "OUTPUT_LOOP" else null)
        val xs = (1..10).map { e("a$it", "lightning", it <= 5) } + (1..10).map { e("b$it", "luna", false) }
        val f = Evaluation.riskFeatures(xs, "OUTPUT_LOOP")
        assertEquals("25.0", f.at("overall").v())
        // lightning は 5/10＝50%、全体 5/20＝25% → 2 倍
        assertEquals("50.0", f.at("byFeature", "モデル:lightning", "rate").v()); assertEquals("2.0", f.at("byFeature", "モデル:lightning", "lift").v())
    }

    @Test fun taskSizeComparesBigAndNormalTasks() {
        fun task(id: String, title: String) = com.androidharness.app.data.db.WorkTaskEntity(id = id, title = title, progressState = "完了", createdAt = 0, updatedAt = 0,
            verificationMethod = """{"checks":[{"type":"file_exists","path":"a.py"},{"type":"command","command":"python3 a.py"}]}""")
        val runs = listOf(
            RunEventEntity("r1", "a", "s-a", now - 900, now - 800, "paused", "Token limit reached", "m1"),
            RunEventEntity("r2", "b", "s-b", now - 750, now - 650, "completed", null, "m1"),
            RunEventEntity("r3", "c", "s-c", now - 750, now - 650, "completed", null, "m1"),
        )
        val tasks = listOf(task("a", "統合テストの実装"), task("b", "テストの追加"), task("c", "テスト結果の調査メモ"))
        val ts = Evaluation.build(input().copy(runs = runs, tasks = tasks)).at("windows", "24h", "taskSize")
        assertEquals("1", ts.at("big")["n"]!!.jsonPrimitive.content)
        assertEquals("2", ts.at("normal")["n"]!!.jsonPrimitive.content)
        assertEquals("2.0", ts.at("big", "checks").v())
        assertEquals("1/3", ts["bigRateByWord"]!!.jsonObject["テスト"]!!.jsonPrimitive.content)
    }

    @Test fun tokenLimitTasksShowWhyTheyStall() {
        fun task(id: String, state: String, reason: String?, retryAfter: Long?) = com.androidharness.app.data.db.WorkTaskEntity(id = id, title = id,
            progressState = state, createdAt = 0, updatedAt = 0, interruptionReason = reason, retryAfter = retryAfter)
        val runs = listOf(
            RunEventEntity("r1", "a", "s-a", now - 900, now - 800, "paused", "Token limit reached", "m1"),
            RunEventEntity("r2", "b", "s-b", now - 900, now - 800, "paused", "Token limit reached", "m1"),
            RunEventEntity("r3", "c", "s-c", now - 900, now - 800, "paused", "Token limit reached", "m1"),
            RunEventEntity("r4", "c", "s-c", now - 700, now - 600, "completed", null, "m1"),
        )
        val tasks = listOf(task("a", "中断", "使用量の上限に達しました（12k）", now - 50), task("c", "完了", null, null))
        val t = Evaluation.build(input().copy(runs = runs, tasks = tasks)).at("windows", "24h", "retries", "tokenLimitTasks")
        assertEquals("1", t.at("stalledState")["中断"]!!.jsonPrimitive.content)
        assertEquals("1", t.at("stalledReasons")["使用量の上限に達しました（#k）"]!!.jsonPrimitive.content)
        assertEquals("1", t["stalledRetryDue"]!!.jsonPrimitive.content)
        assertEquals("1", t["stalledNoTask"]!!.jsonPrimitive.content)
    }

    @Test fun providerLoad_countsCongestionByOverlap() {
        val runs = listOf(
            RunEventEntity("r1", "a", "s1", 0, 100, "completed", null, "m"),
            RunEventEntity("r2", "b", "s2", 10, 50, "paused", "This model is currently experiencing high demand", "m"),
            RunEventEntity("r3", "c", "s3", 200, 300, "completed", null, "m"),
            RunEventEntity("r4", "d", "s4", 210, 260, "paused", "x", "m2"),
        )
        val us = listOf(
            UsageEventEntity(sessionId = "s1", providerName = "P", model = "m", inputTokens = 1, outputTokens = 1, createdAt = 5),
            UsageEventEntity(sessionId = "s2", providerName = "P", model = "m", inputTokens = 1, outputTokens = 1, createdAt = 20),
            UsageEventEntity(sessionId = "s3", providerName = "P", model = "m", inputTokens = 1, outputTokens = 1, createdAt = 205),
            UsageEventEntity(sessionId = "s4", providerName = "Q", model = "m2", inputTokens = 1, outputTokens = 1, createdAt = 215),
        ).groupBy { it.sessionId }
        val o = Evaluation.providerLoad(runs, us)
        val b = o["byOverlap"]!!.jsonObject
        assertEquals(3, b["0"]!!.jsonObject["runs"]!!.jsonPrimitive.content.toInt())
        assertEquals(0, b["0"]!!.jsonObject["congestion"]!!.jsonPrimitive.content.toInt())
        assertEquals(1, b["1"]!!.jsonObject["congestion"]!!.jsonPrimitive.content.toInt())
        val p = o["byProvider"]!!.jsonArray.first().jsonObject
        assertEquals("P", p["provider"]!!.jsonPrimitive.content)
        assertEquals(2, p["peakConcurrent"]!!.jsonPrimitive.content.toInt())
    }

    @Test fun providerLoad_guessesProviderFromModelWhenNoCalls() {
        val runs = listOf(
            RunEventEntity("r1", "a", "s1", 0, 100, "completed", null, "m"),
            RunEventEntity("r2", "b", "s2", 10, 50, "paused", "429 Too Many Requests", "m"),
            RunEventEntity("r3", "c", "s3", 10, 50, "paused", "high demand", "z"),
        )
        val us = listOf(
            UsageEventEntity(sessionId = "s1", providerName = "P", model = "m", inputTokens = 1, outputTokens = 1, createdAt = 5),
        ).groupBy { it.sessionId }
        val o = Evaluation.providerLoad(runs, us)
        assertEquals(1, o["providerFromModel"]!!.jsonPrimitive.content.toInt())
        assertEquals(1, o["unknownProvider"]!!.jsonPrimitive.content.toInt())
        val u = o["unknownByModel"]!!.jsonArray.first().jsonObject
        assertEquals("z", u["model"]!!.jsonPrimitive.content)
        assertEquals(1, u["congestion"]!!.jsonPrimitive.content.toInt())
        val p = o["byProvider"]!!.jsonArray.first().jsonObject
        assertEquals("P", p["provider"]!!.jsonPrimitive.content)
        assertEquals(1, p["congestion"]!!.jsonPrimitive.content.toInt())
    }
}
