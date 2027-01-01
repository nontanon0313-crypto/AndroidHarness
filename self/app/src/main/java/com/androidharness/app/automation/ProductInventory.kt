// 役割：ハーネスが自分の作業場所に作ったもの（ファイルの一覧・行数・1 行の説明・作ったタスク）を書き戻す（仕様サイトの「作ったもの」のページの元。記録だけ）。
package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.workspace.WorkspaceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * 12/29 利用者「作ったものはハーネス自身のものも含めて仕様をすべてまとめる。でなければ何をしているか分からない」。
 * ・対象は自分で作った作業の作業場所（長期目標・自分で作った作業が最上位のもの）だけ。利用者から渡された作業の作業場所は数だけ（公開のリポジトリに書くため）。
 * ・実行用アプリに 1 ファイルずつ問い合わせるので、2 時間に 1 回だけ数え直し、間は前回の結果を使う。
 */
object ProductInventory {
    private const val TTL_MS = 2 * 60 * 60_000L
    private const val MAX_FILES = 600
    private const val MAX_READ = 64 * 1024L
    private const val OWNER_PREFS = "product_owner"
    private val TEXT = setOf("py", "kt", "java", "js", "ts", "sh", "md", "txt", "json", "yaml", "yml", "toml", "csv", "html", "css", "sql", "cfg", "ini")
    @Volatile var appContext: Context? = null

    /** 書いたファイルとタスクの対応を残す（CodeVolume から。最後に書いたタスク）。 */
    fun noteOwner(taskId: String, paths: Collection<String>) {
        val p = appContext?.getSharedPreferences(OWNER_PREFS, Context.MODE_PRIVATE) ?: return
        val e = p.edit()
        if (p.all.size > 8000) p.all.keys.take(2000).forEach { e.remove(it) }
        paths.forEach { e.putString(norm(it), taskId) }
        e.apply()
    }

    fun norm(path: String): String = path.trim().removePrefix("./").trimStart('/')

    /** ファイルの先頭から 1 行の説明（Python の説明文・行頭の注釈・見出し）。純粋（試験用）。 */
    fun describe(text: String): String {
        val lines = text.lineSequence().take(40).map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#!") && !it.startsWith("# -*-") }.toList()
        for (l in lines) {
            val s = l.removePrefix("\"\"\"").removePrefix("'''").removePrefix("///").removePrefix("//").removePrefix("/**").removePrefix("/*")
                .removePrefix("<!--").removePrefix("#").removePrefix("*").removeSuffix("\"\"\"").removeSuffix("'''").removeSuffix("*/").removeSuffix("-->").trim()
            val isComment = l.startsWith("\"\"\"") || l.startsWith("'''") || l.startsWith("//") || l.startsWith("/*") || l.startsWith("#") || l.startsWith("<!--") || l.startsWith("*")
            if (isComment && s.length >= 4) return s.take(100)
            if (!isComment) break
        }
        return ""
    }

    private fun ownRoot(id: String): Boolean = id == Discovery.LONG_GOAL_ID || EfficiencyBreakdown.isOwn(id)

    suspend fun snapshot(c: Context, dao: HarnessDao, now: Long = System.currentTimeMillis()): JsonObject = withContext(Dispatchers.IO) {
        val cache = java.io.File(c.filesDir, "product_inventory.json")
        if (cache.exists() && now - cache.lastModified() < TTL_MS) runCatching { return@withContext Json.parseToJsonElement(cache.readText()).jsonObject }
        val ws = (c.applicationContext as? com.androidharness.app.HarnessApp)?.container?.workspace ?: return@withContext JsonObject(emptyMap())
        val owners = c.getSharedPreferences(OWNER_PREFS, Context.MODE_PRIVATE)
        val projects = ws.projects.first().filter { it.kind == WorkspaceManager.KIND_EXECUTOR && it.uri?.startsWith(WorkspaceManager.TASK_URI_PREFIX) == true }
        val (own, others) = projects.partition { ownRoot(it.uri!!.removePrefix(WorkspaceManager.TASK_URI_PREFIX)) }
        var count = 0
        val out = buildJsonObject {
            put("at", now)
            put("otherWorkspaces", others.size)
            put("workspaces", buildJsonArray {
                for (p in own) {
                    val root = p.uri!!.removePrefix(WorkspaceManager.TASK_URI_PREFIX)
                    val files = runCatching {
                        ws.fsFor(p).walk(".").filter { it.isFile && !it.relPath.startsWith("self/") && !it.relPath.startsWith(".harness-probe/") && !it.relPath.startsWith(".harness-scratch/") }.take((MAX_FILES - count).coerceAtLeast(0)).toList()
                    }.getOrDefault(emptyList())
                    count += files.size
                    add(buildJsonObject {
                        put("root", root)
                        put("files", buildJsonArray {
                            for (f in files.sortedBy { it.relPath }) add(buildJsonObject {
                                put("p", f.relPath); put("bytes", f.length)
                                val ext = f.name.substringAfterLast('.', "").lowercase()
                                if (ext in TEXT && f.length in 1..MAX_READ) runCatching { f.readText() }.getOrNull()?.let { t ->
                                    put("lines", t.lines().size); describe(t).takeIf { it.isNotEmpty() }?.let { put("desc", it) }
                                }
                                owners.getString(norm(f.relPath), null)?.let { tid ->
                                    put("task", tid)
                                    runCatching { dao.getWorkTask(tid) }.getOrNull()?.let { t -> put("title", t.title.take(80)); t.parentId?.let { put("parent", it) } }
                                }
                            })
                        })
                    })
                }
            })
            put("truncated", count >= MAX_FILES)
        }
        runCatching { cache.writeText(out.toString()) }
        out
    }
}
