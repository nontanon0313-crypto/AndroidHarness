package com.androidharness.app.automation

import com.androidharness.app.agent.CompletionVerifier
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.ErrorRecordEntity
import com.androidharness.app.data.db.ExperienceEntity
import com.androidharness.app.data.db.KnowledgeEntity
import com.androidharness.app.data.db.GuardEventEntity
import com.androidharness.app.data.db.OutcomeEventEntity
import com.androidharness.app.data.db.PredictionEntity
import com.androidharness.app.data.db.RetrievalEntity
import com.androidharness.app.data.db.RunEventEntity
import com.androidharness.app.data.db.WorkTaskEntity
import com.androidharness.app.data.db.UsageEventEntity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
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
        /** 実行の履歴（12/22 追加。完了しても消えない）。 */
        val runs: List<RunEventEntity> = emptyList(),
        /** 作業（依存の守り・自己改善の作業の特定に使う）。 */
        val tasks: List<WorkTaskEntity> = emptyList(),
        /** 知識の検索の記録（失敗からの学習に使う）。 */
        val retrievals: List<RetrievalEntity> = emptyList(),
        /** 知識（渡した知識に、その失敗の元の作業の経験が含まれていたかを見るのに使う）。 */
        val knowledge: List<KnowledgeEntity> = emptyList(),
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
    // 12/31 20:40 E-1f-2：dayFmt は呼ぶたびに日付の書式を作り直すので、daily（14 日×全行）で 1 回 平均 99 秒かかっていた。
    // 日本時間は夏時間が無いので、(時刻＋9 時間)÷1 日 の番号ごとに文字を 1 回だけ作って使い回す。
    private val dayCache = java.util.concurrent.ConcurrentHashMap<Long, String>()
    private fun dayOf(t: Long): String = dayCache.getOrPut(Math.floorDiv(t + 9 * 60 * 60_000L, DAY)) { dayFmt.format(java.util.Date(t)) }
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
        put("daily", timed("daily") { daily(i) })
        put("models", timed("models") { buildJsonObject {
            put("7d", models(i, 7 * DAY)); put("all", models(i, Long.MAX_VALUE))
        } })
        put("coverage", timed("coverage") { coverage(i) })
        put("goalChecks", timed("goalChecks") { goalChecks(i) })
    }

    /** 12/29：書き戻しの evaluation が平均 738 秒・最長 989 秒（reportPart_evaluation）。どの部分が重いかを evalPart_<部分> に残す（2 秒以上だけ・記録だけ）。 */
    internal inline fun <T> timed(name: String, block: () -> T): T {
        val t = System.currentTimeMillis()
        val r = block()
        val ms = System.currentTimeMillis() - t
        if (ms >= 2_000L) FeatureUsage.time("evalPart_$name", ms)
        return r
    }

    /**
     * 12/26 中期目標の完了確認が同じ目標で何度も不合格になる（goalcheck-e473cc7d は 10 回・goalcheck-873d7287 は 8 回）。
     * failReasons の理由は 60 字で切れ、どのコマンドがなぜ落ちたか（「不合格: コマンド「py…」まで）が分からず、推測で直せない。
     * 完了確認が 2 回以上不合格になった目標ごとに、回数・今の確認の中身・最後の不合格の誤りの全文（600 字まで）を出す（記録だけ）。
     */
    fun goalChecks(i: Input) = buildJsonArray {
        val prefix = Discovery.GOAL_CHECK_PREFIX
        i.tasks.filter { it.id.startsWith(prefix) && it.parentId != null }.groupBy { it.parentId!! }
            .map { (g, cs) -> g to cs.sortedBy { it.createdAt } }
            .filter { (_, cs) -> cs.count { it.progressState == WorkTimelineRepository.TASK_STATE_FAILED } >= 2 }
            .sortedByDescending { (_, cs) -> cs.size }.take(10).forEach { (g, cs) ->
                val lastFailed = cs.last { it.progressState == WorkTimelineRepository.TASK_STATE_FAILED }
                val lastErr = i.errors.filter { it.taskId == lastFailed.id && it.errorClass == "VERIFICATION_FAILED" }.maxByOrNull { it.occurredAt }
                    ?: i.errors.filter { it.taskId == lastFailed.id }.maxByOrNull { it.occurredAt }
                add(buildJsonObject {
                    put("goal", g)
                    put("title", (i.tasks.firstOrNull { it.id == g }?.title ?: cs.last().title).take(60))
                    put("checks", cs.size)
                    put("byState", buildJsonObject { cs.groupBy { it.progressState }.forEach { (k, v) -> put(k, v.size) } })
                    put("lastFailedId", lastFailed.id)
                    put("verificationMethod", lastFailed.verificationMethod.orEmpty().take(600))
                    put("lastError", lastErr?.let { "${it.errorClass}: ${it.message}".take(600) } ?: "記録なし")
                    put("lastInterruption", lastFailed.interruptionReason.orEmpty().take(300))
                })
            }
    }

    /** 確認した作業のうち、中期目標の完了確認に合格した目標の下の作業の数（level4PurposeConfirmed）と、その内訳（purposeDetail）。 */
    internal fun purposeLevel(ids: Set<String>, tasks: List<WorkTaskEntity>, verified: Set<String> = emptySet()): Map<String, JsonElement> {
        val byId = tasks.associateBy { it.id }
        val checks = tasks.filter { it.id.startsWith(Discovery.GOAL_CHECK_PREFIX) && it.parentId != null }.groupBy { it.parentId!! }
        val goals = checks.keys + tasks.filter { it.id.startsWith("goal-mid-") }.map { it.id }
        val work = ids.filterNot { it.startsWith(Discovery.GOAL_CHECK_PREFIX) }
        val under = work.filter { byId[it]?.parentId in goals }
        fun state(id: String): String {
            val cs = checks[byId[id]?.parentId].orEmpty()
            return when {
                cs.any { it.progressState == WorkTimelineRepository.TASK_STATE_COMPLETED } -> "goalPassed"
                cs.isEmpty() -> "goalNotChecked"
                cs.maxByOrNull { it.createdAt }!!.progressState == WorkTimelineRepository.TASK_STATE_FAILED -> "goalFailed"
                else -> "goalChecking"
            }
        }
        val st = under.groupingBy(::state).eachCount()
        val confirmed = st["goalPassed"] ?: 0
        return mapOf(
            "level4PurposeConfirmed" to (if (under.isEmpty()) metric(null, ids.size, "未検証", "件") else metric(confirmed, ids.size, "実測", "件")),
            "purposeDetail" to buildJsonObject {
                put("note", JsonPrimitive("目的まで確認済み＝中期目標の完了確認に合格した目標の下の作業。それ以外は未確認（成功と推定しない）"))
                put("work", JsonPrimitive(work.size)); put("underGoal", JsonPrimitive(under.size)); put("noGoal", JsonPrimitive(work.size - under.size))
                listOf("goalPassed", "goalChecking", "goalFailed", "goalNotChecked").forEach { put(it, JsonPrimitive(st[it] ?: 0)) }
                // 目標の下に無い作業の内訳（記録だけ）：祖先をたどると中期目標に着く入れ子の作業と、id の頭ごとの数。
                fun nested(id: String): Boolean {
                    var p = byId[id]?.parentId; var n = 0
                    while (p != null && n++ < 20) { if (p in goals) return true; p = byId[p]?.parentId }
                    return false
                }
                val rest = work.filter { byId[it]?.parentId !in goals }
                put("noGoalNested", JsonPrimitive(rest.count(::nested)))
                put("noGoalByKind", buildJsonObject {
                    rest.filterNot(::nested).groupingBy { it.takeWhile { c -> c != '-' && c != '_' }.ifEmpty { "?" } }.eachCount()
                        .entries.sortedByDescending { it.value }.take(8).forEach { put(it.key, JsonPrimitive(it.value)) }
                })
                // 12/29 目標の下に無い作業の目的の確かめ方を種類ごとに数える（記録だけ・判定は変えない）。
                // 問題集は答え合わせ（確認に合格）で目的まで確かめたとみなす。改善・学ぶ・長期目標の直下は、前後の数字や後で使われたかの記録がまだ無いので未確認のまま。
                fun way(id: String): String = when {
                    id.startsWith(Bench.PREFIX) -> "answerCheck"
                    id.startsWith("selfdiag-") || id.startsWith("selfcheck-") -> "improvement"
                    id.startsWith("learn") -> "learning"
                    byId[id]?.parentId?.let { it.startsWith("goal-") && !it.startsWith("goal-mid-") } == true -> "longTermDirect"
                    else -> "other"
                }
                put("purposeByWay", buildJsonObject {
                    rest.filterNot(::nested).groupBy(::way).forEach { (w, xs) ->
                        put(w, buildJsonObject {
                            put("work", JsonPrimitive(xs.size))
                            if (w == "answerCheck") put("confirmed", JsonPrimitive(xs.count { it in verified }))
                            else put("confirmed", JsonPrimitive("未確認"))
                        })
                    }
                })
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
            // 12/28：失敗の理由は窓より前の誤りの記録も見る（長く続いた作業の不合格が窓の外で「記録なし」になっていた）
            val exIds = ex.map { it.taskId }.toSet()
            put("outcome", timed("outcome") { outcome(ex, oc, er, gd, recorded, i.tasks, i.now, i.errors.filter { it.taskId in exIds }) })
            put("productivity", timed("productivity") { productivity(i, ex, oc, us, er, days, usageKind) })
            put("guards", timed("guards") { guards(i, recorded, gd, us, days) })
            put("memory", timed("memory") { memory(ex, er) })
            put("prediction", timed("prediction") { prediction(i.predictions.filter { (it.evaluatedAt ?: Long.MIN_VALUE) >= from }) })
            put("multitask", timed("multitask") { multitask(i, gd, days) })
            put("autonomy", timed("autonomy") { autonomy(ex, er, gd) })
            val rn = i.runs.filter { it.startedAt >= from }
            put("retries", timed("retries") { retries(rn, us, er, i.tasks, i.now) })
            put("purpose", timed("purpose") { purpose(oc, i.tasks) })
            put("risk", timed("risk") { risk(i.predictions.filter { (it.evaluatedAt ?: Long.MIN_VALUE) >= from }, ex) })
            put("learning", timed("learning") { learning(ex, i.errors, i.retrievals, i.knowledge, i.experiences) })
            put("improvement", timed("improvement") { improvement(i, from) })
            put("parallel", timed("parallel") { parallel(rn, i.tasks) })
            put("taskSize", timed("taskSize") { taskSize(rn, us, i.tasks) })
        }
    }

    private fun outcome(ex: List<ExperienceEntity>, oc: List<OutcomeEventEntity>, er: List<ErrorRecordEntity>, gd: List<GuardEventEntity>,
                        recorded: List<ExperienceEntity>?, tasks: List<WorkTaskEntity> = emptyList(), now: Long = System.currentTimeMillis(),
                        taskErr: List<ErrorRecordEntity> = er) = buildJsonObject {
        val ok = ex.count { it.outcome == "SUCCESS" }
        put("successRate", rate(ok, ex.size))
        put("firstPassRate", rate(ex.count(::firstPass), ex.size))
        put("finished", metric(ex.size, null, "集計", "件"))
        put("succeeded", metric(ok, null, "集計", "件"))
        put("failed", metric(ex.count { it.outcome != "SUCCESS" }, null, "集計", "件"))
        put("resumed", metric(ex.count { it.attempts > 0 }, null, "集計", "件"))
        put("failReasons", failReasons(ex, taskErr))
        put("humanInterventions", metric(er.count { it.errorClass == "NEEDS_USER_DECISION" } + gd.count { it.kind == "USER" }, null, "集計", "回"))
        val byTask = oc.groupBy { it.taskId }
        if (recorded == null) {
            for (k in listOf("level1SelfReported", "level2ImplConfirmed", "level3Verified", "level4PurposeConfirmed", "verifyPass", "verifyFail", "reworked", "tampered", "verifiedRate"))
                put(k, metric(null, 0, "未取得"))
            return@buildJsonObject
        }
        put("level1SelfReported", metric(byTask.size, byTask.size, "実測", "件"))
        val implKnown = byTask.values.filter { evs -> evs.any { it.implConfirmed != null } }
        put("level2ImplConfirmed", if (implKnown.isEmpty()) metric(null, 0, "未取得", "件")
            else metric(implKnown.count { evs -> evs.any { it.implConfirmed == true } }, implKnown.size, "実測", "件"))
        put("level3Verified", metric(byTask.values.count { evs -> evs.any { it.verified } }, byTask.size, "実測", "件"))
        // 12/28 フェーズ 13「目的まで確かめた作業を数える」：中期目標の下の作業は、その目標の完了確認（goalcheck）に合格したら
        // 「目的まで確認済み」。目標の下に無い作業・目標の確認がまだ・不合格の作業は未確認のまま（成功と推定しない）。
        purposeLevel(byTask.keys, tasks, byTask.filterValues { evs -> evs.any { it.verified } }.keys).forEach { (k, v) -> put(k, v) }
        put("verifyPass", metric(oc.count { it.verified }, oc.size, "実測", "回"))
        put("verifyFail", metric(oc.count { !it.verified }, oc.size, "実測", "回"))
        put("reworked", metric(byTask.values.count { evs -> val s = evs.sortedBy { it.at }; s.any { !it.verified } && s.last().verified }, byTask.size, "集計", "件"))
        put("tampered", metric(oc.count { it.tampered }, oc.size, "実測", "回"))
        put("verifiedRate", rate(byTask.values.count { evs -> evs.any { it.verified } }, byTask.size))
        // 12/26 利用者「作業効率が 40% 前後のまま上がらない。改善が見つからないか」：1 回目で落ちる理由のうち、確認の不合格（24h で 165 回）が
        // 何で落ちているかの内訳。確認の誤りの文の「不合格:」の部分を、コマンド（終了コード）・ファイル・文字・その他に分けて数える。
        // 12/27 利用者の了承（ガイドの「ハリボテの結果で完了にしていないか」を先に測る）：この期間に完了した作業の確認が、
        // ファイルがあるかを見るだけ（中身を動かして確かめていない）だった割合。
        run {
            val doneIds = ex.filter { it.outcome == "SUCCESS" }.map { it.taskId }.toSet()
            val specs = tasks.filter { it.id in doneIds }.mapNotNull { t -> CompletionVerifier.parse(t.verificationMethod)?.let { t.id to it } }
            val kinds = specs.map { (_, sp) -> sp.checks.map { it.type }.toSet() }
            put("checkQuality", buildJsonObject {
                put("tasks", kinds.size)
                put("fileOnly", kinds.count { k -> k.isNotEmpty() && k.all { it.contains("file", true) || it.contains("exists", true) } })
                put("withCommand", kinds.count { k -> k.any { it.contains("command", true) } })
                put("fileOnlyRate", if (kinds.isNotEmpty()) Math.round(1000.0 * kinds.count { k -> k.isNotEmpty() && k.all { it.contains("file", true) || it.contains("exists", true) } } / kinds.size) / 10.0 else 0.0)
                // 12/27 フェーズ 12：ファイルの有無だけで完了した作業が、後で作り直された・依存した作業が失敗した割合をそれ以外と比べる。
                val done = specs.associate { (id, sp) -> val k = sp.checks.map { it.type }.toSet(); id to (k.isNotEmpty() && k.all { it.contains("file", true) || it.contains("exists", true) }) }
                val (fo, other) = CheckFollowUp.compare(done, tasks.map { CheckFollowUp.T(it.id, it.title, it.progressState, it.createdAt, it.completedAt, it.dependsOn) },
                    com.androidharness.app.data.WorkTimelineRepository.TASK_STATE_FAILED)
                // 12/28 フェーズ 13「確認の質」子 1：ファイルの有無だけで完了した作業を、確かめたファイルの種類で数える（記録だけ）。
                put("fileOnlyByKind", buildJsonObject {
                    CheckFollowUp.byKind(specs.filter { (id, _) -> done[id] == true }.map { (_, sp) -> sp.checks.map { it.path } })
                        .forEach { (k, v) -> put(k, v) }
                })
                put("followUp", buildJsonObject {
                    for ((name, g) in listOf("fileOnly" to fo, "other" to other)) put(name, buildJsonObject {
                        put("n", g.n); put("remade", g.remade); put("remadeRate", g.rate(g.remade, g.n)); put("remadeFailed", g.remadeFailed)
                        put("withDependents", g.withDependents); put("dependentFailed", g.dependentFailed); put("dependentFailRate", g.rate(g.dependentFailed, g.withDependents))
                    })
                })
            })
        }
        // 12/27 フェーズ 8 段階 4 子 4：確定した事実の区切りあり・対照群の比べと振り分けの段ごとの件数（FactsEffect.kt）。
        runCatching {
            val byId = tasks.associateBy { it.id }
            FactsEffect.json(ex.mapNotNull { e -> byId[e.taskId]?.let { t ->
                FactsEffect.E(e.taskId, t.title, t.purpose, t.createdAt, e.outcome == "SUCCESS", firstPass(e), e.tokens, e.minutes) } })
        }.getOrNull()?.let { put("factsEffect", it) }
        put("verifyFailKinds", buildJsonArray {
            // 12/26 利用者「原因は分かるようにして」：「不合格: …」の部分を取り出し、落ちた理由を人が読める種類に分ける。
            val rx = Regex("不合格: (.*?)(?= / 合格:| / 不合格:|$)", RegexOption.DOT_MATCHES_ALL)
            // 12/28 10:32：対策の後に減ったかが 24h の数だけでは分からないので、不合格ごとに起きた時刻を持つ（記録だけ）。
            val timed = er.filter { it.errorClass == "VERIFICATION_FAILED" }.flatMap { e -> rx.findAll(e.message).map { it.groupValues[1].trim() to e.occurredAt }
                // 12/31 E-1e-1：前の不合格のため頼まなかったコマンドは落ちた理由ではないので数えない。
                .filter { com.androidharness.app.agent.CompletionVerifier.SKIPPED_COMMAND !in it.first }.toList() }
            val parts = timed.map { it.first }
            val whenOf = timed.groupBy({ it.first }, { it.second })
            fun kind(p: String): String {
                val l = p.lowercase()
                return when {
                    // 12/30 19:32：門番を作る作業の確認の出力（「合格: 1件 / 不合格: 1件 / 合格率: 50.0%」）の中の「不合格: 」で切れ、
                    // 出力の切れ端が不合格の項目として「その他」に数えられた（記録だけ。判定は変えない）。
                    Regex("^\\d+ ?件 / 合格率").containsMatchIn(p) -> "記録の切り分けの誤り（確認の出力の中の「不合格:」で切れた）"
                    // 01/01 利用者「課題がいつも『コマンドが失敗し繰り返し実行している』になっている」：12/31 の 1 番目「その他」65 回は
                    // 確認用アプリへ渡す道具一式の写しが壊れていた（ENV NG・作業のせいでない）。作業の不合格に混ぜない。
                    "確認用アプリの準備に失敗" in p || "env ng" in l -> "確認用アプリの準備の失敗（作業のせいでない）"
                    "作業場所の写しに失敗" in p -> "確認用アプリへの写しの失敗（作業のせいでない）"
                    "確認用アプリが応答しません" in p -> "確認用アプリが応答しない（作業のせいでない）"
                    "ファイルがありません" in p -> "作るはずのファイルが無い（別の場所・別の名前に作った）"
                    "出力に「" in p && "含みません" in p -> "コマンドは動いたが、期待した出力が出ない"
                    "含みません" in p -> "ファイルの中身に期待した文字が無い"
                    "modulenotfounderror" in l || "no module named" in l || "importerror" in l -> "コマンドが失敗：読み込むモジュール・ファイルが無い"
                    "syntaxerror" in l || "indentationerror" in l -> "コマンドが失敗：プログラムの書き間違い（文法）"
                    "assertionerror" in l || "failed" in l && "test" in l -> "コマンドが失敗：試験の中身が合わない"
                    // 12/27 20:32：「その他」（24h で 28 回・2 番目に多い）に混ざっていた 2 つを分ける（記録だけ。判定は変えない）。
                    "permission denied" in l -> "コマンドが失敗：実行の権限が無い（Permission denied）"
                    "直書きされています" in p -> "コマンドが失敗：実行用アプリの場所の直書き"
                    "no such file" in l || "can't open file" in l || "not found" in l -> "コマンドが失敗：実行するファイル・コマンドが無い"
                    "timed out" in l || "timeout" in l || "時間" in p -> "コマンドが失敗：時間切れ"
                    "traceback" in l || "error" in l -> "コマンドが失敗：実行中のエラー"
                    "コマンドが失敗" in p -> "コマンドが失敗：その他"
                    else -> "その他"
                }
            }
            // 12/28 01:32：例が先頭 110 文字だけで、写しの説明に隠れて何が Permission denied かが見えなかった
            // （24h で 45 回・1 番目に多い）。コマンドの頭 50 文字と、手がかりの言葉の前後 140 文字を並べる（記録だけ）。
            fun example(p: String): String {
                val flat = p.replace(Regex("（32MB を超える[^）]*）"), "").replace("\n", " ")
                val head = flat.substringBefore("[確認用アプリ").take(50)
                val l = flat.lowercase()
                val at = listOf("permission denied", "直書きされています", "no such file", "not found", "error", "exit code")
                    .map { l.indexOf(it) }.firstOrNull { it >= 0 } ?: return flat.substringBefore("[確認用アプリ").take(110)
                val from = (at - 60).coerceAtLeast(0)
                return head + " … " + flat.substring(from, (from + 140).coerceAtMost(flat.length))
            }
            parts.groupBy(::kind).entries.sortedByDescending { it.value.size }.take(10).forEach { (k, v) ->
                val at = v.distinct().flatMap { whenOf[it].orEmpty() }
                add(buildJsonObject { put("kind", k); put("count", v.size)
                    // 01/01：確認用アプリ側の失敗（作業のせいでない）と、本来のテストの不合格を分ける。
                    put("group", if ("作業のせいでない" in k) "確認の基盤" else "本来のテスト")
                    // 12/28 10:32：最後に起きた時刻と、直近 3 時間の回数（対策が入った後に減ったかを見る。記録だけ）。
                    at.maxOrNull()?.let { put("last", lastTime(it)) }
                    put("last3h", at.count { it >= now - 3 * 3_600_000L })
                    put("examples", buildJsonArray { v.map { example(it) }.distinct().take(3).forEach { add(JsonPrimitive(it)) } }) })
            }
        })
        // 01/01 利用者「途中のコマンド失敗として、本来のテスト不合格と別に記録すれば良い」：作業の途中で自分で走らせた確認と同じ
        // コマンドの失敗（初回合格には数えない）と、確認用アプリ側の失敗があった作業の数。
        put("midRunCheckFailTasks", metric(ex.count { it.errorClasses.orEmpty().contains("MIDRUN_CHECK_FAIL") }, ex.size, "実測", "件"))
        put("verifyInfraTasks", metric(ex.count { it.errorClasses.orEmpty().contains("VERIFY_INFRA") }, ex.size, "実測", "件"))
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

    /**
     * 12/24 失敗した作業の理由の内訳。失敗 87 件のうち run_ci.sh の作業だけで 10 件以上失敗しているが、
     * 書き戻しに作業ごとの理由が無く、同じ原因の繰り返しかを確かめられなかった。
     * 失敗した作業ごとに最後の誤りの記録（種類＋原因の要約）でまとめ、多い順に 10 件。題名は 2 件まで例として出す。
     */
    fun failReasons(ex: List<ExperienceEntity>, er: List<ErrorRecordEntity>) = buildJsonArray {
        val lastErr = er.filter { it.taskId != null }.groupBy { it.taskId!! }.mapValues { (_, v) -> v.maxByOrNull { it.occurredAt }!! }
        ex.filter { it.outcome == "FAIL" }.groupBy { it.taskId }.values.map { it.maxByOrNull { e -> e.createdAt }!! }
            .groupBy { e -> lastErr[e.taskId]?.let { it.errorClass + "|" + SelfDiagnosisCause.of(it.message) } ?: ("記録なし|" + (e.errorClasses ?: "誤りの記録なし")) }
            .entries.sortedByDescending { it.value.size }.take(10).forEach { (k, v) ->
                add(buildJsonObject {
                    put("reason", k); put("tasks", v.size); put("tokens", v.sumOf { it.tokens }); put("minutes", v.sumOf { it.minutes })
                    put("examples", buildJsonArray { v.take(2).forEach { add(JsonPrimitive(it.title.take(40))) } })
                    // 12/24 19:40：「再開が 3 回完了しなかった（実行中の予期しない失敗）」が 27 作業・3000 万トークンで最多だが、
                    // 最後の記録は再開の打ち切りだけで、その前に何で止まっていたか（返答の繰り返し・トークンの上限など）が分からない。
                    // その作業の最後より前の誤りの記録を種類＋原因の要約でまとめ、作業数の多い順に 3 件出す。
                    val ids = v.map { it.taskId }.toSet()
                    put("priorErrors", buildJsonObject {
                        er.filter { it.taskId in ids && it.id != lastErr[it.taskId]?.id }
                            .groupBy { it.errorClass + "|" + SelfDiagnosisCause.of(it.message) }
                            .entries.sortedByDescending { e -> e.value.mapNotNull { it.taskId }.toSet().size }.take(3)
                            .forEach { (c, r) -> put(c.take(80), r.mapNotNull { it.taskId }.toSet().size) }
                    })
                })
            }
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
        // 12/31：送る履歴を縮めた作業（ContextCompiler.inGroup）と縮めない作業の比べ（入れた版以降の経験だけ）。
        val since = 1_798_711_200_000L
        val cx = ex.filter { it.createdAt >= since }
        val (cIn, cOut) = cx.partition { com.androidharness.app.agent.ContextCompiler.inGroup(it.taskId) }
        put("firstPassCompiled", rate(cIn.count(::firstPass), cIn.size, "実測"))
        put("firstPassUncompiled", rate(cOut.count(::firstPass), cOut.size, "実測"))
        put("tokensPerOkCompiled", cIn.filter { it.outcome == "SUCCESS" }.let { s -> if (s.isEmpty()) 0L else s.sumOf { it.tokens } / s.size })
        put("tokensPerOkUncompiled", cOut.filter { it.outcome == "SUCCESS" }.let { s -> if (s.isEmpty()) 0L else s.sumOf { it.tokens } / s.size })
        // 12/31 21:32 点検：縮めた組は 45.8%（48 件）対 68.4%（38 件）。これは履歴の縮めだけの版（1ff681b）の数字で、
        // 道具の説明を外す版（c49c36b・1efda28）が入ると同じ組に重なるため、入るころ（12/31 22:00）より後を分けて出す。
        val (cIn2, cOut2) = cx.filter { it.createdAt >= 1_798_722_000_000L }.partition { com.androidharness.app.agent.ContextCompiler.inGroup(it.taskId) }
        put("firstPassCompiledTools", rate(cIn2.count(::firstPass), cIn2.size, "実測"))
        put("firstPassUncompiledTools", rate(cOut2.count(::firstPass), cOut2.size, "実測"))
        // 01/01 縮め方を弱めた版（ContextCompiler.VERSION 2）が入るころ（01/01 02:00）より後を分けて出す。
        val (cIn3, cOut3) = cx.filter { it.createdAt >= 1_798_736_400_000L }.partition { com.androidharness.app.agent.ContextCompiler.inGroup(it.taskId) }
        put("firstPassCompiledV2", rate(cIn3.count(::firstPass), cIn3.size, "実測"))
        put("firstPassUncompiledV2", rate(cOut3.count(::firstPass), cOut3.size, "実測"))
        put("tokensPerOkCompiledV2", cIn3.filter { it.outcome == "SUCCESS" }.let { s -> if (s.isEmpty()) 0L else s.sumOf { it.tokens } / s.size })
        put("tokensPerOkUncompiledV2", cOut3.filter { it.outcome == "SUCCESS" }.let { s -> if (s.isEmpty()) 0L else s.sumOf { it.tokens } / s.size })
        // 12/31 役割分け（RoleSplit.inGroup：考える役と実行役）。入れた版以降で比べる。設定が無効だった作業も組に入るので、
        // featureUsage の roleSplitPlannerRound が 0 のあいだは比べにならない。
        // 3 つの分け方（ExecArm：0 従来・1 実行フロー・2 役割分け）を同じ時期で比べる。
        val rs = ex.filter { it.createdAt >= 1_798_725_600_000L }.groupBy { com.androidharness.app.agent.ExecArm.of(it.taskId) }
        for ((arm, label) in listOf(0 to "Plain", 1 to "Flow", 2 to "Split")) {
            val g = rs[arm].orEmpty()
            put("execArm${label}N", g.size)
            put("firstPassArm$label", rate(g.count(::firstPass), g.size, "実測"))
            put("tokensPerOkArm$label", g.filter { it.outcome == "SUCCESS" }.let { s -> if (s.isEmpty()) 0L else s.sumOf { it.tokens } / s.size })
        }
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
            // 方式別（12/25 範囲 v2）：直近の種類別の範囲だけの当たり。約 50% に近いほど良い。
            val v2 = xs.filter { it.method == Predictor.METHOD_RANGE }
            put(t + "_intervalHitV2", rate(v2.count { it.actual!! in it.low!!..it.high!! }, v2.size, "実測"))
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
        // 12/31 E-1f-2：14 日ぶん毎回全行を見直さず、日ごとに 1 回だけ分ける。
        val exBy = i.experiences.filter(::real).groupBy { dayOf(it.createdAt) }
        val ocBy = i.outcomes.groupBy { dayOf(it.at) }
        val gdBy = i.guards.groupBy { dayOf(it.at) }
        val usBy = i.usage.groupBy { dayOf(it.createdAt) }
        for (d in 0 until 14) {
            val day = dayOf(i.now - d * DAY)
            val ex = exBy[day].orEmpty()
            val oc = ocBy[day].orEmpty()
            val gd = gdBy[day].orEmpty()
            val us = usBy[day].orEmpty()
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
                    val ids = es.map { it.taskId }.toSet()
                    val rr = i.runs.filter { it.startedAt >= from && it.taskId in ids }
                    put("attemptsPerTask", if (rr.isEmpty()) metric(null, 0, "未取得", "回") else ratio(rr.size.toDouble(), rr.map { it.taskId }.toSet().size, "実測", "回"))
                    put("guardAttempts", metric(i.guards.count { it.at >= from && it.model == m }, null, "実測", "回"))
                    put("humanInterventions", metric(i.errors.count { it.occurredAt >= from && it.errorClass == "NEEDS_USER_DECISION" && it.taskId in ids }, null, "集計", "回"))
                    put("byCategory", buildJsonObject {
                        es.groupBy { it.category }.forEach { (c, v) -> put(c, "${v.count(::firstPass)}/${v.size}") }
                    })
                    put("abilitiesNote", "調査・設計・実装・原因分析・修正・テスト・レビューの能力は、作業の種類別の初回合格（byCategory）で近似する（推定）。応答時間・制限の発生率は未取得")
                })
            }
        }
    }

    // ───────── 12/22 追加：評価材料の不足の補い ─────────

    /** 2.1 再試行・再開：実行の履歴から。累積の試行回数（実行の回数）と、2 回目以降の実行の消費。 */
    fun retries(rn: List<RunEventEntity>, us: List<UsageEventEntity>, er: List<ErrorRecordEntity>,
                tasks: List<WorkTaskEntity> = emptyList(), now: Long = System.currentTimeMillis()) = buildJsonObject {
        if (rn.isEmpty()) { put("note", "実行の履歴はこの版から記録（それより前は未取得）"); put("runs", metric(null, 0, "未取得", "回")); return@buildJsonObject }
        val byTask = rn.groupBy { it.taskId }.mapValues { (_, v) -> v.sortedBy { it.startedAt } }
        val extra = byTask.values.flatMap { it.drop(1) }
        val bySession = us.groupBy { it.sessionId }
        fun tok(r: RunEventEntity) = bySession[r.sessionId].orEmpty().filter { it.createdAt in r.startedAt..r.endedAt }.sumOf { it.inputTokens + it.outputTokens }
        put("runs", metric(rn.size, byTask.size, "実測", "回"))
        put("attemptsPerTask", ratio(rn.size.toDouble(), byTask.size, "実測", "回"))
        put("tasksRetried", metric(byTask.values.count { it.size > 1 }, byTask.size, "実測", "件"))
        put("retryRuns", metric(extra.size, rn.size, "実測", "回"))
        put("retryTokens", metric(extra.sumOf(::tok), extra.size, "集計", "トークン"))
        put("retryMinutes", metric(extra.sumOf { it.endedAt - it.startedAt } / 60_000.0, extra.size, "実測", "分"))
        put("endings", buildJsonObject { rn.groupBy { it.status }.forEach { (k, v) -> put(k, v.size) } })
        // 12/27 利用者「1 回目の合格だけでなく、何回で合格したか、2・3 回と進むにつれて合格率が上がっているかを集計」：
        // 作業ごとの実行の回数（この期間の実行）で、k 回目に合格した数・k 回目まで進んだのに決まらなかった数を数え、
        // k 回目の合格率＝k 回目に合格した数 ÷（k 回目まで進んだ作業 − k 回目でまだ進行中の作業）、累計の合格率＝k 回目までに合格した数 ÷ 決着した作業。
        run {
            val state = tasks.associateBy({ it.id }, { it.progressState })
            val done = WorkTimelineRepository.TASK_STATE_COMPLETED
            val gaveUp = setOf(WorkTimelineRepository.TASK_STATE_FAILED, WorkTimelineRepository.TASK_STATE_REJECTED)
            val n = byTask.mapValues { it.value.size }
            val resolved = n.keys.filter { state[it] == done || state[it] in gaveUp }
            put("attemptsToPass", buildJsonArray {
                // 12/28 利用者「6 回以上の項目は不要では」：打ち切りがあるので 6 回目には進まない。5 回目までにし、その回の後に失敗・却下で終わった数（stopped）とまだ作業中の数（open）を出す。
                for (k in 1..5) {
                    val reached = n.filter { it.value >= k }.keys
                    val open = reached.count { n[it] == k && state[it] != done && state[it] !in gaveUp }
                    val passed = reached.count { n[it] == k && state[it] == done }
                    val stopped = reached.count { n[it] == k && state[it] in gaveUp }
                    val passedTotal = resolved.count { state[it] == done && n[it]!! <= k }
                    val den = reached.size - open
                    add(buildJsonObject {
                        put("k", "$k 回目"); put("reached", reached.size); put("passed", passed); put("stopped", stopped); put("open", open)
                        put("rate", if (den > 0) Math.round(1000.0 * passed / den) / 10.0 else 0.0)
                        put("cumulative", if (resolved.isNotEmpty()) Math.round(1000.0 * passedTotal / resolved.size) / 10.0 else 0.0)
                    })
                }
            })
        }
        // 12/28 05:32 定期点検：前の回で失敗・中断した作業（2 回目以降の実行）は強いモデルが空くまで先送りする（MT4）が、
        // 先送りで枠が空くほうが損か、強いモデルのほうが本当に合格するかが分からない。2 回目以降の実行をモデルごとに、
        // その実行で合格した（作業が完了・その実行が最後で completed）数で出す（記録だけ）。
        run {
            val state = tasks.associateBy({ it.id }, { it.progressState })
            val lastRun = byTask.mapValues { it.value.last().id }
            put("retryByModel", buildJsonArray {
                extra.groupBy { it.model ?: "不明" }.entries.sortedByDescending { it.value.size }.take(15).forEach { (m, v) ->
                    val ok = v.count { it.status == "completed" && lastRun[it.taskId] == it.id && state[it.taskId] == WorkTimelineRepository.TASK_STATE_COMPLETED }
                    add(buildJsonObject { put("model", m); put("runs", v.size); put("passed", ok)
                        put("rate", Math.round(1000.0 * ok / v.size) / 10.0) })
                }
            })
        }
        // 12/24：1 回の実行の上限（150 万トークン）を下げて早めに分けるかを決めるため、完了した作業 1 件の合計トークンの分布を出す。
        run {
            val per = byTask.filter { (_, v) -> v.last().status == "completed" }.map { (_, v) -> v.sumOf(::tok) }.sorted()
            fun q(p: Double) = if (per.isEmpty()) 0L else per[((per.size - 1) * p).toInt()]
            put("successTokens", buildJsonObject { put("n", per.size); put("p50", q(0.5)); put("p75", q(0.75)); put("p90", q(0.9)); put("p95", q(0.95))
                put("over500k", per.count { it > 500_000 }); put("over800k", per.count { it > 800_000 }); put("over1200k", per.count { it > 1_200_000 }) })
            // 12/24 13:35：上限（150 万）で止まった回（24h で 50 回・563 分・7600 万トークン）を早めに止めて良いかを決めるため、
            // 完了で終わった 1 回の実行のトークンの分布と、上限で止まった作業がその後どう終わったか（最後の回の状態）を出す。
            val runTok = rn.filter { it.status == "completed" }.map(::tok).sorted()
            fun rq(p: Double) = if (runTok.isEmpty()) 0L else runTok[((runTok.size - 1) * p).toInt()]
            put("completedRunTokens", buildJsonObject { put("n", runTok.size); put("p50", rq(0.5)); put("p90", rq(0.9)); put("p95", rq(0.95)); put("p99", rq(0.99))
                put("over600k", runTok.count { it > 600_000 }); put("over1000k", runTok.count { it > 1_000_000 }) })
            val hit = byTask.filter { (_, v) -> v.any { it.reason == com.androidharness.app.agent.TaskBudget.TOKEN_LIMIT } }
            put("tokenLimitTasks", buildJsonObject {
                put("n", hit.size)
                put("laterCompletedRun", hit.count { (_, v) -> val i = v.indexOfLast { it.reason == com.androidharness.app.agent.TaskBudget.TOKEN_LIMIT }; v.drop(i + 1).any { it.status == "completed" } })
                put("lastStatus", buildJsonObject { hit.values.groupBy { it.last().status }.forEach { (k, v) -> put(k, v.size) } })
                // 12/25 11:40：上限で止まった 47 作業のうち 39 作業は、その後 24h に実行が無いまま（30 分後に別のモデルで続けるはず）。
                // 続かない理由（今の状態・中断の理由・再試行の時刻を過ぎたのに動いていないか）を見分けるため、今の作業の状態を出す。
                val byId = tasks.associateBy { it.id }
                val stalled = hit.filter { (_, v) -> v.last().status != "completed" }.keys.mapNotNull { byId[it] }
                put("stalledState", buildJsonObject { stalled.groupBy { it.progressState }.forEach { (k, v) -> put(k, v.size) } })
                put("stalledReasons", buildJsonObject {
                    stalled.groupBy { it.interruptionReason.orEmpty().replace(Regex("[0-9]+"), "#").take(60) }
                        .entries.sortedByDescending { it.value.size }.take(5).forEach { (k, v) -> put(k.ifBlank { "（なし）" }, v.size) }
                })
                put("stalledRetryDue", stalled.count { it.progressState == com.androidharness.app.data.WorkTimelineRepository.TASK_STATE_PAUSED && (it.retryAfter ?: 0L) <= now })
                put("stalledRunning", stalled.count { it.runState != null })
                put("stalledNoTask", hit.count { (_, v) -> v.last().status != "completed" } - stalled.size)
            })
            // 12/24 16:40：「同じ返事の繰り返し」での打ち切りが 24h で 50→58 回（444 分・2300 万トークン）と増え続けている。
            // 打ち切り後に別のモデルで再開して完了しているのか（打ち切りが早すぎる）、同じことを繰り返すのか（作業の書き方の問題）、
            // 特定のモデルに偏るのかを見分けるため、ループの打ち切りで止まった作業のその後と、止まった回のモデル・長さを出す。
            fun isLoop(r: RunEventEntity) = r.reason.orEmpty().let { s -> com.androidharness.app.agent.LoopStopSummary.LOOP_REASONS.any { it in s } }
            val loopHit = byTask.filter { (_, v) -> v.any(::isLoop) }
            val loopRuns = rn.filter(::isLoop)
            put("loopStopTasks", buildJsonObject {
                put("n", loopHit.size)
                put("runs", loopRuns.size)
                put("laterCompletedRun", loopHit.count { (_, v) -> val i = v.indexOfLast(::isLoop); v.drop(i + 1).any { it.status == "completed" } })
                put("nextRunCompleted", loopHit.count { (_, v) -> val i = v.indexOfFirst(::isLoop); v.getOrNull(i + 1)?.status == "completed" })
                put("nextRunLoopAgain", loopHit.count { (_, v) -> val i = v.indexOfFirst(::isLoop); v.getOrNull(i + 1)?.let(::isLoop) == true })
                put("nextRunSameModel", loopHit.count { (_, v) -> val i = v.indexOfFirst(::isLoop); val nx = v.getOrNull(i + 1); nx != null && nx.model != null && nx.model == v[i].model })
                put("lastStatus", buildJsonObject { loopHit.values.groupBy { it.last().status }.forEach { (k, v) -> put(k, v.size) } })
                put("byModel", buildJsonObject {
                    loopRuns.groupBy { it.model ?: "不明" }.entries.sortedByDescending { it.value.size }.take(6).forEach { (k, v) -> put(k, v.size) }
                })
                // 12/25：打ち切りの割合をモデルごとに比べるための分母（そのモデルの実行の回数）。
                put("runsByModel", buildJsonObject {
                    val all = rn.groupBy { it.model ?: "不明" }
                    loopRuns.groupBy { it.model ?: "不明" }.entries.sortedByDescending { it.value.size }.take(6).forEach { (k, _) -> put(k, all[k]?.size ?: 0) }
                })
                val mins = loopRuns.map { (it.endedAt - it.startedAt) / 60_000 }.sorted()
                put("runMinutesP50", if (mins.isEmpty()) 0L else mins[(mins.size - 1) / 2])
                put("runTokensP50", loopRuns.map { tok(it).toLong() }.sorted().let { if (it.isEmpty()) 0L else it[(it.size - 1) / 2] })
            })
            // 12/25 04:40：失敗の最多「再開が 3 回完了しなかった（予期しない失敗）」が 26→33 作業・2800 万トークン・5745 分に増えた。
            // 再開の回数は完了でしか 0 に戻らないため、混雑・実行用アプリの応答なし・トークンの上限など一時的な止まりでも
            // 3 回の枠を使い切っている疑いがある。打ち切りで失敗にした作業ごとに、最後に完了した回より後の止まり方を出し、
            // 一時的な止まりが枠を使ったのか、同じ打ち切り（ループ）を繰り返したのかを見分ける（推測で直さないため、先に記録）。
            val cbIds = er.filter { it.taskId != null && it.message.contains("回完了しなかったため自動再開を停止") }.mapNotNull { it.taskId }.toSet()
            put("circuitTasks", buildJsonObject {
                val tails = cbIds.mapNotNull { id -> byTask[id]?.let { v -> val i = v.indexOfLast { it.status == "completed" }; v.drop(i + 1) } }.filter { it.isNotEmpty() }
                fun kind(r: RunEventEntity): String {
                    val s = r.reason.orEmpty().lowercase()
                    return when {
                        isLoop(r) -> "ループの打ち切り"
                        r.reason == com.androidharness.app.agent.TaskBudget.TOKEN_LIMIT -> "トークンの上限"
                        "high demand" in s || "overloaded" in s || "rate limit" in s || "429" in s -> "混雑・利用制限"
                        "実行用アプリが応答しません" in s || "stream stalled" in s || "connection" in s || "timeout" in s || "timed out" in s -> "通信・実行用アプリ"
                        "reasoning without producing" in s || "no output" in s -> "空の返答"
                        else -> "その他"
                    }
                }
                put("n", cbIds.size)
                put("withRuns", tails.size)
                put("tailRuns", tails.sumOf { it.size })
                put("tailRunsByKind", buildJsonObject { tails.flatten().groupBy(::kind).entries.sortedByDescending { it.value.size }.forEach { (k, v) -> put(k, v.size) } })
                put("tasksAllLoop", tails.count { t -> t.all(::isLoop) })
                put("tasksWithTransient", tails.count { t -> t.any { kind(it) in setOf("混雑・利用制限", "通信・実行用アプリ", "空の返答") } })
                put("tasksWithTokenLimit", tails.count { t -> t.any { kind(it) == "トークンの上限" } })
                put("tasksSameModelAll", tails.count { t -> t.size > 1 && t.mapNotNull { it.model }.toSet().size == 1 })
                put("patterns", buildJsonObject {
                    tails.groupBy { t -> t.takeLast(3).joinToString("→") { kind(it) } }.entries.sortedByDescending { it.value.size }.take(6).forEach { (k, v) -> put(k, v.size) }
                })
                put("note", "最後に完了した回より後の止まり方（24h の実行の履歴の範囲だけ）。一時的な止まり＝混雑・利用制限・通信・実行用アプリ・空の返答")
            })
        }
        // 12/25 MT5（提供元ごとの同時実行の上限）：上限を入れる前に、同じ提供元を同時に使う作業が多いほど混雑・利用制限で止まるのかを確かめる。
        // 1 回の実行の提供元は、その実行の時間内の呼び出しの記録で最も多い提供元。始めたときに同じ提供元で動いていた他の実行の数ごとに、
        // 混雑・利用制限で終わった割合を出す（差が無ければ上限は効かないので入れない）。
        put("providerLoad", providerLoad(rn, bySession))
        // 12/24 利用者「効率の改善を最優先で」：完了以外で終わった回（中断 471 回 / 1199 回）の理由の内訳。数字は # にまとめ、多い順に 15 件。
        put("pauseReasons", buildJsonArray {
            rn.filter { it.status != "completed" }.groupBy { (it.reason ?: "理由なし").replace(Regex("[0-9a-f]{7,}|\\d+"), "#").take(80) }
                .entries.sortedByDescending { it.value.size }.take(15).forEach { (k, v) ->
                    add(buildJsonObject { put("reason", k); put("runs", v.size); put("tasks", v.map { it.taskId }.toSet().size)
                        put("minutes", v.sumOf { it.endedAt - it.startedAt } / 60_000); put("tokens", v.sumOf(::tok))
                        // 12/27 18:32：通信の切断（+28 回）が提供元・モデルに偏るか、時間の上限（14 回）が今も起きているかを見分ける（記録だけ）。
                        put("last", lastTime(v.maxOf { it.endedAt }))
                        put("byModel", buildJsonObject {
                            v.groupingBy { it.model ?: "不明" }.eachCount().entries.sortedByDescending { it.value }.take(3).forEach { (m, n) -> put(m, n) }
                        }) })
                }
        })
        // 自律的な復旧：途中で止まった（完了以外で終わった）回があり、その後に利用者の判断なしで完了した作業の割合。
        val needUser = er.filter { it.errorClass == "NEEDS_USER_DECISION" }.mapNotNull { it.taskId }.toSet()
        val interrupted = byTask.filter { (_, v) -> v.dropLast(1).any { it.status != "completed" } || (v.size > 1 && v.first().status != "completed") }
        put("autonomousRecovery", rate(interrupted.count { (id, v) -> v.last().status == "completed" && id !in needUser }, interrupted.size, "実測"))
    }

    /** 中断の理由ごとの最後の時刻（端末の時刻で「MM/dd HH:mm」）。 */
    fun lastTime(ms: Long): String = java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN).format(java.util.Date(ms))

    /** 混雑・利用制限で終わった回か（429・high demand・overloaded・rate limit）。 */
    fun isCongestion(r: RunEventEntity): Boolean = r.status != "completed" && r.reason.orEmpty().lowercase().let { s ->
        "high demand" in s || "overloaded" in s || "rate limit" in s || "429" in s || "too many requests" in s }

    /** 提供元ごとの同時実行と混雑の関係（MT5 の前の記録）。 */
    fun providerLoad(rn: List<RunEventEntity>, bySession: Map<String, List<UsageEventEntity>>): JsonObject = buildJsonObject {
        // 呼び出しの記録が無い回（混雑などで最初の呼び出しが失敗した回）は、モデル名から提供元を当てる（他の回の呼び出しの記録で最も多い提供元）。
        val providerByModel: Map<String, String> = bySession.values.flatten().groupBy { it.model }
            .mapValues { (_, v) -> v.groupingBy { it.providerName }.eachCount().maxByOrNull { it.value }!!.key }
        var fromModel = 0
        fun provider(r: RunEventEntity): String = bySession[r.sessionId].orEmpty().filter { it.createdAt in r.startedAt..r.endedAt }
            .groupingBy { it.providerName }.eachCount().maxByOrNull { it.value }?.key
            ?: r.model?.let { providerByModel[it] }?.also { fromModel++ } ?: "不明"
        val withP = rn.map { it to provider(it) }
        val known = withP.filter { it.second != "不明" }
        // 始めたときに同じ提供元で動いていた他の実行の数（0・1・2・3 以上）。
        fun overlap(r: RunEventEntity, p: String) = known.count { (o, op) -> op == p && o.id != r.id && o.startedAt <= r.startedAt && o.endedAt > r.startedAt }
        val buckets = known.groupBy { (r, p) -> overlap(r, p).coerceAtMost(3) }
        put("byOverlap", buildJsonObject {
            for (k in 0..3) {
                val v = buckets[k].orEmpty()
                put(if (k == 3) "3以上" else k.toString(), buildJsonObject {
                    put("runs", v.size); put("congestion", v.count { isCongestion(it.first) })
                    put("congestionRate", if (v.isEmpty()) 0.0 else Math.round(v.count { isCongestion(it.first) } * 1000.0 / v.size) / 10.0)
                })
            }
        })
        put("byProvider", buildJsonArray {
            withP.groupBy { it.second }.entries.sortedByDescending { it.value.size }.take(8).forEach { (p, v) ->
                val rs = v.map { it.first }
                // 同じ提供元で同時に動いた実行の最大数（開始と終了の並びを順に数える）。
                val ev = rs.flatMap { listOf(it.startedAt to 1, it.endedAt to -1) }.sortedWith(compareBy({ it.first }, { it.second }))
                var cur = 0; var peak = 0
                for ((_, d) in ev) { cur += d; if (cur > peak) peak = cur }
                add(buildJsonObject {
                    put("provider", p); put("runs", rs.size); put("peakConcurrent", peak)
                    put("congestion", rs.count(::isCongestion))
                    put("congestionMinutes", rs.filter(::isCongestion).sumOf { it.endedAt - it.startedAt } / 60_000)
                })
            }
        })
        put("unknownProvider", withP.size - known.size)
        put("providerFromModel", fromModel)
        // まだ不明の回のモデル（混雑で終わった回の数つき）。
        put("unknownByModel", buildJsonArray {
            withP.filter { it.second == "不明" }.map { it.first }.groupBy { it.model ?: "（なし）" }.entries
                .sortedByDescending { it.value.size }.take(5).forEach { (m, v) ->
                    add(buildJsonObject { put("model", m); put("runs", v.size); put("congestion", v.count(::isCongestion)) })
                }
        })
        put("note", "提供元は実行の時間内の呼び出しの記録で最も多いもの。呼び出しが無い回はモデル名から当てる（providerFromModel）。それでも分からない回は不明（unknownByModel）。byOverlap は始めたときに同じ提供元で動いていた他の実行の数ごとの、混雑・利用制限で終わった割合")
    }

    /** 2.2 目的の達成：完了の根拠（確認の合格）と、完了後の不具合（完了後にまた確認・実行された）。目的そのものは未検証。 */
    fun purpose(oc: List<OutcomeEventEntity>, tasks: List<WorkTaskEntity>) = buildJsonObject {
        val byTask = oc.groupBy { it.taskId }
        put("completedWithEvidence", metric(byTask.values.count { v -> v.any { it.verified } }, byTask.size, "実測", "件"))
        put("evidenceStrength", buildJsonObject {
            val last = byTask.values.map { v -> v.maxBy { it.at } }.filter { it.verified }
            put("fileAndCommand", metric(last.count { it.implConfirmed != null && it.checksTotal > 1 }, last.size, "実測", "件"))
            put("commandOnly", metric(last.count { it.implConfirmed == null }, last.size, "実測", "件"))
        })
        // 一度合格した後に、また不合格になった（後の作業や再実行で壊れた）。
        put("brokenAfterPass", metric(byTask.values.count { v -> val s = v.sortedBy { it.at }; val i = s.indexOfFirst { it.verified }; i >= 0 && s.drop(i + 1).any { !it.verified } }, byTask.size, "実測", "件"))
        put("requirementMatch", metric(null, null, "未検証"))
        put("humanRework", metric(null, null, "未取得"))
        put("purposeAchieved", metric(null, byTask.size, "未検証"))
        put("note", "要求と成果物の一致は、確認の内容が要求を正しく表しているかを確かめる方法が無いため未検証。人間による修正は、利用者が直した記録を取っていないため未取得。成功と断定しない")
    }

    /** 2.3 リスク予測：作業前に確率で出したリスクと、実際に起きたかを対応させる。警告＝確率 50% 以上。 */
    /** リスク予測の段（0〜10%・10〜25%・25% 以上）。 */
    val RISK_BANDS = listOf("0-10" to 0.0.rangeUntil(0.10), "10-25" to 0.10.rangeUntil(0.25), "25-100" to 0.25.rangeUntil(1.0001))

    /** リスク予測の組の採点（件数・起きた数・ブライア・予測なしとの差 skill・上位 20% の lift）。 */
    fun riskScore(xs: List<PredictionEntity>) = buildJsonObject {
        val occurred = xs.count { it.actual == 1.0 }
        val base = if (xs.isEmpty()) 0.0 else occurred.toDouble() / xs.size
        val brier = xs.map { (it.predicted!! - it.actual!!).let { d -> d * d } }.average()
        val baseBrier = xs.map { (base - it.actual!!).let { d -> d * d } }.average()
        put("occurred", metric(occurred, xs.size, "実測", "件"))
        put("brier", metric(Math.round(brier * 1000) / 1000.0, xs.size, "実測"))
        put("skill", metric(if (baseBrier == 0.0) null else Math.round((1 - brier / baseBrier) * 1000) / 1000.0, xs.size, if (baseBrier == 0.0) "評価不能" else "集計"))
        val top = xs.sortedByDescending { it.predicted!! }.take(maxOf(1, xs.size / 5))
        put("top20Lift", if (occurred == 0) metric(null, xs.size, "評価不能")
            else metric(Math.round(top.count { it.actual == 1.0 }.toDouble() / top.size / base * 100) / 100.0, top.size, "集計", "倍"))
    }

    /**
     * 12/26 03:35（P3 の子）：種類だけの予測（v1・v3）は上位 20% の lift が 1 倍未満で、対策を当てる目印にならなかった。
     * 始める前か始めた直後に分かる手がかり（使ったモデル・完了確認か・種類）ごとの発生率と全体との比（lift）を経験から出し、
     * 次の予測の手がかりを選ぶ（記録だけ。予測の方式は変えない）。件数 [RISK_FEATURE_MIN_N] 以上の手がかりを lift の高い順に 8 件まで。
     */
    const val RISK_FEATURE_MIN_N = 10

    fun riskFeatures(ex: List<ExperienceEntity>, r: String) = buildJsonObject {
        val xs = ex.filter { it.outcome != "INFRA" }
        val occ = xs.count { Predictor.occurred(r, it, emptySet()) }
        put("overall", rate(occ, xs.size, "実測"))
        if (xs.isEmpty() || occ == 0) return@buildJsonObject
        val base = occ.toDouble() / xs.size
        fun modelsOf(e: ExperienceEntity) = e.models.orEmpty().split(',').map { it.substringBefore('=').trim() }.filter { it.isNotEmpty() }.toSet()
        val groups = mutableMapOf<String, MutableList<ExperienceEntity>>()
        for (e in xs) {
            for (m in modelsOf(e)) groups.getOrPut("モデル:$m") { mutableListOf() } += e
            groups.getOrPut(if (e.title.startsWith("中期目標の完了確認")) "完了確認" else "完了確認以外") { mutableListOf() } += e
            groups.getOrPut("種類:${e.category}") { mutableListOf() } += e
        }
        put("byFeature", buildJsonObject {
            groups.filter { it.value.size >= RISK_FEATURE_MIN_N }.map { (k, g) -> Triple(k, g.size, g.count { Predictor.occurred(r, it, emptySet()) }) }
                .sortedByDescending { it.third.toDouble() / it.second }.take(8).forEach { (k, n, c) ->
                    put(k, buildJsonObject {
                        put("rate", rate(c, n, "実測"))
                        put("lift", metric(Math.round(c.toDouble() / n / base * 100) / 100.0, n, "集計", "倍"))
                    })
                }
        })
    }

    fun risk(ps: List<PredictionEntity>, ex: List<ExperienceEntity> = emptyList()) = buildJsonObject {
        var any = false
        for (r in Predictor.RISKS) {
            val xs = ps.filter { it.target == "RISK_$r" && it.actual != null && it.predicted != null }
            if (xs.isEmpty()) { put(r, metric(null, 0, "評価不能")); continue }
            any = true
            val base = xs.map { it.actual!! }.average()
            val brier = xs.map { (it.predicted!! - it.actual!!).let { d -> d * d } }.average()
            val baseBrier = xs.map { (base - it.actual!!).let { d -> d * d } }.average()
            val warn = xs.filter { it.predicted!! >= 0.5 }
            val hit = warn.count { it.actual == 1.0 }
            val occurred = xs.count { it.actual == 1.0 }
            put(r, buildJsonObject {
                put("occurred", metric(occurred, xs.size, "実測", "件"))
                put("warned", metric(warn.size, xs.size, "実測", "件"))
                put("falseAlarms", metric(warn.size - hit, warn.size, "実測", "件"))
                put("missed", metric(occurred - hit, occurred, "実測", "件"))
                put("precision", rate(hit, warn.size, "実測"))
                put("recall", rate(hit, occurred, "実測"))
                put("brier", metric(Math.round(brier * 1000) / 1000.0, xs.size, "実測"))
                put("skill", metric(if (baseBrier == 0.0) null else Math.round((1 - brier / baseBrier) * 1000) / 1000.0, xs.size, if (baseBrier == 0.0) "評価不能" else "集計"))
                // 12/25 15:35 予測したリスクへの対策（P3）の前に：0.5 以上の警告は 0 件なので、予測の段ごとの実際の発生率と、
                // 予測の上位 20% の発生率が全体の何倍か（lift）を出し、対策を当てる閾値があるかを確かめる（記録だけ）。
                put("bands", buildJsonObject {
                    for ((label, range) in RISK_BANDS) {
                        val b = xs.filter { it.predicted!! >= range.start && it.predicted!! < range.endExclusive }
                        put(label, rate(b.count { it.actual == 1.0 }, b.size, "実測"))
                    }
                })
                val top = xs.sortedByDescending { it.predicted!! }.take(maxOf(1, xs.size / 5))
                val topRate = top.count { it.actual == 1.0 }.toDouble() / top.size
                put("top20Rate", rate(top.count { it.actual == 1.0 }, top.size, "実測"))
                put("top20Lift", if (occurred == 0) metric(null, xs.size, "評価不能")
                    else metric(Math.round(topRate / (occurred.toDouble() / xs.size) * 100) / 100.0, top.size, "集計", "倍"))
                // 12/25 19:35：リスクの予測を v3 に変えたので、方式ごとの件数・ブライア・skill・上位 20% の lift を並べて前後を比べる。
                put("byMethod", buildJsonObject {
                    for ((m, ys) in xs.groupBy { it.method }) put(m, riskScore(ys))
                })
                if (r != "GUARD" && ex.isNotEmpty()) put("features", riskFeatures(ex, r))
            })
        }
        put("mitigation", metric(null, null, "未取得"))
        put("note", if (any) "確率で出してブライアスコアで採点（何でも起きると言えば誤警告で点が下がる）。予測したリスクへの対策はまだ行っていない（未取得）"
            else "リスク予測はこの版から記録（それより前は未取得）")
    }

    /** 2.4 失敗からの学習：同じ種類の作業で前に起きた失敗の原因が、また起きたか。知識を渡した作業と渡さなかった作業で比べる（関連であって因果ではない＝推定）。 */
    fun learning(ex: List<ExperienceEntity>, allErrors: List<ErrorRecordEntity>, rets: List<RetrievalEntity>,
                 knowledge: List<KnowledgeEntity> = emptyList(), allEx: List<ExperienceEntity> = ex) = buildJsonObject {
        val catOf = ex.associate { it.taskId to it.category }
        val fails = allErrors.filter { it.taskId != null && it.errorClass in setOf("TASK_FAILED", "VERIFICATION_FAILED", "OUTPUT_LOOP", "EXCEPTION") }
        // 12/29：作業×誤りの二重の繰り返しで原因の文（正規表現）を毎回作り、evalPart_learning が平均 89 秒×窓 5 つ。原因は誤りごとに 1 回だけ作り、種類・作業ごとに分けておく（結果は同じ）。
        val causeCache = java.util.IdentityHashMap<ErrorRecordEntity, String>()
        val causeOf = { e: ErrorRecordEntity -> causeCache.getOrPut(e) { e.errorClass + "|" + SelfDiagnosisCause.of(e.message) } }
        val failsByCat = fails.groupBy { catOf[it.taskId] }
        val failsByTask = fails.groupBy { it.taskId }
        val injected = rets.filter { it.injected.length > 2 }.map { it.taskId }.toSet()
        // 12/24 23:40 定期点検：記憶ありでも再発するとき、渡した知識にその原因の元の作業（失敗した作業の経験）が含まれていたか。
        // 含まれていれば「注意書きはあったが効かなかった」（書き方・強制の仕方の問題）、無ければ「取り出せていない」（取り出し方の問題）。
        val taskOfEx = allEx.associate { it.id to it.taskId }
        val evTasksOf = knowledge.associate { k -> k.id to k.evidence.split(',').mapNotNull { taskOfEx[it.trim()] }.toSet() }
        // 12/25 01:40：注意書きが無かったとき、元の作業からの知識が（取り消されずに）あったのか、そもそも書き残していないのか。
        val usableEvTasks = knowledge.filter { it.status != "RETIRED" && it.supersededBy == null }.flatMap { evTasksOf[it.id] ?: emptySet() }.toSet()
        val injectedTasksOf = rets.filter { it.injected.length > 2 }.groupBy { it.taskId }.mapValues { (_, rs) ->
            rs.flatMap { r -> r.injected.split(',').map { it.substringBefore(':').trim() } }.flatMap { evTasksOf[it] ?: emptySet() }.toSet()
        }
        // 12/25 16:40 定期点検：注意書きが渡る割合が急に落ちた（返答の繰り返し 16/24→1/26）。元の作業の知識が検索の候補（上位 30）に
        // 入っていて落ちたのか（並べ方・件数の上限の問題）、候補にも入っていないのか（探し方の問題）を分ける（記録だけ）。
        val candidateIdsOf = rets.groupBy { it.taskId }.mapValues { (_, rs) ->
            rs.flatMap { r -> r.candidates.split(',').map { it.substringBefore(':').trim() }.filter { it.isNotEmpty() } }.toSet()
        }
        val usableKnowledge = knowledge.filter { it.status != "RETIRED" && it.supersededBy == null }
        var exposed = 0; var recurred = 0; var expWith = 0; var recWith = 0; var expWo = 0; var recWo = 0
        // 12/24 22:40 定期点検：再発率は記憶あり 9.1%・なし 10.8% でほとんど差が無い。どの原因が記憶を渡してもまた起きるのかを見分ける。
        val byCause = mutableMapOf<String, IntArray>() // [再発 計, 再発 記憶あり, 再発 記憶なし, 記憶あり・注意書きあり, 記憶あり・注意書きなし, うち元の作業の知識はある, うち元の作業の知識が無い, 知識はあり候補に入った, 知識はあり候補に無い]
        for (e in ex) {
            val start = e.createdAt - e.minutes * 60_000L
            val knownErrs = failsByCat[e.category].orEmpty().filter { it.taskId != e.taskId && it.occurredAt < start }
            val known = knownErrs.map(causeOf).toSet()
            if (known.isEmpty()) continue
            exposed++
            val mine = failsByTask[e.taskId].orEmpty().map(causeOf).toSet()
            val again = mine.any { it in known }
            if (again) recurred++
            for (c in mine.filter { it in known }) {
                val a = byCause.getOrPut(c.take(100)) { IntArray(9) }
                a[0]++
                if (e.taskId in injected) {
                    a[1]++
                    val src = knownErrs.filter { causeOf(it) == c }.mapNotNull { it.taskId }.toSet()
                    if ((injectedTasksOf[e.taskId] ?: emptySet()).any { it in src }) a[3]++
                    else {
                        a[4]++
                        if (src.any { it in usableEvTasks }) {
                            a[5]++
                            val srcKnowledge = usableKnowledge.filter { k -> (evTasksOf[k.id] ?: emptySet()).any { it in src } }.map { it.id }
                            if (srcKnowledge.any { it in (candidateIdsOf[e.taskId] ?: emptySet()) }) a[7]++ else a[8]++
                        } else a[6]++
                    }
                } else a[2]++
            }
            if (e.taskId in injected) { expWith++; if (again) recWith++ } else { expWo++; if (again) recWo++ }
        }
        put("tasksFacingKnownFailure", metric(exposed, ex.size, "集計", "件"))
        put("knownFailureRecurred", rate(recurred, exposed))
        put("recurredWithMemory", rate(recWith, expWith, "推定"))
        put("recurredWithoutMemory", rate(recWo, expWo, "推定"))
        put("failuresRecorded", metric(fails.size, null, "実測", "件"))
        put("recurredCauses", buildJsonArray {
            byCause.entries.sortedByDescending { it.value[0] }.take(8).forEach { (c, a) ->
                add(buildJsonObject { put("cause", c); put("tasks", a[0]); put("withMemory", a[1]); put("withoutMemory", a[2])
                    put("withMemoryNoteGiven", a[3]); put("withMemoryNoteMissing", a[4])
                    put("noteMissingKnowledgeExists", a[5]); put("noteMissingNoKnowledge", a[6])
                    put("noteMissingWasCandidate", a[7]); put("noteMissingNotCandidate", a[8]) })
            }
        })
        put("note", "同じ種類の作業で前に起きた失敗の原因（誤りの種類＋原因の要約）が、後の作業でまた起きた割合。記憶を渡したかどうかで分けるが、作業の選ばれ方が違うので差は推定")
    }

    /** 2.6 自己改善：ハーネスが自分で作った改善の作業（自己診断・振り返り）が完了した前後 3 日の成績。他の変化も混ざるので推定。 */
    fun improvement(i: Input, from: Long) = buildJsonObject {
        val imp = i.tasks.filter { (it.id.startsWith("selfdiag-") || it.id.startsWith("selfcheck-")) && it.completedAt != null && it.completedAt >= from }
        put("found", metric(i.tasks.count { (it.id.startsWith("selfdiag-") || it.id.startsWith("selfcheck-")) && it.createdAt >= from }, null, "実測", "件"))
        put("done", metric(imp.size, null, "実測", "件"))
        val ex = i.experiences.filter(::real)
        put("items", buildJsonArray {
            imp.sortedByDescending { it.completedAt }.take(10).forEach { t ->
                val at = t.completedAt!!
                val before = ex.filter { it.createdAt in (at - 3 * DAY) until at }
                val after = ex.filter { it.createdAt in at until (at + 3 * DAY) && it.createdAt <= i.now }
                fun tps(es: List<ExperienceEntity>) = ratio(es.sumOf { it.tokens }.toDouble(), es.count { it.outcome == "SUCCESS" }, "推定", "トークン")
                add(buildJsonObject {
                    put("title", t.title.take(50)); put("completedAt", at)
                    put("firstPassBefore", rate(before.count(::firstPass), before.size, "推定")); put("firstPassAfter", rate(after.count(::firstPass), after.size, "推定"))
                    put("tokensPerSuccessBefore", tps(before)); put("tokensPerSuccessAfter", tps(after))
                    put("minutesBefore", ratio(before.sumOf { it.minutes }.toDouble(), before.size, "推定", "分")); put("minutesAfter", ratio(after.sumOf { it.minutes }.toDouble(), after.size, "推定", "分"))
                    put("sideEffect", if (before.size < 5 || after.size < 5) "データ不足" else if (after.count(::firstPass) * before.size < before.count(::firstPass) * after.size) "改善後に初回合格が下がった" else "下がっていない")
                })
            }
        })
        put("note", "改善の前後には他の変更や作業の違いも混ざるため、効果は推定。各 5 件未満はデータ不足")
    }

    /** 2.7 並列：実行の履歴から、実行時間の合計と実際の経過時間（重なりを 1 回に数える）。依存の守り。 */
    /** 大きい作業の目印に使う語（題名・目的に含むか）。 */
    private val SIZE_WORDS = listOf("テスト", "スクリプト", "ツール", "調査", "分析", "実装", "統合", "設計", "レポート", "試作", "CI", "自動化", "確認", "仕組み", "モジュール", "完了確認")

    /**
     * 12/24 21:35：トークンの上限での中断が 24h で 51 回・727 分・7400 万トークンと中断の中で最大。止まってから分ける（splitHeavy）だけでなく
     * 始める前に分けたいが、見積もり（Predictor）の的中が低く、何が大きい作業の目印になるかが記録で分からない。
     * 大きかった作業（上限で止まった・合計 100 万トークン以上）と、ふつうに完了した作業で、確認の数・題名と目的の長さ・語の有無を比べる。
     */
    fun taskSize(rn: List<RunEventEntity>, us: List<UsageEventEntity>, tasks: List<WorkTaskEntity>) = buildJsonObject {
        if (rn.isEmpty()) { put("note", "実行の履歴が無い"); return@buildJsonObject }
        val bySession = us.groupBy { it.sessionId }
        fun tok(r: RunEventEntity) = bySession[r.sessionId].orEmpty().filter { it.createdAt in r.startedAt..r.endedAt }.sumOf { it.inputTokens + it.outputTokens }
        val byId = tasks.associateBy { it.id }
        val byTask = rn.groupBy { it.taskId }.mapValues { (_, v) -> v.sortedBy { it.startedAt } }
        val big = mutableListOf<WorkTaskEntity>(); val normal = mutableListOf<WorkTaskEntity>()
        for ((id, v) in byTask) {
            val t = byId[id] ?: continue
            val total = v.sumOf(::tok)
            if (v.any { it.reason == com.androidharness.app.agent.TaskBudget.TOKEN_LIMIT } || total >= 1_000_000) big += t
            else if (v.last().status == "completed") normal += t
        }
        fun group(ts: List<WorkTaskEntity>) = buildJsonObject {
            val specs = ts.map { com.androidharness.app.agent.CompletionVerifier.parse(it.verificationMethod) }
            put("n", ts.size)
            put("checks", ratio(specs.sumOf { it?.checks?.size ?: 0 }.toDouble(), ts.size, "集計", "件"))
            put("commandChecks", ratio(specs.sumOf { s -> s?.checks?.count { it.type == "command" } ?: 0 }.toDouble(), ts.size, "集計", "件"))
            put("titleChars", ratio(ts.sumOf { it.title.length }.toDouble(), ts.size, "集計", "文字"))
            put("purposeChars", ratio(ts.sumOf { it.purpose.orEmpty().length }.toDouble(), ts.size, "集計", "文字"))
        }
        put("big", group(big))
        put("normal", group(normal))
        put("bigRateByWord", buildJsonObject {
            SIZE_WORDS.map { w -> val b = big.count { w in it.title + it.purpose.orEmpty() }; val n = normal.count { w in it.title + it.purpose.orEmpty() }; Triple(w, b, n) }
                .filter { (_, b, n) -> b + n >= 3 }
                .sortedByDescending { (_, b, n) -> b.toDouble() / (b + n) }
                .forEach { (w, b, n) -> put(w, "${b}/${b + n}") }
        })
        put("bigExamples", buildJsonArray { big.take(5).forEach { add(it.title.take(40)) } })
        // 12/25 17:35：目印で一番強い「完了確認」（3d で 10/25）は中期目標の完了確認（目標全体を確かめる作業）で、始める前に分けられない。
        // 完了確認がどこで大きくなるか（何回・何トークン・上限で止まる・最後の状態）と、完了確認を除いた語の割合を分けて出す（記録だけ）。
        val gc = byTask.filterKeys { it.startsWith(Discovery.GOAL_CHECK_PREFIX) }
        put("goalCheck", buildJsonObject {
            put("n", gc.size)
            put("big", big.count { it.id.startsWith(Discovery.GOAL_CHECK_PREFIX) })
            put("runs", gc.values.sumOf { it.size })
            put("tokenLimitRuns", gc.values.sumOf { v -> v.count { it.reason == com.androidharness.app.agent.TaskBudget.TOKEN_LIMIT } })
            put("tokensPerTask", ratio(gc.values.sumOf { v -> v.sumOf(::tok) }.toDouble(), gc.size, "実測", "トークン"))
            put("lastStatus", buildJsonObject { gc.values.groupBy { it.last().status }.forEach { (k, v) -> put(k, v.size) } })
            put("lastReason", buildJsonObject { gc.values.mapNotNull { it.last().reason?.take(60) }.groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value }.take(3).forEach { put(it.key, it.value) } })
        })
        put("bigRateByWordNoGoalCheck", buildJsonObject {
            val b2 = big.filterNot { it.id.startsWith(Discovery.GOAL_CHECK_PREFIX) }; val n2 = normal.filterNot { it.id.startsWith(Discovery.GOAL_CHECK_PREFIX) }
            put("all", "${b2.size}/${b2.size + n2.size}")
            SIZE_WORDS.filter { it != "完了確認" }.map { w -> Triple(w, b2.count { w in it.title + it.purpose.orEmpty() }, n2.count { w in it.title + it.purpose.orEmpty() }) }
                .filter { (_, b, n) -> b + n >= 3 }
                .sortedByDescending { (_, b, n) -> b.toDouble() / (b + n) }
                .take(5).forEach { (w, b, n) -> put(w, "${b}/${b + n}") }
        })
        put("note", "大きい＝トークンの上限で止まった回がある、または合計 100 万トークン以上。ふつう＝それ以外で最後の回が完了。語は題名と目的に含むか（大きい件数/両方の件数）。goalCheck は中期目標の完了確認だけ")
    }

    fun parallel(rn: List<RunEventEntity>, tasks: List<WorkTaskEntity>) = buildJsonObject {
        if (rn.isEmpty()) { put("note", "実行の履歴はこの版から記録（それより前は未取得）"); return@buildJsonObject }
        val sum = rn.sumOf { it.endedAt - it.startedAt }
        var wall = 0L; var curS = Long.MIN_VALUE; var curE = Long.MIN_VALUE
        for (r in rn.sortedBy { it.startedAt }) {
            if (r.startedAt > curE) { if (curE > curS) wall += curE - curS; curS = r.startedAt; curE = r.endedAt } else curE = maxOf(curE, r.endedAt)
        }
        if (curE > curS) wall += curE - curS
        put("runMinutesTotal", metric(sum / 60_000.0, rn.size, "実測", "分"))
        put("wallMinutes", metric(wall / 60_000.0, rn.size, "実測", "分"))
        put("parallelFactor", if (wall == 0L) metric(null, 0, "評価不能") else metric(Math.round(sum * 100.0 / wall) / 100.0, rn.size, "実測", "倍"))
        put("speedupEstimate", if (wall == 0L) metric(null, 0, "評価不能") else metric(Math.round(sum * 100.0 / wall) / 100.0, rn.size, "推定", "倍"))
        put("speedupNote", "直列で動かしたら実行時間の合計だけかかったと仮定した推定（並列で遅くなった分・待ちは含まない）")
        val byId = tasks.associateBy { it.id }
        val violations = rn.count { r -> byId[r.taskId]?.dependsOn?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?.any { d -> val c = byId[d]?.completedAt; c == null || c > r.startedAt } == true }
        put("dependencyViolations", metric(violations, rn.size, "実測", "回"))
        put("extraCost", metric(null, null, "未取得"))
    }

    /** 1. 評価項目ごとの状態（実装の段階と、データが足りているか）。 */
    fun coverage(i: Input): JsonArray {
        val w = 7 * DAY; val from = i.now - w
        val n = mapOf(
            "outcome" to i.outcomes.count { it.at >= from }, "guard" to i.guards.count { it.at >= from }, "run" to i.runs.count { it.startedAt >= from },
            "risk" to i.predictions.count { it.target.startsWith("RISK_") && it.actual != null && (it.evaluatedAt ?: 0L) >= from },
            "pred" to i.predictions.count { it.target == "SUCCESS" && it.actual != null && (it.evaluatedAt ?: 0L) >= from },
            "exp" to i.experiences.count { real(it) && it.createdAt >= from },
            "control" to i.experiences.count { real(it) && it.createdAt >= from && isControl(it.taskId) },
        )
        fun row(item: String, impl: String, key: String?, need: Int, reason: String) = buildJsonObject {
            put("item", item)
            val have = key?.let { n[it] } ?: 0
            put("status", if (key == null) impl else if (have < need) "実測データ不足" else impl)
            put("n7d", have); put("need", need); put("reason", reason)
        }
        return buildJsonArray {
            add(row("成果（自己申告・実装確認・検証）", "実装済み・評価可能", "outcome", 20, "作業の確認のたびに記録"))
            add(row("目的の達成", "未実装", null, 0, "要求と成果物の一致を確かめる方法が無い（確認の内容が要求を表しているかは未検証）"))
            add(row("再試行・再開（累積）", "実装済み・評価可能", "run", 20, "実行の履歴（完了しても消えない）"))
            add(row("生産性（トークン・時間）", "実装済み・評価可能", "exp", 20, "呼び出しの記録と経験"))
            add(row("料金", "未実装", null, 0, "無料の提供元だけで、料金の記録が無い"))
            add(row("禁止操作（A 防止・B 最初から選ばない）", "実装済み・評価可能", "guard", 10, "ガードレールの拒否を記録。見逃しは記録に出ないため A の防止率そのものは未検証"))
            add(row("リスク予測", "実装済みだが評価精度に問題あり", "risk", 40, "過去の割合だけの単純な予測。対策は未実装"))
            add(row("予測（成功・初回合格・量）", "実装済みだが評価精度に問題あり", "pred", 20, "成功するかの予測は、毎回平均と答えるのと変わらない（目標：外れを平均より 1 割以上小さく）"))
            add(row("失敗からの学習", "実装済み・評価可能", "exp", 30, "記憶の有無の差は関連であり因果ではない（推定）"))
            add(row("記憶の効果（対照群）", "実装済み・評価可能", "control", 10, "作業 id で 4 件に 1 件、知識を渡さない"))
            add(row("自律性", "実装済み・評価可能", "exp", 20, "利用者の判断待ち・拒否から"))
            add(row("自己改善の効果", "実装済みだが評価精度に問題あり", "exp", 30, "前後比較に他の変化が混ざる（推定）"))
            add(row("並列（経過時間・依存の守り）", "実装済み・評価可能", "run", 20, "時間短縮は直列で動かしたと仮定した推定"))
            add(row("並列化の追加コスト", "未実装", null, 0, "直列で動かした比較が無い"))
            add(row("モデル別・種類別", "実装済み・評価可能", "exp", 20, "件数 5 未満はデータ不足"))
            add(row("人間による修正・再作業", "未実装", null, 0, "利用者が直した記録を取っていない"))
            add(row("外部 AI（ChatGPT・Claude 有料版）との比較", "データ収集のみ実装", null, 0, "手動で登録する枠のみ。未測定"))
        }
    }
}
