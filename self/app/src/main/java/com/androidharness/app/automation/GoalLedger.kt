// 役割：中期目標（親タスク）ごとの進み具合と、完了した中期目標の実績を、既存の作業の表から作って書き戻す（新しい表は作らない）。
package com.androidharness.app.automation

import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.HarnessDao
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 12/28 利用者「管理について、ChatGPT の意見を参考に修正して」（docs/autonomy/TASK_LIFECYCLE.md）。
 * 進捗を「中期目標の数（55/57）」の累計で出していたため、新しい目標ができるたびに割合が下がり、今の作業の進み具合が分からなかった。
 * 中期目標ごとに、その下の作業の数で進み具合を出す（却下した作業は数えない）。完了した中期目標は実績（完了日時・完了した作業の数・完了確認の合否）として分けて出す。
 * 完了した目標・作業は作業の表に残り（履歴・重複の判定・経験に使う）、スケジューラーと作業探しの対象からは外れている（実行できる状態だけを選ぶ・作業探しは進行中の目標だけを見る）。
 */
object GoalLedger {
    private val DONE = WorkTimelineRepository.TASK_STATE_COMPLETED
    private val REJ = WorkTimelineRepository.TASK_STATE_REJECTED
    private val FAIL = WorkTimelineRepository.TASK_STATE_FAILED

    suspend fun snapshot(dao: HarnessDao): JsonArray {
        val all = dao.getAllWorkTasks()
        val mids = all.filter { runCatching { dao.taskMeta(it.id)?.kind }.getOrNull() == "GOAL_MID" }
        val byParent = all.groupBy { it.parentId }
        val todayStart = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Tokyo")).atStartOfDay(java.time.ZoneId.of("Asia/Tokyo")).toInstant().toEpochMilli()
        return buildJsonArray {
            for (g in mids.sortedByDescending { it.completedAt ?: it.updatedAt }) {
                val kids = byParent[g.id].orEmpty()
                val work = kids.filter { !it.id.startsWith(Discovery.GOAL_CHECK_PREFIX) }
                val checks = kids.filter { it.id.startsWith(Discovery.GOAL_CHECK_PREFIX) }.sortedBy { it.createdAt }
                add(buildJsonObject {
                    put("id", g.id); put("title", g.title.take(80)); put("state", g.progressState)
                    // 12/30 利用者「これで何がどうなるか分からない」：目的（変わること・確かめ方）を出す。
                    put("purpose", g.purpose.orEmpty().take(240))
                    // 12/29 利用者「今日一日で中期目標がどのくらい進んだのか分からない」：完了の時刻が空の中期目標は、完了にした更新の時刻を使う。
                    put("createdAt", g.createdAt)
                    (g.completedAt ?: g.updatedAt.takeIf { g.progressState == DONE })?.let { put("completedAt", it) }
                    put("doneToday", work.count { it.progressState == DONE && (it.completedAt ?: it.updatedAt) >= todayStart })
                    put("done", work.count { it.progressState == DONE })
                    put("total", work.count { it.progressState != REJ })
                    put("running", work.count { it.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS })
                    put("failed", work.count { it.progressState == FAIL })
                    put("rejected", work.count { it.progressState == REJ })
                    checks.lastOrNull()?.let { put("check", it.progressState); put("checks", checks.size) }
                })
            }
        }
    }
}
