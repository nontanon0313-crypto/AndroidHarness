package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.HarnessApp
import kotlinx.serialization.json.JsonObject

/** 端末の DB と設定から評価の入力を集める（読むだけ）。 */
object EvaluationCollector {
    suspend fun collect(app: HarnessApp, now: Long = System.currentTimeMillis()): JsonObject {
        val dao = app.container.dao
        val day = 24 * 60 * 60_000L
        val sd = app.getSharedPreferences("self_diagnosis", Context.MODE_PRIVATE).all
        fun longs(prefix: String) = sd.filterKeys { it.startsWith(prefix) && Regex("[0-9]{2}/[0-9]{2}").matches(it.removePrefix(prefix)) }
            .mapNotNull { (k, v) -> (v as? Long)?.let { k.removePrefix(prefix) to it } }.toMap()
        val sum = longs("conc_sum_"); val n = longs("conc_n_"); val mx = longs("conc_max_")
        val conc = n.keys.associateWith { Triple(sum[it] ?: 0L, n[it] ?: 0L, mx[it] ?: 0L) }
        val allTasks = dao.getAllWorkTasks()
        val tasks = allTasks.filter { it.phase != null }
        val t0 = System.currentTimeMillis()
        val input = Evaluation.Input(
            now = now,
            experiences = dao.recentExperiences(4000),
            outcomes = dao.outcomeEventsSince(0L),
            guards = dao.guardEventsSince(0L),
            usage = dao.usageEventsSince(now - 30 * day),
            errors = dao.errorRecordsSince(now - 30 * day),
            predictions = dao.recentPredictions(4000),
            toolCallsByDay = com.androidharness.app.agent.GuardEvents.toolCallsByDay(app),
            idleByDay = longs("idle_"),
            concByDay = conc,
            discoveryLog = Discovery(app).log(),
            snapshot = tasks.groupingBy { it.progressState }.eachCount(),
            recordingSince = com.androidharness.app.agent.GuardEvents.since(app),
            runs = dao.runEventsSince(now - 30 * day),
            tasks = allTasks,
            retrievals = dao.recentRetrievals(3000),
            knowledge = dao.allKnowledge(5000),
        )
        val collected = System.currentTimeMillis() - t0
        if (collected >= 2_000L) FeatureUsage.time("evalPart_collect", collected)
        return Evaluation.build(input)
    }
}
