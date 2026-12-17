package com.androidharness.app.automation

import com.androidharness.app.data.db.ExperienceEntity
import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.coroutines.flow.first

/**
 * 次世代 B：経験の記録と自己モデル。
 *
 * 経験：完了・失敗した作業タスクごとに、既存の記録（使用量・誤りの記録・再開回数）から 1 行を作る。
 * モデルは使わない（無料モデルの調子に左右されない）。15 分ごとに動き、まだ経験の無いものだけ作る（何度動いても同じ結果）。
 *
 * 自己モデル：経験を作業の種類ごとに集計する（成功率・初回合格率・平均量・よくある失敗・モデルごとの成功率）。
 * 表は作らず毎回計算する。結果の書き戻しに入れ、後のフェーズで課題の発見・優先順位・モデル選択に使う。
 */
class ExperienceRecorder(private val dao: HarnessDao) {

    suspend fun sweep(limit: Int = 30): Int {
        var made = 0
        for (t in dao.recentFinishedTasks(limit)) {
            if (t.parentId == null) continue // マスタープランそのものは除く
            if (dao.experienceCount(t.id) > 0) continue
            val e = build(t)
            if (dao.insertExperience(e) >= 0) {
                // 次世代 C：入れた知識の使用回数と成功を数え、成績を判定し直す。
                runCatching { KnowledgeBase.applyOutcome(e) }
                made++
            }
        }
        return made
    }

    private suspend fun build(t: WorkTaskEntity): ExperienceEntity {
        val usage = t.sessionId?.let { sid -> runCatching { dao.usageEventsForSession(sid).first() }.getOrDefault(emptyList()) }.orEmpty()
        val errors = runCatching { dao.getErrorRecordsByTask(t.id) }.getOrDefault(emptyList())
        val tools = t.sessionId?.let { sid -> toolCounts(sid) }.orEmpty()
        val root = rootOf(t)
        return ExperienceEntity(
            id = "${t.id}@${t.updatedAt}",
            taskId = t.id,
            goalId = root?.id,
            category = categorize(t, tools.keys),
            title = t.title.take(120),
            models = usage.groupBy { it.model }.entries.joinToString(", ") { (m, v) -> "$m=${v.sumOf { it.inputTokens + it.outputTokens }}/${v.size}" }
                .ifEmpty { null },
            tokens = usage.sumOf { it.inputTokens + it.outputTokens },
            minutes = ((t.completedAt ?: t.updatedAt) - t.createdAt).coerceAtLeast(0) / 60_000,
            attempts = t.retryCount + t.resumptionAttemptCount,
            outcome = if (t.progressState == "完了") "SUCCESS" else "FAIL",
            verifyPassedFirst = errors.none { it.errorClass == "VERIFICATION_FAILED" },
            errorClasses = errors.map { it.errorClass }.distinct().joinToString(",").ifEmpty { null },
            toolsUsed = tools.entries.sortedByDescending { it.value }.joinToString(",") { "${it.key}=${it.value}" }.ifEmpty { null },
            knowledgeUsed = KnowledgeBase.usedBy(t.id).joinToString(",").ifEmpty { null },
            createdAt = System.currentTimeMillis(),
        )
    }

    private suspend fun rootOf(t: WorkTaskEntity): WorkTaskEntity? {
        var cur = t
        repeat(10) {
            val parent = cur.parentId?.let { dao.getWorkTask(it) } ?: return cur
            if (parent.parentId == null) return cur
            cur = parent
        }
        return cur
    }

    private suspend fun toolCounts(sessionId: String): Map<String, Int> = runCatching {
        val re = Regex("\"name\"\\s*:\\s*\"([A-Za-z0-9_]+)\"")
        dao.messagesFlow(sessionId).first().flatMap { m -> re.findAll(m.toolCallsJson).map { it.groupValues[1] }.toList() }
            .groupingBy { it }.eachCount()
    }.getOrDefault(emptyMap())

    companion object {
        /** 題名・目的・使った道具から、作業の種類を決める（決まった規則。モデルは使わない）。 */
        fun categorize(t: WorkTaskEntity, tools: Set<String>): String {
            val text = (t.title + " " + t.purpose.orEmpty()).lowercase()
            return when {
                t.id.startsWith("review-pr-") || "レビュー" in t.title -> "REVIEW"
                "research_collect" in tools || "調査" in text || "research" in text -> "RESEARCH"
                "make_dashboard" in tools || "集計" in text || "dashboard" in text || "csv" in text -> "DATA"
                tools.any { it.startsWith("isolated_git") || it.startsWith("git_") } || "git" in text || "push" in text -> "GIT"
                tools.any { it in setOf("write_file", "edit_file", "multi_edit", "apply_patch") } || ".py" in text || "コマンド" in text -> "CODE"
                else -> "OTHER"
            }
        }
    }
}

object SelfModel {
    data class Category(val name: String, val count: Int, val successRate: Double, val firstPassRate: Double,
        val avgTokens: Long, val avgMinutes: Long, val commonErrors: List<String>, val modelSuccess: Map<String, String>)

    suspend fun compute(dao: HarnessDao, window: Int = 200): List<Category> {
        val ex = dao.recentExperiences(window)
        return ex.groupBy { it.category }.map { (cat, list) ->
            val main = { e: ExperienceEntity -> e.models?.substringBefore('=')?.substringBefore(',')?.trim().orEmpty() }
            Category(
                name = cat,
                count = list.size,
                successRate = list.count { it.outcome == "SUCCESS" }.toDouble() / list.size,
                firstPassRate = list.count { it.verifyPassedFirst }.toDouble() / list.size,
                avgTokens = list.sumOf { it.tokens } / list.size,
                avgMinutes = list.sumOf { it.minutes } / list.size,
                commonErrors = list.flatMap { it.errorClasses.orEmpty().split(',') }.filter { it.isNotBlank() }
                    .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).map { "${it.key}×${it.value}" },
                modelSuccess = list.filter { main(it).isNotEmpty() }.groupBy(main).mapValues { (_, v) ->
                    "${v.count { it.outcome == "SUCCESS" }}/${v.size}"
                },
            )
        }.sortedByDescending { it.count }
    }

    fun format(c: Category) = "${c.name}: ${c.count} 件、成功 ${(c.successRate * 100).toInt()}%、初回合格 ${(c.firstPassRate * 100).toInt()}%、" +
        "平均 ${c.avgTokens} トークン・${c.avgMinutes} 分、失敗 ${c.commonErrors}、モデル別 ${c.modelSuccess}"
}
