package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.tools.Schema
import com.androidharness.app.tools.Tool
import com.androidharness.app.tools.ToolContext
import com.androidharness.app.tools.ToolResult
import kotlinx.serialization.json.JsonObject

/**
 * 自動ループ（タスクの受け取りと結果の書き戻し）を今すぐ 1 回動かし、どうなったかを 1 行で返す。引数なし。
 * 書き戻しに失敗したときは、GitHub の応答（番号と内容）を返す（推測で直さず、測るため）。
 */
class LoopStatusTool(
    private val context: Context,
    private val inbox: TaskInbox,
    private val reporter: ResultsReporter,
) : Tool {
    override val name = NAME
    override val description =
        "Run the automation loop once now: pick up task files from the repository, then write the results report " +
            "to the harness-results branch. Returns one line starting with 'LOOP'. No arguments."
    override val parametersSchema = Schema.obj(emptyMap())
    override val isReadOnly = false

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val added = runCatching { inbox.sync() }.getOrElse { listOf("ERR ${it.message}") }
        val known = context.getSharedPreferences(TaskInbox.PREFS, Context.MODE_PRIVATE).getStringSet(TaskInbox.KEY_IDS, emptySet()).orEmpty()
        val ok = runCatching { reporter.report(force = true) }.getOrDefault(false)
        val line = "LOOP 受け取り 新規=$added 既知=${known.sorted()} | 書き戻し=${if (ok) "OK" else "NG（${reporter.lastError ?: "理由不明"}）"}"
        return ToolResult(ok, line)
    }

    companion object { const val NAME = "loop_status" }
}
