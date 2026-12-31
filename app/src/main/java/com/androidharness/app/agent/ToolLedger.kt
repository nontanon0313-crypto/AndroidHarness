package com.androidharness.app.agent

/**
 * 足した道具の帳簿（01/01 利用者「使われていない道具は何のために作ったの？使う理由を記録してないんじゃないか？
 * 明確に使う理由と状況を覚えているの？1回限りの道具を作ったのなら、ずっと保存しているとゴミが貯まらないか？」）。
 *
 * 作った理由・使う状況・効果の判定・片付ける条件は docs/autonomy/TOOLS.md に書く（正本）。
 * ここでは帳簿に載せた道具について、見せた回数（offer_<名前>）と使った回数（use_<名前>）を数える。
 * scripts/anomalies.py の tool_unused が、見せたのに使われない道具を TOOLS.md の理由と一緒に出す。
 */
object ToolLedger {
    val TRACKED = setOf("calc", RunSteps.NAME, "task", "propose_self_patch", "model_scout", "propose_goal",
        "research_collect", "make_dashboard", "read_tool_output", "plan_subtasks")

    fun offered(names: Collection<String>) {
        names.filter { it in TRACKED }.forEach { com.androidharness.app.automation.FeatureUsage.hit("offer_$it") }
    }

    fun used(name: String) {
        if (name in TRACKED) com.androidharness.app.automation.FeatureUsage.hit("use_$name")
    }
}
