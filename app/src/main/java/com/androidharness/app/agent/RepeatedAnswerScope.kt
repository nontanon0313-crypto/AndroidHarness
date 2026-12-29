package com.androidharness.app.agent

import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.Role

/**
 * 「同じ回答の繰り返し」判定で比較対象にする過去のアシスタント回答を選ぶ。
 *
 * 比較対象は現在のターンの回答だけ（同じ turnId、またはまだ保存されておらず turnId が無いもの）。
 * - 新しいユーザー指示（別ターン）に対して前回と似た報告を返すのは正当なため対象外にする（D-17）。
 * - 自動継続・再開は同じ turnId を引き継ぐため、継続をまたいだ反復は引き続き検出される。
 * - 12/30：確認の前の促し（MissingFileNudge）で残した下書きと同じまとめでも、促しの後に道具で直していれば繰り返しにしない。
 */
internal object RepeatedAnswerScope {
    const val MAX_PRIORS = 8

    fun priors(working: List<ChatMessage>, currentTurnId: String): List<ChatMessage> =
        working.asReversed()
            .filter { it.role == Role.ASSISTANT && it.text.isNotBlank() }
            .filter { it.turnId == null || it.turnId == currentTurnId }
            .take(MAX_PRIORS)

    /** 確認の前の促し（MissingFileNudge の 3 種）の文の先頭。促しの前の下書きを見分けるのに使う。 */
    const val NUDGE_HEAD = "まだ終えないでください。"

    /**
     * 12/30 06:32：繰り返しの見分けの種類。
     * - REPEAT：いつもの繰り返し（止める）。
     * - AFTER_NUDGE_IDLE：促しの前の下書きと同じで、促しの後に道具を 1 回も使っていない（止める）。
     * - AFTER_NUDGE_WORKED：促しの前の下書きと同じだが、促しの後に道具を使って直した（正当なまとめなので止めない）。
     */
    enum class Kind { NONE, REPEAT, AFTER_NUDGE_IDLE, AFTER_NUDGE_WORKED }

    fun classify(answerText: String, working: List<ChatMessage>, currentTurnId: String): Kind {
        if (answerText.isBlank()) return Kind.NONE
        val idx = working.indices.reversed()
            .filter { i -> working[i].let { it.role == Role.ASSISTANT && it.text.isNotBlank() && (it.turnId == null || it.turnId == currentTurnId) } }
            .take(MAX_PRIORS)
            .filter { OutputLoopDetector.answersSimilar(working[it].text, answerText) }
        if (idx.isEmpty()) return Kind.NONE
        var idle = false
        for (i in idx) {
            val next = working.getOrNull(i + 1)
            val nudged = next != null && next.role == Role.USER && next.text.startsWith(NUDGE_HEAD)
            if (!nudged) return Kind.REPEAT
            if (working.drop(i + 2).none { it.role == Role.TOOL }) idle = true
        }
        return if (idle) Kind.AFTER_NUDGE_IDLE else Kind.AFTER_NUDGE_WORKED
    }

    /**
     * 12/30 08:32：回答指紋の再出現（output_loop_fingerprint_repeat）で止めたとき、確認の前の促しの後に道具を使った回だったかを数えるため。
     * 会話に促しがあり、その後に道具の結果が 1 つでもあれば true。
     */
    fun workedAfterNudge(working: List<ChatMessage>): Boolean {
        val i = working.indexOfLast { it.role == Role.USER && it.text.startsWith(NUDGE_HEAD) }
        return i >= 0 && working.drop(i + 1).any { it.role == Role.TOOL }
    }

    fun isRepeated(answerText: String, working: List<ChatMessage>, currentTurnId: String): Boolean =
        classify(answerText, working, currentTurnId).let { it == Kind.REPEAT || it == Kind.AFTER_NUDGE_IDLE }
}
