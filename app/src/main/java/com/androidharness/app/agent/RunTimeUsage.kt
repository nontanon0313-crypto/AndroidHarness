package com.androidharness.app.agent

/**
 * 12/27 1 分あたりのトークン（12/25 3.1 万→12/26 2.3 万→12/27 0.9 万）と 1 回の時間（完了 1 回 7.5→8.6→13.4 分）の悪化の原因を分ける記録。
 * 作業の回が終わるたびに、経過を道具・提供元の再試行の待ち・それ以外（モデルの返事待ち）に分けて featureUsage の runTime* に数える。動作は変えない。
 */
object RunTimeUsage {
    /** 完了した回の経過（平均・最長）。中断した回は PAUSED_RUN。 */
    const val RUN = "runTimeCompleted"
    const val PAUSED_RUN = "runTimePaused"
    /** 完了した回のうち道具を動かしていた時間。 */
    const val TOOL = "runTimeTool"
    /** 完了した回のうち提供元の再試行で待った時間。 */
    const val RETRY_WAIT = "runTimeRetryWait"
    /** 完了した回のうち道具・再試行の待ち以外（モデルの返事待ち・つなぎ）。 */
    const val MODEL = "runTimeModel"
    /** 完了した回で、道具が経過の半分以上だった回・返事待ちが半分を超えた回・再試行の待ちが 1 割以上だった回。 */
    const val TOOL_MOSTLY = "runTimeToolMostly"
    const val MODEL_MOSTLY = "runTimeModelMostly"
    const val RETRY_HEAVY = "runTimeRetryHeavy"
    /** 完了した回で、返事待ち 1 分あたりのトークンが 5,000 未満だった回（遅い返事）。 */
    const val SLOW_MODEL = "runTimeSlowModel"

    /** 数える種類と時間（純粋な関数。試験用）。経過が 0 以下なら何も数えない。 */
    fun entries(completed: Boolean, runMs: Long, toolMs: Long, toolCalls: Int, retryMs: Long, retryCount: Int, runTokens: Long): List<Pair<String, Long?>> {
        if (runMs <= 0) return emptyList()
        if (!completed) return listOf(PAUSED_RUN to runMs)
        val tool = toolMs.coerceIn(0, runMs)
        val retry = retryMs.coerceIn(0, runMs - tool)
        val model = runMs - tool - retry
        val out = mutableListOf<Pair<String, Long?>>(RUN to runMs, TOOL to tool, RETRY_WAIT to retry, MODEL to model)
        out += (if (tool * 2 >= runMs) TOOL_MOSTLY else MODEL_MOSTLY) to null
        if (retry * 10 >= runMs && retryCount > 0) out += RETRY_HEAVY to null
        if (model >= 60_000 && runTokens * 60_000 / model < 5_000) out += SLOW_MODEL to null
        return out
    }

    fun record(completed: Boolean, runMs: Long, toolMs: Long, toolCalls: Int, retryMs: Long, retryCount: Int, runTokens: Long) {
        runCatching {
            entries(completed, runMs, toolMs, toolCalls, retryMs, retryCount, runTokens).forEach { (k, ms) ->
                if (ms == null) com.androidharness.app.automation.FeatureUsage.hit(k)
                else com.androidharness.app.automation.FeatureUsage.time(k, ms)
            }
        }
    }
}
