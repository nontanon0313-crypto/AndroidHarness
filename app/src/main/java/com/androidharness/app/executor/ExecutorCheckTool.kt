package com.androidharness.app.executor

import android.content.Context
import com.androidharness.app.tools.Schema
import com.androidharness.app.tools.Tool
import com.androidharness.app.tools.ToolContext
import com.androidharness.app.tools.ToolResult
import kotlinx.serialization.json.JsonObject

/** 実行用アプリの A0 確認を 1 回で行うツール。引数はなく、調べる内容は固定。 */
class ExecutorCheckTool(
    private val context: Context,
    private val envSync: ExecutorEnvSync? = null,
) : Tool {
    override val name = NAME
    override val description =
        "Check the separated executor app (A0): that it runs a command, cannot reach the network, " +
            "and cannot read this app's database; then hands it this app's Linux toolchain and checks bash/python/git run inside it (A1). " +
            "Returns one line starting with 'A0 PASS' or 'A0 FAIL', followed by 'A1 PASS' or 'A1 FAIL'. No arguments. " +
            "The first call may take several minutes while the toolchain is copied."
    override val parametersSchema = Schema.obj(emptyMap())
    override val isReadOnly = true

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val line = ExecutorProbe.run(context, envSync)
        return ToolResult(line.startsWith("A0 PASS") && (envSync == null || line.contains("A1 PASS")), line)
    }

    companion object { const val NAME = "executor_check" }
}
