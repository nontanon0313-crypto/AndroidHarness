package com.androidharness.app.tools

import com.androidharness.app.data.env.LinuxEnvironmentManager
import com.androidharness.app.data.env.ShellTierRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * GitHub Actions ワークフローの完了を、モデルのラウンドを挟まずに待機する。
 *
 * 障害（トークン枯渇・同一メッセージ連発）:
 * - モデルが `gh run view` を短間隔で繰り返し、毎回「まだ実行中」と報告していた。
 * - shell の timeout 上限は 600 秒のため、28 分のジョブを1回で待てない。
 *
 * このツールは Kotlin 側でポーリングし、完了またはタイムアウトまで1回のツール結果だけを返す。
 * 中間の進捗はモデルにも UI にも流さない（ログのみ）。
 */
class GitHubWorkflowWaitTool(
    private val router: ShellTierRouter,
    private val linuxEnv: LinuxEnvironmentManager,
) : Tool {
    override val name = "github_workflow_wait"
    override val description =
        "Wait until a GitHub Actions workflow run completes (or until timeout). " +
            "Polls internally every 60 seconds and returns only the final status. " +
            "Use this instead of repeatedly calling `gh run view` / `gh run list` — " +
            "those short polls burn tokens and produce duplicate status messages. " +
            "Do not emit intermediate progress text while this tool runs; the harness waits silently."
    override val parametersSchema = Schema.obj(
        mapOf(
            "run_id" to Schema.string("GitHub Actions run database id (numeric)."),
            "repo" to Schema.string("owner/name (default: nontanon0313-crypto/AndroidHarness)."),
            "timeout_minutes" to Schema.integer("Maximum wait in minutes (default 35, max 60)."),
            "poll_seconds" to Schema.integer("Internal poll interval in seconds (default 60, min 30, max 180)."),
        ),
        required = listOf("run_id"),
    )
    override val isReadOnly = true

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult =
        withContext(Dispatchers.IO) {
            val runId = args["run_id"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (runId.isEmpty() || !runId.all { it.isDigit() }) {
                return@withContext ToolResult(false, "run_id must be a numeric GitHub Actions run id.")
            }
            val repo = args["repo"]?.jsonPrimitive?.content?.trim()
                ?.takeIf { it.isNotEmpty() } ?: DEFAULT_REPO
            val timeoutMin = (args["timeout_minutes"]?.jsonPrimitive?.intOrNull ?: 35)
                .coerceIn(1, 60)
            val pollSec = (args["poll_seconds"]?.jsonPrimitive?.intOrNull ?: 60)
                .coerceIn(30, 180)

            val root = ctx.workspace.shellRoot
                ?: return@withContext ToolResult(false, "No shell workspace path; cannot run gh.")

            val deadline = System.currentTimeMillis() + timeoutMin * 60_000L
            var lastStatus = ""
            var lastConclusion = ""
            var lastUrl = ""
            var polls = 0

            while (System.currentTimeMillis() < deadline) {
                polls++
                val viewCmd =
                    "gh run view ${runId.shellQuote()} --repo ${repo.shellQuote()} " +
                        "--json databaseId,status,conclusion,headSha,url,name,displayTitle 2>/dev/null"
                val res = router.run(
                    command = viewCmd,
                    cwd = File(root),
                    timeoutMs = (pollSec + 30) * 1000,
                    maxOutput = 32_000,
                )
                val json = res.rawOutput.trim().ifEmpty { res.rawStderr.trim() }
                val status = jsonField(json, "status")
                val conclusion = jsonField(json, "conclusion")
                val url = jsonField(json, "url")
                if (status.isNotEmpty()) lastStatus = status
                if (conclusion.isNotEmpty()) lastConclusion = conclusion
                if (url.isNotEmpty()) lastUrl = url

                android.util.Log.i(
                    "WorkflowWait",
                    "run=$runId poll=$polls status=$status conclusion=$conclusion",
                )

                if (status.equals("completed", ignoreCase = true)) {
                    val ok = conclusion.equals("success", ignoreCase = true)
                    return@withContext ToolResult(
                        ok,
                        buildString {
                            append("workflow run ").append(runId).append(" completed\n")
                            append("status: ").append(status).append('\n')
                            append("conclusion: ").append(conclusion).append('\n')
                            if (lastUrl.isNotEmpty()) append("url: ").append(lastUrl).append('\n')
                            append("polls: ").append(polls).append('\n')
                            if (!ok) {
                                append("Build failed or was cancelled. Do not retry the same wait blindly; ")
                                append("inspect logs with `gh run view $runId --log` or the Actions UI.\n")
                            }
                        },
                    )
                }

                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) break
                delay(minOf(pollSec * 1000L, remaining))
            }

            ToolResult(
                false,
                buildString {
                    append("Timed out after ").append(timeoutMin).append(" minutes waiting for run ")
                    append(runId).append(".\n")
                    append("last status: ").append(lastStatus.ifEmpty { "unknown" }).append('\n')
                    append("last conclusion: ").append(lastConclusion.ifEmpty { "none" }).append('\n')
                    if (lastUrl.isNotEmpty()) append("url: ").append(lastUrl).append('\n')
                    append("polls: ").append(polls).append('\n')
                    append("Re-check once with github_workflow_wait or gh run view; do not spam status checks.\n")
                },
            )
        }

    private fun jsonField(json: String, key: String): String {
        // Lightweight extract to avoid pulling a full JSON parser dependency into the hot path.
        val pattern = Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"")
        pattern.find(json)?.groupValues?.getOrNull(1)?.let { return it }
        val nullPattern = Regex("\"$key\"\\s*:\\s*null")
        if (nullPattern.containsMatchIn(json)) return ""
        val numPattern = Regex("\"$key\"\\s*:\\s*([0-9]+)")
        return numPattern.find(json)?.groupValues?.getOrNull(1).orEmpty()
    }

    private fun String.shellQuote(): String = "'" + replace("'", "'\\''") + "'"

    companion object {
        const val DEFAULT_REPO = "nontanon0313-crypto/AndroidHarness"
    }
}
