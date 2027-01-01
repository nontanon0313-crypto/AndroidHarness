package com.androidharness.app.automation

/**
 * 年を持たない日付の鍵（"MM/dd"）を新しい順に並べる。文字列のまま並べると年をまたいだとき
 * "12/31" が "01/01" より新しく見える（01/02 の違和感 done_drop の誤検知の原因）ので、今日より後の日は前の年とみなす。
 */
object DayKeys {
    private fun ord(key: String, now: java.util.Calendar): Int? {
        val m = key.substringBefore('/').toIntOrNull() ?: return null
        val d = key.substringAfter('/').take(2).toIntOrNull() ?: return null
        val y = now.get(java.util.Calendar.YEAR)
        val today = (now.get(java.util.Calendar.MONTH) + 1) * 100 + now.get(java.util.Calendar.DAY_OF_MONTH)
        val md = m * 100 + d
        return (if (md > today) y - 1 else y) * 10000 + md
    }

    /** 新しい順。読めない鍵は最後。 */
    fun recentFirst(keys: Collection<String>, nowMs: Long = System.currentTimeMillis()): List<String> {
        val now = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
        return keys.sortedByDescending { ord(it, now) ?: Int.MIN_VALUE }
    }

    /** いちばん新しい鍵。 */
    fun latest(keys: Collection<String>, nowMs: Long = System.currentTimeMillis()): String? = recentFirst(keys, nowMs).firstOrNull()
}
