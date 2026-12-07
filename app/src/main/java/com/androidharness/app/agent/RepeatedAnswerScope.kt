package com.androidharness.app.agent

import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.Role

/**
 * 「同じ回答の繰り返し」判定で比較対象にする過去のアシスタント回答を選ぶ。
 *
 * 比較対象は現在のターンの回答だけ（同じ turnId、またはまだ保存されておらず turnId が無いもの）。
 * - 新しいユーザー指示（別ターン）に対して前回と似た報告を返すのは正当なため対象外にする（D-17）。
 * - 自動継続・再開は同じ turnId を引き継ぐため、継続をまたいだ反復は引き続き検出される。
 */
internal object RepeatedAnswerScope {
    const val MAX_PRIORS = 8

    fun priors(working: List<ChatMessage>, currentTurnId: String): List<ChatMessage> =
        working.asReversed()
            .filter { it.role == Role.ASSISTANT && it.text.isNotBlank() }
            .filter { it.turnId == null || it.turnId == currentTurnId }
            .take(MAX_PRIORS)

    fun isRepeated(answerText: String, working: List<ChatMessage>, currentTurnId: String): Boolean =
        answerText.isNotBlank() &&
            priors(working, currentTurnId).any { OutputLoopDetector.answersSimilar(it.text, answerText) }
}
