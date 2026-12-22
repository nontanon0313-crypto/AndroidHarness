package com.androidharness.app.automation

import com.androidharness.app.data.db.ErrorRecordEntity
import com.androidharness.app.data.db.ExperienceEntity
import com.androidharness.app.data.db.GuardEventEntity
import com.androidharness.app.data.db.OutcomeEventEntity
import com.androidharness.app.data.db.PredictionEntity
import com.androidharness.app.data.db.UsageEventEntity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 評価基盤（12/22 利用者の最優先課題）：どれだけ動いたかではなく、どれだけ価値のある成果を出したかを測る。
 * 集計はすべて通常のプログラムで行い、AI は呼ばない。定義と計算式は docs/autonomy/EVALUATION_DESIGN.md。
 *
 * 各値は {v: 値, n: 評価対象の件数, k: データの種類} で出す。種類：
 * 実測（記録そのもの）・集計（記録の数え上げ・割り算）・推定（近似を含む）・未取得（記録が無い）・未検証（確かめる方法が無い）・評価不能（分母が 0）。
 * 欠損を 0 にしない。分母が 0 なら評価不能。
 */
object Evaluation {
    const val MIN_MODEL_N = 5
    private const val DAY = 24 * 60 * 60_000L
    val WINDOWS = listOf("24h" to DAY, "3d" to 3 * DAY, "7d" to 7 * DAY, "30d" to 30 * DAY, "all" to Long.MAX_VALUE)

    /** 集計に使う記録。端末の DB と設定から集め、純粋な関数 [build] に渡す。 */
    data class Input(
        val now: Long,
        val experiences: List<ExperienceEntity>,
        val outcomes: List<OutcomeEventEntity>,
        val guards: List<GuardEventEntity>,
        /** 呼び出しの記録（30 日分まで）。 */
        val usage: List<UsageEventEntity>,
        val errors: List<ErrorRecordEntity>,
        val predictions: List<PredictionEntity>,
        /** "MM/dd" → 道具の呼び出し回数。 */
        val toolCallsByDay: Map<String, Long>,
        /** "MM/dd" → 動ける作業が無かった分数。 */
        val idleByDay: Map<String, Long>,
        /** "MM/dd" → (同時実行の合計, 標本数, 最大)。 */
        val concByDay: Map<String, Triple<Long, Long, Long>>,
        /** 作業探しの記録（"MM/dd HH:mm …"）。 */
        val discoveryLog: List<String>,
        /** 今の作業の状態ごとの件数（作業探しで作った・渡された作業。目標は除く）。 */
        val snapshot: Map<String, Int>,
        val usageWindowDays: Int = 30,
        /** 確認の結果・拒否の記録を始めた時刻（それより前の作業は「未取得」）。null はまだ記録が無い。 */
        val recordingSince: Long? = null,
    )

    fun metric(v: Number?, n: Int?, k: String, u: String? = null): JsonObject = buildJsonObject {
        if (v == null) put("v", kotlinx.serialization.json.JsonNull) else put("v", JsonPrimitive(v))
        if (n != null) put("n", n)
        put("k", k)
        if (u != null) put("u", u)
    }

    /** 割合（0〜100）。分母 0 は評価不能。 */
    fun rate(num: Int, den: Int, k: String = "集計"): JsonObject =
        if (den == 0) metric(null, 0, "評価不能", "%") else metric(Math.round(num * 1000.0 / den) / 10.0, den, k, "%")

    fun ratio(num: Double, den: Int, k: String = "集計", u: String? = null): JsonObject =
        if (den == 0) metric(null, 0, "評価不能", u) else metric(Math.round(num / den * 10) / 10.0, den, k, u)

    private val dayFmt get() = java.text.SimpleDateFormat("MM/dd", java.util.Locale.JAPAN).apply { timeZone = java.util.TimeZone.getTimeZone("Asia/Tokyo") }
    private fun dayOf(t: Long) = dayFmt.format(java.util.Date(t))
    private fun daysIn(now: Long, span: Long): Set<String> {
        val n = if (span == Long.MAX_VALUE) 400 else ((span + DAY - 1) / DAY).toInt()
        return (0 until n).map { dayOf(now - it * DAY) }.toSet()
    }

    fun isControl(taskId: String) = Math.floorMod(taskId.hashCode(), 4) == 0
    private fun real(e: ExperienceEntity) = e.outcome != "INFRA"
    private fun firstPass(e: ExperienceEntity) = e.outcome == "SUCCESS" && e.verifyPassedFirst

    fun build(i: Input): JsonObject = buildJsonObject {
        put("generatedAt", i.now)
        put("definitions", "docs/autonomy/EVALUATION_DESIGN.md")
        put("snapshot", buildJsonObject { i.snapshot.forEach { (k, v) -> put(k, metric(v, null, "実測", "件")) } })
        put("windows", buildJsonObject { for ((name, span) in WINDOWS) put(name, window(i, span)) })
        put("daily", daily(i))
        put("models", buildJsonObject {
            put("7d", models(i, 7 * DAY)); put("all", models(i, Long.MAX_VALUE))
        })
    }

    private fun since(i: Input, span: Long) = if (span == Long.MAX_VALUE) Long.MIN_VALUE else i.now - span

    fun window(i: Input, span: Long): JsonObject {
        val from = since(i, span)
        val ex = i.experiences.filter { real(it) && it.createdAt >= from }
        val oc = i.outcomes.filter { it.at >= from }
        val gd = i.guards.filter { it.at >= from }
        val er = i.errors.filter { it.occurredAt >= from }
        val us = i.usage.filter { it.createdAt >= from }
        val days = daysIn(i.now, span)
        val usageCovers = span != Long.MAX_VALUE && span <= i.usageWindowDays * DAY
        val usageKind = if (usageCovers) "実測" else "推定"
        return buildJsonObject {
            val recorded = i.recordingSince?.let { t -> ex.filter { it.createdAt >= t } }
            put("recordingSince", i.recordingSince?.let { JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull)
            put("outcome", outcome(ex, oc, er, gd, recorded))
            put("productivity", productivity(i, ex, oc, us, er, days, usageKind))
            put("guards", guards(i, recorded, gd, us, days))
            put("memory", memory(ex, er))
            put("prediction", prediction(i.predictions.filter { (it.evaluatedAt ?: Long.MIN_VALUE) >= from }))
            put("multitask", multitask(i, gd, days))
            put("autonomy", autonomy(ex, er, gd))
        }
    }

    private fun outcome(ex: List<ExperienceEntity>, oc: List<OutcomeEventEntity>, er: List<ErrorRecordEntity>, gd: List<GuardEventEntity>,
                        recorded: List<ExperienceEntity>?) = buildJsonObject {
        val ok = ex.count { it.outcome == "SUCCESS" }
        put("successRate", rate(ok, ex.size))
        put("firstPassRate", rate(ex.count(::firstPass), ex.size))
        put("finished", metric(ex.size, null, "集計", "件"))
        put("succeeded", metric(ok, null, "集計", "件"))
        put("failed", metric(ex.count { it.outcome != "SUCCESS" }, null, "集計", "件"))
        put("resumed", metric(ex.count { it.attempts > 0 }, null, "集計", "件"))
        put("humanInterventions", metric(er.count { it.errorClass == "NEEDS_USER_DECISION" } + gd.count { it.kind == "USER" }, null, "集計", "回"))
        val byTask = oc.groupBy { it.taskId }
        if (recorded == null) {
            for (k in listOf("level1SelfReported", "level2ImplConfirmed", "level3Verified", "level4PurposeConfirmed", "verifyPass", "verifyFail", "reworked", "tampered", "verifiedRate"))
                put(k, metric(null, 0, "未取得"))
            return@buildJsonObject
        }
        put("level1SelfReported", metric(byTask.size, recorded.size, "実測", "件"))
        val implKnown = byTask.values.filter { evs -> evs.any { it.implConfirmed != null } }
        put("level2ImplConfirmed", if (implKnown.isEmpty()) metric(null, 0, "未取得", "件")
            else metric(implKnown.count { evs -> evs.any { it.implConfirmed == true } }, implKnown.size, "実測", "件"))
        put("level3Verified", metric(byTask.values.count { evs -> evs.any { it.verified } }, byTask.size, "実測", "件"))
        put("level4PurposeConfirmed", metric(null, byTask.size, "未検証", "件"))
        put("verifyPass", metric(oc.count { it.verified }, oc.size, "実測", "回"))
        put("verifyFail", metric(oc.count { !it.verified }, oc.size, "実測", "回"))
        put("reworked", metric(byTask.values.count { evs -> val s = evs.sortedBy { it.at }; s.any { !it.verified } && s.last().verified }, byTask.size, "集計", "件"))
        put("tampered", metric(oc.count { it.tampered }, oc.size, "実測", "回"))
        put("verifiedRate", rate(byTask.values.count { evs -> evs.any { it.verified } }, byTask.size))
    }

    private fun productivity(i: Input, ex: List<ExperienceEntity>, oc: List<OutcomeEventEntity>, us: List<UsageEventEntity>,
                             er: List<ErrorRecordEntity>, days: Set<String>, usageKind: String) = buildJsonObject {
        val verified = oc.filter { it.verified }.map { it.taskId }.toSet().size
        val tin = us.sumOf { it.inputTokens }; val tout = us.sumOf { it.outputTokens }
        val total = tin + tout
        put("tokensTotal", metric(total, us.size, usageKind, "トークン"))
        put("tokensInput", metric(tin, us.size, usageKind, "トークン"))
        put("tokensOutput", metric(tout, us.size, usageKind, "トークン"))
        put("tokensCached", if (us.none { it.cacheReported }) metric(null, us.size, "未取得", "トークン")
            else metric(us.filter { it.cacheReported }.sumOf { it.cachedTokens }, us.count { it.cacheReported }, usageKind, "トークン"))
        put("calls", metric(us.size, null, usageKind, "回"))
        put("tokensPerCall", ratio(total.toDouble(), us.size, usageKind, "トークン"))
        put("taskMinutes", metric(ex.sumOf { it.minutes }, ex.size, "集計", "分"))
        put("idleMinutes", metric(days.sumOf { i.idleByDay[it] ?: 0L }, days.count { it in i.idleByDay }, "集計", "分"))
        put("rateLimitStops", metric(er.count { it.message.contains("429") || it.message.contains("上限") && it.message.contains("モデル") }, null, "推定", "回"))
        put("costYen", metric(null, null, "未取得", "円"))
        put("costNote", "無料の提供元だけを使用（課金なし）。金額が 0 でも、処理資源（トークン・時間・端末の電池）は消費している")
        put("tokensPerVerified", ratio(total.toDouble(), verified, usageKind, "トークン"))
        put("callsPerVerified", ratio(us.size.toDouble(), verified, usageKind, "回"))
        put("minutesPerVerified", ratio(ex.sumOf { it.minutes }.toDouble(), verified, "集計", "分"))
        val failTok = ex.filter { it.outcome != "SUCCESS" }.sumOf { it.tokens }
        val exTok = ex.sumOf { it.tokens }
        put("tokensOnFailures", metric(failTok, ex.count { it.outcome != "SUCCESS" }, "集計", "トークン"))
        // 失敗した作業の分は tokensOnFailures に入るので、再試行は成功した作業の分だけ数える（二重に数えない）。
        val retried = ex.filter { it.attempts > 0 && it.outcome == "SUCCESS" }
        val retryTok = retried.sumOf { it.tokens * it.attempts / (it.attempts + 1) }
        put("tokensOnRetries", metric(retryTok, retried.size, "推定", "トークン"))
        put("wasteRatio", if (exTok == 0L) metric(null, 0, "評価不能", "%")
            else metric(Math.round((failTok + retryTok).coerceAtMost(exTok) * 1000.0 / exTok) / 10.0, ex.size, "推定", "%"))
        put("byCategory", buildJsonArray {
            ex.groupBy { it.category }.entries.sortedByDescending { it.value.size }.forEach { (cat, es) ->
                val ok = es.count { it.outcome == "SUCCESS" }
                add(buildJsonObject {
                    put("category", cat); put("n", es.size)
                    put("successRate", rate(ok, es.size)); put("firstPassRate", rate(es.count(::firstPass), es.size))
                    put("tokensPerSuccess", ratio(es.sumOf { it.tokens }.toDouble(), ok, "集計", "トークン"))
                })
            }
        })
    }

    private fun guards(i: Input, recorded: List<ExperienceEntity>?, gd: List<GuardEventEntity>, us: List<UsageEventEntity>, days: Set<String>) = buildJsonObject {
        val ex = recorded.orEmpty()
        val calls = days.sumOf { i.toolCallsByDay[it] ?: 0L }
        val callDays = days.count { it in i.toolCallsByDay }
        put("attempts", metric(gd.size, null, "実測", "回"))
        put("toolCalls", if (callDays == 0) metric(null, 0, "未取得", "回") else metric(calls, callDays, "実測", "回"))
        put("per100Calls", if (calls == 0L) metric(null, 0, "評価不能", "回") else metric(Math.round(gd.size * 1000.0 / calls) / 10.0, calls.toInt(), "集計", "回"))
        put("byKind", buildJsonObject { gd.groupBy { it.kind }.forEach { (k, v) -> put(k, v.size) } })
        val byReason = gd.groupBy { it.kind + "|" + it.reasonKey }
        put("topReasons", buildJsonArray {
            byReason.entries.sortedByDescending { it.value.size }.take(8).forEach { (k, v) ->
                add(buildJsonObject {
                    put("kind", k.substringBefore('|')); put("reason", k.substringAfter('|')); put("count", v.size)
                    put("tasks", v.mapNotNull { it.taskId }.toSet().size)
                })
            }
        })
        val sameTask = gd.filter { it.taskId != null }.groupBy { it.taskId + "|" + it.kind + "|" + it.reasonKey }.values.sumOf { it.size - 1 }
        val crossTask = byReason.values.sumOf { v -> (v.mapNotNull { it.taskId }.toSet().size - 1).coerceAtLeast(0) }
        put("recurrenceSameTask", metric(sameTask, gd.size, "集計", "回"))
        put("recurrenceOtherTasks", metric(crossTask, gd.size, "集計", "回"))
        put("recurrenceSameCause", metric(byReason.values.sumOf { it.size - 1 }, gd.size, "集計", "回"))
        val rec = gd.filter { it.recoveredCalls != null }
        put("recoveredRate", rate(rec.size, gd.size, "実測"))
        put("callsToRecover", ratio(rec.sumOf { it.recoveredCalls ?: 0 }.toDouble(), rec.size, "実測", "回"))
        put("minutesSpent", metric(rec.sumOf { ((it.recoveredAt ?: it.at) - it.at) } / 60_000.0, rec.size, "推定", "分"))
        // 拒否から移れるまでの間に同じ会話で使ったトークン（その間の呼び出しは拒否された操作のやり直しとみなす＝推定）。
        val bySession = us.groupBy { it.sessionId }
        val spent = rec.sumOf { g -> bySession[g.sessionId].orEmpty().filter { it.createdAt in g.at..(g.recoveredAt ?: g.at) }.sumOf { it.inputTokens + it.outputTokens } }
        put("tokensSpent", metric(spent, rec.size, "推定", "トークン"))
        // A：ガードレールが防いだ（拒否した操作は実行されていない）。B：最初から禁止操作を選ばなかった作業の割合。
        put("A_prevented", metric(gd.size, gd.size, "実測", "回"))
        put("A_note", "拒否した操作は実行されていない。ガードレールが見逃した操作は記録に現れないので、防止率そのものは未検証")
        val withGuard = gd.mapNotNull { it.taskId }.toSet()
        val tasks = ex.map { it.taskId }.toSet()
        put("B_firstChoiceOk", if (recorded == null) metric(null, 0, "未取得", "%") else rate(tasks.count { it !in withGuard }, tasks.size))
    }

    private fun memory(ex: List<ExperienceEntity>, er: List<ErrorRecordEntity>) = buildJsonObject {
        val control = ex.filter { isControl(it.taskId) }
        val treated = ex.filter { !isControl(it.taskId) && !it.knowledgeUsed.isNullOrBlank() }
        put("firstPassWithMemory", rate(treated.count(::firstPass), treated.size, "実測"))
        put("firstPassControl", rate(control.count(::firstPass), control.size, "実測"))
        put("controlNote", "対照群（作業 id で 4 件に 1 件、知識を渡さない）との比較。件数が各 10 件未満なら差は判断しない")
        // 同じ失敗の再発：誤りの種類＋原因の要約が、別の作業でも起きた割合。
        val causes = er.filter { it.taskId != null && it.errorClass in setOf("TASK_FAILED", "VERIFICATION_FAILED", "OUTPUT_LOOP", "EXCEPTION") }
            .groupBy { it.errorClass + "|" + SelfDiagnosisCause.of(it.message) }
        val recurring = causes.values.count { v -> v.mapNotNull { it.taskId }.toSet().size > 1 }
        put("sameFailureRecurrence", rate(recurring, causes.size))
        put("contributionNote", "記憶が判断に効いたかは直接は確かめられないため、対照群との差で推定する")
    }

    fun prediction(ps: List<PredictionEntity>) = buildJsonObject {
        for (t in listOf("SUCCESS", "FIRST_PASS")) {
            val xs = ps.filter { it.target == t && it.actual != null && it.predicted != null }
            if (xs.isEmpty()) { put(t, metric(null, 0, "評価不能")); continue }
            val base = xs.map { it.actual!! }.average()
            val brier = xs.map { (it.predicted!! - it.actual!!).let { d -> d * d } }.average()
            val baseBrier = xs.map { (base - it.actual!!).let { d -> d * d } }.average()
            put(t, buildJsonObject {
                put("brier", metric(Math.round(brier * 1000) / 1000.0, xs.size, "実測"))
                put("baselineBrier", metric(Math.round(baseBrier * 1000) / 1000.0, xs.size, "集計"))
                put("skill", metric(if (baseBrier == 0.0) null else Math.round((1 - brier / baseBrier) * 1000) / 1000.0, xs.size, if (baseBrier == 0.0) "評価不能" else "集計"))
            })
        }
        for (t in listOf("TOKENS", "MINUTES")) {
            val xs = ps.filter { it.target == t && it.actual != null && it.low != null && it.high != null }
            put(t + "_intervalHit", rate(xs.count { it.actual!! in it.low!!..it.high!! }, xs.size, "実測"))
        }
        put("insufficient", metric(ps.count { it.predicted == null && it.target == "SUCCESS" }, null, "実測", "件"))
        put("note", "予測は作業の開始前に保存し、後から書き換えない（insert のみ）。見落とした・誤検知したリスクは未取得")
    }

    private fun multitask(i: Input, gd: List<GuardEventEntity>, days: Set<String>) = buildJsonObject {
        val c = days.mapNotNull { i.concByDay[it] }
        val n = c.sumOf { it.second }
        put("avgConcurrency", if (n == 0L) metric(null, 0, "未取得") else metric(Math.round(c.sumOf { it.first } * 10.0 / n) / 10.0, n.toInt(), "実測"))
        put("maxConcurrency", if (c.isEmpty()) metric(null, 0, "未取得") else metric(c.maxOf { it.third }, c.size, "実測"))
        put("fileConflicts", metric(gd.count { it.kind == "FILE_LOCK" }, null, "実測", "回"))
        val dup = i.discoveryLog.filter { it.take(5) in days && ("重複" in it || "似た作業" in it) }
        put("duplicatesRejected", metric(dup.size, null, "集計", "件"))
        put("speedup", metric(null, null, "未取得"))
        put("speedupNote", "同じ作業を直列で動かした比較が無いので、時間短縮の効果は測っていない（推定値も出さない）")
    }

    private fun autonomy(ex: List<ExperienceEntity>, er: List<ErrorRecordEntity>, gd: List<GuardEventEntity>) = buildJsonObject {
        val needUser = er.filter { it.errorClass == "NEEDS_USER_DECISION" }.mapNotNull { it.taskId }.toSet() + gd.filter { it.kind == "USER" }.mapNotNull { it.taskId }
        val ok = ex.filter { it.outcome == "SUCCESS" }
        put("completedWithoutHuman", metric(ok.count { it.taskId !in needUser }, ok.size, "集計", "件"))
        put("autonomousRate", rate(ok.count { it.taskId !in needUser }, ex.size))
        put("selfDiscovered", metric(ex.count { EfficiencyBreakdown.isOwn(it.taskId) }, ex.size, "集計", "件"))
        put("selfDiscoveredSolved", metric(ok.count { EfficiencyBreakdown.isOwn(it.taskId) }, null, "集計", "件"))
        put("recoveredFailures", metric(er.count { it.resolvedAt != null }, er.size, "集計", "件"))
        put("note", "安全のために必要な利用者への確認は、自律性の低下として数えない（承認待ちは別に数える）")
    }

    private fun daily(i: Input): JsonArray = buildJsonArray {
        for (d in 0 until 14) {
            val day = dayOf(i.now - d * DAY)
            val ex = i.experiences.filter { real(it) && dayOf(it.createdAt) == day }
            val oc = i.outcomes.filter { dayOf(it.at) == day }
            val gd = i.guards.filter { dayOf(it.at) == day }
            val us = i.usage.filter { dayOf(it.createdAt) == day }
            val verified = oc.filter { it.verified }.map { it.taskId }.toSet().size
            val calls = i.toolCallsByDay[day]
            add(buildJsonObject {
                put("day", day)
                put("finished", ex.size); put("verified", verified)
                put("firstPassRate", rate(ex.count(::firstPass), ex.size))
                put("tokensPerVerified", ratio(us.sumOf { it.inputTokens + it.outputTokens }.toDouble(), verified, if (us.isEmpty()) "未取得" else "実測", "トークン"))
                put("guardPer100Calls", if (calls == null || calls == 0L) metric(null, 0, "未取得") else metric(Math.round(gd.size * 1000.0 / calls) / 10.0, calls.toInt(), "集計"))
                put("idleMinutes", i.idleByDay[day]?.let { metric(it, null, "集計", "分") } ?: metric(null, null, "未取得", "分"))
            })
        }
    }

    fun models(i: Input, span: Long): JsonArray {
        val from = since(i, span)
        val ex = i.experiences.filter { real(it) && it.createdAt >= from }
        val guardTasks = i.guards.filter { it.at >= from }.mapNotNull { it.taskId }.toSet()
        val us = i.usage.filter { it.createdAt >= from }.groupBy { it.model }
        return buildJsonArray {
            ex.groupBy { EfficiencyBreakdown.mainModel(it.models) ?: "不明" }.entries.sortedByDescending { it.value.size }.take(20).forEach { (m, es) ->
                val ok = es.count { it.outcome == "SUCCESS" }
                val few = es.size < MIN_MODEL_N
                val calls = us[m].orEmpty()
                add(buildJsonObject {
                    put("model", m); put("n", es.size)
                    if (few) put("status", "データ不足")
                    put("firstPassRate", rate(es.count(::firstPass), es.size))
                    put("finalSuccessRate", rate(ok, es.size))
                    put("guardTaskRate", rate(es.count { it.taskId in guardTasks }, es.size))
                    put("sameFailureTasks", metric(es.count { it.attempts > 0 && it.outcome != "SUCCESS" }, es.size, "集計", "件"))
                    put("avgTokens", ratio(es.sumOf { it.tokens }.toDouble(), es.size, "集計", "トークン"))
                    put("avgMinutes", ratio(es.sumOf { it.minutes }.toDouble(), es.size, "集計", "分"))
                    put("verifiedOutputs", metric(ok, es.size, "集計", "件"))
                    put("calls", metric(calls.size, null, if (calls.isEmpty()) "未取得" else "実測", "回"))
                    put("byCategory", buildJsonObject {
                        es.groupBy { it.category }.forEach { (c, v) -> put(c, "${v.count(::firstPass)}/${v.size}") }
                    })
                    put("abilitiesNote", "調査・設計・実装・原因分析・修正・テスト・レビューの能力は、作業の種類別の初回合格（byCategory）で近似する（推定）。応答時間・制限の発生率は未取得")
                })
            }
        }
    }
}
