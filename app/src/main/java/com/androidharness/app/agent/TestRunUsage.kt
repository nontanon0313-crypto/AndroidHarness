package com.androidharness.app.agent

/**
 * 12/27 フェーズ 12「記録：試験の再実行の回数と 1 回の実行時間」：作業の中でモデルが shell で試験を動かした回数・時間、
 * 同じ作業での再実行（同じ命令の繰り返しを含む）と長すぎる実行を featureUsage に数える。動作は変えない（記録だけ）。
 */
object TestRunUsage {
    private val patterns = listOf(
        Regex("""(^|[;&|(]\s*)pytest(\s|$)"""),
        Regex("""\bpython3?\s+-m\s+pytest\b"""),
        Regex("""\bpython3?\s+-m\s+unittest\b"""),
        Regex("""\bpython3?\s+(-\S+\s+)*\S*(^|/|\b)(test_[\w.-]*|[\w.-]*_test)\.py\b"""),
        Regex("""(\b(bash|sh)\s+|(^|[\s;&|])\./)\S*(test[\w.-]*|[\w.-]*_test)\.sh\b"""),
        Regex("""\bnpm\s+(run\s+)?test\b"""),
        Regex("""\bnode\s+--test\b"""),
        Regex("""(^|[;&|(]\s*)(npx\s+)?jest(\s|$)"""),
        Regex("""\bgradlew?\s+(\S+\s+)*\S*test\w*\b""", RegexOption.IGNORE_CASE),
    )

    /** 試験を動かす命令か。 */
    fun isTest(command: String): Boolean {
        val c = command.trim()
        if (c.isEmpty()) return false
        return patterns.any { it.containsMatchIn(c) }
    }

    /** 同じ作業での命令の回数（このプロセスの中だけ。多くなりすぎたら捨てる）。 */
    private val perTask = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.ConcurrentHashMap<String, Int>>()
    private const val MAX_TASKS = 500
    const val LONG_MS = 120_000L

    /** 数える種類（書き戻しの featureUsage に出る名前）。試験でなければ空。 */
    fun keys(taskId: String, command: String, ms: Long, ok: Boolean): List<String> {
        if (!isTest(command)) return emptyList()
        if (perTask.size > MAX_TASKS) perTask.clear()
        val counts = perTask.getOrPut(taskId) { java.util.concurrent.ConcurrentHashMap() }
        val norm = command.trim().replace(Regex("""\s+"""), " ")
        val total = counts.merge(ALL, 1) { a, b -> a + b } ?: 1
        val same = counts.merge(norm, 1) { a, b -> a + b } ?: 1
        val out = mutableListOf(TEST_RUN)
        if (!ok) out += TEST_RUN_FAIL
        if (total >= 2) out += TEST_RERUN
        if (same >= 2) out += TEST_RERUN_SAME
        if (total == 3) out += TEST_RERUN_TASK3
        if (ms >= LONG_MS) out += TEST_RUN_LONG
        return out
    }

    /** shell の命令が終わるたびに呼ぶ。試験の命令だけを数え、試験 1 回の時間も残す。 */
    fun record(taskId: String, command: String, ms: Long, ok: Boolean) {
        runCatching {
            val ks = keys(taskId, command, ms, ok)
            if (ks.isEmpty()) return
            ks.forEach { com.androidharness.app.automation.FeatureUsage.hit(it) }
            com.androidharness.app.automation.FeatureUsage.time(TEST_RUN_TIME, ms)
        }
    }

    private const val ALL = "\u0000all"
    /** 試験の命令の回数。 */
    const val TEST_RUN = "testRun"
    /** 試験の命令が失敗で返った回数。 */
    const val TEST_RUN_FAIL = "testRunFail"
    /** 同じ作業で 2 回目以降の試験の回数。 */
    const val TEST_RERUN = "testRerun"
    /** 同じ作業で同じ試験の命令をもう一度動かした回数。 */
    const val TEST_RERUN_SAME = "testRerunSame"
    /** 試験を 3 回以上動かした作業の数。 */
    const val TEST_RERUN_TASK3 = "testRerunTask3"
    /** 1 回が 2 分以上かかった試験の回数。 */
    const val TEST_RUN_LONG = "testRunLong"
    /** 試験 1 回の時間（平均・最長）。 */
    const val TEST_RUN_TIME = "testRunTime"
}
