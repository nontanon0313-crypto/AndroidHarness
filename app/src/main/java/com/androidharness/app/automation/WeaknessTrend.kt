package com.androidharness.app.automation

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 12/26 予定表「弱点ごとの効果（その弱点の回数の前後）を記録に出す」：作業探しに渡した弱点ごとに、
 * 初めて渡したときの回数と、最後に渡したときの回数を残し、書き戻しの weaknessEffect に出す。
 * 弱点を渡したことで、その弱点が減ったかを前後で比べるため。動作には影響しない（記録だけ）。
 * 保存の形は 1 行 1 件「鍵\t初回時刻\t初回の回数\t最後の時刻\t最後の回数」。モデルは使わない。
 */
object WeaknessTrend {
    const val MAX_KEYS = 30
    private const val KEEP_MS = 3L * 24 * 60 * 60_000L

    data class Entry(val key: String, val firstAt: Long, val firstCount: Int, val lastAt: Long, val lastCount: Int)

    fun parse(stored: String): List<Entry> = stored.split('\n').mapNotNull { line ->
        val p = line.split('\t')
        if (p.size != 5) null else runCatching { Entry(p[0], p[1].toLong(), p[2].toInt(), p[3].toLong(), p[4].toInt()) }.getOrNull()
    }

    fun format(entries: List<Entry>): String = entries.joinToString("\n") { "${it.key}\t${it.firstAt}\t${it.firstCount}\t${it.lastAt}\t${it.lastCount}" }

    /**
     * 今回渡した弱点（鍵と回数）で記録を更新する。初めての鍵は初回を今にし、知っている鍵は最後だけ更新する。
     * 今回渡さなかった鍵は、その弱点が上位から消えたことが分かるよう、最後の回数を 0 にせずそのまま残す（3 日で消す）。
     */
    fun update(stored: String, items: List<Pair<String, Int>>, now: Long): String {
        val byKey = LinkedHashMap<String, Entry>()
        parse(stored).filter { now - it.lastAt <= KEEP_MS }.forEach { byKey[it.key] = it }
        for ((k, n) in items) {
            val key = k.replace('\t', ' ').replace('\n', ' ').trim()
            if (key.isEmpty()) continue
            val old = byKey[key]
            byKey[key] = old?.copy(lastAt = now, lastCount = n) ?: Entry(key, now, n, now, n)
        }
        return format(byKey.values.sortedByDescending { it.lastAt }.take(MAX_KEYS))
    }

    /** 書き戻し用：「鍵：初回 MM/dd HH:mm に N → 最後 MM/dd HH:mm に M（差）」。最後に渡した時刻の新しい順。 */
    fun report(stored: String, fmt: SimpleDateFormat = SimpleDateFormat("MM/dd HH:mm", Locale.JAPAN)): List<String> =
        parse(stored).sortedByDescending { it.lastAt }.map { e ->
            val d = e.lastCount - e.firstCount
            val diff = if (e.firstAt == e.lastAt) "1 回だけ" else if (d > 0) "+$d" else if (d < 0) "$d" else "±0"
            "${e.key}：初回 ${fmt.format(Date(e.firstAt))} に ${e.firstCount} → 最後 ${fmt.format(Date(e.lastAt))} に ${e.lastCount}（$diff）"
        }
}
