package com.androidharness.app.agent

import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.workspace.WorkspaceFs
import org.json.JSONObject

/**
 * ビルド手順（build_guard / BUILD_PROCEDURE）が「実行中」かどうかを見て、
 * git_commit / git_push を許可するかを判定する。
 *
 * ルール（障害修正）:
 * - 通常のコード修正作業では commit / push を**常に許可**する。
 * - 禁止されるのは、build_guard の手順が**進行中**で、かつ
 *   当該操作がそのステージで許可されていない場合のみ。
 * - 過去のメモリやプロンプト解釈で「常時禁止」と誤適用してはならない。
 * - [workTimelineRepository] が指定され、有効な権限レコードがあれば
 *   それを最優先する。これによりDBに保存されたユーザーの明示的な
 *   許可・禁止が、古いメモリやチェックポイントより優先される。
 *
 * ステージ対応（BUILD_PROCEDURE.md）:
 * - 工程 6 = コミット
 * - 工程 7 = プッシュ
 * - それ以外の工程が in_progress の間は、commit/push を拒否する。
 */
object BuildProcedureGate {

    private const val STATE_PATH = ".harness/build_state.json"

    data class Decision(
        val allowed: Boolean,
        val reason: String? = null,
    )

    /**
     * @param operation "commit" or "push"
     * @param workTimelineRepository 権限情報を参照するリポジトリ（省略時はbuild_state.jsonのみ判定）
     * @param workspacePath 対象ワークスペースパス
     * @param projectId 対象プロジェクトID（未解決時は null。空文字列へのフォールバックは禁止）
     */
    suspend fun check(
        workspace: WorkspaceFs,
        operation: String,
        workTimelineRepository: WorkTimelineRepository? = null,
        workspacePath: String = "",
        projectId: String? = null,
    ): Decision {
        // 1. DBから有効な権限情報を取得（最優先）
        if (workTimelineRepository != null && workspacePath.isNotBlank()) {
            // projectId が未解決（null または blank）の場合は fail-closed で拒否。
            // build_state.json へのフォールバックによって権限判定を迂回させない。
            if (projectId == null || projectId.isBlank()) {
                return Decision(
                    allowed = false,
                    reason = "projectId を解決できなかったため、git ${operation} を拒否しました（DB権限判定が必要な操作です）。",
                )
            }
            val now = com.androidharness.app.core.JstTimeUtils.nowEpochMillis()
            val effective = workTimelineRepository.getEffectivePermission(
                workspacePath = workspacePath,
                projectId = projectId,
                taskId = null,
                operation = operation,
                now = now,
            )
            if (effective != null) {
                return when (effective) {
                    "allow" -> Decision(allowed = true)
                    "deny" -> Decision(allowed = false, reason = "work_task_permissions による明示的な拒否: $operation")
                    "require_approval" -> Decision(allowed = false, reason = "$operation は個別承認が必要です（work_task_permissions）")
                    else -> Decision(allowed = true)
                }
            }
        }

        // 2. フォールバック: build_state.json のステージ状態で判定
        val state = readState(workspace) ?: return Decision(allowed = true)
        val currentStage = state.optInt("currentStage", -1)
        if (currentStage < 1) return Decision(allowed = true)

        val stageStatus = state.optJSONObject("stageStatus") ?: return Decision(allowed = true)
        val status = stageStatus.optString(currentStage.toString(), "pending")

        // 手順が動いていない（すべて pending/completed で in_progress が無い）なら許可
        val anyInProgress = (1..12).any { stageStatus.optString(it.toString(), "") == "in_progress" }
        if (!anyInProgress) return Decision(allowed = true)

        val allowedStage = when (operation) {
            "commit" -> 6
            "push" -> 7
            else -> return Decision(allowed = true)
        }

        if (currentStage == allowedStage && status == "in_progress") {
            return Decision(allowed = true)
        }

        return Decision(
            allowed = false,
            reason = buildString {
                append("build_guard 手順が進行中です（現在ステージ ")
                append(currentStage)
                append(" / status=")
                append(status)
                append("）。")
                append(operation)
                append(" はステージ ")
                append(allowedStage)
                append(" でのみ許可されます。")
                append("通常のコード修正作業であれば、build_guard を終了（または該当ステージまで進める）してから再実行してください。")
                append("「コミット・プッシュ禁止」を全作業に適用してはいけません。")
            },
        )
    }

    private fun readState(workspace: WorkspaceFs): JSONObject? = runCatching {
        val node = workspace.resolve(STATE_PATH)
        if (!node.exists || !node.isFile) return null
        val text = node.readText().trim()
        if (text.isEmpty()) return null
        JSONObject(text)
    }.getOrNull()
}
