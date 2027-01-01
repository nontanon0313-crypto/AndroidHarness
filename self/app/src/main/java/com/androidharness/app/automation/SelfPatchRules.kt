// 役割：段階 2-1b-1。ハーネスが自分のコードに出す直し（差分）を、AI を使わない決まりで断るか判定する。判定側（本体）にだけ置き、作業からは変えられない。
package com.androidharness.app.automation

/**
 * 12/30 利用者「ハーネスは修正して良い」・設計 docs/autonomy/SELF_MODIFY_DESIGN.md の「門番」と「決まり」。
 * 断る決まり：
 *  - 安全の仕組み（SilentInstaller.SAFETY_PATHS）に触れる
 *  - 測る仕組み（問題集・評価・違和感の規則・書き戻し・段階の正本）に触れる（自分の成績を自分で書き換えない）
 *  - 大きすぎる（変更 300 行・10 ファイルまで）
 *  - 提案の本文に「変わること」と「確かめ方」が無い
 *  - 差分が空・読めない
 * 門番の決まりを緩める変更は利用者の承認だけで入れる（この表を変える版は利用者が確かめる）。
 */
object SelfPatchRules {
    const val MAX_LINES = 300
    const val MAX_FILES = 10

    /** 測る仕組み。ここが変わると成績や違和感の見え方を自分で変えられるので断る。 */
    val MEASURE_PATHS = listOf(
        "app/src/main/java/com/androidharness/app/automation/Bench.kt",           // 問題集（定期評価）
        "app/src/main/java/com/androidharness/app/automation/Evaluation.kt",      // 評価
        "app/src/main/java/com/androidharness/app/automation/EvaluationCollector.kt",
        "app/src/main/java/com/androidharness/app/automation/ResultsReporter.kt", // 書き戻し
        "app/src/main/java/com/androidharness/app/automation/SelfPatchRules.kt",  // この門番自身
        "app/src/main/assets/product/stages.json",                                // 段階の正本
        "scripts/anomalies.py", "scripts/anomaly_rules.json",                     // 違和感の規則
    )

    data class FileChange(val path: String, val added: Int, val removed: Int)

    data class Verdict(val ok: Boolean, val reasons: List<String>, val files: List<FileChange>) {
        val lines: Int get() = files.sumOf { it.added + it.removed }
    }

    /** git の unified diff（git diff の出力）から、ファイルごとの足した行・消した行を数える。 */
    fun parse(diff: String): List<FileChange> {
        val out = linkedMapOf<String, IntArray>()
        var cur: String? = null
        for (line in diff.lineSequence()) {
            when {
                line.startsWith("diff --git ") -> {
                    cur = line.substringAfter(" b/", "").ifBlank { null }
                    cur?.let { out.getOrPut(it) { IntArray(2) } }
                }
                line.startsWith("+++ ") -> {
                    val p = line.removePrefix("+++ ").trim()
                    if (p != "/dev/null") { cur = p.removePrefix("b/"); out.getOrPut(cur!!) { IntArray(2) } }
                }
                line.startsWith("--- ") -> {
                    val p = line.removePrefix("--- ").trim()
                    if (cur == null && p != "/dev/null") { cur = p.removePrefix("a/"); out.getOrPut(cur!!) { IntArray(2) } }
                }
                line.startsWith("+") -> cur?.let { out.getValue(it)[0]++ }
                line.startsWith("-") -> cur?.let { out.getValue(it)[1]++ }
            }
        }
        return out.map { (p, c) -> FileChange(p, c[0], c[1]) }
    }

    /** 同じ場所か、ファイル名が同じなら測る仕組みに触れるとみなす（別の場所へ写して書き換えるのも断る）。 */
    fun touchesMeasure(files: List<String>): List<String> =
        files.filter { f -> MEASURE_PATHS.any { m -> f == m || f.substringAfterLast('/') == m.substringAfterLast('/') } }

    /** 直しを出してよいか。理由が 1 つでもあれば断る。 */
    fun judge(diff: String, body: String): Verdict {
        val files = parse(diff)
        val reasons = mutableListOf<String>()
        if (files.isEmpty()) reasons += "差分が空か読めない"
        val paths = files.map { it.path }
        val safety = paths.filter { SilentInstaller.touchesSafety(listOf(it)) }
        if (safety.isNotEmpty()) reasons += "安全の仕組みに触れる：" + safety.take(3).joinToString("、")
        val measure = touchesMeasure(paths)
        if (measure.isNotEmpty()) reasons += "測る仕組みに触れる：" + measure.take(3).joinToString("、")
        val lines = files.sumOf { it.added + it.removed }
        if (lines > MAX_LINES) reasons += "大きすぎる：$lines 行（$MAX_LINES 行まで）"
        if (files.size > MAX_FILES) reasons += "大きすぎる：${files.size} ファイル（$MAX_FILES ファイルまで）"
        if (!body.contains("変わること")) reasons += "提案の本文に「変わること」が無い"
        if (!body.contains("確かめ方")) reasons += "提案の本文に「確かめ方」が無い"
        return Verdict(reasons.isEmpty(), reasons, files)
    }
}
