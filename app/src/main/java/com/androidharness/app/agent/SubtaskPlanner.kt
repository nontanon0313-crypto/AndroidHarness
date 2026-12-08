package com.androidharness.app.agent

import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * モデルが提案する子タスク 1 件（plan_subtasks ツールの入力）。
 * [key] は同じ親の中で一意な短い名前。[dependsOn] は同じ提案内の key、または既存の兄弟タスク ID。
 */
@Serializable
data class SubtaskDraft(
    val key: String,
    val title: String,
    val purpose: String,
    val completionCondition: String? = null,
    val verification: TaskVerificationSpec? = null,
    val dependsOn: List<String> = emptyList(),
)

/** 検証を通過し、登録できる形にした子タスク。 */
data class ValidatedSubtask(
    val id: String,
    val title: String,
    val purpose: String,
    val completionCondition: String?,
    val verificationJson: String,
    val dependsOn: List<String>,
)

/**
 * モデルが提案した計画をプログラムで検査する（T5-2）。
 * 不正な計画は 1 件も登録しない（全件合格のときだけ登録する）。
 */
object SubtaskPlanValidator {
    const val MAX_PER_CALL = 10
    const val MAX_CHILDREN = 30
    const val MAX_DEPTH = 3
    private val KEY = Regex("^[a-z0-9][a-z0-9-]{0,39}$")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    sealed interface Result {
        data class Ok(val subtasks: List<ValidatedSubtask>) : Result
        data class Rejected(val errors: List<String>) : Result
    }

    fun parseDrafts(raw: String): List<SubtaskDraft>? = runCatching {
        json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(SubtaskDraft.serializer()), raw)
    }.getOrNull()

    /**
     * @param parent 子タスクを追加する親（現在のタスク）
     * @param parentDepth 親の深さ（マスタープラン直下のタスクが 1）
     * @param existingChildren 親の既存の子タスク
     */
    fun validate(
        parent: WorkTaskEntity,
        parentDepth: Int,
        existingChildren: List<WorkTaskEntity>,
        drafts: List<SubtaskDraft>,
    ): Result {
        val errors = mutableListOf<String>()
        if (drafts.isEmpty()) errors += "子タスクが 1 件もありません。"
        if (drafts.size > MAX_PER_CALL) errors += "1 回に登録できる子タスクは $MAX_PER_CALL 件までです（${drafts.size} 件）。"
        if (existingChildren.size + drafts.size > MAX_CHILDREN) {
            errors += "1 つのタスクの子タスクは $MAX_CHILDREN 件までです（既存 ${existingChildren.size} 件）。"
        }
        if (parentDepth + 1 > MAX_DEPTH) errors += "これ以上細かく分けられません（階層の上限 $MAX_DEPTH）。このタスクの中で作業してください。"

        val idOf = { key: String -> "${parent.id}.$key" }
        val existingIds = existingChildren.map { it.id }.toSet()
        val keys = drafts.map { it.key }
        keys.groupingBy { it }.eachCount().filter { it.value > 1 }.keys.forEach { errors += "key「$it」が重複しています。" }

        drafts.forEach { d ->
            val label = "「${d.key}」"
            if (!KEY.matches(d.key)) errors += "$label: key は英小文字・数字・ハイフン（40 文字まで）にしてください。"
            if (idOf(d.key) in existingIds) errors += "$label: 同じ key の子タスクが既にあります。"
            if (d.title.isBlank() || d.title.length > 100) errors += "$label: title は 1〜100 文字にしてください。"
            if (d.purpose.isBlank()) errors += "$label: purpose（目的）が空です。"
            val spec = d.verification
            if (spec == null || spec.checks.isEmpty()) {
                errors += "$label: verification.checks が必要です（完了をプログラムで確認できないタスクは登録できません）。"
            } else {
                spec.checks.forEachIndexed { i, c -> checkProblem(c)?.let { errors += "$label checks[$i]: $it" } }
            }
            d.dependsOn.forEach { dep ->
                if (dep == d.key) errors += "$label: 自分自身には依存できません。"
                else if (dep !in keys && dep !in existingIds) errors += "$label: 依存先「$dep」は、この計画の key にも既存の子タスクにもありません。"
            }
        }
        if (errors.isEmpty()) findCycle(drafts)?.let { errors += "依存関係が循環しています: ${it.joinToString(" → ")}" }
        if (errors.isNotEmpty()) return Result.Rejected(errors)

        return Result.Ok(drafts.map { d ->
            ValidatedSubtask(
                id = idOf(d.key),
                title = d.title.trim(),
                purpose = d.purpose.trim(),
                completionCondition = d.completionCondition?.trim()?.takeIf { it.isNotEmpty() },
                verificationJson = json.encodeToString(TaskVerificationSpec.serializer(), d.verification!!),
                dependsOn = d.dependsOn.map { if (it in keys) idOf(it) else it },
            )
        })
    }

    /** 検証項目が実行できる形か。問題があれば理由。 */
    fun checkProblem(c: TaskVerificationCheck): String? = when {
        c.path.isBlank() -> "path が空です。"
        c.type == CompletionVerifier.FILE_EXISTS -> null
        c.type == CompletionVerifier.FILE_CONTAINS -> if (c.text.isNullOrEmpty()) "file_contains には text が必要です。" else null
        c.type == CompletionVerifier.FILE_LINE_EQUALS ->
            if (c.text == null || c.line == null || c.line < 1) "file_line_equals には line（1 以上）と text が必要です。" else null
        else -> "未対応の type「${c.type}」です（file_exists / file_contains / file_line_equals）。"
    }

    /** 循環があればその経路。 */
    private fun findCycle(drafts: List<SubtaskDraft>): List<String>? {
        val edges = drafts.associate { d -> d.key to d.dependsOn.filter { dep -> drafts.any { it.key == dep } } }
        val state = mutableMapOf<String, Int>() // 1 = 訪問中, 2 = 完了
        val path = ArrayDeque<String>()
        fun dfs(k: String): List<String>? {
            state[k] = 1; path.addLast(k)
            for (n in edges[k].orEmpty()) {
                if (state[n] == 1) return path.toList().dropWhile { it != n } + n
                if (state[n] == null) dfs(n)?.let { return it }
            }
            path.removeLast(); state[k] = 2
            return null
        }
        for (k in edges.keys) if (state[k] == null) dfs(k)?.let { return it }
        return null
    }
}
