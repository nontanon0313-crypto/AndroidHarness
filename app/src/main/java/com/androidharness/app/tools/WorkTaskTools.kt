package com.androidharness.app.tools

import com.androidharness.app.agent.SubtaskPlanValidator
import com.androidharness.app.agent.UserDecisionGate
import com.androidharness.app.agent.WorkResumptionManager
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
                val needsApproval = com.androidharness.app.agent.PlanApproval.required(repo, parent)
                result.subtasks.forEach { s ->
                    repo.seedWorkTask(
                        id = s.id,
                        parentId = parent.id,
                        phase = parent.phase ?: 1,
                        title = s.title,
                        purpose = s.purpose,
                        completionCondition = s.completionCondition,
                        verificationMethod = s.verificationJson,
                        progressState = if (needsApproval) WorkTimelineRepository.TASK_STATE_AWAITING_APPROVAL
                            else WorkTimelineRepository.TASK_STATE_NOT_STARTED,
                        dependsOn = s.dependsOn.joinToString(",").ifEmpty { null },
                    )
                }
                if (needsApproval) {
                    com.androidharness.app.agent.PlanApproval.announce(parent, result.subtasks.map { it.title })
                    return ToolResult(true,
                        "子タスクを ${result.subtasks.size} 件、利用者の承認待ちで登録しました。承認されると依存関係の順に自動で実行され、" +
                            "却下されたらこのタスクが再開されるので計画を立て直してください。ここで作業を終えてください。\n" +
                            result.subtasks.joinToString("\n") { "- ${it.id}: ${it.title}" })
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

/**
 * ハーネス自身で解決できない問題で作業を止め、利用者の判断を仰ぐ（T4-4）。
 *
 * 自動実行タスクの中では、タスクを「利用者の判断待ち」にして自動再開の対象から外す。
 * 実行の終了は検証にかけず、そのまま中断として残す（RunManager）。終了時の報告は通知で利用者に届く。
 */
class RequestUserDecisionTool(
    private val timeline: WorkTimelineRepository?,
) : Tool {
    override val name = NAME
    override val description =
        "Stop and ask the user to decide, when the work is blocked by something you cannot fix yourself " +
        "(missing permission or token scope, an app or service that is not installed or not available, " +
        "an account or setting only the user can change). Do not wait, retry the same thing, or look for " +
        "workarounds such as other apps or other databases first. In an autonomous work task this pauses the task " +
        "until the user answers. After calling it, use no more tools: state in 2-3 sentences what is blocked and " +
        "what the user needs to do, then end your turn."
    override val parametersSchema = Schema.obj(
        mapOf(
            "problem" to Schema.string("What is blocked and the exact error, in one or two sentences."),
            "needed" to Schema.string("What the user needs to do or decide."),
        ),
        required = listOf("problem", "needed"),
    )
    override val isReadOnly = false

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val problem = args["problem"]?.jsonPrimitive?.content?.trim().orEmpty()
        val needed = args["needed"]?.jsonPrimitive?.content?.trim().orEmpty()
        if (problem.isEmpty() || needed.isEmpty()) return ToolResult(false, "problem と needed の両方が必要です。")
        val task = ctx.sessionId?.let { sid -> timeline?.getWorkTaskBySessionId(sid) }
            ?: return ToolResult(true,
                "この会話には利用者がいます。待機・再試行・代替手段の探索をせず、止まっている内容と" +
                    "利用者に必要な対応を伝えて、ここで作業を止めてください。")
        timeline!!.setWorkTaskInterruptionReason(task.id, UserDecisionGate.waitingReason(problem, needed))
        timeline.setWorkTaskRetryAfter(task.id, Long.MAX_VALUE)
        return ToolResult(true,
            "タスク「${task.title}」を利用者の判断待ちにしました。利用者が指示するまで自動では再開しません。" +
                "これ以上ツールを使わず、止まっている内容と利用者に必要な対応を 2〜3 文で報告して終了してください。")
    }

    companion object { const val NAME = "request_user_decision" }
}

/**
 * 利用者の判断待ち・利用者が止めたタスクを、利用者の指示つきで再開させる（T4-4）。
 *
 * 自動実行タスクの中からは使えない（自分で止めた判断を自分で解除させない）。
 * 指示は次の実行の「前回の結果」に載る。
 */
class ResumeWorkTaskTool(
    private val timeline: WorkTimelineRepository?,
) : Tool {
    override val name = NAME
    override val description =
        "Resume a paused or failed autonomous work task after the user has decided what to do. " +
        "Use it only when the user asks to resume a task; pass the user's instruction so the task can act on it. " +
        "Not available inside an autonomous work task. The task restarts automatically within about 15 minutes."
    override val parametersSchema = Schema.obj(
        mapOf(
            "taskId" to Schema.string("ID of the work task to resume."),
            "instruction" to Schema.string("The user's decision or instruction for the task, in their words."),
        ),
        required = listOf("taskId", "instruction"),
    )
    override val isReadOnly = false

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val repo = timeline ?: return ToolResult(false, "このアプリでは作業タスクを管理できません。")
        if (ctx.sessionId?.let { repo.getWorkTaskBySessionId(it) } != null) {
            return ToolResult(false, "自動実行中のタスクからは再開できません。利用者の指示を待ってください。")
        }
        val id = args["taskId"]?.jsonPrimitive?.content?.trim().orEmpty()
        val instruction = args["instruction"]?.jsonPrimitive?.content?.trim().orEmpty()
        if (id.isEmpty() || instruction.isEmpty()) return ToolResult(false, "taskId と instruction の両方が必要です。")
        val task = repo.getWorkTask(id) ?: return ToolResult(false, "タスク $id が見つかりません。")
        if (!UserDecisionGate.isResumableByUser(task)) {
            return ToolResult(false, "タスク「${task.title}」は再開を指示できる状態ではありません（${task.progressState}）。")
        }
        repo.setWorkTaskInterruptionReason(task.id, UserDecisionGate.resumedReason(task.interruptionReason, instruction))
        repo.saveResumptionAttemptCount(task.id, 0)
        repo.saveResumptionCircuitBreaker(task.id, WorkResumptionManager.CIRCUIT_BREAKER_CLOSED)
        repo.setWorkTaskRetryAfter(task.id, 0L)
        repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
        return ToolResult(true, "タスク「${task.title}」を再開対象に戻しました。15 分以内に自動で再開します。")
    }

    companion object { const val NAME = "resume_work_task" }
}
