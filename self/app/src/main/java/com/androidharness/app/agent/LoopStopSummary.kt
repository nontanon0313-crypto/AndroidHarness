package com.androidharness.app.agent

import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.Role

/**
 * 出力ループで停止したときの状況を、会話の中身を含めずに要約する（B-1 の計測用）。
 *
 * 会話が後で消されても、どの形のループだったか（1 回の返答の中か、返答をまたいだか、
 * ツールを呼んでいたか）を障害記録から判定できるようにする。
 */
object LoopStopSummary {

    /** ループ検知による停止理由（AgentEngine の Finished.reason）。 */
    val LOOP_REASONS = setOf(
        "output_loop_aborted",
        "output_loop_session_killed",
        "output_loop_fingerprint_repeat",
        "repeated_status_answer_suppressed",
        "tool_call_signature_repeat",
        "plan_only_session_killed",
    )

    /** どの判定でループとみなしたかを RunManager に伝える通知の接頭辞。 */
    const val REASON_NOTICE_PREFIX = "出力ループの判定: "

    fun isLoopStop(reason: String?): Boolean = reason != null && reason in LOOP_REASONS

    /**
     * 12/26 08:40 定期点検：停止理由の文にループの打ち切りが含まれるか。作業の再開の扱い（別のモデルで続ける・新しいチャット）で使う。
     * 以前は output_loop_aborted と repeated_status_answer_suppressed だけを見ていたため、tool_call_signature_repeat などの
     * ほかの打ち切りは「回復できない停止」として 1 回目でその作業が失敗になっていた（24h で 13 作業・695 分）。
     */
    fun containsLoopStop(reason: String?): Boolean = reason != null && LOOP_REASONS.any { it in reason }

    /**
     * 打ち切りで終わった回のモデルがどの道で決まったか（FeatureUsage の名前）。打ち切りでなければ null。
     * 途中の切り替えで来た・自動継続の回の始めのモデル・新しく始めた回の始めのモデル、を分ける。
     */
    fun loopStopPath(reason: String?, startModel: String?, endModel: String?, followUp: Boolean): String? {
        if (!containsLoopStop(reason)) return null
        return when {
            endModel != null && endModel != startModel -> com.androidharness.app.automation.FeatureUsage.LOOP_STOP_SWITCHED_MODEL
            followUp -> com.androidharness.app.automation.FeatureUsage.LOOP_STOP_START_MODEL_FOLLOW_UP
            else -> com.androidharness.app.automation.FeatureUsage.LOOP_STOP_START_MODEL_NEW
        }
    }

    /**
     * 最後の利用者発言より後の流れを数える。
     * 例: 「AI返答12(ツール付2) ツール結果2(エラー1) ターン3 最多行x9: まず、…を確認します。」
     */
    fun describe(messages: List<ChatMessage>): String {
        val lastUser = messages.indexOfLast { it.role == Role.USER }
        val tail = if (lastUser >= 0) messages.subList(lastUser + 1, messages.size) else messages
        val assistants = tail.filter { it.role == Role.ASSISTANT }
        val withCalls = assistants.count { it.toolCalls.isNotEmpty() }
        val results = tail.filter { it.role == Role.TOOL }
        val errors = results.count { it.isError }
        val turns = tail.mapNotNull { it.turnId }.distinct().size
        val lines = assistants.flatMap { a -> a.text.lines().map { it.trim() }.filter { it.length >= 6 } }
        val top = lines.groupingBy { it }.eachCount().maxByOrNull { it.value }
        return buildString {
            append("AI返答").append(assistants.size).append("(ツール付").append(withCalls).append(") ")
            append("ツール結果").append(results.size).append("(エラー").append(errors).append(") ")
            append("ターン").append(turns)
            if (top != null && top.value >= 2) append(" 最多行x").append(top.value).append(": ").append(top.key.take(60))
        }
    }
}
