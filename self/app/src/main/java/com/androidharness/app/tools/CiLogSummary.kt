package com.androidharness.app.tools

/**
 * GitHub Actions のジョブログから、失敗の原因になった行だけを抜き出す（T2-5 / B-4）。
 *
 * ログは数万行あり、そのまま渡すと AI が原因を読み取れない。コンパイルエラー、失敗したタスクとテスト、
 * Gradle の「What went wrong」、Actions の ##[error] だけを、重複を除いて短く返す。
 */
object CiLogSummary {

    const val MAX_LINES = 40
    const val MAX_LINE_CHARS = 200
    private const val FALLBACK_TAIL = 15

    private val TIMESTAMP = Regex("""^\d{4}-\d\d-\d\dT[\d:.]+Z\s?""")
    private val ANSI = Regex("""\u001B\[[0-9;]*[A-Za-z]""")
    private val TEST_FAILED = Regex("""^\S.* > .* FAILED$""")

    fun clean(line: String): String = ANSI.replace(TIMESTAMP.replace(line, ""), "").trimEnd()

    fun extract(log: String): List<String> {
        val lines = log.lineSequence().map(::clean).toList()
        val picked = LinkedHashSet<String>()
        var i = 0
        while (i < lines.size && picked.size < MAX_LINES) {
            val line = lines[i]
            val t = line.trim()
            when {
                t.startsWith("e: ") || t.startsWith("##[error]") || t.contains(" error: ") || t.startsWith("error:") ->
                    picked += t
                t == "* What went wrong:" -> {
                    picked += t
                    lines.drop(i + 1).map { it.trim() }.takeWhile { !it.startsWith("* ") }
                        .filter { it.isNotEmpty() }.take(4).forEach { picked += it }
                }
                TEST_FAILED.matches(t) -> {
                    picked += t
                    lines.drop(i + 1).map { it.trim() }.filter { it.isNotEmpty() }.take(2).forEach { picked += it }
                }
                t.startsWith("> Task ") && t.endsWith(" FAILED") -> picked += t
            }
            i++
        }
        val result = if (picked.isNotEmpty()) picked.toList()
        else lines.map { it.trim() }.filter { it.isNotEmpty() }.takeLast(FALLBACK_TAIL)
        return result.take(MAX_LINES).map { if (it.length > MAX_LINE_CHARS) it.take(MAX_LINE_CHARS) + "…" else it }
    }
}
