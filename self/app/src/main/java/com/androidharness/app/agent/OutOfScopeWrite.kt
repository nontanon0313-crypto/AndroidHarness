package com.androidharness.app.agent

/**
 * 12/27 フェーズ 12「記録：決められた範囲の外で書き換えたファイル」：作業の中で write_file・edit_file で書いたファイルが、
 * 作業の指示（題名・目的・確認）に名前の出てこないファイルかを featureUsage に数える。動作は変えない（記録だけ）。
 */
object OutOfScopeWrite {
    /** 作業場所の一時ファイルの置き場。範囲の外として数えない。 */
    private const val SCRATCH = ".harness-scratch/"
    private val testName = Regex("""(^|/)(test_[^/]*|[^/]*_test\.[^/]*|[^/]*Test\.[^/]*|[^/]*\.test\.[^/]*)$""")

    /** 同じ作業で範囲の外に書いたか（このプロセスの中だけ。多くなりすぎたら捨てる）。 */
    private val outsideTasks = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())
    private const val MAX_TASKS = 500

    /** 指示にファイルの名前（最後の部分）が出てくれば範囲の中。大文字・小文字は区別しない。 */
    fun inScope(path: String, scopeText: String): Boolean {
        val name = path.trim().trimEnd('/').substringAfterLast('/')
        if (name.isEmpty()) return true
        return scopeText.contains(name, ignoreCase = true)
    }

    /** 数える種類（書き戻しの featureUsage に出る名前）。数えないものは空。 */
    fun keys(taskId: String, tool: String, path: String, scopeText: String): List<String> {
        if (tool != "write_file" && tool != "edit_file") return emptyList()
        val p = path.trim().replace('\\', '/')
        if (p.isEmpty() || SCRATCH in p) return emptyList()
        if (scopeText.isBlank()) return listOf(SCOPE_NO_TEXT)
        val out = mutableListOf(SCOPE_WRITE)
        if (inScope(p, scopeText)) return out
        out += if (tool == "edit_file") SCOPE_EDIT_OUTSIDE else SCOPE_WRITE_OUTSIDE
        if (testName.containsMatchIn(p)) out += SCOPE_OUTSIDE_TEST
        if (outsideTasks.size > MAX_TASKS) outsideTasks.clear()
        if (outsideTasks.add(taskId)) out += SCOPE_OUTSIDE_TASK
        return out
    }

    /** write_file・edit_file が成功するたびに呼ぶ。 */
    fun record(taskId: String, tool: String, path: String, scopeText: String) {
        runCatching { keys(taskId, tool, path, scopeText).forEach { com.androidharness.app.automation.FeatureUsage.hit(it) } }
    }

    /** 範囲を判定できた書き込みの回数（write_file・edit_file）。 */
    const val SCOPE_WRITE = "scopeWrite"
    /** 指示に名前の無いファイルを write_file で書いた回数。 */
    const val SCOPE_WRITE_OUTSIDE = "scopeWriteOutside"
    /** 指示に名前の無い既存のファイルを edit_file で書き換えた回数（大胆な共通コードの書き換えの目印）。 */
    const val SCOPE_EDIT_OUTSIDE = "scopeEditOutside"
    /** 範囲の外の書き込みのうち、試験のファイルだった回数。 */
    const val SCOPE_OUTSIDE_TEST = "scopeOutsideTest"
    /** 範囲の外に 1 回以上書いた作業の数。 */
    const val SCOPE_OUTSIDE_TASK = "scopeOutsideTask"
    /** 指示の文が無く、範囲を判定できなかった書き込みの回数。 */
    const val SCOPE_NO_TEXT = "scopeNoText"
}
