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

    fun cool(providerId: String, model: String, ms: Long) {
        val k = key(providerId, model); val now0 = System.currentTimeMillis()
        // 12/23：上限の窓が誤りの中身から分からない提供元（5 時間・1 週間など）でも余らせず・無駄に呼び過ぎないよう、
        // 休みが明けて 15 分以内にまた上限なら、前回の 2 倍休ませる（24 時間まで）。
        val prevEnd = until[k] ?: 0L
        val len = if (prevEnd > 0 && now0 - prevEnd in 0..15 * 60_000L) maxOf(ms, minOf((lastLen[k] ?: ms) * 2, 24 * 60 * 60_000L)) else ms
        lastLen[k] = len
        val t = now0 + len
        until[k] = t
        record("cool", "$providerId|$model")
        // 12/23：アプリの再起動（更新）で休ませた記録が消え、上限のモデルをまた呼んでいた。端末に残す。
        appContext?.getSharedPreferences("model_cooldown", Context.MODE_PRIVATE)?.let { p ->
            val now = System.currentTimeMillis()
            val kept = p.getString("until", "").orEmpty().lines().filter { l -> l.substringAfterLast('\t').toLongOrNull()?.let { it > now } == true && l.substringBeforeLast('\t') != k }
            p.edit().putString("until", (kept + "$k\t$t").takeLast(500).joinToString("\n")).apply()
        }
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
        p.getString("until", "").orEmpty().lines().forEach { l ->
            val t = l.substringAfterLast('\t').toLongOrNull() ?: return@forEach
            until.merge(l.substringBeforeLast('\t'), t) { a, b -> maxOf(a, b) }
        }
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
