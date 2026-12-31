package com.androidharness.app.agent

/**
 * 12/26 フェーズ 8 段階 2 の子 1（DETERMINISTIC_PLAN.md の決定 4）：作業の中でモデルが shell で計算した回数を数え、
 * 計算の道具（calc）を入れる前後の比較の「前」にする。動作は変えない（記録だけ）。
 * 計算とみなすのは、python の -c で数どうしの演算・集計をする・bc・expr・awk の BEGIN での演算・シェルの $(( )) だけ。
 */
object CalcUsage {
    private val pyInline = Regex("""\bpython3?\s+-c\s""")
    private val numOp = Regex("""\d\s*(\*\*|[-+*/%])\s*\(?\s*\d""")
    private val aggregate = Regex("""\b(sum|round|mean|median|divmod)\s*\(|\b(statistics|math)\.""")
    private val bc = Regex("""(^|[|;&]\s*)bc(\s|$)""")
    private val expr = Regex("""(^|[|;&(]\s*|\s)expr\s+-?\d""")
    private val awkBegin = Regex("""\bawk\s+(-\S+\s+)*['"]BEGIN\s*\{[^}]*\d\s*[-+*/%]""")
    private val shellArith = Regex("""\$\(\([^)]*\d[^)]*\)\)""")

    /** 計算の種類（python・bc・expr・awk・shell）。計算でなければ null。 */
    fun kind(command: String): String? {
        val c = command.trim()
        if (c.isEmpty()) return null
        if (pyInline.containsMatchIn(c)) {
            val code = c.substring(pyInline.find(c)!!.range.last)
            return if (numOp.containsMatchIn(code) || aggregate.containsMatchIn(code)) "python" else null
        }
        return when {
            bc.containsMatchIn(c) -> "bc"
            expr.containsMatchIn(c) -> "expr"
            awkBegin.containsMatchIn(c) -> "awk"
            shellArith.containsMatchIn(c) -> "shell"
            else -> null
        }
    }

    /** shell の命令 1 回ごとに呼ぶ。全体の回数と、計算だった回数（種類別も）を featureUsage に残す。 */
    fun record(command: String) {
        runCatching {
            com.androidharness.app.automation.FeatureUsage.hit(SHELL_COMMAND)
            kind(command)?.let { k ->
                com.androidharness.app.automation.FeatureUsage.hit(SHELL_CALC)
                com.androidharness.app.automation.FeatureUsage.hit("${SHELL_CALC}_$k")
            }
        }
    }

    /**
     * 12/31 18:40 予定表「calc の案内」：calc を渡して 8 時間、calcTool 0 回（選ばれない）。shell で計算した回の結果に、
     * 同じ作業で 1 回だけ calc の案内を 1 行足す（結果の中身・合否は変えない）。足した回は featureUsage の calcHinted。
     */
    const val HINT = "\n（計算は calc の道具で丸めを明示して行えます：expression・inputs・scale・mode）"
    private val hinted = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun hintFor(taskId: String?, command: String?): String? {
        if (taskId == null || command == null || command.length > 300 || kind(command) == null) return null
        if (!hinted.add(taskId)) return null
        if (hinted.size > 2000) hinted.clear()
        runCatching { com.androidharness.app.automation.FeatureUsage.hit("calcHinted") }
        return HINT
    }

    const val SHELL_COMMAND = "shellCommand"
    const val SHELL_CALC = "shellCalc"
}
