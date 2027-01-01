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
                made++
                // 次の課題 K：始める前の予測に結果を書く。
                runCatching { Predictor.evaluate(dao, e) }
                // 記憶の設計 M2：この作業で行った検索に、結果を書く（検索の当たり外れの評価に使う）。
                runCatching { dao.setRetrievalOutcome(t.id, e.outcome) }
            }
        }
        // 01/01 利用者「作業中に不合格にしてるなら、作業用のコマンド失敗と本来のテストの失敗を区別しないといけないのでは。
        // 『その他』ではなく途中のコマンド失敗として、本来のテスト不合格と別に記録すれば良い」：初回合格は、終わりの確認（確認用アプリ）が
        // 1 回目で通ったかだけで決める。作業の途中で自分で走らせたコマンド・試験の失敗（MIDRUN_CHECK_FAIL）と、確認用アプリの準備の失敗
        // （VERIFY_INFRA・作業のせいでない）は別に記録し、初回合格には混ぜない。前の決まり（12/19 T31A）で外した最近 200 件も決め直す。
        if (!recheckedThisProcess) for (e in dao.recentExperiences(200).filter { it.outcome == "SUCCESS" }) {
            val errors = runCatching { dao.getErrorRecordsByTask(e.taskId) }.getOrDefault(emptyList())
            val first = officialFirstPass(errors)
            if (first != e.verifyPassedFirst) dao.setExperienceFirstPass(e.id, first)
        }
        recheckedThisProcess = true
        // 既に FAIL として記録したもののうち、モデルの上限・誤りで止まったものは INFRA に直す（12/18）。
        for (e in dao.recentExperiences(500).filter { it.outcome == "FAIL" }) {
            val errors = runCatching { dao.getErrorRecordsByTask(e.taskId) }.getOrDefault(emptyList())
            if (isInfraFailure(errors.map { it.message })) {
                dao.setExperienceOutcome(e.id, "INFRA")
                runCatching { dao.setRetrievalOutcome(e.taskId, "INFRA") }
            }
        }
        // 次世代 C：知識の使用回数・成功・状態を、経験から数え直す（何度動いても同じ結果）。
        runCatching { KnowledgeBase.recount() }
        // 記憶 M4：判断の結果（モデルの選択の後の成績）を書き足す。
        runCatching { Decisions.evaluate() }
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
            outcome = when {
                t.progressState == "完了" -> "SUCCESS"
                isInfraFailure(errors.map { it.message }) -> "INFRA"
                else -> "FAIL"
            },
            verifyPassedFirst = officialFirstPass(errors),
            errorClasses = (errors.map { it.errorClass }.distinct() +
                listOfNotNull(MIDRUN_CHECK_FAIL.takeIf { failedCheckDuringRun(t) },
                    VERIFY_INFRA.takeIf { errors.any { it.errorClass == "VERIFICATION_FAILED" && verifyInfraOnly(it.message) } }))
                .joinToString(",").ifEmpty { null },
            toolsUsed = tools.entries.sortedByDescending { it.value }.joinToString(",") { "${it.key}=${it.value}" }.ifEmpty { null },
            knowledgeUsed = KnowledgeBase.usedBy(t.id).joinToString(",").ifEmpty { null },
            createdAt = System.currentTimeMillis(),
        )
    }

    private val MIDRUN_CHECK_FAIL = "MIDRUN_CHECK_FAIL"
    private val VERIFY_INFRA = "VERIFY_INFRA"
    private val infraRe = Regex("確認用アプリの準備に失敗|作業場所の写しに失敗|確認用アプリが応答しません|ENV NG")

    /** 終わりの確認の不合格がすべて確認用アプリ側の失敗（作業のせいでない）か。 */
    fun verifyInfraOnly(message: String): Boolean {
        val parts = Regex("不合格: (.*?)(?= / 合格:| / 不合格:|$)", RegexOption.DOT_MATCHES_ALL).findAll(message).map { it.groupValues[1] }.toList()
        return parts.isNotEmpty() && parts.all { infraRe.containsMatchIn(it) }
    }

    /** 初回合格：終わりの確認の不合格（作業のせいでないものを除く）が 1 度も無い。 */
    fun officialFirstPass(errors: List<com.androidharness.app.data.db.ErrorRecordEntity>): Boolean =
        errors.none { it.errorClass == "VERIFICATION_FAILED" && !verifyInfraOnly(it.message) }

    /**
     * 作業の途中で、確認と同じコマンドを自分で走らせて不合格の出力を得ていたか（12/19：最後の確認だけ見ると、
     * 途中で NG を出して直した作業も「初回合格」になり、知識の効果が甘く出た。T31A）。
     * 確認のコマンドの中の長い語（12 文字以上）を含む shell の呼び出しで、結果に期待の文字が無いものがあれば true。
     */
    suspend fun failedCheckDuringRun(t: WorkTaskEntity): Boolean = runCatching {
        val sid = t.sessionId ?: return false
        val spec = t.verificationMethod?.let { kotlinx.serialization.json.Json.parseToJsonElement(it) as? kotlinx.serialization.json.JsonObject }
            ?: return false
        val checks = (spec["checks"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { it as? kotlinx.serialization.json.JsonObject }
            .filter { it["type"]?.toString()?.trim('"') == "command" }
            .mapNotNull { c ->
                val cmd = c["command"]?.toString()?.let { kotlinx.serialization.json.Json.decodeFromString<String>(it) } ?: return@mapNotNull null
                val text = c["text"]?.toString()?.let { kotlinx.serialization.json.Json.decodeFromString<String>(it) } ?: return@mapNotNull null
                val key = Regex("[A-Za-z0-9+/=_.-]{12,}").findAll(cmd).map { it.value }.maxByOrNull { it.length } ?: return@mapNotNull null
                key to text
            }
        if (checks.isEmpty()) return false
        val msgs = dao.messages(sid)
        val argsById = mutableMapOf<String, String>()
        val idRe = Regex("\"id\"\\s*:\\s*\"([^\"]+)\"")
        for (m in msgs.filter { it.role.equals("assistant", true) && it.toolCallsJson.length > 2 }) {
            val arr = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(m.toolCallsJson) as? kotlinx.serialization.json.JsonArray }.getOrNull()
            arr?.forEach { el -> val o = el as? kotlinx.serialization.json.JsonObject ?: return@forEach
                val id = o["id"]?.toString()?.trim('"') ?: return@forEach
                argsById[id] = o.toString() }
            if (arr == null) idRe.findAll(m.toolCallsJson).forEach { argsById[it.groupValues[1]] = m.toolCallsJson }
        }
        // 01/01 01:32 定期点検：問題集（bench）は試験が先に渡されるので、書く前に試験を走らせて不合格を見るのが普通で、
        // 渡された作業の bench の初回合格が 4%（12/31・64 件）と、問題集自身の数え（最初の確認で合格 48/64）と食い違った。
        // ファイルを書く道具（write_file・edit_file・apply_patch）を最初に呼んだ後の不合格だけを「途中で直した」と数える。
        val writeRe = Regex("\"name\"\\s*:\\s*\"(write_file|edit_file|apply_patch)\"")
        var edited = false
        msgs.any { m ->
            if (m.role.equals("assistant", true) && writeRe.containsMatchIn(m.toolCallsJson)) edited = true
            edited && m.role.equals("tool", true) && m.toolCallId != null &&
                checks.any { (key, text) -> argsById[m.toolCallId]?.contains(key) == true && text !in m.text }
        }
    }.getOrDefault(false)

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
        @Volatile private var recheckedThisProcess = false

        /**
         * 作業そのものではなく、モデルの上限（429・クォータ）やモデル側の誤りで止まった失敗か。
         * こうした失敗は作業の種類の成績にも、知識の効果の判定にも入れない（12/18 実測で、誤った判定の原因になった）。
         */
        fun isInfraFailure(messages: List<String>): Boolean {
            val m = messages.joinToString("\n").lowercase()
            if (m.isEmpty()) return false
            // 「回復できない停止: <プロバイダ>: HTTP 4xx/5xx」はモデル API 側で止まったもの（要求の形が合わない 400 を含む）。
            if (Regex("回復できない停止: [^\\n]{0,60}http [45]\\d\\d").containsMatchIn(m)) return true
            // 01/01 19:45 定期点検：CursorWindow（アプリの記録の 1 行が 2MB を超えた）はハーネスの記録の問題で、作業の中身の失敗ではない。
            // 作業の失敗として数えると、作業探しが「CursorWindow 回避のファイル読み込みラッパー」の作業を 24 時間で 10 件以上作り、
            // 誤った知識（ファイルを塊で読めば防げる）まで作っていた。
            if ("cursorwindow" in m && "verification_failed" !in m && "検証失敗" !in m) return true
            return listOf("http 429", "rate limit", "quota", "too many requests", "not enabled for this request",
                "http 500", "http 502", "http 503", "http 504", "overloaded").any { it in m } &&
                "verification_failed" !in m && "検証失敗" !in m
        }

        /** 題名・目的・使った道具から、作業の種類を決める（決まった規則。モデルは使わない）。 */
        fun categorize(t: WorkTaskEntity, tools: Set<String>): String = categorizeText(t.id, t.title, t.title + " " + t.purpose.orEmpty(), tools)

        /**
         * 始める前に分かる題名だけで決めた種類（12/25 予測 v3）。経験の種類は使った道具でも決まる（書いたら CODE）ため、
         * 始める前の種類（道具なし）と食い違い、予測で OTHER と見た作業に「道具を使わずに終わった OTHER の経験」の割合を当てていた。
         * 経験には目的が残っていないので、今の作業も過去の経験も題名（先頭 120 文字）だけで同じ規則に当てる。
         */
        fun startCategory(id: String, title: String): String = categorizeText(id, title, title.take(120), emptySet())

        private fun categorizeText(id: String, title: String, raw: String, tools: Set<String>): String {
            val text = raw.lowercase()
            return when {
                id.startsWith("review-pr-") || "レビュー" in title -> "REVIEW"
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
        val ex = dao.recentExperiences(window).filter { it.outcome != "INFRA" }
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
