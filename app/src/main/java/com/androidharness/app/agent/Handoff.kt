package com.androidharness.app.agent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * 引き継ぎ（12/23 利用者の了承。Anthropic の「進捗ファイルで次の回へ状況を渡す」）。
 *
 * やり直し・再開のとき、前回までの作業の記録（会話に残った道具の呼び出しと結果）から、ハーネスが決まった形の引き継ぎを作り、
 * 再開の指示に添える。AI の要約ではなく記録からそのまま拾うので、内容をでっち上げない（古い情報は「前回まで」と明記）。
 *
 * - 書き換えたファイル（write_file・edit_file・multi_edit・apply_patch）
 * - 読んだファイル（中身が変わっていなければ読み直さなくてよい）
 * - 失敗したコマンド（終了コードが 0 以外。同じものを確かめずに繰り返さない）
 * - 誤りになった道具の呼び出し
 */
object Handoff {
    private val json = Json { ignoreUnknownKeys = true }
    private val writeTools = setOf("write_file", "edit_file", "multi_edit", "apply_patch")
    private val exitRe = Regex("exit code:\\s*(-?\\d+)")

    data class Msg(val role: String, val text: String, val toolCallsJson: String, val toolCallId: String?, val toolName: String?, val isError: Boolean)

    fun build(messages: List<Msg>): String {
        val calls = HashMap<String, Pair<String, JsonObject>>()
        val written = LinkedHashSet<String>(); val read = LinkedHashSet<String>()
        val failed = LinkedHashMap<String, String>(); val errors = LinkedHashMap<String, String>()
        for (m in messages) {
            when (m.role.lowercase()) {
                "assistant" -> runCatching { json.parseToJsonElement(m.toolCallsJson) as JsonArray }.getOrNull()?.forEach { el ->
                    val o = el as? JsonObject ?: return@forEach
                    val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                    val name = o["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                    val args = runCatching { json.parseToJsonElement(o["argumentsJson"]?.jsonPrimitive?.contentOrNull ?: "{}") as JsonObject }.getOrDefault(JsonObject(emptyMap()))
                    calls[id] = name to args
                    val path = args["path"]?.jsonPrimitive?.contentOrNull ?: args["file_path"]?.jsonPrimitive?.contentOrNull
                    if (name in writeTools && path != null) { written.remove(path); written += path }
                    if (name == "read_file" && path != null) { read.remove(path); read += path }
                }
                "tool" -> {
                    val (name, args) = m.toolCallId?.let { calls[it] } ?: continue
                    if (name == "shell" || name == "shell_background") {
                        val code = exitRe.find(m.text)?.groupValues?.get(1)?.toIntOrNull()
                        val cmd = args["command"]?.jsonPrimitive?.contentOrNull?.replace('\n', ' ')?.take(160) ?: continue
                        if (code != null && code != 0) { failed.remove(cmd); failed[cmd] = "終了コード $code：" + tail(m.text) }
                        else failed.remove(cmd)
                    } else if (m.isError) {
                        val key = "$name ${args.entries.take(2).joinToString(" ") { "${it.key}=${it.value.toString().take(60)}" }}"
                        errors.remove(key); errors[key] = m.text.replace('\n', ' ').take(140)
                    }
                }
            }
        }
        if (written.isEmpty() && read.isEmpty() && failed.isEmpty() && errors.isEmpty()) return ""
        return buildString {
            append("前回までの引き継ぎ（ハーネスが作業の記録から自動で作成。その後に変わっている可能性があるので、必要なら確かめてから使う）：\n")
            if (written.isNotEmpty()) append("- 書き換えたファイル：").append(written.toList().takeLast(12).joinToString("、")).append('\n')
            if (read.isNotEmpty()) append("- 読んだファイル（書き換えていなければ読み直さなくてよい）：").append((read - written).toList().takeLast(12).joinToString("、")).append('\n')
            if (failed.isNotEmpty()) {
                append("- 失敗したコマンド（原因を直さずに同じものを繰り返さない）：\n")
                failed.entries.toList().takeLast(5).forEach { (c, why) -> append("  ・").append(c).append(" → ").append(why).append('\n') }
            }
            if (errors.isNotEmpty()) {
                append("- 誤りになった道具の呼び出し：\n")
                errors.entries.toList().takeLast(4).forEach { (k, why) -> append("  ・").append(k).append(" → ").append(why).append('\n') }
            }
        }.take(2500)
    }

    /** 出力の終わり（誤りの行が多い）を短く。 */
    private fun tail(text: String): String {
        val lines = text.replace("\\n", "\n").lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("[ran in") }
        val err = lines.lastOrNull { Regex("(?i)error|exception|traceback|failed|not found|no such").containsMatchIn(it) } ?: lines.lastOrNull().orEmpty()
        return err.take(160)
    }
}
