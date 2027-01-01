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

    /** [weak]：自分の作業で 10 回以上使い、最終的な成功が 5 割未満のモデル（12/22 予定：失敗に消えるトークンを減らす）。 */
    data class Candidate(val providerId: String, val model: String, val strength: Double, val available: Boolean, val busy: Boolean, val weak: Boolean = false,
                         /** 直近 24 時間で返答の繰り返し・出力のループの打ち切りが多いモデル（[loopProne]）。後回しにする（外さない）。 */
                         val loopProne: Boolean = false,
                         /** 12/26：直近 24 時間で検証の不合格が多いモデル（[verifyProne]）。打ち切りの次に後回しにする（外さない）。 */
                         val verifyProne: Boolean = false,
                         /** 12/26：このモデルで今動いている作業の数（同じモデルに集めると毎分・毎日の上限に早く当たる）。 */
                         val running: Int = 0,
                         /** 12/27 利用者「モデル振り分けをする際、提供元も考慮に入れて割振ればいい」：同じ提供元（同じキー）で今動いている作業の数。
                          *  モデルが多くても提供元が偏ると（24h で 627/約 1000 回が Nvidia のキー）、そのキーの上限・混雑にまとめて当たる。 */
                         val providerRunning: Int = 0,
                         /** 12/27：上限が提供元（キー）全体で共有される提供元（ProviderLimitScope.SHARED）。中で散らしても上限は同じなので、強いモデルを選ぶ。 */
                         val sharedLimit: Boolean = false,
                         /** 12/31 先に効率 E-2：直近 3 日の成功 1 件あたりのトークンが全体の [HEAVY_FACTOR] 倍以上のモデル（[tokenHeavy]）。検証の不合格の次に後回しにする（外さない）。 */
                         val tokenHeavy: Boolean = false)

    sealed class Choice {
        data class Pick(val c: Candidate) : Choice()
        /** 使える候補が無い（従来どおり選ばれているモデルで始める）。 */
        object None : Choice()
    }

    /**
     * 始めるモデルを選ぶ。
     * - 使えないもの（休み中・キー無し・この作業で繰り返しに陥ったもの）は除く。
     * - 難しい作業は、設定された候補全体の強さの中央値以上のものを、強い順に選ぶ。強いモデルが使えない間は弱いモデルで始める（先送りしない）。
     * - 動いている作業の少ない提供元を先に、その中で動いている作業の少ないモデルを、強い順に選ぶ。
     */
    fun choose(all: List<Candidate>, hard: Boolean): Choice {
        // 成功率の低いモデルは、他に使えるものが 1 つも無いときだけ使う（作業を止めないため完全には外さない）。
        val usable = all.filter { it.available && !it.weak }.ifEmpty { all.filter { it.available } }
        if (usable.isEmpty()) return Choice.None
        val median = all.map { it.strength }.sorted().let { s -> s[(s.size - 1) / 2] }
        val strong = usable.filter { it.strength >= median }
        // 12/29 利用者「強いモデルしかやらない。をやめて、強いモデルが使えない間弱いモデルでも回す」：先送りをやめる
        // （12/28 は先送り 146 件で枠が空き、再開待ちだけの回が 18→55 回）。
        val pool = if (hard) strong.ifEmpty { usable } else usable
        // 12/25 定期点検：打ち切り 94 回のうち 67 回が 1 つのモデル（nemotron-3.5-lightning）。打ち切りの 1 回は中央値 6 分・25 万トークンで、
        // 提供元の毎分の上限に当たる（混雑の中断は 24h で 30 回・34 分）より高くつくため、打ち切りの多いモデルを先に後回しにする。
        // 12/26 利用者「全体で一日の最大効率を目指して。単体の効率は重要ではない」：1 つの強いモデルに作業を集めると、そのモデルだけが
        // 早く上限に当たり、残りの時間は遅いモデルと待ちになる（12/25 は動いていた時間が前日の 65%・1 分あたりのトークンが 74%）。
        // 動いている作業の少ないモデルから順に配り、全部のモデルの枠を 1 日の中で使い切る。強さは同じ数のときの順番にだけ使う。
        // 12/26 05:35 予測したリスクへの対策（P3）：risk.VERIFICATION_FAILED.features で、主に使ったモデルによって検証の不合格が全体の 2〜6 倍
        // （granite-4.0-h-micro 75%・24 件、全体 12.2%）。不合格の作業は直しと再確認で時間とトークンを使い、1 日の合格数を減らすので、打ち切りの次に後回しにする。
        // 12/27 利用者「提供元も考慮に入れて割振ればいい」：動いている作業の少ない提供元を先に、その中で動いている作業の少ないモデルを選ぶ。
        // 12/27 利用者「同じ提供元で同じリソースを使うなら一番適したモデルを選択する方がよい」：上限を共有する提供元の中では、動いている数を見ずに強いモデルを選ぶ。
        // 12/29 利用者「強さの評価も難易度と合格率両方見るべき」：難しい作業は、その難しさでの合格率（[strength]）を提供元の散らしより先に見る
        // （12/28 までは強さが最後の決め手で、やり直しの 207 回が合格 40% のモデルに流れ、合格 73〜80% のモデルは 20〜80 回だった）。
        // 0.05 刻みで丸め、ほぼ同じ強さの中では従来どおり空いている提供元へ散らす。
        // 12/31 先に効率 E-2（利用者「問題なのはモデルが効率よく動いているかどうか」）：成功 1 件 313k（12/30）の増えは、トークンの多いモデルへ
        // 合格が寄った分を含む（nemotron-3-nano-omni-reasoning 1545k/件 など）。成功 1 件のトークンが全体の 2 倍以上のモデルは、検証の不合格の次に後回しにする。
        if (hard) return Choice.Pick(pool.sortedWith(compareBy<Candidate> { it.loopProne }.thenBy { it.verifyProne }.thenBy { it.tokenHeavy }
            .thenByDescending { Math.round(it.strength * 20) }.thenBy { it.providerRunning }.thenBy { if (it.sharedLimit) 0 else it.running }
            .thenBy { it.busy }.thenByDescending { it.strength }).first())
        return Choice.Pick(pool.sortedWith(compareBy<Candidate> { it.loopProne }.thenBy { it.verifyProne }.thenBy { it.tokenHeavy }.thenBy { it.providerRunning }.thenBy { if (it.sharedLimit) 0 else it.running }.thenBy { it.busy }.thenByDescending { it.strength }).first())
    }

    /** 検証の不合格の多さを見ない並びで選ばれたはずの候補が、検証の不合格が多いモデルだったか（記録用）。 */
    fun wouldPickVerifyProne(all: List<Candidate>, hard: Boolean): Boolean {
        val usable = all.filter { it.available && !it.weak }.ifEmpty { all.filter { it.available } }
        if (usable.isEmpty()) return false
        val median = all.map { it.strength }.sorted().let { s -> s[(s.size - 1) / 2] }
        val pool = if (hard) usable.filter { it.strength >= median }.ifEmpty { usable } else usable
        return pool.sortedWith(compareBy<Candidate> { it.loopProne }.thenBy { it.providerRunning }.thenBy { it.running }.thenBy { it.busy }.thenByDescending { it.strength }).firstOrNull()?.verifyProne == true
    }

    /** 旧来の並び（打ち切りの多さを見ない）で選ばれたはずの候補が、打ち切りの多いモデルだったか（記録用）。 */
    fun wouldPickLoopProne(all: List<Candidate>, hard: Boolean): Boolean {
        val usable = all.filter { it.available && !it.weak }.ifEmpty { all.filter { it.available } }
        if (usable.isEmpty()) return false
        val median = all.map { it.strength }.sorted().let { s -> s[(s.size - 1) / 2] }
        val pool = if (hard) usable.filter { it.strength >= median }.ifEmpty { usable } else usable
        return pool.sortedWith(compareBy<Candidate> { it.busy }.thenByDescending { it.strength }).firstOrNull()?.loopProne == true
    }

    /** 打ち切りの多いモデルとみなす下限：実行の回数・打ち切りの割合・全体の割合に対する倍率。 */
    const val LOOP_MIN_RUNS = 20
    const val LOOP_MIN_RATE = 0.10
    const val LOOP_RATE_FACTOR = 1.5

    /**
     * 直近の実行（モデル・打ち切りだったか）から、打ち切りの多いモデルを選ぶ純粋な関数。
     * 実行が [LOOP_MIN_RUNS] 回以上あり、打ち切りの割合が [LOOP_MIN_RATE] 以上かつ全体の割合の [LOOP_RATE_FACTOR] 倍以上のもの。
     */
    /** 検証の不合格が多いモデルとみなす下限：作業の数・不合格の割合・全体の割合に対する倍率。 */
    const val VERIFY_MIN_RUNS = 10
    const val VERIFY_MIN_RATE = 0.25
    const val VERIFY_RATE_FACTOR = 2.0

    /**
     * 直近の作業（主に使ったモデル・検証の不合格があったか）から、検証の不合格が多いモデルを選ぶ純粋な関数。
     * 作業が [VERIFY_MIN_RUNS] 件以上あり、不合格の割合が [VERIFY_MIN_RATE] 以上かつ全体の割合の [VERIFY_RATE_FACTOR] 倍以上のもの。
     */
    fun verifyProne(runs: List<Pair<String, Boolean>>): Set<String> {
        if (runs.isEmpty()) return emptySet()
        val overall = runs.count { it.second }.toDouble() / runs.size
        return runs.groupBy { it.first }.filter { (_, v) ->
            val rate = v.count { it.second }.toDouble() / v.size
            v.size >= VERIFY_MIN_RUNS && rate >= VERIFY_MIN_RATE && rate >= overall * VERIFY_RATE_FACTOR
        }.keys
    }

    fun loopProne(runs: List<Pair<String, Boolean>>): Set<String> {
        if (runs.isEmpty()) return emptySet()
        val overall = runs.count { it.second }.toDouble() / runs.size
        return runs.groupBy { it.first }.filter { (_, v) ->
            val rate = v.count { it.second }.toDouble() / v.size
            v.size >= LOOP_MIN_RUNS && rate >= LOOP_MIN_RATE && rate >= overall * LOOP_RATE_FACTOR
        }.keys
    }

    /** 成功 1 件のトークンの多いモデルを見ない並びで選ばれたはずの候補が、トークンの多いモデルだったか（記録用・E-2）。 */
    fun wouldPickTokenHeavy(all: List<Candidate>, hard: Boolean): Boolean {
        val picked = (choose(all.map { it.copy(tokenHeavy = false) }, hard) as? Choice.Pick)?.c ?: return false
        return all.firstOrNull { it.providerId == picked.providerId && it.model == picked.model }?.tokenHeavy == true
    }

    /** 成功 1 件のトークンの多いモデルとみなす下限：作業の数・全体の成功 1 件のトークンに対する倍率（E-2）。 */
    const val HEAVY_MIN_RUNS = 5
    /** 01/01：2.0 では成功 1 件 313k→436k と効かなかったので 1.3 に下げた（並び替えだけで外さない）。 */
    const val HEAVY_FACTOR = 1.3

    /**
     * 直近の作業（主に使ったモデル・使ったトークン・合格したか）から、成功 1 件のトークンの多いモデルを選ぶ純粋な関数（E-2）。
     * 失敗した作業のトークンも成功 1 件の費用に入れる。作業が [HEAVY_MIN_RUNS] 件以上あり、
     * 合格が 0 件か、成功 1 件のトークンが全体の [HEAVY_FACTOR] 倍以上のもの。
     */
    fun tokenHeavy(runs: List<Triple<String, Long, Boolean>>): Set<String> {
        val ok = runs.count { it.third }
        if (ok == 0) return emptySet()
        val overall = runs.sumOf { it.second }.toDouble() / ok
        return runs.groupBy { it.first }.filter { (_, v) ->
            val k = v.count { it.third }
            v.size >= HEAVY_MIN_RUNS && (k == 0 || v.sumOf { it.second }.toDouble() / k >= overall * HEAVY_FACTOR)
        }.keys
    }
}
