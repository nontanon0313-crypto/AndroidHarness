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

    fun cool(providerId: String, model: String, ms: Long) {
        until[key(providerId, model)] = System.currentTimeMillis() + ms
        record("cool", "$providerId|$model")
    }

    fun isCooling(providerId: String, model: String): Boolean =
        (until[key(providerId, model)] ?: 0L) > System.currentTimeMillis()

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
