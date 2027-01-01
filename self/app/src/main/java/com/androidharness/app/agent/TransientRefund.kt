package com.androidharness.app.agent

import android.content.Context

/**
 * 12/25 08:40 定期点検：失敗の最多「再開が 3 回完了しなかった（予期しない失敗）」（24h で 38 作業・2830 万トークン）の
 * 打ち切りで失敗にした作業のうち、履歴のある 13 作業中 7 作業は、最後の完了より後に一時的な止まり（混雑・通信・
 * 実行用アプリの応答なし・空の返答）を含んでいた（retries.circuitTasks）。再開の回数は完了でしか 0 に戻らず、
 * 利用制限（API_QUOTA）だけが回数を返していたため、作業の誤りではない止まりでも 3 回の枠を使っていた。
 *
 * 一時的な止まりで終わった回は再開の回数を 1 つ返す。ただし同じ作業で返すのは [MAX_REFUNDS] 回まで
 * （提供元が長く落ちていても、無限に待って再開を繰り返さない）。ループの打ち切り・トークンの上限・道具の形の誤りなど、
 * 作業やモデルの中身による止まりは返さない（従来どおり 3 回で打ち切る）。判定・確認は変えない。
 */
object TransientRefund {
    const val MAX_REFUNDS = 6
    private fun prefs(c: Context) = c.getSharedPreferences("transient_refund", Context.MODE_PRIVATE)

    /** 作業の中身によらない一時的な止まりか（利用制限は従来どおり別に返すので含めない）。 */
    fun isTransient(rawText: String): Boolean {
        val s = rawText.lowercase()
        if (LoopStopSummary.containsLoopStop(rawText)) return false
        if (rawText == TaskBudget.TOKEN_LIMIT) return false
        if ("電池が少ないので一時停止" in rawText) return true
        return "experiencing high demand" in s || "model is overloaded" in s || "overloaded" in s ||
            "returned no output at all" in s || "stopped after reasoning without producing an answer" in s || "token limit before producing output" in s ||
            "upstream server error" in s || "実行用アプリが応答しません" in s ||
            "software caused connection abort" in s || "stream was reset" in s || "unable to resolve host" in s || "no address associated with hostname" in s || "connection reset" in s || "connection refused" in s ||
            "failure in ssl library" in s || "read error: ssl" in s || "ssl handshake" in s ||
            "timed out" in s || "timeout" in s || StreamRetrier.isStallFailure(rawText) ||
            Regex("http 5\\d\\d").containsMatchIn(s)
    }

    /** 返すかを決め、返すなら数を 1 足して true。数は作業が完了したら [clear] で消す。 */
    fun take(c: Context, taskId: String, rawText: String): Boolean {
        if (!isTransient(rawText)) return false
        val p = prefs(c)
        val n = p.getInt(taskId, 0)
        if (n >= MAX_REFUNDS) return false
        p.edit().putInt(taskId, n + 1).apply()
        com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.TRANSIENT_REFUND)
        return true
    }

    /**
     * 12/25 10:35 定期点検：失敗の最多「再開が 3 回完了しなかった（予期しない失敗）」45 作業の前の止まり方で、
     * 「実行が終わったのに『進行中』のまま残っていた」が 11 回（再発の原因でも 19 作業）。これはハーネスの状態の
     * 書き残しで、作業の中身の失敗ではないのに、拾い直すときに再開の回数を返していなかった（プロセスの再起動で
     * 残ったものは起動時に返している）。同じ [MAX_REFUNDS] の枠で 1 つ返す。
     */
    fun takeOrphan(c: Context, taskId: String): Boolean {
        val p = prefs(c)
        val n = p.getInt(taskId, 0)
        if (n >= MAX_REFUNDS) return false
        p.edit().putInt(taskId, n + 1).apply()
        com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.ORPHAN_REFUND)
        return true
    }

    /**
     * 12/26 22:32 定期点検：失敗の最多「再開が 3 回完了しなかった（予期しない失敗）」（24h で 34 作業・3670 分、09:23 の 21 から増加）の
     * 前の止まり方は返答の繰り返しの打ち切り（output_loop_aborted 6・repeated_status_answer_suppressed 10）が多い。打ち切りのあとは
     * そのモデルを避けて別のモデルで続け、次の回は 40 中 36 回が完了している（retries.loopStopTasks.nextRunCompleted）のに、
     * 打ち切りの回が 3 回の枠を使うため、続く確認の不合格で枠が尽きていた。打ち切りで終わった回は同じ作業で [MAX_LOOP_REFUNDS] 回まで
     * 再開の回数を 1 つ返す（同じモデルは ModelAvoid で避けるので、同じ繰り返しを無限には続けない）。判定・確認は変えない。
     */
    const val MAX_LOOP_REFUNDS = 2

    fun takeLoop(c: Context, taskId: String, rawText: String?): Boolean {
        if (!LoopStopSummary.containsLoopStop(rawText)) return false
        val p = prefs(c)
        val key = "loop:$taskId"
        val n = p.getInt(key, 0)
        if (n >= MAX_LOOP_REFUNDS) return false
        p.edit().putInt(key, n + 1).apply()
        com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.LOOP_REFUND)
        return true
    }

    fun clear(c: Context, taskId: String) {
        runCatching { prefs(c).edit().remove(taskId).remove("loop:$taskId").apply() }
    }
}
