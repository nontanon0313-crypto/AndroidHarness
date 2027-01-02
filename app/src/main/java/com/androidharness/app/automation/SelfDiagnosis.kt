package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.HarnessApp
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.TaskMetaEntity
import com.androidharness.app.data.db.WorkTaskEntity

/**
 * 自分の問題に自分で気づく（12/20 利用者：「自己改善はとても重要」「長時間作業が停止しているのはおかしい」）。
 * 15 分ごとの見回りから呼ぶ。決まった計算だけで異常を見つけ（モデル不要）、見つけたら自己診断の作業を作る。
 *
 * 見つける異常：
 * - 同じ原因の失敗が 6 時間に 2 件以上（例：output_loop_aborted・許可外の切り替え先）
 * - 自分で作った作業の失敗率が 12 時間で 50% 以上（3 件以上）
 * - 1 件で 100 万トークンを超えた作業
 * - 承認済みの目標があるのに、動ける作業が 60 分以上 1 件も無い（手が止まっている）→ すぐ発見をやり直す
 *
 * 自己診断の作業（IMPROVEMENT、長期目標の下、承認なし）は、失敗の記録と作業の流れの抜粋を添えて、
 * 原因・対策・プログラムの提案を self-diagnosis-*.md に書かせる。ハーネス本体を直す必要があれば、
 * ai/ ブランチへのプルリクエストまで（取り込みは自動レビュー＋利用者のマージ）。同じ原因は 1 日 1 回まで。
 */
class SelfDiagnosis(private val app: HarnessApp) {
    private val context: Context get() = app
    private fun prefs() = context.getSharedPreferences("self_diagnosis", Context.MODE_PRIVATE)

    suspend fun tick(now: Long = System.currentTimeMillis()) {
        val dao = app.container.dao
        val tasks = dao.getAllWorkTasks()
        val goal = tasks.firstOrNull { it.id == Discovery.LONG_GOAL_ID } ?: return
        val auto = tasks.filter { t -> t.phase != null && dao.taskMeta(t.id)?.origin in setOf("DISCOVERY", "SELFDIAG") }

        // 手が止まっている：動ける作業が無い
        // 長く待つ中断だけなら動ける作業は無いとみなす（12/21：60 分→20 分）。
        val active = tasks.any { Discovery.readySoon(it, now) }
        if (!active) {
            val since = prefs().getLong("idle_since", 0L).takeIf { it > 0 } ?: now.also { prefs().edit().putLong("idle_since", it).apply() }
            if (now - since > 20 * 60_000L && now - prefs().getLong("idle_kick", 0L) > 20 * 60_000L) {
                prefs().edit().putLong("idle_kick", now).apply()
                Discovery(app).run { note("手が止まっている（動ける作業が ${(now - since) / 60_000} 分ない）ので発見をやり直す"); maybeRun(force = true) }
            }
        } else prefs().edit().remove("idle_since").apply()
        // 止まっている時間を測る（15 分ごとの見回りで、動ける作業が無かった時間を足す。日ごとに分けて 7 日分）。
        recordIdle(now, !active)
        // マルチタスクの効果を測る（課題 K）：見回りごとに、動いている作業の数と、使っている提供元の数を記録する。
        runCatching {
            val running = tasks.filter { it.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS && it.phase != null }
            val providers = running.mapNotNull { t -> t.sessionId?.let { sid -> app.container.runManager.controls.flow(sid).value.provider?.id } }.toSet()
            val day = java.text.SimpleDateFormat("MM/dd", java.util.Locale.JAPAN).format(java.util.Date(now))
            val p = prefs()
            // 12/31 先に効率 E-1：「進行中」の平均 14.4（12/30）に対し、実行の記録の分の合計は 1 日 4,957 分（平均 3.4 件分）しかない。
            // 進行中のうち、実行（エージェントの回）が本当に動いている数と、その作業のモデルが休み中の数を数える（記録だけ）。
            val live = running.count { t -> runCatching { app.container.runManager.isRunning(t.sessionId) }.getOrDefault(false) }
            val cooled = running.count { t ->
                t.sessionId?.let { sid -> app.container.runManager.controls.flow(sid).value.provider }
                    ?.let { cfg -> runCatching { com.androidharness.app.llm.ModelCooldown.isCooling(cfg.id, cfg.model) }.getOrDefault(false) } == true
            }
            // 12/31 E-1b：実行が動いていない「進行中」が何を待っているかを数える（12/31 途中 進行中 15.9 に対し動いている 4.3・休み中 0.8。残りの 1 割強が不明）。
            val idle = running.filter { t -> runCatching { !app.container.runManager.isRunning(t.sessionId) }.getOrDefault(false) }.groupingBy { t ->
                when {
                    t.sessionId == null -> "会話なし"
                    runCatching { app.container.runManager.hasPendingFollowUp(t.sessionId ?: "") }.getOrDefault(false) -> "確認・後続の実行中"
                    (t.retryAfter ?: 0L) > now -> "再開の時刻待ち"
                    t.runState == "running" -> "実行中の印だけ"
                    else -> "印なし"
                }
            }.eachCount()
            val ed = p.edit()
            idle.forEach { (k, v) -> ed.putLong("conc_idle_${day}_$k", p.getLong("conc_idle_${day}_$k", 0L) + v) }
            ed.apply()
            val idleNote = idle.entries.sortedByDescending { it.value }.joinToString(" ") { "${it.key} ${it.value}" }.let { if (it.isEmpty()) "" else "（動いていない内訳 $it）" }
            p.edit().putLong("conc_live_sum_$day", p.getLong("conc_live_sum_$day", 0L) + live)
                .putLong("conc_cool_sum_$day", p.getLong("conc_cool_sum_$day", 0L) + cooled)
                // 12/31 03:32 E-1a：版を入れる前の見回りも n に入って平均が薄まっていた（0.2）ので、数えた回を別に持つ。
                .putLong("conc_live_n_$day", p.getLong("conc_live_n_$day", 0L) + 1)
                // 日の平均を待たずに毎時の点検で読めるよう、直近の見回りの値も残す（時刻・進行中・実行が動いている・モデルが休み中）。
                .putString("conc_last", "${java.text.SimpleDateFormat("HH:mm", java.util.Locale.JAPAN).format(java.util.Date(now))} 進行中 ${running.size}・実行が動いている $live・モデルが休み中 $cooled$idleNote").apply()
            p.edit().putLong("conc_n_$day", p.getLong("conc_n_$day", 0L) + 1)
                .putLong("conc_sum_$day", p.getLong("conc_sum_$day", 0L) + running.size)
                .putLong("prov_sum_$day", p.getLong("prov_sum_$day", 0L) + providers.size)
                .putLong("conc_max_$day", maxOf(p.getLong("conc_max_$day", 0L), running.size.toLong())).apply()
        }
        // 12/26 同時平均が上限より低い（24h 平均 12.9・最大 20）理由を分ける（記録だけ。動作は変えない）。
        // 12/27：再開の側は Prioritizer の runnable（依存先の完了待ちを除く）だけを始めるので、同じ集合で数える。
        runCatching {
            val plan = Prioritizer.plan(tasks, runCatching { dao.allTaskMeta() }.getOrDefault(emptyList()).associateBy { it.taskId }, now)
            val depWaiting = plan.blocked.count { !it.deadDependency && !it.cycle && it.task.phase != null &&
                it.task.progressState in com.androidharness.app.agent.WorkResumptionManager.RESUMABLE_STATES }
            recordSlots(tasks, now, plan.runnable.map { it.task.id }.toSet(), depWaiting)
        }

        // 失敗の原因ごとの件数
        val failed = auto.filter { it.progressState == WorkTimelineRepository.TASK_STATE_FAILED && now - it.updatedAt < 6 * 60 * 60_000L }
        val causes = mutableMapOf<String, MutableList<WorkTaskEntity>>()
        for (t in failed) {
            val msg = runCatching { dao.getErrorRecordsByTask(t.id) }.getOrDefault(emptyList()).lastOrNull()?.message.orEmpty()
            causes.getOrPut(cause(msg)) { mutableListOf() } += t
        }
        val findings = mutableListOf<Pair<String, List<WorkTaskEntity>>>()
        causes.filter { it.value.size >= 2 }.forEach { (c, ts) -> findings += "同じ原因の失敗が ${ts.size} 件（$c）" to ts }
        val recent = auto.filter { now - it.updatedAt < 12 * 60 * 60_000L && it.progressState in setOf(
            WorkTimelineRepository.TASK_STATE_COMPLETED, WorkTimelineRepository.TASK_STATE_FAILED) }
        val failRate = recent.count { it.progressState == WorkTimelineRepository.TASK_STATE_FAILED }.toDouble() / recent.size.coerceAtLeast(1)
        if (recent.size >= 3 && failRate >= 0.5) findings += "自分で作った作業の失敗率が ${(failRate * 100).toInt()}%（${recent.size} 件中）" to
            recent.filter { it.progressState == WorkTimelineRepository.TASK_STATE_FAILED }
        val heavy = runCatching { dao.recentExperiences(200) }.getOrDefault(emptyList()).filter { it.tokens > 1_000_000 && now - it.createdAt < 24 * 60 * 60_000L }
        if (heavy.isNotEmpty()) findings += "1 件で 100 万トークンを超えた作業が ${heavy.size} 件" to tasks.filter { t -> heavy.any { it.taskId == t.id } }

        for ((what, evidence) in findings) createDiagnosis(goal, what, evidence, now)
    }

    private fun recordIdle(now: Long, idle: Boolean) {
        val p = prefs()
        val last = p.getLong("idle_last_tick", 0L)
        p.edit().putLong("idle_last_tick", now).apply()
        if (!idle || last == 0L) return
        val minutes = ((now - last) / 60_000L).coerceAtMost(60L) // 見回りが省電力で遅れた分を全部は数えない（1 回 60 分まで）
        val day = java.text.SimpleDateFormat("MM/dd", java.util.Locale.JAPAN).format(java.util.Date(now))
        p.edit().putLong("idle_$day", p.getLong("idle_$day", 0L) + minutes).apply()
    }

    /**
     * 12/26：見回りごとに、同時実行の上限（[Discovery.limitFor]）と動いている作業の数の差（空き）を、理由ごとに日ごとに足す。
     * 再開の側（WorkResumptionManager.resumeInterruptedTasks）と同じ絞り込みで「すぐ始められる作業」を数える。
     * - none：始められる作業も、あとで再開する中断も無い（作業探しが足りない）
     * - retry：中断の再開待ち（retryAfter が先）だけが残っている
     * - ready：始められる作業があるのに空いている（同じファイルの作業が動いている・次の再開の回の前）
     * full は上限まで動いていた見回りの回数。
     */
    private fun recordSlots(tasks: List<WorkTaskEntity>, now: Long, runnableIds: Set<String>, depWaiting: Int) {
        val limit = Discovery.limitFor(context)
        val running = tasks.count { it.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS }
        val waitingParents = tasks.filter { it.progressState in com.androidharness.app.agent.WorkResumptionManager.ACTIVE_CHILD_STATES }
            .mapNotNull { it.parentId }.toSet()
        val resumable = tasks.filter { it.phase != null && it.progressState in com.androidharness.app.agent.WorkResumptionManager.RESUMABLE_STATES && it.id !in waitingParents }
        // 12/27：依存先の完了待ちの作業は再開の側が始めないので「始められる作業」に入れない（以前は入れていた）。
        val readyTasks = resumable.filter { (it.retryAfter == null || it.retryAfter <= now) && it.id in runnableIds }
        val ready = readyTasks.size
        val later = resumable.size - ready
        // 12/26 14:40：「始められる作業あり」の空きが平均 5.9 枠。再開の判定と同じく、動いている作業と同じファイルを扱う作業は
        // 始めないので、それだけが残っている空きを分ける（file）。残りは、再開の判定が最後に動いてからの分を足す（gap）。
        val busyFiles = tasks.filter { it.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS }
            .flatMap { com.androidharness.app.agent.TaskFiles.of(it) }.toSet()
        val readyFree = readyTasks.count { t -> com.androidharness.app.agent.TaskFiles.of(t).none { it in busyFiles } }
        val free = (limit - running).coerceAtLeast(0).toLong()
        val day = java.text.SimpleDateFormat("MM/dd", java.util.Locale.JAPAN).format(java.util.Date(now))
        val p = prefs()
        val key = when {
            free == 0L -> "slot_full_"
            readyFree > 0 -> "slot_ready_"
            ready > 0 -> "slot_file_"
            later > 0 -> "slot_retry_"
            else -> "slot_none_"
        }
        val e = p.edit().putLong("slot_n_$day", p.getLong("slot_n_$day", 0L) + 1)
            .putLong("slot_lim_$day", p.getLong("slot_lim_$day", 0L) + limit)
            .putLong("slot_dep_$day", p.getLong("slot_dep_$day", 0L) + depWaiting)
        // 12/28：上限がどの分かれで決まったか（[Discovery.limitReason]）。上限まで動いていた回も分けて数える。
        val why = Discovery.limitReason(context)
        e.putLong("slot_why_${why}_$day", p.getLong("slot_why_${why}_$day", 0L) + 1)
        if (free == 0L) e.putLong("slot_whyfull_${why}_$day", p.getLong("slot_whyfull_${why}_$day", 0L) + 1)
        if (key == "slot_full_") e.putLong("$key$day", p.getLong("$key$day", 0L) + 1)
        else if (key == "slot_ready_") {
            // 12/27：以前は空き全部を「始められる作業あり」に足していた（始められる作業 平均 1.8 件で空き 平均 8.8）。
            // 始められる作業の数までを ready に、残りは作業が無い側（同じファイル・再開待ち・作業なし）に分ける。
            val readyPart = minOf(free, readyFree.toLong())
            val restKey = when { ready > readyFree -> "slot_file_"; later > 0 -> "slot_retry_"; else -> "slot_none_" }
            e.putLong("$key$day", p.getLong("$key$day", 0L) + readyPart)
            if (free > readyPart) e.putLong("$restKey$day", p.getLong("$restKey$day", 0L) + (free - readyPart))
        } else e.putLong("$key$day", p.getLong("$key$day", 0L) + free)
        // 12/27 14:32 定期点検：「再開待ちだけ」の空き（12/27 平均 4.0 枠）は、再開の時刻待ち（retryAfter が先）と
        // 依存先の完了待ち（runnable でない）が混ざっていた。回数・件数・最短の時刻までの分・時刻待ちの理由を分けて数える（記録だけ）。
        if (key == "slot_retry_" || (key == "slot_ready_" && readyFree < free && ready <= readyFree && later > 0)) {
            val timer = resumable.filter { it.retryAfter != null && it.retryAfter > now }
            val depOnly = resumable.count { (it.retryAfter == null || it.retryAfter <= now) && it.id !in runnableIds }
            val soonest = timer.minOfOrNull { it.retryAfter!! }?.let { ((it - now) / 60_000L).coerceIn(0L, 120L) } ?: 0L
            e.putLong("slot_rtn_$day", p.getLong("slot_rtn_$day", 0L) + 1)
                .putLong("slot_rttimer_$day", p.getLong("slot_rttimer_$day", 0L) + timer.size)
                .putLong("slot_rtdep_$day", p.getLong("slot_rtdep_$day", 0L) + depOnly)
                .putLong("slot_rtsoon_$day", p.getLong("slot_rtsoon_$day", 0L) + soonest)
                .putString("slot_rtwhy_$day", SlotSkipNames.merge(p.getString("slot_rtwhy_$day", "").orEmpty(),
                    timer.map { SlotRetryWhy.key(it.interruptionReason) }))
        }
        if (key == "slot_ready_") {
            // 12/27：始められる作業があるのに空いている回が、プロセスの起動（インストール・再起動）から 10 分以内かを数える。
            val upMin = (android.os.SystemClock.uptimeMillis() - android.os.Process.getStartUptimeMillis()) / 60_000L
            if (upMin < 10) e.putLong("slot_readyboot_$day", p.getLong("slot_readyboot_$day", 0L) + 1)
            val lastRun = context.getSharedPreferences("resumption_worker", Context.MODE_PRIVATE).getLong("last_run", 0L)
            val gap = if (lastRun == 0L) 0L else ((now - lastRun) / 60_000L).coerceIn(0L, 60L)
            // 12/27 定期点検：再開の判定が今ロック待ち・途中か、直前の判定の所要と候補・開始の数（WorkResumptionManager.PassStats）。
            val ps = com.androidharness.app.agent.WorkResumptionManager.PassStats
            val wall = System.currentTimeMillis()
            when {
                ps.requestedAt > ps.startedAt -> e.putLong("slot_readylock_$day", p.getLong("slot_readylock_$day", 0L) + 1)
                ps.startedAt > ps.endedAt -> e.putLong("slot_readyinpass_$day", p.getLong("slot_readyinpass_$day", 0L) + 1)
                    .putLong("slot_readyinpasssec_$day", p.getLong("slot_readyinpasssec_$day", 0L) + ((wall - ps.startedAt) / 1000L).coerceIn(0L, 3600L))
                ps.endedAt > 0L -> e.putLong("slot_readydone_$day", p.getLong("slot_readydone_$day", 0L) + 1)
                    .putLong("slot_readydursec_$day", p.getLong("slot_readydursec_$day", 0L) + ((ps.endedAt - ps.startedAt) / 1000L).coerceIn(0L, 3600L))
                    .putLong("slot_readysince_$day", p.getLong("slot_readysince_$day", 0L) + ((wall - ps.endedAt) / 60_000L).coerceIn(0L, 60L))
                    .putLong("slot_readycand_$day", p.getLong("slot_readycand_$day", 0L) + ps.candidates)
                    .putLong("slot_readystarted_$day", p.getLong("slot_readystarted_$day", 0L) + ps.started)
                    .putLong("slot_readyprun_$day", p.getLong("slot_readyprun_$day", 0L) + ps.running)
                    .putLong("slot_skfile_$day", p.getLong("slot_skfile_$day", 0L) + ps.skipFile)
                    .putLong("slot_skfileself_$day", p.getLong("slot_skfileself_$day", 0L) + ps.skipFileSelf)
                    .putLong("slot_sklimit_$day", p.getLong("slot_sklimit_$day", 0L) + ps.skipLimit)
                    .putLong("slot_skresuming_$day", p.getLong("slot_skresuming_$day", 0L) + ps.skipResuming)
                    .putLong("slot_skpaused_$day", p.getLong("slot_skpaused_$day", 0L) + ps.skipPaused)
                    .putLong("slot_skcircuit_$day", p.getLong("slot_skcircuit_$day", 0L) + ps.skipCircuit)
                    .putLong("slot_skother_$day", p.getLong("slot_skother_$day", 0L) + ps.skipOther)
                    .putString("slot_sknames_$day", SlotSkipNames.merge(p.getString("slot_sknames_$day", "").orEmpty(), ps.busyNames))
                else -> e.putLong("slot_readynopass_$day", p.getLong("slot_readynopass_$day", 0L) + 1)
            }
            e.putLong("slot_readyn_$day", p.getLong("slot_readyn_$day", 0L) + 1)
                .putLong("slot_readytasks_$day", p.getLong("slot_readytasks_$day", 0L) + readyFree)
                .putLong("slot_gap_$day", p.getLong("slot_gap_$day", 0L) + gap)
        }
        e.apply()
    }

    /** 上限の決まり方の回数（[recordSlots]）。「・上限の理由 充電中 n（上限まで m）…」。記録が無い日は空文字。 */
    private fun limitWhyLine(day: String): String {
        val p = prefs()
        val names = listOf("charging" to "充電中", "chargingWarm" to "充電中・少し熱い", "battery50" to "電池 50% 以上", "batterylow" to "電池 50% 未満", "hot" to "高温", "unknown" to "不明")
        val parts = names.mapNotNull { (k, label) ->
            val n = p.getLong("slot_why_${k}_$day", 0L)
            if (n == 0L) null else "$label $n（上限まで ${p.getLong("slot_whyfull_${k}_$day", 0L)}）"
        }
        return if (parts.isEmpty()) "" else "・上限の理由 " + parts.joinToString(" ")
    }

    /** 日ごとの空きの内訳（[recordSlots]）。記録が無い日は空文字。 */
    private fun slotLine(day: String): String {
        val p = prefs()
        val n = p.getLong("slot_n_$day", 0L)
        if (n == 0L) return ""
        fun avg(k: String) = "%.1f".format(p.getLong("$k$day", 0L).toDouble() / n)
        return "・上限 平均 ${avg("slot_lim_")}・空き 平均（作業なし ${avg("slot_none_")}・再開待ちだけ ${avg("slot_retry_")}・" +
            "同じファイルの作業待ち ${avg("slot_file_")}・始められる作業あり ${avg("slot_ready_")}）・上限まで ${p.getLong("slot_full_$day", 0L)}/$n 回" +
            limitWhyLine(day) +
            p.getLong("slot_rtn_$day", 0L).let { rt ->
                if (rt == 0L) "" else "・再開待ちだけの回 $rt 回（時刻待ち 平均 ${"%.1f".format(p.getLong("slot_rttimer_$day", 0L).toDouble() / rt)} 件・" +
                    "最短の時刻まで 平均 ${p.getLong("slot_rtsoon_$day", 0L) / rt} 分・依存の完了待ち 平均 ${"%.1f".format(p.getLong("slot_rtdep_$day", 0L).toDouble() / rt)} 件" +
                    p.getString("slot_rtwhy_$day", "").orEmpty().let { if (it.isEmpty()) "" else "・時刻待ちの理由 $it" } + "）"
            } +
            p.getLong("slot_readyn_$day", 0L).let { rn ->
                if (rn == 0L) "" else "・始められる作業ありの回 $rn 回（作業 平均 ${"%.1f".format(p.getLong("slot_readytasks_$day", 0L).toDouble() / rn)} 件・" +
                    "再開の判定から 平均 ${"%.0f".format(p.getLong("slot_gap_$day", 0L).toDouble() / rn)} 分・" +
                    "起動から 10 分以内 ${p.getLong("slot_readyboot_$day", 0L)} 回・" +
                    "そのとき再開の判定が ロック待ち ${p.getLong("slot_readylock_$day", 0L)} 回・途中 ${p.getLong("slot_readyinpass_$day", 0L)} 回" +
                    p.getLong("slot_readyinpass_$day", 0L).let { ip -> if (ip == 0L) "" else "（経過 平均 ${p.getLong("slot_readyinpasssec_$day", 0L) / ip} 秒）" } +
                    "・このプロセスで未実行 ${p.getLong("slot_readynopass_$day", 0L)} 回" +
                    p.getLong("slot_readydone_$day", 0L).let { dn -> if (dn == 0L) "" else "・終わっていた ${dn} 回（所要 平均 ${p.getLong("slot_readydursec_$day", 0L) / dn} 秒・" +
                        "終わってから 平均 ${p.getLong("slot_readysince_$day", 0L) / dn} 分・候補 平均 ${"%.1f".format(p.getLong("slot_readycand_$day", 0L).toDouble() / dn)} 件・" +
                        "動いていた 平均 ${"%.1f".format(p.getLong("slot_readyprun_$day", 0L).toDouble() / dn)} 件・始めた 平均 ${"%.1f".format(p.getLong("slot_readystarted_$day", 0L).toDouble() / dn)} 件" +
                        "・始めなかった理由 計：同じファイル ${p.getLong("slot_skfile_$day", 0L)}（この回に始めた作業と ${p.getLong("slot_skfileself_$day", 0L)}）・" +
                        "上限 ${p.getLong("slot_sklimit_$day", 0L)}・再開中 ${p.getLong("slot_skresuming_$day", 0L)}・利用者の停止 ${p.getLong("slot_skpaused_$day", 0L)}・" +
                        "回数の上限 ${p.getLong("slot_skcircuit_$day", 0L)}・実行中/先送り/開始の失敗 ${p.getLong("slot_skother_$day", 0L)}" +
                        p.getString("slot_sknames_$day", "").orEmpty().let { if (it.isEmpty()) "" else "・重なったファイル $it" } + "）" } +
                    "）"
            } + "・依存の完了待ち 平均 ${avg("slot_dep_")} 件"
    }

    /**
     * 日ごとの効率（課題 K）：完了した作業の数・平均と最大の同時実行数・平均の提供元の数・初回合格率・成功 1 件あたりのトークン・
     * 止まっていた分数。日をまたいで比べ、並列を増やした前後で、速さだけでなく品質と消費も見る。
     */
    suspend fun efficiencyByDay(): List<String> {
        val p = prefs()
        val raw = runCatching { app.container.dao.recentExperiences(4000) }.getOrDefault(emptyList())
        val ex = raw.filter { it.outcome != "INFRA" }
        val fmt = java.text.SimpleDateFormat("MM/dd", java.util.Locale.JAPAN)
        val byDay = ex.groupBy { fmt.format(java.util.Date(it.createdAt)) }
        // 01/02：年をまたいだ並びと、読み込みの上限（4000 件）で途中から始まるいちばん古い日を外す。
        // 上限に届いたかは INFRA を除く前の件数で見る（除いた後で数えると 4000 未満になり、途中の 12/27 が出ていた）。
        val partial = if (raw.size >= 4000) raw.minByOrNull { it.createdAt }?.let { fmt.format(java.util.Date(it.createdAt)) } else null
        val newest = DayKeys.latest(byDay.keys)
        return DayKeys.recentFirst(byDay.keys).filter { it != partial }.take(7).map { day ->
            val es = byDay.getValue(day)
            val ok = es.count { it.outcome == "SUCCESS" }
            val first = es.count { it.outcome == "SUCCESS" && it.verifyPassedFirst }
            val n = p.getLong("conc_n_$day", 0L)
            val conc = if (n > 0) "%.1f".format(p.getLong("conc_sum_$day", 0L).toDouble() / n) else "－"
            val prov = if (n > 0) "%.1f".format(p.getLong("prov_sum_$day", 0L).toDouble() / n) else "－"
            // 12/31 E-1：進行中のうち実行が動いている数・モデルが休み中の数（記録の無い日は出さない）。
            val liveN = p.getLong("conc_live_n_$day", 0L).takeIf { it > 0 } ?: n
            val liveNote = if (liveN > 0 && p.contains("conc_live_sum_$day"))
                "（実行が動いている ${"%.1f".format(p.getLong("conc_live_sum_$day", 0L).toDouble() / liveN)}・モデルが休み中 ${"%.1f".format(p.getLong("conc_cool_sum_$day", 0L).toDouble() / liveN)}・数えた回 $liveN" +
                    p.all.keys.filter { it.startsWith("conc_idle_${day}_") }.map { it.removePrefix("conc_idle_${day}_") to p.getLong(it, 0L) }
                        .sortedByDescending { it.second }.joinToString(" ") { "${it.first} ${"%.1f".format(it.second.toDouble() / liveN)}" }.let { if (it.isEmpty()) "" else "・動いていない内訳 平均 $it" } +
                    (p.getString("conc_last", null)?.takeIf { day == newest }?.let { "・直近の見回り $it" } ?: "") + "）" else ""
            val (own, given) = es.partition { EfficiencyBreakdown.isOwn(it.taskId) }
            "$day 完了 $ok/${es.size}・初回合格 ${if (es.isEmpty()) 0 else first * 100 / es.size}%・同時 平均 $conc 最大 ${p.getLong("conc_max_$day", 0L)}$liveNote・" +
                "提供元 平均 $prov・成功 1 件 ${if (ok == 0) "－" else (es.sumOf { it.tokens } / ok / 1000).toString() + "k"} トークン・止まり ${p.getLong("idle_$day", 0L)} 分" + slotLine(day) +
                "・自分で作った作業 ${EfficiencyBreakdown.line(own)}・渡された作業 ${EfficiencyBreakdown.line(given)}" +
                EfficiencyBreakdown.givenByKind(given) +
                EfficiencyBreakdown.tokenSplit(es)
        }
    }

    /** 12/22：効率の悪化の原因を分けるため、モデル別（主に使ったモデル）の直近 3 日の成績。 */
    suspend fun efficiencyByModel(now: Long = System.currentTimeMillis()): List<String> {
        val ex = runCatching { app.container.dao.recentExperiences(4000) }.getOrDefault(emptyList())
            .filter { it.outcome != "INFRA" && now - it.createdAt < 3 * 24 * 60 * 60_000L }
        return ex.groupBy { EfficiencyBreakdown.mainModel(it.models) ?: "不明" }.entries.sortedByDescending { it.value.size }
            .map { (m, es) -> "$m ${EfficiencyBreakdown.line(es)}" }
    }

    /** 日ごとの「動ける作業が無かった」分数（新しい日から 7 日分）。 */
    fun idleByDay(): List<String> {
        val p = prefs()
        return p.all.keys.filter { Regex("idle_[0-9]{2}/[0-9]{2}").matches(it) }.map { it.removePrefix("idle_") }
            .let { DayKeys.recentFirst(it) }.take(7).map { "$it ${p.getLong("idle_$it", 0L)} 分" }
    }

    fun cause(msg: String): String = SelfDiagnosisCause.of(msg)

    private suspend fun createDiagnosis(goal: WorkTaskEntity, what: String, evidence: List<WorkTaskEntity>, now: Long) {
        val dao = app.container.dao
        val key = "diag_" + what.replace(Regex("[0-9]+"), "#").hashCode()
        if (now - prefs().getLong(key, 0L) < 24 * 60 * 60_000L) return
        val open = dao.getAllWorkTasks().any { it.id.startsWith("selfdiag-") && it.progressState !in Discovery.DONE }
        if (open) return // 端末の負荷：自己診断は同時に 1 件
        prefs().edit().putLong(key, now).apply()
        val id = "selfdiag-" + java.text.SimpleDateFormat("MMddHHmm", java.util.Locale.JAPAN).format(java.util.Date(now))
        val detail = buildString {
            for (t in evidence.take(4)) {
                val errs = runCatching { dao.getErrorRecordsByTask(t.id) }.getOrDefault(emptyList()).takeLast(3).joinToString(" / ") { it.message.take(200) }
                append("- 作業「").append(t.title.take(50)).append("」（").append(t.progressState).append("）\n  誤り：").append(KnowledgeBase.redact(errs).ifEmpty { "記録なし" }).append('\n')
                t.sessionId?.let { sid -> append("  作業の流れの終わり：\n").append(app.container.learner.traceOf(sid).lines().takeLast(8).joinToString("\n") { "    $it" }.take(1200)).append('\n') }
            }
        }.take(5000)
        val file = "self-diagnosis-$id.md"
        dao.insertWorkTaskIfAbsent(WorkTaskEntity(id = id, parentId = goal.id, phase = 9,
            title = "自己診断：$what",
            purpose = "見回りが異常を見つけました：$what。\n以下の記録から、なぜ起きたか（モデルの性質・作業の大きさ・ハーネスの仕組みのどれか）を確かめ、" +
                "ワークスペースの $file に「## 起きたこと」「## 原因」「## 対策（作業の進め方）」「## プログラムの提案」の見出しで書く。" +
                "ハーネス本体を直す必要があれば、提案に直す場所と理由を書く（本体への反映はプルリクエストと利用者のマージを通す）。\n\n$detail",
            completionCondition = "$file に原因と対策が書かれていること",
            verificationMethod = """{"checks":[{"type":"file_contains","path":"$file","text":"## 原因"},{"type":"file_contains","path":"$file","text":"## 対策"}]}""",
            progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED, dependsOn = null, createdAt = now, updatedAt = now))
        dao.upsertTaskMeta(TaskMetaEntity(id, "IMPROVEMENT", "SELFDIAG", 0.9, 0.8, 0.3, 0.1, Discovery.fingerprint(what), now))
        Discovery(app).note("自己診断：$what → 作業 $id を作った")
        ResumptionWorker.scheduleNow(context)
    }
}

object EfficiencyBreakdown {
    /** ハーネスが自分で作った作業か（発見・自己診断・振り返り・自分の変更のレビュー）。それ以外は利用者が渡した作業。 */
    fun isOwn(taskId: String): Boolean = listOf("auto-", "selfdiag-", "selfcheck-", "review-pr-").any { taskId.startsWith(it) }

    /** "名前=トークン/回, …" から最も多く使ったモデル。 */
    fun mainModel(models: String?): String? = models.orEmpty().split(',').mapNotNull { part ->
        val name = part.substringBefore('=').trim(); val tok = part.substringAfter('=', "").substringBefore('/').trim().toLongOrNull()
        if (name.isEmpty() || tok == null) null else name to tok
    }.maxByOrNull { it.second }?.first

    fun line(es: List<com.androidharness.app.data.db.ExperienceEntity>): String {
        if (es.isEmpty()) return "0 件"
        val ok = es.count { it.outcome == "SUCCESS" }
        val first = es.count { it.outcome == "SUCCESS" && it.verifyPassedFirst }
        return "完了 $ok/${es.size}・初回合格 ${first * 100 / es.size}%・成功 1 件 ${if (ok == 0) "－" else (es.sumOf { it.tokens } / ok / 1000).toString() + "k"}"
    }

    /**
     * 12/30 11:32 定期点検：段階 2 の確かめ方「渡された作業の 1 回目の合格 50% 以上」が 26% で一番遠いが、渡された作業が
     * 定期評価の問題・中期目標の完了確認・仮想世界の作業などのどれで落ちているかを数えていなかった。id の頭（最初の「-」の前）ごとに
     * 件数・初回合格・成功 1 件のトークンを件数の多い順に 5 つ出す（記録だけ）。
     */
    fun givenByKind(given: List<com.androidharness.app.data.db.ExperienceEntity>): String {
        if (given.isEmpty()) return ""
        val kinds = given.groupBy { it.taskId.substringBefore('-').ifBlank { "その他" } }.entries.sortedByDescending { it.value.size }.take(5)
        return "・渡された作業の内訳（" + kinds.joinToString(" ") { (k, xs) ->
            val ok = xs.count { it.outcome == "SUCCESS" }
            val first = xs.count { it.outcome == "SUCCESS" && it.verifyPassedFirst }
            "$k ${xs.size}件 初回 ${first * 100 / xs.size}% 成功 1 件 ${if (ok == 0) "－" else (xs.sumOf { it.tokens } / ok / 1000).toString() + "k"}"
        } + "）"
    }

    /**
     * 12/30 00:32 定期点検：成功 1 件のトークンが終わった 3 日で 1.3 倍（12/27 206k→12/29 267k）。モデルごとでもほぼ全部増えていて、
     * 作業が大きくなったのか、やり直し・失敗が増えたのかが記録で分けられなかったので、その日の内訳を出す（記録だけ）。
     * 合格 1 件の分母は同じ（成功の数）で、初回合格・やり直して合格・失敗のトークンが、それぞれ 1 件あたり何 k 分かを足し算で分ける。
     * 種類（category）ごとの成功 1 件のトークンも件数の多い順に 4 つ。
     */
    fun tokenSplit(es: List<com.androidharness.app.data.db.ExperienceEntity>): String {
        val ok = es.count { it.outcome == "SUCCESS" }
        if (ok == 0) return ""
        fun k(v: Long) = (v / ok / 1000).toString() + "k"
        val firstOk = es.filter { it.outcome == "SUCCESS" && it.verifyPassedFirst }
        val laterOk = es.filter { it.outcome == "SUCCESS" && !it.verifyPassedFirst }
        val fail = es.filter { it.outcome != "SUCCESS" }
        val per = { xs: List<com.androidharness.app.data.db.ExperienceEntity> -> if (xs.isEmpty()) "－" else (xs.sumOf { it.tokens } / xs.size / 1000).toString() + "k" }
        val cats = es.groupBy { it.category }.entries.sortedByDescending { it.value.size }.take(4).joinToString(" ") { (c, xs) ->
            val o = xs.count { it.outcome == "SUCCESS" }
            "$c ${if (o == 0) "－" else (xs.sumOf { it.tokens } / o / 1000).toString() + "k"}/${xs.size}件"
        }
        return "・トークンの内訳（合格 1 件あたり：初回合格の分 ${k(firstOk.sumOf { it.tokens })}・やり直した合格の分 ${k(laterOk.sumOf { it.tokens })}・失敗の分 ${k(fail.sumOf { it.tokens })}" +
            "／1 件の平均：初回合格 ${per(firstOk)} ${firstOk.size}件・やり直した合格 ${per(laterOk)} ${laterOk.size}件・失敗 ${per(fail)} ${fail.size}件" +
            "／種類ごと $cats）"
    }
}

object SelfDiagnosisCause {
    /** 失敗の文から原因の種類を取り出す（「回復できない停止: 」の後ろ。題名と数字は落とす）。 */
    fun of(msg: String): String = failFirst(msg.substringAfter("」: ").substringAfter("回復できない停止: "))
        .replace(Regex("[0-9]+"), "#").take(60).ifBlank { "理由不明" }

    /** 01/02：確かめの文が「合格: A / 不合格: B」の順だと 60 文字で切ると合格の項目だけが残り、落ちた理由が見えなかった。合格の項目を落として不合格から始める。 */
    fun failFirst(s: String): String {
        val f = s.indexOf("不合格: ")
        val p = s.indexOf("合格: ")
        return if (f > 0 && p in 0 until f) s.substring(0, p) + s.substring(f) else s
    }
}

/** 12/27：再開の判定で重なったファイル名を日ごとに数える（「名前:回数」を回数の多い順に 5 つまで）。 */
object SlotSkipNames {
    fun merge(stored: String, names: List<String>): String {
        val m = linkedMapOf<String, Long>()
        stored.split(' ').filter { ':' in it }.forEach { e -> m[e.substringBeforeLast(':')] = e.substringAfterLast(':').toLongOrNull() ?: 0L }
        names.forEach { m[it] = (m[it] ?: 0L) + 1 }
        return m.entries.sortedByDescending { it.value }.take(5).joinToString(" ") { "${it.key}:${it.value}" }
    }
}
