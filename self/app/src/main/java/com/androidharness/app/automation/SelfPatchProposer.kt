// 役割：段階 2-1b-2。実行用アプリが self/ で作った直し（差分と直したファイル）を、判定側が決まり（SelfPatchRules）で確かめ、今のトークンで別の枝に入れて提案（プルリクエスト）を出す。
package com.androidharness.app.automation

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * 12/30 利用者の確認：直しは実行用アプリ（隔離・ネットなし・トークンなし）で作り、提案は判定側が今アプリに入っているトークンで出す。
 * 変わること：ハーネスの直しが GitHub に提案として出る（main には直接入らない。入れるのは門番 2-2・2-3）。
 * ・差分（git diff）で門番の決まりを先に当て、断ったら何も外へ出さない。
 * ・送るファイルの一覧が差分のファイルと食い違えば断る（差分は小さく見せて別のファイルを送ることを防ぐ）。
 * ・枝は self-patch/<印>。元の版（self/.harness-self.json の sha）を親にしたコミットを 1 つ作る。
 */
object SelfPatchProposer {
    const val BRANCH_PREFIX = "self-patch/"
    private const val PREFS = "self_patch"

    /** GitHub の REST を 1 回呼ぶ（判定側のトークンを使う）。成功なら本文、失敗なら null。 */
    fun interface GitHubCall { suspend fun call(method: String, path: String, json: String?): String? }

    data class Outcome(val ok: Boolean, val message: String, val url: String? = null, val reasons: List<String> = emptyList())

    /** 送ってよいか（決まりと、ファイルの一覧の一致）。純粋（試験用）。 */
    fun check(diff: String, body: String, files: Map<String, String?>): SelfPatchRules.Verdict {
        val v = SelfPatchRules.judge(diff, body)
        val inDiff = v.files.map { it.path }.toSet()
        val extra = files.keys.filter { it !in inDiff }
        val missing = inDiff.filter { it !in files.keys }
        val bad = files.keys.filter { it.startsWith("/") || ".." in it.split('/') || it.isBlank() }
        val more = buildList {
            if (extra.isNotEmpty()) add("差分に無いファイルを送ろうとした：" + extra.take(3).joinToString("、"))
            if (missing.isNotEmpty()) add("差分のファイルの中身が無い：" + missing.take(3).joinToString("、"))
            if (bad.isNotEmpty()) add("ファイルの場所が正しくない：" + bad.take(3).joinToString("、"))
        }
        return if (more.isEmpty()) v else v.copy(ok = false, reasons = v.reasons + more)
    }

    /** 枝の名前。印は英数字と - だけ。純粋（試験用）。 */
    fun branchName(id: String): String = BRANCH_PREFIX + id.lowercase().replace(Regex("[^a-z0-9-]+"), "-").trim('-').take(40).ifBlank { "patch" }

    /** 木（tree）の要素。中身は文字のまま渡し、null は消す。純粋（試験用）。 */
    fun treeJson(baseTree: String, files: Map<String, String?>): String = buildJsonObject {
        put("base_tree", baseTree)
        putJsonArray("tree") {
            for ((path, content) in files.toSortedMap()) addJsonObject {
                put("path", path); put("mode", "100644"); put("type", "blob")
                if (content == null) put("sha", JsonNull) else put("content", content)
            }
        }
    }.toString()

    private fun field(json: String?, vararg keys: String): String? = runCatching {
        var o = Json.parseToJsonElement(json ?: return null).jsonObject
        for (k in keys.dropLast(1)) o = o[k]!!.jsonObject
        o[keys.last()]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    /**
     * 決まりを当ててから提案を出す。repo は「owner/name」。baseSha は写しの元の版。
     * 外へ出すのはこの関数だけで、実行用アプリはトークンもネットも持たない。
     */
    suspend fun propose(gh: GitHubCall, repo: String, baseSha: String, id: String, title: String, body: String,
                        diff: String, files: Map<String, String?>): Outcome {
        val v = check(diff, body, files)
        if (!v.ok) return Outcome(false, "断った：" + v.reasons.joinToString("／"), reasons = v.reasons)
        val baseTree = field(gh.call("GET", "/repos/$repo/git/commits/$baseSha", null), "tree", "sha")
            ?: return Outcome(false, "元の版 ${baseSha.take(8)} が読めない")
        val tree = field(gh.call("POST", "/repos/$repo/git/trees", treeJson(baseTree, files)), "sha")
            ?: return Outcome(false, "木を作れない")
        val commit = field(gh.call("POST", "/repos/$repo/git/commits", buildJsonObject {
            put("message", "自分の直し：$title"); put("tree", tree); putJsonArray("parents") { add(kotlinx.serialization.json.JsonPrimitive(baseSha)) }
        }.toString()), "sha") ?: return Outcome(false, "コミットを作れない")
        val branch = branchName(id)
        gh.call("POST", "/repos/$repo/git/refs", buildJsonObject { put("ref", "refs/heads/$branch"); put("sha", commit) }.toString())
            ?: return Outcome(false, "枝 $branch を作れない（同じ名前があるかもしれない）")
        val pr = gh.call("POST", "/repos/$repo/pulls", buildJsonObject {
            put("title", "自分の直し：$title".take(120)); put("head", branch); put("base", "main")
            put("body", body + "\n\n---\nハーネスが自分で出した直し（段階 2）。決まり：${v.files.size} ファイル・${v.lines} 行。")
        }.toString()) ?: return Outcome(false, "提案を出せない（枝 $branch は作った）")
        return Outcome(true, "提案を出した（${v.files.size} ファイル・${v.lines} 行）", url = field(pr, "html_url"))
    }

    /** 結果を残す（進捗ページの「断った提案と理由」に使う）。 */
    fun record(c: Context, id: String, o: Outcome, now: Long = System.currentTimeMillis()) {
        FeatureUsage.hit(if (o.ok) "selfPatchProposed" else "selfPatchRefused")
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val line = "${java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN).format(java.util.Date(now))} $id ${o.message}${o.url?.let { " $it" } ?: ""}"
        val log = (listOf(line) + p.getString("log", "").orEmpty().lines().filter { it.isNotBlank() }).take(20)
        p.edit().putString("log", log.joinToString("\n")).apply()
    }

    /**
     * 段階 2-1c-3a：作業探しから提案までのどこで止まったかを latest.json の selfPatch に出す（記録だけ）。
     * states は自分を直す作業（目的が [自分の直し] で始まる）の進み具合、log は record が残した最近 20 件。純粋（試験用）。
     */
    fun summary(states: List<String>, log: List<String>): kotlinx.serialization.json.JsonObject = kotlinx.serialization.json.buildJsonObject {
        val by = states.groupingBy { it }.eachCount()
        put("tasks", "${states.size} 件" + if (by.isEmpty()) "" else "（" + by.entries.sortedByDescending { it.value }.joinToString("・") { "${it.key} ${it.value}" } + "）")
        val proposed = log.count { "提案を出した" in it }
        put("proposed", proposed)
        put("refused", log.size - proposed)
        val reasons = log.filter { "提案を出した" !in it }.map { reasonOf(it) }.groupingBy { it }.eachCount()
        put("reasons", reasons.entries.sortedByDescending { it.value }.take(5).joinToString(" ") { "${it.key}:${it.value}" })
        put("log", kotlinx.serialization.json.JsonArray(log.take(10).map { kotlinx.serialization.json.JsonPrimitive(it.take(200)) }))
    }

    /** 記録の行（「MM/dd HH:mm id 文」）から断りの理由の種類を取り出す（「断った：」の後か、文の先頭 24 文字）。純粋（試験用）。 */
    fun reasonOf(line: String): String {
        val msg = line.split(' ', limit = 4).getOrElse(3) { line }
        val r = msg.substringAfter("断った：", msg).substringBefore("／").substringBefore("（")
        return r.take(24).trim()
    }

    fun log(c: Context): List<String> = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("log", "").orEmpty().lines().filter { it.isNotBlank() }
}
