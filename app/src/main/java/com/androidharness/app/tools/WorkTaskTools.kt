package com.androidharness.app.tools

import com.androidharness.app.agent.SubtaskPlanValidator
import com.androidharness.app.data.WorkTimelineRepository
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 自動実行中のタスクを、検証仕様つきの子タスクに分ける（T5-1）。
 *
 * 計画はプログラムが検査し（[SubtaskPlanValidator]）、全件合格したときだけ登録する。
 * 登録した子タスクは依存関係の順に自動で実行され、すべて終わるまで親タスクは再開されない。
 * 子タスクが終わると親タスクが再開され、親の検証仕様で全体の成果を確認する。
 */
class PlanSubtasksTool(
    private val timeline: WorkTimelineRepository?,
) : Tool {
    override val name = "plan_subtasks"
    override val description =
        "Split the current autonomous work task into smaller subtasks that run automatically in dependency order. " +
        "Only works in a chat that is running a work task. Every subtask needs verification.checks the app can run " +
        "after the work (file_exists / file_contains / file_line_equals on workspace-relative paths); without it the " +
        "plan is rejected. The current task resumes after all subtasks finish, and must then satisfy its own checks. " +
        "After planning, end your turn; do not do the subtasks' work yourself. " +
        "subtasks is a JSON array like [{\"key\":\"write-a\",\"title\":\"...\",\"purpose\":\"...\"," +
        "\"completionCondition\":\"...\",\"verification\":{\"checks\":[{\"type\":\"file_exists\",\"path\":\"a.txt\"}]," +
        "\"requiredReads\":[\"AGENTS.md\"]},\"dependsOn\":[\"other-key\"]}]."
    override val parametersSchema = Schema.obj(
        mapOf("subtasks" to Schema.string("JSON array of subtasks (see the tool description).")),
        required = listOf("subtasks"),
    )
    override val isReadOnly = false

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val repo = timeline ?: return ToolResult(false, "このアプリでは作業タスクを管理できません。")
        val sessionId = ctx.sessionId ?: return ToolResult(false, "チャットが特定できないため使えません。")
        val parent = repo.getWorkTaskBySessionId(sessionId)
            ?: return ToolResult(false, "このチャットは自動実行中の作業タスクではないため、子タスクを作れません。")
        val element = args["subtasks"] ?: return ToolResult(false, "subtasks がありません。")
        val raw = if (element is JsonArray) element.toString() else element.jsonPrimitive.content
        val drafts = SubtaskPlanValidator.parseDrafts(raw)
            ?: return ToolResult(false, "subtasks を読み取れません。説明にある形式の JSON 配列にしてください。")

        val children = repo.getWorkTasks(parent.id)
        when (val result = SubtaskPlanValidator.validate(parent, depthOf(repo, parent.id), children, drafts)) {
            is SubtaskPlanValidator.Result.Rejected -> return ToolResult(false,
                "計画を登録しませんでした（1 件も登録していません）。次の点を直して再提出してください:\n" +
                    result.errors.joinToString("\n") { "- $it" })
            is SubtaskPlanValidator.Result.Ok -> {
                result.subtasks.forEach { s ->
                    repo.seedWorkTask(
                        id = s.id,
                        parentId = parent.id,
                        phase = parent.phase ?: 1,
                        title = s.title,
                        purpose = s.purpose,
                        completionCondition = s.completionCondition,
                        verificationMethod = s.verificationJson,
                        progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED,
                        dependsOn = s.dependsOn.joinToString(",").ifEmpty { null },
                    )
                }
                return ToolResult(true,
                    "子タスクを ${result.subtasks.size} 件登録しました。依存関係の順に自動で実行されます。" +
                        "このタスクは子タスクがすべて終わった後に再開されます。ここで作業を終えてください。\n" +
                        result.subtasks.joinToString("\n") { "- ${it.id}: ${it.title}" })
            }
        }
    }

    /** マスタープラン直下を 1 とした深さ。 */
    private suspend fun depthOf(repo: WorkTimelineRepository, taskId: String): Int {
        var depth = 0
        var current = repo.getWorkTask(taskId)
        while (current?.parentId != null && depth < 10) {
            depth++
            current = repo.getWorkTask(current.parentId!!)
        }
        return depth
    }
}
