package com.androidharness.app.agent

/**
 * 12/27 登録簿「Time limit」（調査中）の原因を分ける記録：時間の上限で止まった回で、この回の経過のうち
 * 道具（shell など）を動かしていた時間と、それ以外（モデルの返事待ち・つなぎ）の時間を featureUsage に数える。動作は変えない。
 */
object TimeLimitUsage {
    /** 時間の上限で止まった回の数と、この回の経過（平均・最長）。 */
    const val RUN = "timeLimitRun"
    /** そのうち道具を動かしていた時間の合計（平均・最長）。 */
    const val TOOL = "timeLimitTool"
    /** そのうち道具以外の時間（モデルの返事待ちなど。平均・最長）。 */
    const val NON_TOOL = "timeLimitNonTool"
    /** そのうち一番長かった道具 1 回の時間（平均・最長）。 */
    const val LONGEST_TOOL = "timeLimitLongestTool"
    /** 道具の時間が経過の半分以上だった回の数。 */
    const val TOOL_MOSTLY = "timeLimitToolMostly"
    /** 道具以外の時間が経過の半分を超えた回の数。 */
    const val MODEL_MOSTLY = "timeLimitModelMostly"
    /** 道具の呼び出しが 0 回だった回の数（返事待ちだけで時間を使い切った）。 */
    const val NO_TOOL = "timeLimitNoTool"

    /** 数える種類と時間（純粋な関数。試験用）。この回の経過が 0 以下なら何も数えない（保存した経過だけで上限に達した再確認）。 */
    fun entries(runMs: Long, toolMs: Long, toolCalls: Int, longestToolMs: Long): List<Pair<String, Long?>> {
        if (runMs <= 0) return emptyList()
        val tool = toolMs.coerceIn(0, runMs)
        val out = mutableListOf<Pair<String, Long?>>(
            RUN to runMs, TOOL to tool, NON_TOOL to runMs - tool, LONGEST_TOOL to longestToolMs.coerceIn(0, runMs),
        )
        out += (if (tool * 2 >= runMs) TOOL_MOSTLY else MODEL_MOSTLY) to null
        if (toolCalls == 0) out += NO_TOOL to null
        return out
    }

    fun record(runMs: Long, toolMs: Long, toolCalls: Int, longestToolMs: Long) {
        runCatching {
            entries(runMs, toolMs, toolCalls, longestToolMs).forEach { (k, ms) ->
                if (ms == null) com.androidharness.app.automation.FeatureUsage.hit(k)
                else com.androidharness.app.automation.FeatureUsage.time(k, ms)
            }
        }
    }
}
