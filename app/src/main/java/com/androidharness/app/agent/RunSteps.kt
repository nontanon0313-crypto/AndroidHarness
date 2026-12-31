package com.androidharness.app.agent

import com.androidharness.app.core.ToolCallData
import com.androidharness.app.tools.Schema
import com.androidharness.app.tools.Tool
import com.androidharness.app.tools.ToolContext
import com.androidharness.app.tools.ToolResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 実行フロー（12/31 利用者「判断と実行の分離」。ChatGPT の参考「AI の計画を実行可能なフローに変換する」「DAG」「局所的な再計画」）。
 *
 * モデルが決めた手順（道具の呼び出しの並び）を 1 回で受け取り、ハーネスがモデルを呼ばずに順に実行して、結果だけを返す。
 * - 1 手ずつモデルに考えさせない：n 手の作業がモデル呼び出し 1 回＋結果を見る 1 回になる（式の n·S を減らす）。
 * - 依存（needs）：書かなければ直前の手に依存する（安全側）。needs: [] なら独立。独立した読むだけの手は同時に動かす。
 * - 失敗した手に依存する手だけを飛ばし、関係のない手は続ける（全体をやり直さない）。
 * - 成功の判定はプログラム：道具が成功し、終了コードが 0 で、expect があればその文字列を含むこと。分からないものは成功にしない。
 * - 各手は普段と同じ許可・制限の道（executeWithFailureGuard）を通る。許可を迂回しない。
 * - 結果：手ごとに 1 行（短い出力はそのまま）。長い出力は後ろに全文を付け、read_tool_output で絞って読ませる。
 */
object RunSteps {
    const val NAME = "run_steps"
    @Volatile var enabled = true
    const val MAX_STEPS = 20
    private const val INLINE = 1500
    /** フローの中で使えない道具（入れ子・質問・計画そのもの・子のエージェント）。 */
    val DENIED = setOf(NAME, "task", "ask_user", "request_user_decision", "todo_write", "plan_subtasks", "subagent_wait", "subagent_status", "subagent_stop")
    private val json = Json { ignoreUnknownKeys = true }
    private val exitRe = Regex("exit code:\\s*(-?\\d+)")

    data class Step(val id: String, val tool: String, val argsJson: String, val needs: List<String>, val expect: String?)
    enum class Status { OK, FAIL, SKIP }

    /** 12/31 23:00〜01/01 02:20 の実行フローの組 41 件で run_steps が 1 回も使われなかった（runStepsCall 0）ので、使う場面と形を具体的に書く。 */
    const val NOTE = "\n\n## run_steps\n" +
        "Whenever your next actions do not depend on reading each other's output (read several files, edit then build, run tests), " +
        "send them as ONE run_steps call instead of separate tool calls. Each step: id, tool, args (the same JSON you would pass to that tool), " +
        "optional needs (ids it waits for; omitted = previous step) and expect (text the output must contain). " +
        "Example: {\"steps\":[{\"id\":\"a\",\"tool\":\"read_file\",\"args\":\"{\\\"path\\\":\\\"src/A.kt\\\"}\",\"needs\":[]}," +
        "{\"id\":\"b\",\"tool\":\"read_file\",\"args\":\"{\\\"path\\\":\\\"src/B.kt\\\"}\",\"needs\":[]}]}. " +
        "You get one line per step; failed steps show the key error lines and dependent steps are skipped.\n"

    class RunStepsTool : Tool {
        override val name = NAME
        override val description = "Run several tool calls in order without asking you between them."
        override val parametersSchema = Schema.obj(mapOf(
            "steps" to Schema.array(Schema.obj(mapOf(
                "id" to Schema.string(""), "tool" to Schema.string(""), "args" to Schema.string("JSON object"),
                "needs" to Schema.array(Schema.string(""), "ids; omitted = previous step; [] = none"),
                "expect" to Schema.string("text the output must contain"),
            ), required = listOf("id", "tool", "args")), ""),
        ), required = listOf("steps"))
        override val isReadOnly = false
        override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult =
            ToolResult(false, "run_steps is handled by the engine.")
    }

    /** 手順を読み、形・道具・依存（前の手だけ・循環なし）を確かめる。1 つでも不正なら全体を実行しない。 */
    fun parse(argumentsJson: String, known: (String) -> Boolean): Result<List<Step>> = runCatching {
        val root = json.parseToJsonElement(argumentsJson).jsonObject
        val raw = root["steps"]?.jsonArray ?: error("steps is required")
        require(raw.isNotEmpty()) { "steps is empty" }
        require(raw.size <= MAX_STEPS) { "at most $MAX_STEPS steps" }
        val seen = LinkedHashSet<String>()
        raw.mapIndexed { i, e ->
            val o = e.jsonObject
            val id = o["id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: "s${i + 1}"
            require(seen.add(id)) { "duplicate step id $id" }
            val tool = o["tool"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            require(tool !in DENIED) { "$tool cannot run inside run_steps" }
            require(known(tool)) { "unknown tool $tool" }
            val args = when (val a = o["args"]) {
                null -> "{}"
                is JsonObject -> a.toString()
                is JsonPrimitive -> a.contentOrNull?.let { s -> json.parseToJsonElement(s).jsonObject.toString() } ?: "{}"
                else -> error("args of $id must be a JSON object")
            }
            val needs = when (val n = o["needs"]) {
                null -> listOfNotNull(seen.toList().getOrNull(seen.size - 2))
                is JsonArray -> n.map { it.jsonPrimitive.content }
                else -> error("needs of $id must be a list")
            }
            needs.forEach { require(it in seen && it != id) { "step $id needs $it, which is not an earlier step" } }
            Step(id, tool, args, needs, o["expect"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() })
        }
    }

    fun succeeded(step: Step, r: ToolResult): Boolean {
        if (!r.ok) return false
        val code = exitRe.findAll(r.output).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()
        if (code != null && code != 0) return false
        return step.expect == null || r.output.contains(step.expect)
    }

    /** 依存の順に実行する。読むだけの手が並んで準備できていれば同時に動かす。 */
    suspend fun run(
        callId: String,
        steps: List<Step>,
        parallelSafe: (ToolCallData) -> Boolean,
        stopped: () -> Boolean,
        exec: suspend (ToolCallData) -> ToolResult,
    ): ToolResult {
        val status = LinkedHashMap<String, Status>()
        val results = HashMap<String, ToolResult>()
        fun call(s: Step) = ToolCallData("$callId.${s.id}", s.tool, s.argsJson)
        val remaining = steps.toMutableList()
        while (remaining.isNotEmpty()) {
            if (stopped()) break
            val blocked = remaining.filter { s -> s.needs.any { status[it] == Status.FAIL || status[it] == Status.SKIP } }
            blocked.forEach { status[it.id] = Status.SKIP }
            remaining.removeAll(blocked)
            val ready = remaining.filter { s -> s.needs.all { status[it] == Status.OK } }
            if (ready.isEmpty()) break
            val batch = if (parallelSafe(call(ready.first()))) ready.filter { parallelSafe(call(it)) } else listOf(ready.first())
            val done = if (batch.size == 1) listOf(batch[0] to exec(call(batch[0])))
                else coroutineScope { batch.map { s -> async { s to exec(call(s)) } }.awaitAll() }
            done.forEach { (s, r) -> results[s.id] = r; status[s.id] = if (succeeded(s, r)) Status.OK else Status.FAIL }
            remaining.removeAll(batch)
        }
        remaining.forEach { status.putIfAbsent(it.id, Status.SKIP) }
        return summarize(callId, steps, status, results)
    }

    fun summarize(callId: String, steps: List<Step>, status: Map<String, Status>, results: Map<String, ToolResult>): ToolResult {
        val ok = status.values.count { it == Status.OK }
        val failed = steps.filter { status[it.id] == Status.FAIL }.map { it.id }
        val skipped = steps.filter { status[it.id] == Status.SKIP }.map { it.id }
        val long = ArrayList<Pair<Step, String>>()
        val text = buildString {
            append("run_steps: $ok/${steps.size} ok")
            if (failed.isNotEmpty()) append(", failed ${failed.joinToString()}")
            if (skipped.isNotEmpty()) append(", skipped ${skipped.joinToString()}")
            append('\n')
            for (s in steps) {
                val r = results[s.id]
                when (status[s.id]) {
                    Status.SKIP, null -> append("[${s.id}] skip ${s.tool}\n")
                    Status.OK -> {
                        append("[${s.id}] ok ${s.tool}")
                        val out = r!!.output.trim()
                        if (out.length <= INLINE) append(if (out.isEmpty()) "\n" else ":\n$out\n")
                        else { append(":\n${out.take(600)}\n… (${out.length} chars, full text below)\n"); long += s to out }
                    }
                    Status.FAIL -> {
                        append("[${s.id}] FAIL ${s.tool}")
                        if (s.expect != null && r!!.ok) append(" (expected text not found: ${s.expect})")
                        append(":\n${keyLines(r!!.output)}\n")
                        if (r.output.length > INLINE) long += s to r.output
                    }
                }
            }
            if (long.isNotEmpty()) {
                append("Full outputs: read_tool_output tool_call_id=$callId with pattern or lines.\n")
                long.forEach { (s, out) -> append("==== ${s.id} ====\n").append(out).append('\n') }
            }
        }
        return ToolResult(failed.isEmpty() && skipped.isEmpty(), text)
    }

    /** 失敗の要点：誤り・失敗の行（最大 8 行）と最後の 3 行。 */
    fun keyLines(output: String): String {
        val lines = output.lines().filter { it.isNotBlank() }
        val hits = lines.filter { Regex("(?i)error|fail|exception|not found|denied|exit code").containsMatchIn(it) }.take(8)
        return (hits + lines.takeLast(3)).distinct().joinToString("\n") { it.take(240) }.take(1600)
    }
}
