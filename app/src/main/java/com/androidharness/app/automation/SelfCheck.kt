package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.HarnessApp
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.WorkTaskEntity

/**
 * 記憶の設計 M5（次世代 D を含む）：1 日 1 回の自己点検。決まった計算だけで行い、モデルは使わない。
 *
 * 1. 記憶の探し方の評価（retrievals × experiences）
 *    - 経路ごとに、その経路で入れた知識があった作業の初回合格率と、知識を入れなかった作業の初回合格率を比べる。
 *    - 該当なしの率、取りこぼし（当時、固有の語が当たる知識があったのに入れなかった、かつ作業が初回不合格）の数。
 *    - 誤適用（入れた知識が後で SUSPECT・RETIRED になった）の数。
 * 2. 探し方の調整：本文の近さの経路が、入れなかった作業より 0.1 以上悪ければ閾値を上げ、取りこぼしが多ければ下げる
 *    （0.08〜0.3 の範囲）。変えたら判断の記録に残し、次の点検で前後を比べる材料にする。
 * 3. 苦手の発見：作業の種類ごとの初回合格率が 80% 未満（3 件以上）なら、振り返りの作業タスクを作る（短期の目標なので
 *    承認なし。端末の負荷で抑えるため、同時に開いている点検のタスクは 1 件まで。指紋で重複を防ぐ）。
 */
class SelfCheck(private val app: HarnessApp) {
    private val context: Context get() = app
    private fun prefs() = context.getSharedPreferences("selfcheck", Context.MODE_PRIVATE)

    suspend fun maybeRun() {
        val now = System.currentTimeMillis()
        if (now - prefs().getLong("last_run", 0L) < 24 * 60 * 60_000L) return
        val report = run(now)
        prefs().edit().putLong("last_run", now).putString("report", report).apply()
    }

    fun lastReport(): String? = prefs().getString("report", null)

    suspend fun run(now: Long = System.currentTimeMillis()): String {
        val dao = app.container.dao
        val ex = dao.recentExperiences(2000).filter { it.outcome != "INFRA" }
        val exByTask = ex.associateBy { it.taskId }
        fun good(taskId: String) = exByTask[taskId]?.let { it.outcome == "SUCCESS" && it.verifyPassedFirst }
        val retrievals = dao.recentRetrievals(1000).filter { it.outcome != null && it.outcome != "INFRA" }
            .groupBy { it.taskId }.mapValues { (_, rs) -> rs.maxBy { it.createdAt } }.values
        val knowledge = dao.allKnowledge(5000).associateBy { it.id }
        val lines = mutableListOf<String>()

        // 1. 経路ごとの成績
        val baseline = ex.filter { it.knowledgeUsed == null }
        val baseRate = if (baseline.isNotEmpty()) baseline.count { it.outcome == "SUCCESS" && it.verifyPassedFirst }.toDouble() / baseline.size else null
        val routeStats = mutableMapOf<String, Pair<Int, Int>>()
        var none = 0; var misses = 0; var misapplied = 0
        for (r in retrievals) {
            val g = good(r.taskId) ?: continue
            val injected = r.injected.split(',').filter { it.isNotBlank() }
            if (injected.isEmpty()) none++
            injected.flatMap { it.substringAfter(':').split('+') }.distinct().forEach { route ->
                val (n, ok) = routeStats[route] ?: (0 to 0)
                routeStats[route] = (n + 1) to (ok + if (g) 1 else 0)
            }
            val injectedIds = injected.map { it.substringBefore(':') }.toSet()
            misapplied += injectedIds.count { knowledge[it]?.status in setOf("SUSPECT", "RETIRED") }
            if (!g) {
                val task = dao.getWorkTask(r.taskId)
                val text = (task?.title.orEmpty() + " " + task?.purpose.orEmpty()).lowercase()
                if (knowledge.values.any { it.type != Decisions.TYPE && it.createdAt < r.createdAt && it.id !in injectedIds &&
                        KnowledgeBase.keywordHits(it, text) > 0 }) misses++
            }
        }
        lines += "知識なしの初回合格率=${baseRate?.let { pct(it) } ?: "－"}（${baseline.size} 件）"
        routeStats.forEach { (route, p) -> lines += "経路 $route：${p.first} 件・初回合格 ${pct(p.second.toDouble() / p.first)}" }
        lines += "該当なし ${none}/${retrievals.size} 件・取りこぼし $misses 件・誤適用 $misapplied 件"
        // 対照群との比較（同じ時期・同じ選び方の作業で、知識を入れた／わざと入れなかった）。
        val ctl = retrievals.filter { "対照群" in it.excluded }.mapNotNull { good(it.taskId) }
        val trt = retrievals.filter { it.injected.isNotBlank() && "対照群" !in it.excluded }.mapNotNull { good(it.taskId) }
        if (ctl.isNotEmpty() && trt.isNotEmpty()) lines += "対照群との比較：知識あり 初回合格 ${pct(trt.count { it }.toDouble() / trt.size)}（${trt.size} 件）／" +
            "対照群（入れない）${pct(ctl.count { it }.toDouble() / ctl.size)}（${ctl.size} 件）" + if (ctl.size < 10 || trt.size < 10) "　※件数が少なく結論は出せない" else ""

        // 2. 探し方の調整
        val text = routeStats["TEXT"]
        val cur = KnowledgeBase.textSimilarity()
        var next = cur
        if (text != null && text.first >= 5 && baseRate != null && text.second.toDouble() / text.first + 0.1 < baseRate) next = (cur + 0.03).coerceAtMost(0.3)
        else if (misses >= 3) next = (cur - 0.02).coerceAtLeast(0.08)
        if (next != cur) {
            KnowledgeBase.setTextSimilarity(next)
            Decisions.record("検索の調整", "本文の近さの閾値 ${"%.2f".format(cur)}→${"%.2f".format(next)}", listOf("据え置き"),
                if (next > cur) "本文の近さで入れた知識の作業が、知識なしより成績が悪い" else "取りこぼし $misses 件",
                lines.joinToString(" / "), validDays = 3650, subject = "text_similarity")
            lines += "本文の近さの閾値を ${"%.2f".format(cur)}→${"%.2f".format(next)} に変えた"
        }

        // 3. 苦手の発見と振り返りの作業
        val tasks = dao.getAllWorkTasks()
        val openCheck = tasks.any { it.id.startsWith("selfcheck-") && it.progressState !in setOf(WorkTimelineRepository.TASK_STATE_COMPLETED,
            WorkTimelineRepository.TASK_STATE_FAILED, WorkTimelineRepository.TASK_STATE_REJECTED) }
        val weak = SelfModel.compute(dao).filter { it.count >= 3 && it.firstPassRate < 0.8 && it.name != "OTHER" }
            .sortedBy { it.firstPassRate }
        for (c in weak) lines += "苦手：${c.name} の初回合格 ${pct(c.firstPassRate)}（${c.count} 件）"
        val target = weak.firstOrNull()
        if (target != null && !openCheck) {
            val fp = "selfcheck-" + target.name.lowercase() + "-" + java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.JAPAN).format(java.util.Date(now))
            if (tasks.none { it.id == fp }) {
                val failed = ex.filter { it.category == target.name && !(it.outcome == "SUCCESS" && it.verifyPassedFirst) }.take(5)
                val detailLines = mutableListOf<String>()
                for (e in failed) {
                    val errs = runCatching { dao.getErrorRecordsByTask(e.taskId) }.getOrDefault(emptyList())
                        .take(2).joinToString(" / ") { it.message.take(160) }
                    detailLines += "- 「${e.title.take(50)}」 結果=${e.outcome} やり直し=${e.attempts} 誤り=${KnowledgeBase.redact(errs).ifEmpty { "記録なし" }}"
                }
                val detail = detailLines.joinToString("\n")
                dao.insertWorkTaskIfAbsent(WorkTaskEntity(id = fp, parentId = TaskInbox.DEFAULT_PARENT, phase = 9,
                    title = "自己点検：${target.name} の作業の初回合格が低い原因を調べる",
                    purpose = "自己点検の結果、${target.name} の作業の初回の確認での合格率が ${pct(target.firstPassRate)}（${target.count} 件）でした。\n" +
                        "うまくいかなかった作業：\n$detail\n" +
                        "これらの誤りから、原因と、次に同じ種類の作業で初回に合格するための具体的な決まり・手順を考え、" +
                        "ワークスペースの improve-${target.name.lowercase()}.md に「## 原因」「## 次からの決まり」の 2 つの見出しで書く。" +
                        "ハーネスのプログラムを直す必要があると考えたら、その提案も「## プログラムの提案」に書く（自分では直さない）。",
                    completionCondition = "improve-${target.name.lowercase()}.md に原因と次からの決まりが書かれていること",
                    verificationMethod = """{"checks":[{"type":"file_contains","path":"improve-${target.name.lowercase()}.md","text":"## 次からの決まり"}]}""",
                    progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED, dependsOn = null, createdAt = now, updatedAt = now))
                ResumptionWorker.scheduleNow(context)
                lines += "振り返りの作業 $fp を作った"
            }
        }
        return lines.joinToString("\n")
    }

    private fun pct(x: Double) = "${(x * 100).toInt()}%"
}
