package com.androidharness.app.agent

/**
 * モデル出力の全経路で共有するハードゲート。
 * フレーズ列挙ではなく「長さ」「連続宣言」「検知結果」で止める。
 * answer / thinking / side / subagent のどれかが抜けても、ここに集約すれば同じ上限が効く。
 */
object StreamOutputGuard {
    /** 回答バッファの絶対上限（文字）。これ超えたら以降の append を拒否。 */
    const val MAX_ANSWER_CHARS = 1_500
    /**
     * Thinking バッファの絶対上限。
     * 推論モデルは正常な思考でも数千文字になるため、1,800 では正常な作業を止めていた（D-23）。
     * 思考の繰り返しは [OutputLoopDetector.inspectRunaway]（完全一致の反復のみ）で止める。
     * 8,000 でも kilo-auto/free の正常な思考が 1 ラウンドで超え、自動の作業 4 件以上が
     * output_loop_aborted（hard-cap-8000）で中断・失敗していた（12/20 定期点検）。
     */
    const val MAX_THINKING_CHARS = 24_000
    /** Side / Subagent も同じ上限を共有（経路抜け防止）。 */
    const val MAX_SIDE_CHARS = 1_500

    data class GateResult(
        val accepted: String,
        val locked: Boolean,
        val abort: Boolean,
        val reason: String?,
    )

    /**
     * @param buffer これまでに蓄積した全文
     * @param delta 今回の增量
     * @param maxChars 経路ごとの上限
     * @param alreadyLocked 既にロック済みなら delta を捨てる
     */
    fun accept(
        buffer: CharSequence,
        delta: String,
        maxChars: Int = MAX_ANSWER_CHARS,
        alreadyLocked: Boolean = false,
        /**
         * true: 完全一致の反復（暴走）だけで止める。思考用。
         * 思考では「1. A を作る子タスク」「2. B を作る子タスク」のような正常な箇条書きを、
         * 似た行の判定が繰り返しと誤判定して計画ごと止めていた（D-23、実機 12/08：思考 116 文字で停止）。
         */
        runawayOnly: Boolean = false,
    ): GateResult {
        val detect: (String) -> OutputLoopDetector.Result =
            if (runawayOnly) OutputLoopDetector::inspectRunaway else OutputLoopDetector::inspect
        if (alreadyLocked) {
            return GateResult("", locked = true, abort = true, reason = "already-locked")
        }
        if (delta.isEmpty()) {
            return GateResult("", locked = false, abort = false, reason = null)
        }
        // 容量上限を最優先（ループ検知より先に切る。経路抜け・長文垂れ流しの強制力）
        val nextLen = buffer.length + delta.length
        if (nextLen > maxChars) {
            val room = (maxChars - buffer.length).coerceAtLeast(0)
            val piece = if (room == 0) "" else delta.take(room)
            return GateResult(piece, locked = true, abort = true, reason = "hard-cap-$maxChars")
        }
        // デルタ単体でループ
        if (delta.length >= 24 && detect(delta).detected) {
            val stripped = OutputLoopDetector.strip(delta, maxRepeats = 1)
            return GateResult(stripped, locked = true, abort = true, reason = "delta-loop")
        }
        // 直前行と同一デルタ
        val lastLine = buffer.toString().trimEnd().substringAfterLast('\n', buffer.toString()).trim()
        val deltaTrim = delta.trim()
        if (lastLine.length >= 6 && deltaTrim == lastLine) {
            return GateResult("", locked = true, abort = true, reason = "dup-line")
        }
        // 蓄積後の全文検査（短くても宣言ループを拾う）
        val combined = if (buffer.length + delta.length <= maxChars * 2) {
            buffer.toString() + delta
        } else {
            // 検査用は末尾を優先
            (buffer.toString() + delta).takeLast(maxChars)
        }
        if (combined.length >= 12) {
            val loop = detect(combined)
            if (loop.detected) {
                val stripped = OutputLoopDetector.strip(delta, maxRepeats = 1)
                return GateResult(stripped, locked = true, abort = true, reason = loop.reason)
            }
        }
        return GateResult(delta, locked = false, abort = false, reason = null)
    }
}
