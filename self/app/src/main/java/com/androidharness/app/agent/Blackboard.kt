package com.androidharness.app.agent

import android.content.Context

/**
 * 掲示板（12/22 利用者：複数のモデルが何度も呼ばれるので、メモの再利用で費用を減らす。掲示板で費用が下がった実例がある）。
 * 同じ目標（親）の作業どうしで、終わったこと・失敗の理由を短く共有し、次に始まる作業の最初の指示に入れる。
 * 各作業が同じことを調べ直す・同じ失敗を繰り返すのを減らす。書くのはハーネス（プログラム）だけで、モデルは書けない
 * （他の作業の検証や指示を書き換える経路にしない）。
 */
object Blackboard {
    const val MAX_NOTES = 20
    const val MAX_CHARS = 200
    const val SHOWN = 10
    private fun prefs(c: Context) = c.getSharedPreferences("blackboard", Context.MODE_PRIVATE)

    fun post(c: Context, parentId: String?, text: String, now: Long = System.currentTimeMillis()) {
        if (parentId.isNullOrBlank()) return
        val p = prefs(c)
        val lines = merge(p.getString(parentId, null), clean(text), now)
        p.edit().putString(parentId, lines.joinToString("\n")).apply()
    }

    fun read(c: Context, parentId: String?): List<String> =
        if (parentId.isNullOrBlank()) emptyList() else prefs(c).getString(parentId, null).orEmpty().lines().filter { it.isNotBlank() }.takeLast(SHOWN)

    /** 改行・制御文字を落とし、鍵らしい文字列を伏せ、長さを切る。 */
    internal fun clean(text: String): String = com.androidharness.app.automation.KnowledgeBase.redact(
        text.replace(Regex("[\\r\\n\\t]+"), " ").replace(Regex("\\p{Cntrl}"), "")).trim().take(MAX_CHARS)

    /** 同じ内容（時刻を除く）は新しい方だけ残し、古いものから落とす。 */
    internal fun merge(raw: String?, note: String, now: Long): List<String> {
        if (note.isBlank()) return raw.orEmpty().lines().filter { it.isNotBlank() }
        val stamp = java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN).format(java.util.Date(now))
        val old = raw.orEmpty().lines().filter { it.isNotBlank() && it.substringAfter(' ').substringAfter(' ') != note }
        return (old + "$stamp $note").takeLast(MAX_NOTES)
    }

    fun section(lines: List<String>): String = if (lines.isEmpty()) "" else
        "掲示板（同じ目標の他の作業の記録。同じことを調べ直さず、同じ失敗を避けてください）:\n" + lines.joinToString("\n") { "- $it" } + "\n"
}
