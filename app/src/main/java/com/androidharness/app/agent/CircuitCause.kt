package com.androidharness.app.agent

/**
 * 12/26 18:32 定期点検：失敗の最多「再開が 3 回完了しなかった（実行中の予期しない失敗）」（24h で 33 作業・3542 分）は、
 * 打ち切りの文に分類の名前（どれにも当たらないと「予期しない失敗」）しか出ず、実際の止まり方が分からなかった。
 * 記録で見られた作業（auto-dc99582c・auto-50409947）では、直前の 2 回が「検証失敗」（確認に不合格）で、再開の回数は
 * 完了でしか 0 に戻らないため、確認の不合格・返答の繰り返しも 3 回の枠を使っていた。打ち切りの文に最後の止まり方を足し、
 * 原因ごとに数えられるようにする（動作は変えない）。
 */
object CircuitCause {
    /** 作業に残った最後の中断の理由（interruptionReason）から、止まり方の種類を返す。 */
    fun of(lastReason: String?): String {
        val r = lastReason.orEmpty()
        val s = r.lowercase()
        return when {
            r.isBlank() -> "記録なし"
            "検証失敗" in r || "確認を実行できなかった" in r -> "確認に不合格"
            LoopStopSummary.containsLoopStop(r) || "返答の繰り返し" in r -> "返答の繰り返しで打ち切り"
            "token limit" in s || "使用量の上限" in r -> "トークンの上限"
            "time limit" in s -> "時間の上限"
            "子タスクの完了待ち" in r -> "子の作業の完了待ち"
            "進行中" in r -> "進行中のまま残った"
            "high demand" in s || "overloaded" in s || "rate limit" in s || "429" in s -> "混雑・利用制限"
            "実行用アプリが応答しません" in r || "stream stalled" in s || "connection" in s || "timed out" in s || "timeout" in s -> "通信・実行用アプリ"
            "先送り" in r -> "強いモデルの空き待ち"
            else -> "その他"
        }
    }

    /**
     * 12/31 18:32 定期点検：「モデル・Providerエラー（最後の止まり方：その他）」（0 トークン・20 分）の元の文が記録に無く、
     * 原因を確かめられなかった。「その他」のときは最後の中断の理由の頭 40 字を後ろに足す（前の部分は変えない）。
     */
    fun message(attempts: Int, label: String, lastReason: String?): String {
        val kind = of(lastReason)
        val head = "再開が $attempts 回完了しなかったため自動再開を停止しました: $label（最後の止まり方：$kind）"
        if (kind != "その他") return head
        val excerpt = lastReason.orEmpty().replace(Regex("\\s+"), " ").trim().take(40)
        return "$head：$excerpt"
    }
}
