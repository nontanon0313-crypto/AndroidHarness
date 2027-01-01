package com.androidharness.app.automation

/**
 * 12/27 フェーズ 12「ファイルの有無だけの確認が後で問題になったかを比べる」：完了した作業を、確認がファイルの有無だけだったものと
 * コマンドで確かめたものに分け、後で同じ題名の作業が作り直された割合と、その作業に依存した作業が失敗した割合を比べる（記録だけ）。
 */
object CheckFollowUp {
    /** 比べるのに要る作業の形（WorkTaskEntity から作る）。 */
    data class T(val id: String, val title: String, val state: String, val createdAt: Long, val completedAt: Long?, val dependsOn: String?)

    data class Group(val n: Int, val remade: Int, val remadeFailed: Int, val withDependents: Int, val dependentFailed: Int) {
        fun rate(a: Int, b: Int): Double = if (b > 0) Math.round(1000.0 * a / b) / 10.0 else 0.0
    }

    /** 題名の比べ方：小文字にし、数字・空白・記号を除く（「run_ci.sh の最小実装（5分）」と「run_ci.sh 最小実装」を近くする程度）。 */
    fun key(title: String): String =
        title.lowercase().replace(Regex("""[\d\s\p{Punct}（）「」『』、。・：！？【】〜～]"""), "").replace("の", "")

    /**
     * done：完了した作業の ID ごとの確認の種類（file_only なら true）。all：同じ端末のすべての作業。
     * 作り直し＝完了の後に作られた、題名が同じ別の作業。依存の失敗＝dependsOn にこの作業を持つ作業のうち 1 件でも「失敗」。
     */
    fun compare(done: Map<String, Boolean>, all: List<T>, failed: String): Pair<Group, Group> {
        val byKey = all.groupBy { key(it.title) }
        val dependents = HashMap<String, MutableList<T>>()
        for (t in all) t.dependsOn?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach { dependents.getOrPut(it) { mutableListOf() }.add(t) }
        val byId = all.associateBy { it.id }
        fun group(fileOnly: Boolean): Group {
            val ids = done.filterValues { it == fileOnly }.keys.mapNotNull { byId[it] }
            var remade = 0; var remadeFailed = 0; var withDep = 0; var depFailed = 0
            for (t in ids) {
                val end = t.completedAt ?: continue
                val later = byKey[key(t.title)].orEmpty().filter { it.id != t.id && it.createdAt > end }
                if (later.isNotEmpty()) { remade++; if (later.any { it.state == failed }) remadeFailed++ }
                val deps = dependents[t.id].orEmpty()
                if (deps.isNotEmpty()) { withDep++; if (deps.any { it.state == failed }) depFailed++ }
            }
            return Group(ids.size, remade, remadeFailed, withDep, depFailed)
        }
        return group(true) to group(false)
    }

    /**
     * 12/28 フェーズ 13「確認の質」子 1：ファイルの有無だけの確認で完了した作業を、確かめたファイルの種類で分ける（記録だけ）。
     * コードのファイル（中身を動かして確かめられる）が多ければ、決まった軽い確認（構文の確認など）を足す価値がある。
     * 1 件の作業に種類が混ざるときは コード＞データ＞文書＞その他 の順で 1 つに決める。拡張子の無いもの・フォルダは「その他」。
     */
    fun fileKind(path: String): String {
        val ext = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        return when (ext) {
            "py", "sh", "kt", "kts", "java", "js", "ts", "mjs", "rb", "go", "rs", "c", "cpp", "h", "php", "lua", "pl" -> "コード"
            "json", "yaml", "yml", "csv", "toml", "xml", "ini", "cfg", "tsv", "jsonl" -> "データ"
            "md", "txt", "log", "html", "rst" -> "文書"
            else -> "その他"
        }
    }

    private val kindOrder = listOf("コード", "データ", "文書", "その他")

    /** paths：作業ごとの確かめたファイルの一覧。返すのは種類ごとの作業の数（4 種類すべて、0 も出す）。 */
    fun byKind(paths: List<List<String>>): Map<String, Int> {
        val n = kindOrder.associateWith { 0 }.toMutableMap()
        for (ps in paths) {
            val kinds = ps.map { fileKind(it) }.toSet()
            val k = kindOrder.firstOrNull { it in kinds } ?: "その他"
            n[k] = n.getValue(k) + 1
        }
        return n
    }

    /**
     * 12/28 フェーズ 13「確認の質」子 2 の前の測り：ファイルの有無だけで合格した作業のファイルが、中身の無いもの（ハリボテ）かを
     * AI を使わず決まった見方で見る（記録だけ・判定は変えない）。返すのは理由（"空"・"形が壊れている"・"中身なし"）か null。
     * 空＝空白だけ。形が壊れている＝.json が JSON として読めない。中身なし＝コードで、注釈・空行を除いた行が 2 行以下か、
     * NotImplementedError・「TODO: 実装」のような作りかけの印がある。文書・その他は空だけを見る。
     */
    fun shallow(path: String, content: String?): String? {
        if (content == null) return null
        if (content.isBlank()) return "空"
        val ext = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        if (ext == "json") {
            val ok = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(content) }.isSuccess
            return if (ok) null else "形が壊れている"
        }
        if (fileKind(path) != "コード") return null
        val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("//") }
        if (lines.size <= 2) return "中身なし"
        if (lines.any { it.contains("NotImplementedError") || Regex("""(?i)\bTODO\b.*(implement|実装)""").containsMatchIn(it) }) return "中身なし"
        return null
    }

    /**
     * 合格した作業の確認（type と path の組）がファイルの有無だけ（command が無い）なら、fileOnlyPass と、
     * 確かめたファイルのどれかが [shallow] に当たれば理由ごとに 1 回数える。返すのは当たった理由（無ければ null）。
     */
    fun shallowReason(checks: List<Pair<String, String>>, read: (String) -> String?): String? {
        if (checks.isEmpty() || checks.any { it.first == "command" }) return null
        val reasons = checks.filter { it.second.isNotBlank() }.mapNotNull { shallow(it.second, read(it.second)) }
        return listOf("空", "形が壊れている", "中身なし").firstOrNull { it in reasons } ?: ""
    }

    fun recordShallow(checks: List<Pair<String, String>>, read: (String) -> String?) {
        val why = shallowReason(checks, read) ?: return
        FeatureUsage.hit(FeatureUsage.FILE_ONLY_PASS)
        when (why) {
            "空" -> FeatureUsage.hit(FeatureUsage.FILE_ONLY_EMPTY)
            "形が壊れている" -> FeatureUsage.hit(FeatureUsage.FILE_ONLY_BAD_JSON)
            "中身なし" -> FeatureUsage.hit(FeatureUsage.FILE_ONLY_STUB)
        }
    }
}
