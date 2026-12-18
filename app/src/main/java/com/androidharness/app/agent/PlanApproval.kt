package com.androidharness.app.agent

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.androidharness.app.AgentService
import com.androidharness.app.HarnessApp
import com.androidharness.app.RunResultNotifications
import com.androidharness.app.automation.ResumptionWorker
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 計画の承認（利用者の決定 12/15：開発の進め方の仕組みを導入）。
 *
 * 目標（最上位のタスク）の定義に "planApproval": true があれば、AI が plan_subtasks で立てた子タスクは
 * 「計画の承認待ち」で登録され、自動では動かない。利用者は通知の「承認」「却下」で決める。
 * 承認 → 子タスクを「未着手」にして自動実行。却下 → 子タスクを「却下」にし、親が計画を立て直す。
 */
object PlanApproval {
    /** 通知を出す（起動時に設定）。 */
    @Volatile var notifier: ((context: Context, parent: WorkTaskEntity, titles: List<String>) -> Unit)? = null
    @Volatile var appContext: Context? = null

    /** このタスクの最上位（マスタープラン直下）の定義が、計画の承認を求めているか。 */
    suspend fun required(repo: WorkTimelineRepository, task: WorkTaskEntity): Boolean {
        var cur = task
        var depth = 0
        while (depth++ < 10) {
            val parent = cur.parentId?.let { repo.getWorkTask(it) } ?: break
            if (parent.parentId == null) break
            cur = parent
        }
        return runCatching {
            Json.parseToJsonElement(cur.verificationMethod.orEmpty()).jsonObject["planApproval"]?.jsonPrimitive?.booleanOrNull
        }.getOrNull() == true
    }

    fun announce(parent: WorkTaskEntity, titles: List<String>) {
        val ctx = appContext ?: return
        runCatching { notifier?.invoke(ctx, parent, titles) }
    }

    suspend fun approve(repo: WorkTimelineRepository, parentId: String): Int {
        val waiting = repo.getWorkTasks(parentId).filter { it.progressState == WorkTimelineRepository.TASK_STATE_AWAITING_APPROVAL }
        waiting.forEach { repo.updateWorkTaskProgress(it.id, WorkTimelineRepository.TASK_STATE_NOT_STARTED) }
        return waiting.size
    }

    suspend fun reject(repo: WorkTimelineRepository, parentId: String): Int {
        val waiting = repo.getWorkTasks(parentId).filter { it.progressState == WorkTimelineRepository.TASK_STATE_AWAITING_APPROVAL }
        waiting.forEach { repo.updateWorkTaskProgress(it.id, WorkTimelineRepository.TASK_STATE_REJECTED) }
        return waiting.size
    }

    fun post(context: Context, parent: WorkTaskEntity, titles: List<String>) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        RunResultNotifications.createChannels(context, nm)
        fun action(act: String, code: Int) = PendingIntent.getBroadcast(
            context, parent.id.hashCode() * 4 + code,
            Intent(context, PlanApprovalReceiver::class.java).setAction(act).putExtra(EXTRA_PARENT, parent.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = "「${parent.title}」の計画（${titles.size} 件）:\n" + titles.joinToString("\n") { "・$it" }
        nm.notify(notificationId(parent.id), Notification.Builder(context, AgentService.RESULTS_CHANNEL_ID)
            .setContentTitle("計画の承認をお願いします")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(com.androidharness.app.R.drawable.ic_launcher_monochrome)
            .addAction(Notification.Action.Builder(null, "承認", action(ACTION_APPROVE, 1)).build())
            .addAction(Notification.Action.Builder(null, "却下", action(ACTION_REJECT, 2)).build())
            .setAutoCancel(true)
            .build())
    }

    fun notificationId(parentId: String) = 0x5A00 + (parentId.hashCode() and 0xFFF)

    const val ACTION_APPROVE = "com.androidharness.app.PLAN_APPROVE"
    const val ACTION_REJECT = "com.androidharness.app.PLAN_REJECT"
    const val EXTRA_PARENT = "parentId"
}

class PlanApprovalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val parentId = intent.getStringExtra(PlanApproval.EXTRA_PARENT) ?: return
        val repo = (context.applicationContext as? HarnessApp)?.container?.workTimeline ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    PlanApproval.ACTION_APPROVE -> PlanApproval.approve(repo, parentId)
                    PlanApproval.ACTION_REJECT -> PlanApproval.reject(repo, parentId)
                }
                // 記憶 M4：利用者の判断を記録（何の計画を、承認したか却下したか）。
                runCatching {
                    val t = repo.getWorkTask(parentId)
                    com.androidharness.app.automation.Decisions.record("計画の承認",
                        if (intent.action == PlanApproval.ACTION_APPROVE) "承認" else "却下", listOf(if (intent.action == PlanApproval.ACTION_APPROVE) "却下" else "承認"),
                        "利用者が通知で選んだ", "タスク「${t?.title.orEmpty().take(60)}」の計画", validDays = 3650, subject = parentId)
                }
                context.getSystemService(NotificationManager::class.java)?.cancel(PlanApproval.notificationId(parentId))
                ResumptionWorker.scheduleNow(context)
            } finally {
                pending.finish()
            }
        }
    }
}
