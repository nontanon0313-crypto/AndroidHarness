package com.androidharness.app.automation

import android.app.Notification
import kotlinx.coroutines.launch
import android.app.NotificationManager
import android.content.Context
import android.os.StatFs
import com.androidharness.app.HarnessApp
import com.androidharness.app.R
import com.androidharness.app.AgentService
import com.androidharness.app.RunResultNotifications
import com.androidharness.app.data.WorkTimelineRepository
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 見ていないときも止まらずに進めるための見回り（12/18 利用者の決定）。15 分ごとの作業者から呼ぶ。
 *
 * 1. 止まりの検知と自動の立て直し（通知はしない）
 *    - 「進行中」なのに [STALL_MINUTES] 分、会話に何も増えていない作業は、止めて「中断」に戻し、自動再開に任せる。
 *    - 再開できるタスクがあるのに、自動再開が [RESUME_LATE_MINUTES] 分動いていなければ、すぐ動かす。
 *    - 15 分ごとの見回りの間隔が大きく空いたら（省電力で待たされた）、その長さを記録する。
 * 2. 利用者でなければ直せない問題だけ通知する（同じ種類は 1 日 1 回）
 *    - 結果の書き戻しが認証で拒まれる（GitHub の権限・期限切れ）。
 *    - あるモデル提供元のどのモデルも認証の誤り（401・403）で使えない（キーの無効・期限切れ）。
 *    - 端末の空き容量が [MIN_FREE_MB] MB 未満。
 * 3. 1 日 1 回の掃除（使われないものを溜めない）
 *    - 廃止して [RETIRED_KEEP_DAYS] 日たった知識、作って [UNUSED_KEEP_DAYS] 日たっても一度も使われない知識を消す。
 *    - 終わったタスクの「入れた知識」の控え、振り返りのやり直し回数の控え、[DIAG_KEEP_DAYS] 日より古い診断ファイルを消す。
 */
class Housekeeping(private val app: HarnessApp) {
    private val context: Context get() = app
    private fun prefs() = context.getSharedPreferences("housekeeping", Context.MODE_PRIVATE)

    suspend fun tick() {
        val now = System.currentTimeMillis()
        val p = prefs()
        val last = p.getLong(KEY_LAST_TICK, 0L)
        if (last > 0 && now - last > GAP_NOTE_MINUTES * 60_000L) note("見回りの間隔が ${(now - last) / 60_000} 分空いた（省電力で待たされた可能性）")
        p.edit().putLong(KEY_LAST_TICK, now).apply()
        // 12/22 定期点検：呼び出し元の作業者が止められた取り消し（Job was cancelled）まで誤りとして記録し、
        // 1 日に十数件の雑音になっていた。取り消しは記録せずそのまま投げ直す。
        runCatching { recoverStalls(now) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; note("止まりの検知で誤り: ${it.message}") }
        runCatching { checkNeedsUser(now) }
        runCatching { watchQuota(now) }
        // 12/20：自分の問題に自分で気づく（同じ原因の失敗・高い失敗率・トークンの使いすぎ・手が止まっている）。
        runCatching { SelfDiagnosis(app).tick(now) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; note("自己診断で誤り: ${it.message}") }
        if (now - p.getLong(KEY_LAST_CLEAN, 0L) > 24 * 60 * 60_000L) {
            runCatching { clean(now) }.onSuccess { p.edit().putLong(KEY_LAST_CLEAN, now).putString(KEY_CLEAN_SUMMARY, it).apply() }
        }
    }

    private suspend fun recoverStalls(now: Long) {
        val c = app.container
        val dao = c.dao
        val tasks = dao.getAllWorkTasks()
        for (t in tasks.filter { it.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS && it.sessionId != null }) {
            val sid = t.sessionId ?: continue
            // 子タスクの終わりを待っている親は、会話が増えなくて当然なので対象外。
            if (tasks.any { it.parentId == t.id && it.progressState !in setOf(WorkTimelineRepository.TASK_STATE_COMPLETED,
                    WorkTimelineRepository.TASK_STATE_FAILED, WorkTimelineRepository.TASK_STATE_REJECTED) }) continue
            val lastMsg = runCatching { dao.messages(sid).maxOfOrNull { it.createdAt } }.getOrNull() ?: t.updatedAt
            val idle = now - maxOf(lastMsg, t.updatedAt)
            if (idle < STALL_MINUTES * 60_000L) continue
            runCatching { c.runManager.stop(sid) }
            c.workTimeline.setWorkTaskInterruptionReason(t.id, "長く進まなかったため止めて再開（${idle / 60_000} 分、会話の増加なし）")
            c.workTimeline.updateWorkTaskProgress(t.id, WorkTimelineRepository.TASK_STATE_PAUSED)
            note("「${t.title.take(40)}」が ${idle / 60_000} 分進まず、止めて中断に戻した")
        }
        // 12/20：前の版で「使用量の上限→利用者の判断待ち」のまま止まった作業は、新しい決まり（6 時間あけて自動で続ける）に移す。
        for (t in tasks.filter { it.progressState == WorkTimelineRepository.TASK_STATE_PAUSED && it.retryAfter == Long.MAX_VALUE &&
                it.interruptionReason.orEmpty().contains("使用量の上限に達しました") }) {
            val p = context.getSharedPreferences("budget_resumes", Context.MODE_PRIVATE)
            p.edit().putInt(t.id, p.getInt(t.id, 0) + 1).apply()
            c.workTimeline.setWorkTaskInterruptionReason(t.id, "使用量の上限で止まっていたので、自動で続けます（判断待ちをやめた）")
            c.workTimeline.setWorkTaskRetryAfter(t.id, now)
            note("「${t.title.take(40)}」：使用量の上限の判断待ちをやめ、自動で続ける")
        }
        // 01/01 利用者「そんな確認通知は来ていない。Gitの操作は指示した通りのエージェントのみが有効である。ほかも同様」：
        // 自動の作業が出した判断待ち（git の操作・指定の確認コマンド・時刻の門番）は、利用者に届いておらず、答えは既に決まりにある。
        // 判断待ちのまま止めず、決まりのとおりに進めさせる（git は判定側の git_* だけが行う・確認と門番は決まりのまま）。
        for (t in tasks.filter { com.androidharness.app.agent.UserDecisionGate.isWaiting(it) && it.phase != null }) {
            c.workTimeline.setWorkTaskInterruptionReason(t.id, com.androidharness.app.agent.UserDecisionGate.resumedReason(t.interruptionReason,
                "答えは決まりにあります。git の操作は判定側の git_* の道具だけが行い、実行用の作業場所では使えません。確認のコマンドと時刻の門番は決まりのとおりです。決まりの範囲で進め、決まりで進められないときは、試したことと理由を書いて終えてください。"))
            c.workTimeline.setWorkTaskRetryAfter(t.id, now)
            com.androidharness.app.automation.FeatureUsage.hit("userWaitRuleResumed")
            note("「${t.title.take(40)}」：判断待ちの答えは決まりにあるので、決まりのとおり続ける")
        }
        // 12/22：前の版の「6 時間後に自動で続けます」で待っている作業は、新しい決まり（30 分後に別のモデル）に縮める。
        for (t in tasks.filter { it.progressState == WorkTimelineRepository.TASK_STATE_PAUSED && (it.retryAfter ?: 0L) > now + 30 * 60_000L &&
                it.retryAfter != Long.MAX_VALUE && it.interruptionReason.orEmpty().contains("6 時間後に自動で続けます") }) {
            c.workTimeline.setWorkTaskInterruptionReason(t.id, t.interruptionReason.orEmpty().replace("6 時間後に自動で続けます", "待ち時間を縮めて続けます"))
            c.workTimeline.setWorkTaskRetryAfter(t.id, now)
            note("「${t.title.take(40)}」：使用量の上限の 6 時間待ちをやめ、すぐ続ける")
        }
        val resumable = tasks.any { it.phase != null && it.progressState in setOf(WorkTimelineRepository.TASK_STATE_NOT_STARTED,
            WorkTimelineRepository.TASK_STATE_PAUSED) && (it.retryAfter == null || it.retryAfter <= now) }
        val lastResume = context.getSharedPreferences("resumption_worker", Context.MODE_PRIVATE).getLong("last_run", 0L)
        if (resumable && now - lastResume > RESUME_LATE_MINUTES * 60_000L) {
            ResumptionWorker.scheduleNow(context)
            note("再開できるタスクがあるのに自動再開が ${(now - lastResume) / 60_000} 分動いていなかったので、すぐ動かした")
        }
    }

    private fun checkNeedsUser(now: Long) {
        val reporterErr = app.container.resultsReporter.lastError.orEmpty()
        if (Regex("→ (401|403)").containsMatchIn(reporterErr))
            needsUser("github", "結果の書き戻しが GitHub に拒まれています", "GitHub の連携（トークンの権限・期限）を確認してください。\n$reporterErr")
        val probes = app.container.modelScout.lastResults()
        probes.groupBy { it.provider }.forEach { (provider, list) ->
            if (list.isNotEmpty() && list.all { !it.ok && Regex("^(401|403)").containsMatchIn(it.error.orEmpty()) })
                needsUser("auth-$provider", "$provider のキーが使えません", "$provider のどのモデルも認証の誤りで使えません。キーの再設定が必要です。\n" +
                    list.first().error.orEmpty().take(300))
        }
        val freeMb = runCatching { StatFs(context.filesDir.path).availableBytes / (1024 * 1024) }.getOrDefault(Long.MAX_VALUE)
        if (freeMb < MIN_FREE_MB) needsUser("disk", "端末の空き容量が少なくなっています", "空きが ${freeMb} MB です。作業を続けるには空きが必要です。")
    }

    /**
     * 使えるトークンが尽きたら、新しく使えるモデルを探す（12/20 利用者）。
     * 直近 1 時間に「全部が上限」が 3 回以上あれば、モデル選び（試験つき）をすぐやり直す（1 時間に 1 回まで）。
     * 設定済みの提供元の一覧は日々変わる（新しい無料モデル・上限の戻ったモデル）ので、それを拾う。鍵の要らない組み込みの無料も回す。
     * 選び直しても使えるモデルが 1 つも無く、それが 6 時間続いたら、新しい提供元のキーの登録が要る＝利用者にしかできないので通知する。
     */
    @Suppress("UNUSED_PARAMETER")
    private suspend fun watchQuota(now: Long) {
        // 12/22：利用者が提供元を追加・変更したら、次の見回り（15 分以内）で全モデルを試す。
        if (app.container.modelScout.providersChanged()) {
            // 12/23：点検は数分〜十数分かかるので、見回りの中で待たずに裏で動かす（同時には 1 つだけ：ModelScout の lock）。
            background { val r = runCatching { app.container.modelScout.run() }.getOrElse { "失敗: ${it.message}" }
                note("提供元が追加・変更されたので、まだ試していないモデルを試した：${r.take(160)}") }
            return
        }
        // 12/23 利用者：使えるモデルを探し直す点検はしない（上限は作業中の休ませる仕組み ModelCooldown が扱う）。
        // 12/31：ただし 1 日の上限の戻りより長く休ませたモデルは、本当に使えないかを 1 日 1 回確かめる（ModelScout.recheckBenched）。
        background { val n = runCatching { app.container.modelScout.recheckBenched(now) }.getOrDefault(0)
            if (n > 0) note("長く休ませていたモデル $n 個が試して使えたので、休みを解いた") }
    }

    private fun background(block: suspend () -> Unit) {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob()).launch { block() }
    }

    /** 利用者が対応しなければ直らない問題だけを通知する。同じ種類は 1 日 1 回。 */
    private fun needsUser(kind: String, title: String, text: String) {
        val p = prefs()
        val key = "notified_$kind"
        val now = System.currentTimeMillis()
        if (now - p.getLong(key, 0L) < 24 * 60 * 60_000L) return
        p.edit().putLong(key, now).apply()
        note("要対応の通知: $title")
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        RunResultNotifications.createChannels(context, nm)
        nm.notify(0x6A00 + (kind.hashCode() and 0xFF), Notification.Builder(context, AgentService.RESULTS_CHANNEL_ID)
            .setContentTitle(title).setContentText(text.replace('\n', ' ').take(180))
            .setStyle(Notification.BigTextStyle().bigText(text.take(2000)))
            .setSmallIcon(R.drawable.ic_launcher_monochrome).setAutoCancel(true)
            .setContentIntent(NotificationTaps.open(context, NotificationTaps.OPEN_APP, 0x6B00 + (kind.hashCode() and 0xFF))).build())
    }

    private suspend fun clean(now: Long): String {
        val dao = app.container.dao
        var removedK = 0
        for (k in dao.allKnowledge(5000)) {
            if (k.status != "RETIRED" && k.type != Decisions.TYPE && k.validUntil != null && now - k.validUntil > UNUSED_KEEP_DAYS * DAY) {
                // 期限が切れて 30 日たっても確かめ直されなかった知識は廃止（元の経験の記録は残る）。
                dao.upsertKnowledge(k.copy(status = "RETIRED", updatedAt = now)); continue
            }
            val old = when {
                k.status == "RETIRED" -> now - k.updatedAt > RETIRED_KEEP_DAYS * DAY
                k.uses == 0 && k.status != "RETIRED" -> now - k.createdAt > UNUSED_KEEP_DAYS * DAY
                else -> false
            }
            if (old) { dao.deleteKnowledge(k.id); removedK++ }
        }
        val finished = dao.getAllWorkTasks().filter { it.progressState in setOf(WorkTimelineRepository.TASK_STATE_COMPLETED,
            WorkTimelineRepository.TASK_STATE_FAILED) && now - it.updatedAt > 7 * DAY }.map { it.id }.toSet()
        val used = context.getSharedPreferences("knowledge_used", Context.MODE_PRIVATE)
        val usedKeys = used.all.keys.filter { it in finished }
        used.edit().apply { usedKeys.forEach { remove(it) } }.apply()
        val learner = context.getSharedPreferences("learner", Context.MODE_PRIVATE)
        val tries = learner.all.keys.filter { it.startsWith("tries_") }
        learner.edit().apply { tries.forEach { remove(it) }; remove("done"); remove("done_v2") }.apply()
        var files = 0
        java.io.File(context.filesDir, "diagnostics").walkBottomUp().filter { it.isFile && now - it.lastModified() > DIAG_KEEP_DAYS * DAY }
            .forEach { if (it.delete()) files++ }
        val summary = "知識 $removedK 件・知識の控え ${usedKeys.size} 件・やり直しの控え ${tries.size} 件・診断ファイル $files 件を削除"
        note("掃除: $summary")
        return summary
    }

    private fun note(text: String) {
        val p = prefs()
        val list = p.getString(KEY_NOTES, "").orEmpty().split('\n').filter { it.isNotBlank() }
        val line = "${java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN).format(java.util.Date())} $text"
        p.edit().putString(KEY_NOTES, (list + line).takeLast(30).joinToString("\n")).apply()
    }

    /** 書き戻しに入れる見回りの状況。 */
    fun health() = buildJsonObject {
        val p = prefs()
        put("lastTick", p.getLong(KEY_LAST_TICK, 0L))
        put("lastClean", p.getLong(KEY_LAST_CLEAN, 0L))
        p.getString(KEY_CLEAN_SUMMARY, null)?.let { put("cleanSummary", it) }
        put("notes", JsonArray(p.getString(KEY_NOTES, "").orEmpty().split('\n').filter { it.isNotBlank() }.map { JsonPrimitive(it) }))
    }

    companion object {
        const val STALL_MINUTES = 45L
        const val RESUME_LATE_MINUTES = 20L
        const val GAP_NOTE_MINUTES = 40L
        const val MIN_FREE_MB = 500L
        const val RETIRED_KEEP_DAYS = 7L
        const val UNUSED_KEEP_DAYS = 30L
        const val DIAG_KEEP_DAYS = 14L
        private const val DAY = 24 * 60 * 60_000L
        private const val KEY_LAST_TICK = "last_tick"
        private const val KEY_LAST_CLEAN = "last_clean"
        private const val KEY_CLEAN_SUMMARY = "clean_summary"
        private const val KEY_NOTES = "notes"
    }
}
