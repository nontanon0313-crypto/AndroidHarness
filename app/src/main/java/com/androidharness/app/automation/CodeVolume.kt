// 役割：ハーネスが 1 日に書いたコードの行数（ステップ数）を、書いた全部と、確認に合格した作業の成果物に分けて数える。
package com.androidharness.app.automation

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * 12/28 利用者「昨日で一日何ステップくらいコーディングした？全体と、検証済みの最終成果物それぞれで」。
 * それまで行数を数える記録が無かったので足した（AI は呼ばない・道具の引数から数えるだけ）。
 * ・書いた行（全体）：成功した write_file の内容の行・edit_file／multi_edit の新しい文字列の行・apply_patch の「+」行の合計。やり直しで書き直した分も入る。
 * ・成果物の行（検証済み）：確認に合格した作業で、ファイルごとに増えた行（write_file は内容の行で置き換え、編集は 新−旧、パッチは +−−）を足し、
 *   負のファイルは 0 として合計する。作業が合格した日に数える。
 * 日ごとの値は SharedPreferences「code_volume」の w_／wt_（作業の中）／v_（成果物の行）／vt_（合格した作業の数）／vf_（ファイル数）。
 */
object CodeVolume {
    private const val PREFS = "code_volume"
    private val WRITE_TOOLS = setOf("write_file", "edit_file", "multi_edit", "apply_patch")
    @Volatile var appContext: Context? = null
    private val json = Json { ignoreUnknownKeys = true }

    private fun day(now: Long) = java.text.SimpleDateFormat("MM/dd", java.util.Locale.JAPAN).format(java.util.Date(now))
    private fun lines(s: String?): Int = if (s.isNullOrEmpty()) 0 else s.trimEnd('\n').count { it == '\n' } + 1

    /** 1 回の書き込みから（書いた行, ファイルごとの増えた行, 置き換えか）を求める。純粋な計算（試験用に公開）。 */
    fun measure(tool: String, args: JsonObject): Pair<Int, Map<String, Pair<Int, Boolean>>> {
        val path = args["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
        fun str(o: JsonObject, k: String) = o[k]?.jsonPrimitive?.contentOrNull
        return when (tool) {
            "write_file" -> lines(str(args, "content")).let { it to mapOf(path to (it to true)) }
            "edit_file" -> { val n = lines(str(args, "new_string")); n to mapOf(path to ((n - lines(str(args, "old_string"))) to false)) }
            "multi_edit" -> {
                val edits = runCatching { args["edits"]!!.jsonArray.map { it.jsonObject } }.getOrDefault(emptyList())
                val n = edits.sumOf { lines(str(it, "new_string")) }
                n to mapOf(path to ((n - edits.sumOf { lines(str(it, "old_string")) }) to false))
            }
            "apply_patch" -> {
                val text = str(args, "patch") ?: str(args, "diff") ?: str(args, "input").orEmpty()
                val per = LinkedHashMap<String, Pair<Int, Boolean>>(); var cur = ""; var added = 0
                for (l in text.lines()) {
                    when {
                        l.startsWith("+++ ") -> cur = l.removePrefix("+++ ").removePrefix("b/").trim()
                        l.startsWith("--- ") -> {}
                        l.startsWith("+") -> { added++; per[cur] = ((per[cur]?.first ?: 0) + 1) to false }
                        l.startsWith("-") -> per[cur] = ((per[cur]?.first ?: 0) - 1) to false
                    }
                }
                added to per.filterKeys { it.isNotEmpty() && it != "/dev/null" }
            }
            else -> 0 to emptyMap()
        }
    }

    /** 道具を 1 回呼んだ後（AgentEngine から）。 */
    fun onTool(taskId: String?, tool: String, argumentsJson: String, ok: Boolean, now: Long = System.currentTimeMillis()) {
        if (!ok || tool !in WRITE_TOOLS) return
        if (tool == "apply_patch" && "\"dry_run\":true" in argumentsJson.replace(" ", "")) return
        val p = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return
        runCatching {
            val (written, per) = measure(tool, json.parseToJsonElement(argumentsJson).jsonObject)
            val d = day(now)
            synchronized(this) {
                val e = p.edit().putLong("w_$d", p.getLong("w_$d", 0) + written)
                if (taskId != null) {
                    e.putLong("wt_$d", p.getLong("wt_$d", 0) + written)
                    val cur = runCatching { json.parseToJsonElement(p.getString("t_$taskId", "{}")!!).jsonObject }.getOrDefault(JsonObject(emptyMap()))
                    val next = cur.toMutableMap()
                    per.forEach { (path, v) ->
                        val old = next[path]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
                        next[path] = kotlinx.serialization.json.JsonPrimitive(if (v.second) v.first else old + v.first)
                    }
                    e.putString("t_$taskId", JsonObject(next).toString())
                    ProductInventory.noteOwner(taskId, per.keys)
                }
                e.apply()
            }
        }
    }

    /** 作業が確認に合格したとき（RunManager から）。 */
    fun verified(taskId: String, now: Long = System.currentTimeMillis()) {
        val p = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return
        runCatching {
            synchronized(this) {
                val per = runCatching { json.parseToJsonElement(p.getString("t_$taskId", "{}")!!).jsonObject }.getOrDefault(JsonObject(emptyMap()))
                val net = per.values.sumOf { (it.jsonPrimitive.contentOrNull?.toIntOrNull() ?: 0).coerceAtLeast(0) }
                val d = day(now)
                p.edit().putLong("v_$d", p.getLong("v_$d", 0) + net).putLong("vt_$d", p.getLong("vt_$d", 0) + 1)
                    .putLong("vf_$d", p.getLong("vf_$d", 0) + per.size).remove("t_$taskId").apply()
            }
        }
    }

    /** 書き戻し用：日ごと（新しい順・7 日）。 */
    fun snapshot(): JsonObject {
        val p = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return buildJsonObject { }
        val days = p.all.keys.filter { it.startsWith("w_") }.map { it.removePrefix("w_") }.let { DayKeys.recentFirst(it) }.take(7)
        return buildJsonObject {
            put("note", "行数＝ステップ数。written＝書いた行（やり直し込み）・inTasks＝そのうち作業の中・verifiedLines＝確認に合格した作業でファイルごとに増えた行の合計・verifiedTasks＝合格した作業の数")
            days.forEach { d -> put(d, buildJsonObject {
                put("written", p.getLong("w_$d", 0)); put("inTasks", p.getLong("wt_$d", 0))
                put("verifiedLines", p.getLong("v_$d", 0)); put("verifiedTasks", p.getLong("vt_$d", 0)); put("verifiedFiles", p.getLong("vf_$d", 0))
            }) }
        }
    }
}
