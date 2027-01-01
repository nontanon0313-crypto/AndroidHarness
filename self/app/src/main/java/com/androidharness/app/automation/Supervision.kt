package com.androidharness.app.automation

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.androidharness.app.AgentService
import com.androidharness.app.HarnessApp
import com.androidharness.app.MainActivity
import com.androidharness.app.R
import com.androidharness.app.RunResultNotifications
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.data.db.WorkTaskEntity
import com.androidharness.app.executor.ExecutorFs
import com.androidharness.app.tools.Schema
import com.androidharness.app.tools.Tool
import com.androidharness.app.tools.ToolContext
import com.androidharness.app.tools.ToolFailure
import com.androidharness.app.tools.ToolResult
import com.androidharness.app.workspace.WorkspaceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * 方針と承認だけを利用者が行うための通知（12/17 利用者が導入を決定）。
 * ①成果物の通知 ②承認されたプルリクエストを通知でマージ ③使用量の日次のまとめ。
 * どれも 15 分ごと（CiUpdateWorker）に動く。
 */
class Supervision(
    client: OkHttpClient,
    private val token: suspend () -> String?,
    private val context: Context,
    private val dao: HarnessDao,
    private val workspace: WorkspaceManager,
) {
    private val http = client.newBuilder().callTimeout(60, TimeUnit.SECONDS).build()
    private fun prefs() = context.getSharedPreferences("supervision", Context.MODE_PRIVATE)

    suspend fun tick() = withContext(Dispatchers.IO) {
        if (!context.packageName.endsWith(".debug")) return@withContext
        runCatching { deliverables() }
        runCatching { pullRequests() }
        runCatching { usageDaily() }
    }

    // ① 成果物：受け取り口・レビュー・目標のタスクが完了したら、作ったファイルと報告の冒頭を通知する（押すとタスクのチャット）。
    private suspend fun deliverables() {
        val ids = context.getSharedPreferences(TaskInbox.PREFS, Context.MODE_PRIVATE).getStringSet(TaskInbox.KEY_IDS, emptySet()).orEmpty()
        val done = prefs().getStringSet("delivered", emptySet()).orEmpty().toMutableSet()
        // 初回は、すでに完了しているタスクを通知しない（過去の試験タスクをまとめて通知しないため）。
        if (!prefs().getBoolean("delivered_init", false)) {
            for (id in ids) if (dao.getWorkTask(id)?.progressState == WorkTimelineRepository.TASK_STATE_COMPLETED) done += id
            prefs().edit().putStringSet("delivered", done).putBoolean("delivered_init", true).apply()
            return
        }
        for (id in ids) {
            if (id in done) continue
            val task = dao.getWorkTask(id) ?: continue
            if (task.progressState != WorkTimelineRepository.TASK_STATE_COMPLETED) continue
            done += id
            val project = workspace.projects.first().firstOrNull { it.uri == WorkspaceManager.TASK_URI_PREFIX + id }
            val fs = project?.let { workspace.fsFor(it) } as? ExecutorFs
            val files = fs?.let { f ->
                runCatching {
                    f.walk(".").filter { it.isFile && !it.relPath.startsWith(".git") && "/.git/" !in it.relPath }.take(30).toList()
                }.getOrNull()
            }.orEmpty()
            val main = files.firstOrNull { it.name in setOf("report.md", "review.md") } ?: files.firstOrNull { it.name.endsWith(".md") }
            val excerpt = main?.let { runCatching { it.readText().take(900) }.getOrNull() }.orEmpty()
            val text = buildString {
                append("「${task.title}」が完了しました。")
                if (files.isNotEmpty()) append("\n作ったファイル: ").append(files.joinToString(", ") { it.relPath })
                if (excerpt.isNotBlank()) append("\n\n").append(main!!.relPath).append(":\n").append(excerpt)
            }
            notify(id.hashCode(), "タスク完了・成果物", text, task.sessionId)
        }
        prefs().edit().putStringSet("delivered", done).apply()
    }

    // ② プルリクエスト：最新のレビューが「承認」ならマージの可否を通知、「要修正」なら直すタスクを作る（1 つの PR につき 2 回まで）。
    private suspend fun pullRequests() {
        val auth = runCatching { token()?.takeIf { it.isNotBlank() } }.getOrNull() ?: return
        val list = get(auth, "/repos/${TaskInbox.REPO}/pulls?state=open&per_page=30") ?: return
        val handled = prefs().getStringSet("pr_handled", emptySet()).orEmpty().toMutableSet()
        for (pr in runCatching { kotlinx.serialization.json.Json.parseToJsonElement(list).jsonArray.map { it.jsonObject } }.getOrDefault(emptyList())) {
            val number = pr["number"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: continue
            val head = pr["head"]?.jsonObject
            val ref = head?.get("ref")?.jsonPrimitive?.contentOrNull.orEmpty()
            val sha = head?.get("sha")?.jsonPrimitive?.contentOrNull.orEmpty().take(7)
            if (!ref.startsWith("ai/") || sha.isEmpty()) continue
            val key = "$number@$sha"
            if (key in handled) continue
            val review = dao.getWorkTask(ReviewWatcher.reviewId(number, sha)) ?: continue
            if (review.progressState != WorkTimelineRepository.TASK_STATE_COMPLETED) continue
            val comments = get(auth, "/repos/${TaskInbox.REPO}/issues/$number/comments?per_page=50") ?: continue
            val verdict = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(comments).jsonArray }.getOrNull()
                ?.mapNotNull { it.jsonObject["body"]?.jsonPrimitive?.contentOrNull }?.lastOrNull { it.trimStart().startsWith("判定:") }
                ?: continue
            handled += key
            val title = pr["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if ("承認" in verdict.lineSequence().first()) {
                notifyMerge(number, title, verdict)
            } else {
                val rounds = (1..MAX_FIX_ROUNDS).count { r -> dao.getWorkTask("fix-pr-$number-$r") != null }
                if (rounds >= MAX_FIX_ROUNDS) {
                    notify(number * 7 + 1, "PR #$number：直しても要修正のまま", "2 回直しても「要修正」でした。内容を確かめてください。\n\n" + verdict.take(1500), null)
                    continue
                }
                val r = rounds + 1
                val now = System.currentTimeMillis()
                val fix = WorkTaskEntity(
                    id = "fix-pr-$number-$r", parentId = TaskInbox.DEFAULT_PARENT, phase = 9,
                    title = "修正: PR #$number $title".take(90),
                    purpose = "プルリクエスト #$number（枝 $ref）へのレビューの指摘を直す。\n指摘:\n${verdict.take(2500)}\n\n" +
                        "1) isolated_git_clone で repo=${TaskInbox.REPO}、branch=$ref を dir=pr に取得する。\n" +
                        "2) 指摘を直し、試験があれば通るのを確かめてからコミットする（作者は git -c user.name=AndroidHarness -c user.email=harness@localhost）。\n" +
                        "3) isolated_git_push で dir=pr、repo=${TaskInbox.REPO}、branch=$ref に送る（送ると自動でもう一度レビューされる）。",
                    completionCondition = "指摘を直したコミットが $ref に送られていること",
                    verificationMethod = """{"checks":[{"type":"command","command":"cd pr && git log -1 --format=%an","text":"AndroidHarness"}]}""",
                    progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED, dependsOn = null, createdAt = now, updatedAt = now,
                )
                if (dao.insertWorkTaskIfAbsent(fix) >= 0) {
                    track(fix.id)
                    ResumptionWorker.scheduleNow(context)
                }
            }
        }
        prefs().edit().putStringSet("pr_handled", handled).apply()
    }

    // ③ 使用量：1 日 1 回、直近 24 時間のトークン量（モデルごと）と、上限による切り替えを通知する。
    private suspend fun usageDaily() {
        val last = prefs().getLong("usage_at", 0L)
        if (System.currentTimeMillis() - last < 24 * 60 * 60_000L) return
        val since = System.currentTimeMillis() - 24 * 60 * 60_000L
        val events = dao.usageEventsSince(since)
        val byModel = events.groupBy { it.model }.mapValues { (_, v) -> v.sumOf { it.inputTokens + it.outputTokens } }
            .entries.sortedByDescending { it.value }
        val total = byModel.sumOf { it.value }
        val text = "直近 24 時間：合計 ${"%,d".format(total)} トークン（${events.size} 回）\n" +
            byModel.take(8).joinToString("\n") { "・${it.key}: ${"%,d".format(it.value)}" } +
            "\n" + com.androidharness.app.llm.ModelCooldown.summary()
        prefs().edit().putLong("usage_at", System.currentTimeMillis()).putString("usage_text", text).apply()
        notify(0x7700, "使用量のまとめ", text, null)
    }

    fun usageText(): String = prefs().getString("usage_text", "").orEmpty()

    private fun track(id: String) {
        val p = context.getSharedPreferences(TaskInbox.PREFS, Context.MODE_PRIVATE)
        p.edit().putStringSet(TaskInbox.KEY_IDS, p.getStringSet(TaskInbox.KEY_IDS, emptySet()).orEmpty() + id).apply()
    }

    private fun notify(id: Int, title: String, text: String, sessionId: String?) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        RunResultNotifications.createChannels(context, nm)
        val b = Notification.Builder(context, AgentService.RESULTS_CHANNEL_ID)
            .setContentTitle(title).setContentText(text.replace('\n', ' ').take(180))
            .setStyle(Notification.BigTextStyle().bigText(text.take(4000)))
            .setSmallIcon(R.drawable.ic_launcher_monochrome).setAutoCancel(true)
        if (sessionId != null) b.setContentIntent(PendingIntent.getActivity(context, id,
            Intent(context, MainActivity::class.java).putExtra(AgentService.EXTRA_SESSION_ID, sessionId)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        nm.notify(0x6600 + (id and 0xFFFF), b.build())
    }

    private fun notifyMerge(number: Int, title: String, verdict: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        RunResultNotifications.createChannels(context, nm)
        fun action(act: String, code: Int) = PendingIntent.getBroadcast(context, number * 4 + code,
            Intent(context, MergeReceiver::class.java).setAction(act).putExtra(EXTRA_PR, number),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = "レビューは「承認」でした。下の「マージ」「見送り」で決めてください（本文を押すと GitHub で中身を見られます）。\n「$title」\n\n" + verdict.take(1500)
        nm.notify(mergeNotificationId(number), Notification.Builder(context, AgentService.RESULTS_CHANNEL_ID)
            .setContentTitle("PR #$number をマージしますか").setContentText(text.replace('\n', ' ').take(180))
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            // 本文を押したら、プルリクエストの画面（GitHub）を開いて差分とレビューを見られるようにする（12/17 利用者：本文を押しても何も起きない）。
            .setContentIntent(PendingIntent.getActivity(context, number * 4 + 3,
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/${TaskInbox.REPO}/pull/$number")),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .addAction(Notification.Action.Builder(null, "マージ", action(ACTION_MERGE, 1)).build())
            .addAction(Notification.Action.Builder(null, "見送り", action(ACTION_SKIP, 2)).build())
            .setAutoCancel(true).build())
    }

    /** 通知の「マージ」から呼ぶ。まとめて 1 つのコミットにして取り込む。 */
    suspend fun merge(number: Int): String = withContext(Dispatchers.IO) {
        val auth = runCatching { token()?.takeIf { it.isNotBlank() } }.getOrNull() ?: return@withContext "GitHub が連携されていません"
        runCatching {
            http.newCall(Request.Builder().url("https://api.github.com/repos/${TaskInbox.REPO}/pulls/$number/merge")
                .header("Accept", "application/vnd.github+json").header("Authorization", "Bearer $auth")
                .put("""{"merge_method":"squash"}""".toRequestBody("application/json".toMediaType())).build())
                .execute().use { r -> if (r.isSuccessful) "PR #$number をマージしました" else "マージできませんでした（${r.code}）: ${r.body?.string().orEmpty().take(200)}" }
        }.getOrElse { "マージできませんでした: ${it.message}" }
    }

    fun result(number: Int, text: String) = notify(number * 7 + 3, "PR #$number", text, null)

    private fun get(auth: String, path: String): String? = runCatching {
        http.newCall(Request.Builder().url("https://api.github.com$path").header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer $auth").get().build()).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
    }.getOrNull()

    companion object {
        const val MAX_FIX_ROUNDS = 2
        const val ACTION_MERGE = "com.androidharness.app.PR_MERGE"
        const val ACTION_SKIP = "com.androidharness.app.PR_SKIP"
        const val EXTRA_PR = "pr"
        fun mergeNotificationId(number: Int) = 0x6500 + (number and 0xFF)
    }
}

class MergeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val number = intent.getIntExtra(Supervision.EXTRA_PR, -1).takeIf { it > 0 } ?: return
        context.getSystemService(NotificationManager::class.java)?.cancel(Supervision.mergeNotificationId(number))
        if (intent.action != Supervision.ACTION_MERGE) return
        val sup = (context.applicationContext as? HarnessApp)?.container?.supervision ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val r = sup.merge(number)
                runCatching { Decisions.record("プルリクエストのマージ", "マージ", listOf("見送り"), "利用者が通知で選んだ（自動レビューは承認）",
                    "PR #$number", validDays = 3650, subject = "PR$number") }
                sup.result(number, r)
            } finally { pending.finish() }
        }
    }
}

/**
 * ③ 私（Claude）を通さずに目標を渡す（12/17）。普通のチャットで利用者が目標を伝えると、チャットの AI がこの道具で
 * 目標と最後の確認の案を登録する。確認の案は通知で利用者が承認するまで動かない（AI が甘い確認を書く不正を防ぐ）。
 */
class ProposeGoalTool(private val dao: HarnessDao, private val context: Context) : Tool {
    override val name = "propose_goal"
    override val description = "Register a goal for the harness to work on autonomously, with the final acceptance checks. " +
        "The user must approve the checks in a notification before work starts. Write checks that prove the goal is really met " +
        "(prefer command checks that run the result with concrete inputs and expected outputs). " +
        "check types: file_exists{path}, file_contains{path,text}, command{command,text?} (runs in a copy of the workspace)."
    override val parametersSchema = Schema.obj(mapOf(
        "title" to Schema.string("Short goal title"),
        "purpose" to Schema.string("What to build or do, in detail, in Japanese"),
        "completion_condition" to Schema.string("When the goal counts as done"),
        "checks" to Schema.array(Schema.obj(mapOf(
            "type" to Schema.string("file_exists, file_contains or command"),
            "path" to Schema.string("File path (file checks)"),
            "text" to Schema.string("Text that must appear"),
            "command" to Schema.string("Command (command checks)"),
        ), required = listOf("type")), "1-6 acceptance checks"),
        "plan_approval" to Schema.boolean("Also ask the user to approve the subtask plan"),
    ), required = listOf("title", "purpose", "completion_condition", "checks"))
    override val isReadOnly = false

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        fun s(k: String) = args[k]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val checks = (args["checks"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.take(6)
        if (s("title").isEmpty() || s("purpose").isEmpty() || checks.isEmpty()) throw ToolFailure("title, purpose and at least one check are required.")
        if (checks.any { (it["type"] as? JsonPrimitive)?.contentOrNull !in setOf("file_exists", "file_contains", "command") })
            throw ToolFailure("check type must be file_exists, file_contains or command.")
        if (dao.getWorkTask(TaskInbox.DEFAULT_PARENT) == null) throw ToolFailure("The master plan task is missing.")
        val id = "goal-" + java.util.UUID.randomUUID().toString().take(8)
        val verification = buildJsonObject {
            put("checks", JsonArray(checks))
            if (args["plan_approval"]?.jsonPrimitive?.contentOrNull == "true") put("planApproval", true)
        }
        val now = System.currentTimeMillis()
        dao.insertWorkTaskIfAbsent(WorkTaskEntity(
            id = id, parentId = TaskInbox.DEFAULT_PARENT, phase = 9, title = s("title").take(90), purpose = s("purpose"),
            completionCondition = s("completion_condition"), verificationMethod = verification.toString(),
            progressState = WorkTimelineRepository.TASK_STATE_AWAITING_CHECK_APPROVAL, dependsOn = null, createdAt = now, updatedAt = now,
        ))
        val p = context.getSharedPreferences(TaskInbox.PREFS, Context.MODE_PRIVATE)
        p.edit().putStringSet(TaskInbox.KEY_IDS, p.getStringSet(TaskInbox.KEY_IDS, emptySet()).orEmpty() + id).apply()
        GoalApproval.post(context, id, s("title"), checks)
        return ToolResult(true, "Registered goal $id. It starts after the user approves the checks in the notification.")
    }
}

object GoalApproval {
    const val ACTION_APPROVE = "com.androidharness.app.GOAL_APPROVE"
    const val ACTION_REJECT = "com.androidharness.app.GOAL_REJECT"
    const val EXTRA_ID = "goalId"
    /** 通知の本文を押したときに MainActivity へ渡す、詳しく見る目標の id（12/19：本文を押しても何も起きなかった）。 */
    const val EXTRA_REVIEW = "goal_review_id"
    fun notificationId(id: String) = 0x5800 + (id.hashCode() and 0xFFF)

    fun post(context: Context, id: String, title: String, checks: List<JsonObject>, purpose: String = "") {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        RunResultNotifications.createChannels(context, nm)
        fun action(act: String, code: Int) = PendingIntent.getBroadcast(context, id.hashCode() * 4 + code,
            Intent(context, GoalApprovalReceiver::class.java).setAction(act).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun c(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val text = (if (purpose.isNotBlank()) "目標「$title」\n内容：${purpose.take(400)}\n\n完了の確認：\n" else "目標「$title」の完了の確認：\n") +
            checks.joinToString("\n") { o ->
            when (c(o, "type")) {
                "file_exists" -> "・${c(o, "path")} がある"
                "file_contains" -> "・${c(o, "path")} に「${c(o, "text")}」がある"
                else -> "・コマンド「${c(o, "command").take(120)}」が成功" + c(o, "text").takeIf { it.isNotBlank() }?.let { "し、出力に「$it」" }.orEmpty()
            }
        } + "\nこの確認で完了とみなしてよければ承認してください。"
        nm.notify(notificationId(id), Notification.Builder(context, AgentService.RESULTS_CHANNEL_ID)
            .setContentTitle("目標の確認の承認をお願いします").setContentText(text.replace('\n', ' ').take(180))
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentIntent(PendingIntent.getActivity(context, id.hashCode() * 4 + 3,
                Intent(context, com.androidharness.app.MainActivity::class.java).putExtra(EXTRA_REVIEW, id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .addAction(Notification.Action.Builder(null, "承認", action(ACTION_APPROVE, 1)).build())
            .addAction(Notification.Action.Builder(null, "却下", action(ACTION_REJECT, 2)).build())
            .setAutoCancel(true).build())
    }
}

class GoalApprovalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(GoalApproval.EXTRA_ID) ?: return
        val repo = (context.applicationContext as? HarnessApp)?.container?.workTimeline ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val task = repo.getWorkTask(id)
                if (task?.progressState == WorkTimelineRepository.TASK_STATE_AWAITING_CHECK_APPROVAL) {
                    repo.updateWorkTaskProgress(id,
                        if (intent.action == GoalApproval.ACTION_APPROVE) WorkTimelineRepository.TASK_STATE_NOT_STARTED
                        else WorkTimelineRepository.TASK_STATE_REJECTED)
                    val ok = intent.action == GoalApproval.ACTION_APPROVE
                    runCatching { Decisions.record("目標の確認の承認", if (ok) "承認" else "却下", listOf(if (ok) "却下" else "承認"),
                        "利用者が通知で選んだ", "目標「${task.title.take(60)}」の確認の方法", validDays = 3650, subject = id) }
                }
                context.getSystemService(NotificationManager::class.java)?.cancel(GoalApproval.notificationId(id))
                ResumptionWorker.scheduleNow(context)
            } finally { pending.finish() }
        }
    }
}
