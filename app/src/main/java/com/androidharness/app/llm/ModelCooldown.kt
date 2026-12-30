package com.androidharness.app.llm

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * 使用量の上限などに当たったモデルを、しばらく休ませる（12/16 利用者の決定：1 つが上限なら次へ、無料分を使い回して止まらない）。
 * 休ませている間は切り替えの候補から外し、時間が過ぎたら戻す。全部が上限に当たった回数は記録し、
 * 結果の書き戻しで Claude が見て、足りなければ新しい提供元を探す。
 */
object ModelCooldown {
    const val DEFAULT_MS = 10 * 60_000L
    /** 提供終了・道具の非対応など、時間では直らない失敗。次のモデル探しまで休ませる。 */
    const val BROKEN_MS = 6 * 60 * 60_000L

    private val until = ConcurrentHashMap<String, Long>()
    @Volatile var appContext: Context? = null
    /** 順に回す動きを使うか。アプリの起動時に true にする（単体テストでは元の動きのまま）。 */
    @Volatile var enabled: Boolean = false

    private fun key(providerId: String, model: String) = "$providerId|$model"

    /** 前回休ませた長さ（同じモデルが戻ってすぐまた上限なら、窓が長いとみなして倍にする）。 */
    private val lastLen = ConcurrentHashMap<String, Long>()

    /** 休ませた理由（モデルごとの最後の理由。書き戻しの cooling に出す）。12/31 利用者「発見出来なかったことも含めて問題」。 */
    private val why = ConcurrentHashMap<String, String>()
    fun reasonOf(k: String): String = why[k].orEmpty()

    /** 休ませたままの理由を書き足す（試し直しても使えなかった等。理由の記録の無い古い休みを書き戻しで見分けるため）。12/31。 */
    fun noteReason(providerId: String, model: String, reason: String) {
        loadOnce(); if (reason.isBlank()) return
        why[key(providerId, model)] = shortReason(reason); persistWhy()
    }

    /** 理由を 90 字に縮める。誤りの JSON は空白を詰め、"message" の中身を先に置く（12/31：Gemini の 400 が「"message": "Requests end」で切れて原因が読めなかった）。 */
    internal fun shortReason(reason: String): String {
        val flat = reason.replace(Regex("\\s+"), " ").trim()
        val msg = Regex("\"message\"\\s*:\\s*\"([^\"]+)").find(flat)?.groupValues?.get(1)
        val head = Regex("^(.*?)(HTTP \\d{3})").find(flat)?.let { it.groupValues[1] + it.groupValues[2] }
        return (if (msg != null) listOfNotNull(head, msg).joinToString("：") else flat).take(90)
    }

    fun cool(providerId: String, model: String, ms: Long, reason: String = "") {
        val k = key(providerId, model); val now0 = System.currentTimeMillis()
        if (reason.isNotBlank()) { why[k] = shortReason(reason); persistWhy() }
        // 12/23：上限の窓が誤りの中身から分からない提供元（5 時間・1 週間など）でも余らせず・無駄に呼び過ぎないよう、
        // 休みが明けて 15 分以内にまた上限なら、前回の 2 倍休ませる（24 時間まで）。
        val prevEnd = until[k] ?: 0L
        // 12/30 02:32：休み中に、休む前に始まっていた別の作業の呼び出しがまた途切れると、休みを 5 分に戻し、
        // 倍にする長さ（lastLen）も 5 分に戻していた（laguna は同時に多くの作業を受け、途切れ 24h 95 回のまま）。
        // 休み中の失敗は休みを縮めず、倍にする長さも保つ。
        if (prevEnd > now0) {
            com.androidharness.app.automation.FeatureUsage.hit("coolWhileCooling")
            if (ms < PERMANENT_MS) noteShared(providerId, model, now0)
            val t = maxOf(prevEnd, now0 + ms)
            if (t == prevEnd) { record("cool", "$providerId|$model"); return }
            lastLen[k] = maxOf(lastLen[k] ?: ms, t - now0)
            until[k] = t
            record("cool", "$providerId|$model")
            persistUntil(k, t)
            return
        }
        val len = if (prevEnd > 0 && now0 - prevEnd in 0..15 * 60_000L) maxOf(ms, minOf((lastLen[k] ?: ms) * 2, 24 * 60 * 60_000L)) else ms
        lastLen[k] = len
        if (ms < PERMANENT_MS) noteShared(providerId, model, now0)
        val t = now0 + len
        until[k] = t
        record("cool", "$providerId|$model")
        persistUntil(k, t)
    }

    private fun persistWhy() {
        appContext?.getSharedPreferences("model_cooldown", Context.MODE_PRIVATE)?.edit()
            ?.putString("why", why.entries.toList().takeLast(300).joinToString("\n") { "${it.key}\t${it.value}" })?.apply()
    }

    private fun persistUntil(k: String, t: Long) {
        // 12/23：アプリの再起動（更新）で休ませた記録が消え、上限のモデルをまた呼んでいた。端末に残す。
        appContext?.getSharedPreferences("model_cooldown", Context.MODE_PRIVATE)?.let { p ->
            val now = System.currentTimeMillis()
            val kept = p.getString("until", "").orEmpty().lines().filter { l -> l.substringAfterLast('\t').toLongOrNull()?.let { it > now } == true && l.substringBeforeLast('\t') != k }
            p.edit().putString("until", (kept + "$k\t$t").takeLast(500).joinToString("\n")).apply()
        }
    }

    /**
     * 12/27 利用者「同じ提供元で同じリソースを使うなら一番適したモデルを選択する方がコストパフォーマンスが良くなる」：
     * 上限が提供元（キー）でまとめてかかるのか、モデルごとにかかるのかを提供元ごとに数える（振り分けの変え方を決めるための記録だけ）。
     * ・まとめて：同じ提供元の別のモデルを休ませてから 5 分以内に、このモデルも上限になった（limitShared_<提供元>）
     * ・モデルごと：同じ提供元の別のモデルが上限で休んでいる間に、このモデルは返事を返した（limitSeparate_<提供元>。休み 1 回につき 1 回だけ数える）
     */
    private val lastCoolAt = ConcurrentHashMap<String, Pair<String, Long>>()
    private val separateCounted = ConcurrentHashMap.newKeySet<String>()

    private fun noteShared(providerId: String, model: String, now: Long) {
        lastCoolAt[providerId]?.let { (m, at) ->
            if (m != model && now - at in 0..5 * 60_000L) com.androidharness.app.automation.FeatureUsage.hit("limitShared_$providerId")
        }
        lastCoolAt[providerId] = model to now
    }

    private fun noteSeparate(providerId: String, model: String) {
        val (m, at) = lastCoolAt[providerId] ?: return
        if (m == model) return
        val end = until[key(providerId, m)] ?: return
        if (end <= System.currentTimeMillis() || end - at >= PERMANENT_MS) return
        if (separateCounted.add("$providerId|$m|$at")) com.androidharness.app.automation.FeatureUsage.hit("limitSeparate_$providerId")
    }

    /** 直らない失敗（キーが無効・有料でしか使えない・道具の呼び出しの形が合わない）のときの休み（30 日＝実質外す）。 */
    const val PERMANENT_MS = 30L * 24 * 60 * 60_000L

    /**
     * 12/24 実測（24 時間の中断 437 回の内訳）：直らない失敗のモデルを何度も選び、作業が中断していた。
     * 「This token status is unavailable」129 回・40 件、OpenRouter「requires more credits」「maximum cost exceeds」28 回（有料。使ってはいけない）、
     * Gemini「Function call is missing a thought_signature」21 回。これらはそのモデルを 30 日休ませる（作業の開始・切り替え先・作業探しのどれでも選ばない）。
     */
    fun permanent(message: String): Boolean {
        val m = message.lowercase()
        return "token status is unavailable" in m || "requires more credits" in m || "maximum cost exceeds" in m ||
            ("function call is missing" in m && "thought" in m)
    }

    fun isCooling(providerId: String, model: String): Boolean {
        loadOnce()
        return (until[key(providerId, model)] ?: 0L) > System.currentTimeMillis()
    }

    /** 休ませているモデルと、使えるようになる時刻（モデル 1 つずつの利用状況。書き戻し用）。 */
    fun cooling(): Map<String, Long> { loadOnce(); val now = System.currentTimeMillis(); return until.filterValues { it > now } }

    @Volatile private var loaded = false
    private fun loadOnce() {
        if (loaded) return
        val p = appContext?.getSharedPreferences("model_cooldown", Context.MODE_PRIVATE) ?: return
        loaded = true
        p.getString("episodes", "").orEmpty().lines().forEach { l -> val f = l.split('\t'); if (f.size >= 3) {
            f[1].toLongOrNull()?.let { episodeStart[f[0]] = it }; f[2].toLongOrNull()?.takeIf { it > 0 }?.let { episodeLastFail[f[0]] = it } } }
        p.getString("learned", "").orEmpty().lines().forEach { l -> val f = l.split('\t'); if (f.size >= 4) {
            val lo = f[1].toLongOrNull(); val hi = f[2].toLongOrNull(); val n = f[3].toIntOrNull()
            if (lo != null && hi != null && n != null) learned[f[0]] = Learned(lo, hi, n) } }
        p.getString("why", "").orEmpty().lines().forEach { l -> l.split('\t').takeIf { it.size >= 2 }?.let { why[it[0]] = it[1] } }
        p.getString("until", "").orEmpty().lines().forEach { l ->
            val t = l.substringAfterLast('\t').toLongOrNull() ?: return@forEach
            until.merge(l.substringBeforeLast('\t'), t) { a, b -> maxOf(a, b) }
        }
        // 12/31：署名の無い呼び出しで 30 日休ませた Gemini・Gemma を、署名の直し（GeminiProvider.FOREIGN_SIGNATURE）が入った版で 1 回だけ戻す。
        if (!p.getBoolean("foreign_sig_released", false)) {
            val now = System.currentTimeMillis()
            val freed = releasable(until, now)
            freed.forEach { until.remove(it) }
            p.edit().putBoolean("foreign_sig_released", true)
                .putString("until", until.entries.joinToString("\n") { "${it.key}\t${it.value}" }).apply()
            if (freed.isNotEmpty()) com.androidharness.app.automation.FeatureUsage.hit("geminiSigReleased")
        }
    }

    /** 試して使えたモデルの、1 日の上限の戻り（約 25 時間）より長い休みを解く。有料の誤りで休ませたものは解かない。解いたら true。 */
    fun releaseIfWrong(providerId: String, model: String, now: Long = System.currentTimeMillis()): Boolean {
        loadOnce()
        val k = key(providerId, model)
        if (!wrongBench(until[k], why[k].orEmpty(), now)) return false
        until.remove(k); lastLen.remove(k); learned.remove(k)
        why[k] = "試して使えたので休みを解いた"; persistWhy(); saveEpisodes()
        appContext?.getSharedPreferences("model_cooldown", Context.MODE_PRIVATE)?.edit()
            ?.putString("until", until.entries.joinToString("\n") { "${it.key}\t${it.value}" })?.apply()
        return true
    }

    internal fun wrongBench(end: Long?, reason: String, now: Long): Boolean {
        if (end == null || end - now <= 26L * 60 * 60_000L) return false
        val r = reason.lowercase()
        return "credits" !in r && "cost" !in r
    }

    /** 7 日より長く休ませている Gemini・Gemma（モデル名が gemini・gemma で始まる）。 */
    internal fun releasable(until: Map<String, Long>, now: Long): List<String> =
        until.filter { (k, t) -> t - now > 7L * 24 * 60 * 60_000L && k.substringAfter('|').lowercase().let { it.startsWith("gemini") || it.startsWith("gemma") } }.keys.toList()

    /**
     * 12/23 利用者「回復の周期は基本的に同じ時間。ちゃんと計ってモデルごとに記録しておけばいい」：
     * 上限に当たってから（期間の始まり）、また使えた（成功）までを測って、モデルごとに覚える。
     * 戻る時刻は「最後に断られた時刻」と「使えた時刻」の間にあるので、その幅（下限・上限）を記録し、次は真ん中で試す。
     * 回を重ねると幅が狭まり、ほぼ正確な周期になる。誤りの文に待ち時間が書いてあれば、それを優先する。
     */
    data class Learned(val loMs: Long, val hiMs: Long, val n: Int)

    private val episodeStart = ConcurrentHashMap<String, Long>()
    private val episodeLastFail = ConcurrentHashMap<String, Long>()
    private val learned = ConcurrentHashMap<String, Learned>()

    /** 上限に当たった。誤りの中身・相手の指定・覚えた周期から休ませる長さを決めて休ませる。 */
    fun limited(providerId: String, model: String, message: String, retryAfterSeconds: Long?) {
        loadOnce()
        val k = key(providerId, model); val now = System.currentTimeMillis()
        val start = episodeStart.getOrPut(k) { now }
        if (now != start) episodeLastFail[k] = now
        val explicit = retryAfterSeconds != null || Regex("(?:try again|retry|reset)[^0-9]{0,20}in\\s+\\d").containsMatchIn(message.lowercase())
        val ms = (if (!explicit) learnedRest(learned[k], now - start) else null)
            ?: durationFor(message, retryAfterSeconds, model, now)
        cool(providerId, model, ms, "上限：" + message.take(70))
        saveEpisodes()
    }

    /**
     * 覚えた周期から休ませる長さ（周期の真ん中から、上限の期間の始まりからの経過を引く）。
     * 12/31 利用者「サボってるモデルをなるべく作らないこと」：1 回だけ測った周期は、休み明けに試さなかった時間まで周期に含むので
     * （gemini-3.7-flash 1032〜3251 分・inkling-2-small 4947〜6077 分など 1 回の測定で 17〜100 時間）、次の上限でも何日も休ませ、
     * 使えるのに使わないモデルを作っていた。2 回以上測って幅が狭まった周期だけを使い、1 回だけなら誤りの中身から決める（null）。
     */
    fun learnedRest(l: Learned?, elapsedMs: Long): Long? {
        if (l == null || l.n < 2) return null
        val target = l.loMs + (l.hiMs - l.loMs) / 2
        return (target - elapsedMs).coerceAtLeast(60_000L)
    }

    /** 使えた（返事が来た）。上限の期間の途中なら、周期を測って記録する。 */
    fun succeeded(providerId: String, model: String) {
        loadOnce()
        noteSeparate(providerId, model)
        val k = key(providerId, model)
        val start = episodeStart.remove(k) ?: return
        val now = System.currentTimeMillis()
        val lo = (episodeLastFail.remove(k) ?: start) - start
        val hi = now - start
        if (hi <= 0) return
        val prev = learned[k]
        // 前の記録と合わせて幅を狭める（周期は同じという前提。合わなければ新しい測定を採る）
        val next = if (prev == null) Learned(lo, hi, 1) else {
            val nlo = maxOf(prev.loMs, lo); val nhi = minOf(prev.hiMs, hi)
            if (nlo <= nhi) Learned(nlo, nhi, prev.n + 1) else Learned(lo, hi, 1)
        }
        learned[k] = next
        until.remove(k); lastLen.remove(k)
        saveEpisodes()
    }

    /** 覚えた周期（書き戻し用）。 */
    fun learnedCycles(): Map<String, Learned> { loadOnce(); return learned.toMap() }

    private fun saveEpisodes() {
        val p = appContext?.getSharedPreferences("model_cooldown", Context.MODE_PRIVATE) ?: return
        p.edit().putString("episodes", episodeStart.entries.joinToString("\n") { "${it.key}\t${it.value}\t${episodeLastFail[it.key] ?: 0}" })
            .putString("learned", learned.entries.joinToString("\n") { "${it.key}\t${it.value.loMs}\t${it.value.hiMs}\t${it.value.n}" }).apply()
    }

    /**
     * 12/23 利用者「モデルによって上限が戻る時間がばらばら」：誤りの中身から、そのモデルが使えるようになるまでの時間を決める。
     * - 相手が「何秒後」と返したら、その時間（30 秒〜24 時間）。
     * - 1 日の上限（per day・RPD・daily）なら、次の日付の切り替わり（UTC 0 時。Gemini は太平洋時間 0 時＝UTC 8 時）まで。
     * - 1 分の上限（per minute・RPM・TPM）なら 1 分、1 時間の上限なら 1 時間。
     * - 分からなければ 10 分。
     */
    fun durationFor(message: String, retryAfterSeconds: Long?, model: String = "", now: Long = System.currentTimeMillis()): Long {
        retryAfterSeconds?.let { return (it * 1000).coerceIn(30_000L, 24 * 60 * 60_000L) }
        val m = message.lowercase()
        Regex("(?:try again|retry|reset)[^0-9]{0,20}in\\s+(\\d+(?:\\.\\d+)?)\\s*(s|sec|second|m|min|minute|h|hour)").find(m)?.let { r ->
            val n = r.groupValues[1].toDouble(); val unit = r.groupValues[2]
            val ms = when { unit.startsWith("h") -> n * 3_600_000; unit.startsWith("m") -> n * 60_000; else -> n * 1000 }
            return ms.toLong().coerceIn(30_000L, 24 * 60 * 60_000L)
        }
        val daily = listOf("per day", "per-day", "perday", "requests per day", "rpd", "daily", "free-models-per-day", "per 24").any { it in m }
        if (daily) {
            val offsetHours = if (model.lowercase().startsWith("gemini") || "generativelanguage" in m) 8 else 0
            val dayMs = 24 * 60 * 60_000L
            val shifted = now - offsetHours * 3_600_000L
            val next = (shifted / dayMs + 1) * dayMs + offsetHours * 3_600_000L
            return (next - now + 60_000L).coerceIn(60_000L, dayMs + 60_000L)
        }
        // 12/23 利用者「Claude のように 5 時間の上限もある」：「5 時間」「5-hour」「per 5 hours」などの時間の窓を読む。
        Regex("(\\d+)\\s*-?\\s*(hour|hr|h)\\b(?:s)?\\s*(?:window|limit|rolling|quota)?|per\\s+(\\d+)\\s*hours?").find(m)?.let { r ->
            val h = (r.groupValues[1].ifEmpty { r.groupValues[3] }).toLongOrNull()
            if (h != null && h in 1..48) return h * 3_600_000L
        }
        if (listOf("per hour", "per-hour", "hourly", "rph").any { it in m }) return 60 * 60_000L
        if (listOf("per minute", "per-minute", "rpm", "tpm", "requests per min").any { it in m }) return 60_000L
        return DEFAULT_MS
    }

    fun recordAllLimited() = record("all_limited", "")

    /** 直近 [ms] ミリ秒に「全部が上限」だった回数。 */
    fun allLimitedSince(ms: Long): Int {
        val p = appContext?.getSharedPreferences("model_cooldown", Context.MODE_PRIVATE) ?: return 0
        val from = System.currentTimeMillis() - ms
        return p.getString("events", "").orEmpty().lines().count { l ->
            val parts = l.split('\t'); parts.size >= 2 && parts[1] == "all_limited" && (parts[0].toLongOrNull() ?: 0L) > from }
    }

    /** 結果の書き戻し用：直近 24 時間に休ませた回数と、全部が上限だった回数。 */
    fun summary(): String {
        val p = appContext?.getSharedPreferences("model_cooldown", Context.MODE_PRIVATE) ?: return ""
        val day = System.currentTimeMillis() - 24 * 60 * 60_000L
        val events = p.getString("events", "").orEmpty().lines().filter { it.isNotBlank() }
            .mapNotNull { l -> l.split('\t').takeIf { it.size >= 2 }?.let { (it[0].toLongOrNull() ?: 0L) to it.drop(1) } }
            .filter { it.first > day }
        val cools = events.filter { it.second[0] == "cool" }
        val all = events.count { it.second[0] == "all_limited" }
        val byModel = cools.groupingBy { it.second.getOrNull(1).orEmpty() }.eachCount()
        return "24h: 休ませた ${cools.size} 回 ${byModel}、全部が上限 $all 回"
    }

    @Synchronized private fun record(kind: String, detail: String) {
        val p = appContext?.getSharedPreferences("model_cooldown", Context.MODE_PRIVATE) ?: return
        val lines = (p.getString("events", "").orEmpty().lines().filter { it.isNotBlank() } +
            "${System.currentTimeMillis()}\t$kind\t$detail").takeLast(300)
        p.edit().putString("events", lines.joinToString("\n")).apply()
    }
}
