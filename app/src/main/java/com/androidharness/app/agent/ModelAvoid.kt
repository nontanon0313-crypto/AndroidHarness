package com.androidharness.app.agent

import android.content.Context

/**
 * 作業ごとに「このモデルでは繰り返しに陥った」を覚え、次の回は別のモデルで始める（12/22 利用者の指摘：作業の繰り返し）。
 * 24 時間で忘れる（モデル側の一時的な不調もあるため）。
 */
object ModelAvoid {
    const val TTL_MS = 24 * 60 * 60_000L
    private fun prefs(c: Context) = c.getSharedPreferences("model_avoid", Context.MODE_PRIVATE)

    fun key(providerId: String, model: String) = "$providerId|$model"

    fun add(c: Context, taskId: String, providerId: String, model: String, now: Long = System.currentTimeMillis()) {
        val kept = parse(prefs(c).getString(taskId, null), now) + (key(providerId, model) to now)
        prefs(c).edit().putString(taskId, kept.entries.joinToString(";") { "${it.key}@${it.value}" }).apply()
    }

    fun avoided(c: Context, taskId: String, now: Long = System.currentTimeMillis()): Set<String> =
        parse(prefs(c).getString(taskId, null), now).keys

    /**
     * 避けるモデルがある作業の始めのモデルが、どの道で決まったか（FeatureUsage の名前）。
     * 同じ提供元・同じモデル＝避けたはずのものに戻った、別の提供元の同じ名前のモデル、自動の振り分け、別のモデル、を分ける。
     */
    fun startKind(avoided: Set<String>, providerId: String, model: String, isPrimary: Boolean, harnessAuto: Boolean): String {
        val names = avoided.map { it.substringAfter('|') }.toSet()
        return when {
            key(providerId, model) in avoided -> if (isPrimary) com.androidharness.app.automation.FeatureUsage.MODEL_AVOID_PRIMARY_SAME
                else com.androidharness.app.automation.FeatureUsage.MODEL_AVOID_PICKED_SAME
            model in names -> com.androidharness.app.automation.FeatureUsage.MODEL_AVOID_OTHER_PROVIDER_SAME_NAME
            harnessAuto -> com.androidharness.app.automation.FeatureUsage.MODEL_AVOID_HARNESS_AUTO
            else -> com.androidharness.app.automation.FeatureUsage.MODEL_AVOID_OTHER
        }
    }

    /** "提供元|モデル@時刻;…" を読み、期限切れを落とす。 */
    internal fun parse(raw: String?, now: Long): Map<String, Long> = raw.orEmpty().split(';').mapNotNull { part ->
        val at = part.substringAfterLast('@', "").toLongOrNull() ?: return@mapNotNull null
        val k = part.substringBeforeLast('@')
        if (k.isBlank() || now - at > TTL_MS) null else k to at
    }.toMap()
}

/**
 * 作業の割り振り（課題 MT4）：難しい作業（前の回で失敗・中断した）を、弱いモデルしか空いていないときに始めない。
 * 純粋な関数にして試験できるようにする。
 */
object ModelAssignment {
    /** 先送りの上限。これを超えたら弱いモデルでも始める（作業が止まり続けないように）。 */
    const val MAX_DEFERS = 3
    const val DEFER_MS = 10 * 60_000L

    /** [weak]：自分の作業で 10 回以上使い、最終的な成功が 5 割未満のモデル（12/22 予定：失敗に消えるトークンを減らす）。 */
    data class Candidate(val providerId: String, val model: String, val strength: Double, val available: Boolean, val busy: Boolean, val weak: Boolean = false)

    sealed class Choice {
        data class Pick(val c: Candidate) : Choice()
        /** 難しい作業に向く強いモデルが今は空いていない。少し待つ。 */
        object Defer : Choice()
        /** 使える候補が無い（従来どおり選ばれているモデルで始める）。 */
        object None : Choice()
    }

    /**
     * 始めるモデルを選ぶ。
     * - 使えないもの（休み中・キー無し・この作業で繰り返しに陥ったもの）は除く。
     * - 難しい作業は、設定された候補全体の強さの中央値以上のものだけ。無ければ先送り（[MAX_DEFERS] 回まで）。
     * - 同じ提供元で動いている作業が無いものを先に、強い順に選ぶ。
     */
    fun choose(all: List<Candidate>, hard: Boolean, defers: Int): Choice {
        // 成功率の低いモデルは、他に使えるものが 1 つも無いときだけ使う（作業を止めないため完全には外さない）。
        val usable = all.filter { it.available && !it.weak }.ifEmpty { all.filter { it.available } }
        if (usable.isEmpty()) return Choice.None
        val median = all.map { it.strength }.sorted().let { s -> s[(s.size - 1) / 2] }
        val strong = usable.filter { it.strength >= median }
        val pool = if (hard && defers < MAX_DEFERS) strong else usable
        if (pool.isEmpty()) return Choice.Defer
        return Choice.Pick(pool.sortedWith(compareBy<Candidate> { it.busy }.thenByDescending { it.strength }).first())
    }
}
