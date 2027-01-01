package com.androidharness.app.tools

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

typealias ToolOutputLoader = suspend (sessionId: String, toolCallId: String) -> String?

/** Retrieves persisted output without expanding the entire chat context again. */
class ReadToolOutputTool(private val loader: ToolOutputLoader) : Tool {
    override val name = "read_tool_output"
    override val description = "Read an earlier tool result from this chat, including text omitted from model context. " +
        "Prefer pattern (regex: only matching lines with line numbers and context) or lines (a line range) over paging the whole output."
    override val parametersSchema = Schema.obj(mapOf(
        "tool_call_id" to Schema.string("Tool call ID shown in the truncated-output notice."),
        "pattern" to Schema.string("Regex. Returns only matching lines (numbered) plus `context` lines around each, up to 200 lines."),
        "context" to Schema.integer("Lines of context around each pattern match (0..10). Default 2."),
        "lines" to Schema.string("Line range like 120-180 (1-based, inclusive, at most 400 lines)."),
        "offset" to Schema.integer("1-based character offset. Default 1."),
        "limit" to Schema.integer("Characters per page (1..12000). Default 4000."),
    ), required = listOf("tool_call_id"))
    override val isReadOnly = true

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val sessionId = ctx.sessionId ?: throw ToolFailure("Tool output is only available inside its chat.")
        val id = args["tool_call_id"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: throw ToolFailure("Missing required argument: tool_call_id")
        val offset = args["offset"]?.jsonPrimitive?.intOrNull ?: 1
        val limit = args["limit"]?.jsonPrimitive?.intOrNull ?: 4000
        if (offset < 1) throw ToolFailure("offset must be greater than 0.")
        if (limit !in 1..12000) throw ToolFailure("limit must be between 1 and 12000.")
        val output = loader(sessionId, id) ?: throw ToolFailure("No tool output with that ID exists in this chat.")
        args["pattern"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { pat ->
            com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.READ_OUTPUT_PATTERN)
            return ToolResult(true, grep(output, pat, (args["context"]?.jsonPrimitive?.intOrNull ?: 2).coerceIn(0, 10)))
        }
        args["lines"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let {
            com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.READ_OUTPUT_LINES)
            return ToolResult(true, lineRange(output, it))
        }
        com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.READ_OUTPUT_PAGE)
        if (offset > output.length) return ToolResult(true, "[offset $offset is beyond end of output: ${output.length} chars]")
        var start = offset - 1
        if (start > 0 && output[start].isLowSurrogate() && output[start - 1].isHighSurrogate()) start--
        var end = (start.toLong() + limit).coerceAtMost(output.length.toLong()).toInt()
        if (end < output.length && output[end - 1].isHighSurrogate() && output[end].isLowSurrogate()) end++
        return ToolResult(true, output.substring(start, end) +
            "\n[showing chars ${start + 1}..$end of ${output.length}" +
            (if (end < output.length) "; next offset=${end + 1}" else "") + "]")
    }

    companion object {
        private const val MAX_LINES = 200
        private const val MAX_CHARS = 12_000

        /** 正規表現に合う行（行番号つき）と前後の行だけを返す。 */
        fun grep(output: String, pattern: String, context: Int): String {
            val re = runCatching { Regex(pattern, RegexOption.IGNORE_CASE) }.getOrElse { throw ToolFailure("Invalid regex: ${it.message}") }
            val lines = output.lines()
            val hits = lines.indices.filter { re.containsMatchIn(lines[it]) }
            if (hits.isEmpty()) return "[no lines match /$pattern/ in ${lines.size} lines]"
            val keep = sortedSetOf<Int>()
            for (h in hits) for (j in (h - context)..(h + context)) if (j in lines.indices) keep += j
            val sb = StringBuilder(); var prev = -2; var n = 0
            for (j in keep) {
                if (n >= MAX_LINES || sb.length > MAX_CHARS) { sb.append("[... more matches omitted; narrow the pattern]\n"); break }
                if (j != prev + 1 && prev >= 0) sb.append("--\n")
                sb.append(j + 1).append(if (j in hits) ": " else "- ").append(lines[j].take(400)).append('\n'); prev = j; n++
            }
            return sb.append("[${hits.size} matching lines of ${lines.size}]").toString()
        }

        /** "120-180" の行の範囲を行番号つきで返す。 */
        fun lineRange(output: String, spec: String): String {
            val m = Regex("^\\s*(\\d+)\\s*-\\s*(\\d+)\\s*$").find(spec) ?: throw ToolFailure("lines must look like 120-180")
            val lines = output.lines()
            val a = m.groupValues[1].toInt().coerceAtLeast(1); val b = minOf(m.groupValues[2].toInt(), lines.size, a + 399)
            if (a > lines.size) return "[line $a is beyond end: ${lines.size} lines]"
            val sb = StringBuilder()
            for (j in (a - 1) until b) { if (sb.length > MAX_CHARS) { sb.append("[... truncated at ${MAX_CHARS} chars]\n"); break }; sb.append(j + 1).append(": ").append(lines[j].take(400)).append('\n') }
            return sb.append("[lines $a..$b of ${lines.size}]").toString()
        }
    }
}
