// 役割：知識の引き出し（KnowledgeBase.forTask）が、要る知識を作業の始めに渡せているかを端末の DB で確かめ、結果だけを書き戻す（6 時間に 1 回）。
package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.data.db.ErrorRecordEntity
import com.androidharness.app.data.db.ExperienceEntity
import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.data.db.KnowledgeEntity
import com.androidharness.app.data.db.RetrievalEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * 12/31 利用者「今のやり方で必要な知識や道具を即時結びつけられるように見えないので見直して」（参考：知識検索の実効性と連想能力の検証）。
 *
 * 「要った知識」の決め方（後から分かったことを当時に持ち込まない）：
 * 作業 A の失敗の経験から知識 K（PITFALL）ができた後に、別の作業 B が A と同じ原因（誤りの種類＋原因の要約）で失敗した。
 * K は B が始まる前に DB にあったので、B は K を要っていた。B の失敗より前の、B の最後の引き出しの記録（retrievals）を見て、
 * K を渡したか・候補に入ったか（何位か）・入らなかったなら語の一致と文の似かたがいくつだったかで、取り逃しの原因を分ける。
 * 同じ原因の失敗が別の作業で起きたのに、前の失敗から知識が 1 件もできていなかったものは「知識が保存されていない」。
 *
 * あわせて、渡した経路ごとの初回合格（対照群＝4 件に 1 件渡さない作業と比べる）を出す。モデルは使わない。
 */
object RetrievalAudit {
    /** 12/31 15:00（8-2 の絞り込みを入れた版）。従来の組をこれより後の引き出しだけで数え、同じ時期で比べる。 */
    const val NARROW_SINCE = 1798696800000L
    const val VERSION = 1
    private const val PREFS = "retrieval_audit"
    private const val EVERY_MS = 6L * 60 * 60_000L
    private const val DAY = 86_400_000L

    fun due(version: Int, lastAt: Long, now: Long) = version != VERSION || now - lastAt >= EVERY_MS

    suspend fun maybeRun(c: Context, dao: HarnessDao, upload: suspend (String, ByteArray, String) -> Boolean,
                         now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!due(p.getInt("version", 0), p.getLong("at", 0L), now)) return@withContext
        p.edit().putLong("at", now).apply()
        val started = System.currentTimeMillis()
        val out = runCatching {
            val report = analyze(dao.allKnowledge(20_000), dao.recentExperiences(5_000), dao.errorRecordsSince(now - 14 * DAY),
                dao.recentRetrievals(20_000), KnowledgeBase.textSimilarity(), now)
            val text = buildJsonObject { put("version", VERSION); put("generatedAt", now); put("ms", System.currentTimeMillis() - started)
                report.forEach { (k, v) -> put(k, v) } }.toString()
            if (upload("results/retrieval_audit.json", text.toByteArray(), "results: 知識の引き出しの確かめ（結果だけ）")) "書いた" else "書けなかった"
        }.getOrElse { "失敗：${it.message?.take(120)}" }
        p.edit().putInt("version", VERSION).putString("outcome", out).apply()
        FeatureUsage.time("retrievalAudit", System.currentTimeMillis() - started)
    }

    fun status(c: Context): String = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("outcome", "まだ").orEmpty()

    private fun causeKey(e: ErrorRecordEntity) = e.errorClass + "|" + SelfDiagnosisCause.of(e.message)
    private val FAIL_CLASSES = setOf("TASK_FAILED", "VERIFICATION_FAILED", "OUTPUT_LOOP", "EXCEPTION")

    /** 引き出しの記録の「id:経路+経路,…」を (id, 経路) の並びにする。 */
    fun parseList(s: String): List<Pair<String, Set<String>>> = s.split(',').filter { it.contains(':') }
        .map { x -> x.substringBefore(':') to x.substringAfter(':').split('+').toSet() }

    fun analyze(know: List<KnowledgeEntity>, exps: List<ExperienceEntity>, errs: List<ErrorRecordEntity>,
                rets: List<RetrievalEntity>, threshold: Double, now: Long): Map<String, JsonObject> {
        val expById = exps.associateBy { it.id }
        val fails = errs.filter { it.taskId != null && it.errorClass in FAIL_CLASSES }
        val causesByTask = fails.groupBy { it.taskId!! }.mapValues { (_, v) -> v.map(::causeKey).toSet() }
        val retsByTask = rets.groupBy { it.taskId }.mapValues { (_, v) -> v.sortedBy { it.createdAt } }
        val pitfalls = know.filter { it.type == "PITFALL" }
        // 原因ごとに、その原因の失敗から学んだ知識（作った時刻つき）
        val learned = mutableMapOf<String, MutableList<Pair<KnowledgeEntity, String>>>()
        for (k in pitfalls) for (ev in k.evidence.split(',').filter { it.isNotBlank() }) {
            val src = expById[ev]?.taskId ?: continue
            for (ck in causesByTask[src].orEmpty()) learned.getOrPut(ck) { mutableListOf() } += k to src
        }
        val classes = linkedMapOf<String, Int>()
        val examples = mutableListOf<JsonObject>()
        var needed = 0
        var notStored = 0
        val seen = mutableSetOf<String>()
        for ((ck, list) in fails.groupBy(::causeKey)) {
            val byTask = list.groupBy { it.taskId!! }.mapValues { (_, v) -> v.minOf { it.occurredAt } }.entries.sortedBy { it.value }
            if (byTask.size < 2) continue
            for ((idx, ent) in byTask.withIndex()) {
                if (idx == 0) continue
                val (taskB, at) = ent
                if (!seen.add("$taskB|$ck")) continue
                val ks = learned[ck].orEmpty().filter { (k, src) -> src != taskB && k.createdAt < at }.map { it.first }.distinctBy { it.id }
                if (ks.isEmpty()) { notStored++; continue }
                needed++
                val ret = retsByTask[taskB].orEmpty().lastOrNull { it.createdAt <= at }
                val cls: String
                var rank: Int? = null
                var kw = 0
                var sim = 0.0
                if (ret == null) cls = "引き出しの記録が無い"
                else {
                    val inj = parseList(ret.injected).map { it.first }.toSet()
                    val cand = parseList(ret.candidates).map { it.first }
                    val text = ret.query.substringAfter(' ').lowercase()
                    val hit = ks.firstOrNull { it.id in inj }
                    val best = ks.minByOrNull { k -> cand.indexOf(k.id).let { if (it < 0) Int.MAX_VALUE else it } }!!
                    kw = ks.maxOf { KnowledgeBase.keywordHits(it, text) }
                    sim = ks.maxOf { Learner.similarity(text, it.text + " " + it.conditions) }
                    cls = when {
                        Evaluation.isControl(taskB) -> "対照群なので渡していない"
                        hit != null -> "渡したのに同じ失敗"
                        best.id in cand -> { rank = cand.indexOf(best.id) + 1; "候補に入ったが 5 件に入らない" }
                        ks.all { it.status != "ACTIVE" } -> "知識が外されていた（SUSPECT・RETIRED）"
                        kw == 0 && sim < threshold -> "語が一致せず文も似ていない"
                        kw == 0 -> "語は一致しないが文は似ている（他の除外で落ちた）"
                        else -> "語は一致したが候補の上位 30 件に入らない"
                    }
                }
                classes[cls] = (classes[cls] ?: 0) + 1
                if (examples.size < 12 && cls != "対照群なので渡していない") examples += buildJsonObject {
                    put("class", cls); put("cause", ck.take(80)); put("task", taskB)
                    put("query", KnowledgeBase.redact(ret?.query.orEmpty()).take(160))
                    put("knowledge", KnowledgeBase.redact(ks.first().text).take(160)); put("knowledgeConditions", ks.first().conditions.take(80))
                    put("keywordHits", kw); put("similarity", Math.round(sim * 1000) / 1000.0); rank?.let { put("rank", it) }
                }
            }
        }
        // 渡した経路ごとの初回合格
        val firstByTask = exps.filter { it.outcome != "INFRA" }.groupBy { it.taskId }
            .mapValues { (_, v) -> v.maxByOrNull { it.createdAt }!!.let { it.outcome == "SUCCESS" && it.verifyPassedFirst } }
        val routeStats = linkedMapOf<String, IntArray>()
        fun add(k: String, ok: Boolean) { val a = routeStats.getOrPut(k) { IntArray(2) }; a[0]++; if (ok) a[1]++ }
        for ((task, list) in retsByTask) {
            val ok = firstByTask[task] ?: continue
            if (Evaluation.isControl(task)) {
                add("対照群（渡さない）", ok)
                // 01/01 8-2：絞り込みの組・従来の組と同じ時期の対照群（全期間の対照群は古い時期を含み、時期の差が混ざる）
                if (list.last().createdAt >= NARROW_SINCE) add("対照群（絞り込みを入れた後）", ok)
                continue
            }
            val inj = parseList(list.last().injected)
            if (inj.isEmpty()) { add("候補が無く渡さない", ok); continue }
            add("渡した（全体）", ok)
            inj.flatMap { it.second }.toSet().forEach { add("経路 $it を含む", ok) }
            add("渡した件数 ${inj.size}", ok)
            // 12/31 8-2：絞り込みの組（弱い経路だけの候補と試しを外す）と従来の組（作業 id で 4 件に 1 件）を比べる。印は入れた版から付く
            if (KnowledgeBase.NARROW_MARK in list.last().excluded) add("絞り込みの組（弱い経路と試しを外す）", ok)
            else if (Math.floorMod(task.hashCode(), 4) == 1 && list.last().createdAt >= NARROW_SINCE) add("従来の組（5 件・試しあり）", ok)
        }
        val active = know.filter { it.status == "ACTIVE" }
        return mapOf(
            "needed" to buildJsonObject {
                put("note", "別の作業の同じ原因の失敗から学んだ知識が、次に同じ原因で失敗した作業の始めより前に DB にあった件数と、渡せたか")
                put("cases", needed); put("notStored", notStored)
                putJsonObject("classes") { classes.forEach { (k, v) -> put(k, v) } }
                putJsonArray("examples") { examples.forEach { add(it) } }
            },
            "routes" to buildJsonObject {
                put("note", "引き出しの記録がある作業の最後の結果で、1 回目の確認で合格した割合（%）と件数")
                routeStats.forEach { (k, a) -> putJsonObject(k) { put("n", a[0]); put("firstPass", if (a[0] == 0) 0.0 else Math.round(1000.0 * a[1] / a[0]) / 10.0) } }
            },
            "pool" to buildJsonObject {
                put("knowledge", know.size); put("active", active.size)
                put("neverUsed", active.count { it.uses == 0 })
                putJsonObject("activeByType") { active.groupingBy { it.type }.eachCount().forEach { (k, v) -> put(k, v) } }
                put("withAsciiWords", active.count { Regex("[A-Za-z_][A-Za-z0-9_.-]{2,}").containsMatchIn(it.text + " " + it.conditions.substringAfter(' ')) })
                put("retrievals", rets.size)
                put("avgCandidates", if (rets.isEmpty()) 0.0 else Math.round(10.0 * rets.sumOf { parseList(it.candidates).size } / rets.size) / 10.0)
                put("avgInjected", if (rets.isEmpty()) 0.0 else Math.round(10.0 * rets.sumOf { parseList(it.injected).size } / rets.size) / 10.0)
            },
        )
    }
}
