package com.androidharness.app.automation

// 見回りの空きのうち「再開待ちだけ」の回で、再開の時刻待ちの作業が何の理由で待っているかを、日ごとの集計（SlotSkipNames）に入る短い名前にする。
// 12/27 14:32 定期点検：12/27 は「再開待ちだけ」の空きが平均 4.0 枠（上限 19.6）あるが、時刻待ちか依存先の完了待ちか、何の理由の待ちかが記録に無い。
object SlotRetryWhy {
    private const val MAX = 18

    /** 中断の理由を、空白・コロンの無い短い名前にする（数字は #、空なら「理由なし」）。 */
    fun key(reason: String?): String {
        val r = reason?.trim().orEmpty()
        if (r.isEmpty()) return "理由なし"
        return r.replace(Regex("\\d+"), "#").replace(Regex("[\\s:：]+"), "_").take(MAX)
    }
}
