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
     * - AFTER_TOOLS_WORKED：12/31 11:32 似ていた前の回答が道具を呼ぶときに添えた文で（直後が道具の結果）、その後に道具を使ってから
     *   同じまとめを最後の答えとして書いた（正当なまとめなので止めず確認へ進める）。repeatStopCtx の 11 回のうち 9 回がこれだった。
     *   本当に同じ答えを繰り返すときは、後ろの回答指紋の再出現（output_loop_fingerprint_repeat）が止める。
     */
    enum class Kind { NONE, REPEAT, AFTER_NUDGE_IDLE, AFTER_NUDGE_WORKED, AFTER_TOOLS_WORKED }

    fun classify(answerText: String, working: List<ChatMessage>, currentTurnId: String): Kind {
        if (answerText.isBlank()) return Kind.NONE
        val idx = working.indices.reversed()
            .filter { i -> working[i].let { it.role == Role.ASSISTANT && it.text.isNotBlank() && (it.turnId == null || it.turnId == currentTurnId) } }
            .take(MAX_PRIORS)
            .filter { OutputLoopDetector.answersSimilar(working[it].text, answerText) }
        if (idx.isEmpty()) return Kind.NONE
        var idle = false
        var nudgedAny = false
        for (i in idx) {
            val next = working.getOrNull(i + 1)
            if (next != null && next.role == Role.TOOL) continue
            val nudged = next != null && next.role == Role.USER && next.text.startsWith(NUDGE_HEAD)
            if (!nudged) return Kind.REPEAT
            nudgedAny = true
            if (working.drop(i + 2).none { it.role == Role.TOOL }) idle = true
        }
        if (!nudgedAny) return Kind.AFTER_TOOLS_WORKED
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

    /**
     * 12/30 10:32：いつもの繰り返し（REPEAT）で止めたとき、似ていた前の回答の直後に何があったかの種類（原因の切り分けの記録だけ）。
     * - consecutive：前の回答がすぐ前（間に何も無い）
     * - tool：直後が道具の結果（道具を使った後に同じまとめ）
     * - answerNudge／forceAct／stopHook：決まった促しの文の後
     * - userOther：ほかの利用者の役の文の後
     * - assistant：直後が別の回答
     * 後ろに _toolsN（前の回答から今までの道具の結果の数・0／1-3／4+）を付ける。
     */
    fun repeatContext(answerText: String, working: List<ChatMessage>, currentTurnId: String): String {
        val i = working.indices.reversed()
            .filter { j -> working[j].let { it.role == Role.ASSISTANT && it.text.isNotBlank() && (it.turnId == null || it.turnId == currentTurnId) } }
            .take(MAX_PRIORS)
            .firstOrNull { OutputLoopDetector.answersSimilar(working[it].text, answerText) } ?: return "none"
        val next = working.getOrNull(i + 1)
        val kind = when {
            next == null -> "consecutive"
            next.role == Role.TOOL -> "tool"
            next.role == Role.USER && next.text.startsWith("Your previous reply ended without any visible answer") -> "answerNudge"
            next.role == Role.USER && next.text.startsWith("【強制軌道修正】") -> "forceAct"
            next.role == Role.USER && next.text.startsWith("Stop hook feedback") -> "stopHook"
            next.role == Role.USER -> "userOther"
            else -> "assistant"
        }
        val tools = working.drop(i + 1).count { it.role == Role.TOOL }
        val bucket = when { tools == 0 -> "0"; tools <= 3 -> "1-3"; else -> "4+" }
        return "${kind}_tools$bucket"
    }

    fun isRepeated(answerText: String, working: List<ChatMessage>, currentTurnId: String): Boolean =
        classify(answerText, working, currentTurnId).let { it == Kind.REPEAT || it == Kind.AFTER_NUDGE_IDLE }
}
