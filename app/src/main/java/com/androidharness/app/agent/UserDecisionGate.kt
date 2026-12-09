package com.androidharness.app.agent

import com.androidharness.app.data.db.WorkTaskEntity

/**
 * ハーネス自身で解決できない問題で、自動実行タスクを止めて利用者の判断を待つ（T4-4）。
 *
 * 待機・再試行・代替手段の探索で同じ失敗を繰り返さないよう、タスクを「中断」にして
 * 自動再開の対象から外す（再開可能時刻を無期限にする）。利用者が指示すると再開する。
 */
object UserDecisionGate {

    const val WAITING_PREFIX = "利用者の判断待ち: "
    private const val NEEDED_LABEL = " / 必要な対応: "
    private const val MAX_FIELD_CHARS = 400

    /** タスクに残す中断理由。 */
    fun waitingReason(problem: String, needed: String): String =
        WAITING_PREFIX + problem.trim().take(MAX_FIELD_CHARS) + NEEDED_LABEL + needed.trim().take(MAX_FIELD_CHARS)

    /** 利用者の判断を待っているタスクか。 */
    fun isWaiting(task: WorkTaskEntity): Boolean =
        task.retryAfter == Long.MAX_VALUE && task.interruptionReason?.startsWith(WAITING_PREFIX) == true

    /** 利用者が再開を指示できる状態か（判断待ち、または利用者の停止）。 */
    fun isResumableByUser(task: WorkTaskEntity): Boolean =
        task.progressState in setOf("中断", "失敗") && (task.retryAfter == Long.MAX_VALUE || task.progressState == "失敗")

    /** 再開時に残す理由。止めた理由と利用者の指示の両方を次の実行に渡す。 */
    fun resumedReason(previous: String?, instruction: String): String = buildString {
        previous?.takeIf { it.isNotBlank() }?.let { append("前回止めた理由: ").append(it.take(MAX_FIELD_CHARS * 2)).append(" / ") }
        append("利用者の指示: ").append(instruction.trim().take(MAX_FIELD_CHARS))
    }
}
