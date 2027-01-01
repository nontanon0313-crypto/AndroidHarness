package com.androidharness.app.agent

/**
 * ツール／コマンド実行状態とモデル出力の同期を取る台帳。
 * 文字列検知ではなく「宣言したのに実行していない」ラウンド数で強制介入する。
 *
 * - ツール呼び出しが 0 のままテキスト／thinking だけが出たラウンドを記録
 * - 閾値で軌道修正メッセージを要求し、それでもダメならセッション停止を要求
 */
class ActionLedger(
    private val maxPlanOnlyRounds: Int = 2,
    private val maxPlanOnlyBeforeKill: Int = 3,
) {
    /** ツールなしで出力だけした連続ラウンド数 */
    var planOnlyRounds: Int = 0
        private set

    /** 直近ラウンドでツールが1つでも成功したか */
    var lastRoundHadSuccessfulTool: Boolean = false
        private set

    /** 直近ラウンドのツール名（空なら未実行） */
    var lastToolNames: Set<String> = emptySet()
        private set

    /** ストリーム中にガードが abort したか（経路横断） */
    @Volatile
    var streamAbortRequested: Boolean = false
        private set

    @Volatile
    var streamAbortReason: String? = null
        private set

    fun onStreamAbort(reason: String) {
        streamAbortRequested = true
        streamAbortReason = reason
    }

    fun clearStreamAbort() {
        streamAbortRequested = false
        streamAbortReason = null
    }

    /**
     * 1 ラウンド終了時に呼ぶ。
     * @param hadTextOrThinking モデルが文章を出した
     * @param toolNames このラウンドのツール名
     * @param anyToolOk 1つでも成功
     */
    fun onRoundEnd(
        hadTextOrThinking: Boolean,
        toolNames: Set<String>,
        anyToolOk: Boolean,
    ): Intervention {
        lastToolNames = toolNames
        lastRoundHadSuccessfulTool = anyToolOk
        return when {
            toolNames.isNotEmpty() -> {
                planOnlyRounds = 0
                Intervention.None
            }
            hadTextOrThinking -> {
                planOnlyRounds++
                when {
                    planOnlyRounds >= maxPlanOnlyBeforeKill ->
                        Intervention.KillSession("plan-only x$planOnlyRounds (no tool calls)")
                    planOnlyRounds >= maxPlanOnlyRounds ->
                        Intervention.ForceAct(
                            "plan-only x$planOnlyRounds: model produced text without tools; force action or stop",
                        )
                    else -> Intervention.None
                }
            }
            else -> Intervention.None
        }
    }

    sealed class Intervention {
        data object None : Intervention()
        data class ForceAct(val reason: String) : Intervention()
        data class KillSession(val reason: String) : Intervention()
    }

    companion object {
        /**
         * 軌道修正用ユーザーメッセージ。
         * モデルに「宣言ではなくツールを呼べ。呼べないならユーザーに聞け」を強制する。
         */
        const val FORCE_ACT_MESSAGE =
            "【強制軌道修正】直前のラウンドではツール／コマンドを実行せず、説明・方針・再検討だけが続きました。" +
                "次の応答では必ず1つ以上のツールを呼び出して具体的な作業を進めること。" +
                "ツールが不要な最終回答なら、それだけを簡潔に書き、同じ検討の繰り返しは禁止。" +
                "進められない場合はユーザーに質問して停止すること。"
    }
}
