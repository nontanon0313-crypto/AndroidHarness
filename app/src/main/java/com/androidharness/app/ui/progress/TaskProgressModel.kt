package com.androidharness.app.ui.progress

import com.androidharness.app.agent.TaskFiles
import com.androidharness.app.data.WorkTimelineRepository as W
import com.androidharness.app.data.db.ErrorRecordEntity
import com.androidharness.app.data.db.ExperienceEntity
import com.androidharness.app.data.db.RunEventEntity
import com.androidharness.app.data.db.TaskMetaEntity
import com.androidharness.app.data.db.WorkTaskEntity

/**
 * タスクの進捗の画面（12/22 利用者：何がどこまで進んでいるか分からない）の計算。DB の記録から決まった計算だけで作り、AI は呼ばない。
 *
 * 進捗率：子を持たない作業（葉）だけを数える（親と子を二重に数えない）。完了した葉 ÷ 却下を除いた葉。
 * 件数による進捗で、作業の重さは考えない。完了は目的の達成を意味しない（目的の達成は評価の節で未検証）。
 * 見込み：過去の完了した作業の時間の中央値 × 残りの件数 × 作業あたりの試行 ÷ 並列の倍率。材料が足りなければ「未見積もり」。
 */
object TaskProgressModel {
    const val STALE_MIN = 60
    const val IDLE_RUNNABLE_MIN = 30
    const val MIN_SAMPLES = 5
    const val FINISHED_KEEP_MS = 24 * 60 * 60_000L

    data class Input(
        val now: Long,
        val tasks: List<WorkTaskEntity>,
        val metas: Map<String, TaskMetaEntity>,
        /** 実行の予定の順（既存の作業選び：getRunnableWorkTasks の並び）。 */
        val runnableOrder: List<String>,
        val runs: List<RunEventEntity>,
        val errors: List<ErrorRecordEntity>,
        val experiences: List<ExperienceEntity>,
        /** 実行中の作業 id → 使っているモデル。 */
        val liveModels: Map<String, String?> = emptyMap(),
    )

    data class Node(val task: WorkTaskEntity, val kind: String, val done: Int, val total: Int, val failed: Int, val children: List<Node>)

    data class Next(val task: WorkTaskEntity, val order: Int, val priority: Double, val blocker: String?, val plannedStart: Long?, val estMinutes: Double?)

    data class Stall(val task: WorkTaskEntity, val kind: String, val reason: String, val resumeWhen: String)

    data class Eta(val at: Long?, val basis: String)

    data class View(
        val total: Int, val done: Int, val running: Int, val notStarted: Int, val paused: Int, val failed: Int, val rejected: Int,
        val awaitingHuman: Int, val percent: Double?, val eta: Eta,
        val current: List<WorkTaskEntity>, val roots: List<Node>, val next: List<Next>, val stalls: List<Stall>,
    )

    fun kindOf(t: WorkTaskEntity, metas: Map<String, TaskMetaEntity>, hasChildren: Boolean): String =
        metas[t.id]?.kind ?: if (t.phase == null || hasChildren) "GOAL" else "TASK"

    fun isGoal(kind: String) = kind.startsWith("GOAL")

    fun priority(t: WorkTaskEntity, i: Input, goalIds: Set<String>): Double =
        com.androidharness.app.automation.Discovery.score(i.metas[t.id], t.parentId in goalIds)

    fun build(i: Input): View {
        val children = i.tasks.groupBy { it.parentId }
        val byId = i.tasks.associateBy { it.id }
        val leaves = i.tasks.filter { children[it.id].isNullOrEmpty() && !isGoal(kindOf(it, i.metas, false)) }
        val counted = leaves.filter { it.progressState != W.TASK_STATE_REJECTED }
        fun c(s: String) = counted.count { it.progressState == s }
        val awaiting = i.tasks.count { it.progressState == W.TASK_STATE_AWAITING_APPROVAL || it.progressState == W.TASK_STATE_AWAITING_CHECK_APPROVAL } +
            i.errors.filter { it.errorClass == "NEEDS_USER_DECISION" && it.resolvedAt == null }.mapNotNull { it.taskId }.toSet()
                .count { id -> byId[id]?.progressState !in setOf(W.TASK_STATE_COMPLETED, W.TASK_STATE_REJECTED) }
        val goalIds = i.tasks.filter { isGoal(kindOf(it, i.metas, !children[it.id].isNullOrEmpty())) }.map { it.id }.toSet()

        fun node(t: WorkTaskEntity, depth: Int): Node {
            val kids = if (depth > 6) emptyList() else children[t.id].orEmpty().sortedBy { it.createdAt }.map { node(it, depth + 1) }
            val leaf = kids.isEmpty()
            val counts = if (leaf) Triple(if (t.progressState == W.TASK_STATE_COMPLETED) 1 else 0, if (t.progressState == W.TASK_STATE_REJECTED) 0 else 1,
                if (t.progressState == W.TASK_STATE_FAILED) 1 else 0)
                else Triple(kids.sumOf { it.done }, kids.sumOf { it.total }, kids.sumOf { it.failed })
            return Node(t, kindOf(t, i.metas, !leaf), counts.first, counts.second, counts.third, kids)
        }
        // 01/01 利用者「色んなページに完了したタスクが残り続けている。削除契機が無いものがあるのでは？」：
        // 終わった（完了・却下・失敗）まま 24 時間たった枝は表示から外す（件数・進捗率の数え方は変えない）。
        val finished = setOf(W.TASK_STATE_COMPLETED, W.TASK_STATE_REJECTED, W.TASK_STATE_FAILED)
        fun live(n: Node): Boolean = n.task.progressState !in finished || i.now - n.task.updatedAt < FINISHED_KEEP_MS || n.children.any(::live)
        fun prune(n: Node): Node = n.copy(children = n.children.filter(::live).map(::prune))
        val roots = i.tasks.filter { it.parentId == null || it.parentId !in byId }.sortedBy { it.createdAt }.map { node(it, 0) }
            .filter { it.children.isNotEmpty() || it.task.phase != null }
            .filter(::live).map(::prune)

        val running = i.tasks.filter { it.progressState == W.TASK_STATE_IN_PROGRESS && !isGoal(kindOf(it, i.metas, !children[it.id].isNullOrEmpty())) }
        val busyFiles = running.flatMap { TaskFiles.of(it) }.toSet()
        val completedIds = i.tasks.filter { it.progressState == W.TASK_STATE_COMPLETED }.map { it.id }.toSet()
        fun deps(t: WorkTaskEntity) = t.dependsOn.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val estByCat = i.experiences.filter { it.outcome == "SUCCESS" }.groupBy { it.category }.mapValues { (_, v) -> v.map { it.minutes.toDouble() } }

        val waitingStates = setOf(W.TASK_STATE_NOT_STARTED, W.TASK_STATE_PAUSED)
        val next = i.runnableOrder.mapNotNull { byId[it] }
            .filter { it.progressState in waitingStates && it.phase != null && children[it.id].isNullOrEmpty() }
            .mapIndexed { idx, t ->
                val blocker = blocker(t, i.now, deps(t).filter { it !in completedIds }.mapNotNull { byId[it]?.title ?: it }, TaskFiles.of(t).any { it in busyFiles })
                val cat = com.androidharness.app.automation.ExperienceRecorder.categorize(t, emptySet())
                val est = estByCat[cat]?.takeIf { it.size >= 3 }?.sorted()?.let { it[it.size / 2] }
                Next(t, idx + 1, priority(t, i, goalIds), blocker, t.retryAfter?.takeIf { it > i.now && it != Long.MAX_VALUE }, est)
            }

        val stalls = mutableListOf<Stall>()
        for (t in running) if (i.now - t.updatedAt > STALE_MIN * 60_000L)
            stalls += Stall(t, "長時間更新なし", "${(i.now - t.updatedAt) / 60_000} 分、状態が変わっていない", "見回り（15 分ごと）が止まった実行を見つけて再開する")
        for (t in i.tasks.filter { it.progressState == W.TASK_STATE_AWAITING_APPROVAL || it.progressState == W.TASK_STATE_AWAITING_CHECK_APPROVAL })
            stalls += Stall(t, "利用者の承認待ち", t.progressState, "通知から承認または却下する")
        for (t in counted.filter { it.progressState in waitingStates }) {
            val open = deps(t).filter { it !in completedIds }
            if (open.isNotEmpty()) stalls += Stall(t, "先行作業待ち", open.joinToString("、") { byId[it]?.title?.take(30) ?: it }, "先行作業が完了すると始まる")
        }
        val errByTask = i.errors.filter { it.taskId != null }.groupBy { it.taskId!! }
        for ((id, es) in errByTask) {
            val t = byId[id] ?: continue
            if (t.progressState == W.TASK_STATE_COMPLETED || t.progressState == W.TASK_STATE_REJECTED) continue
            val same = es.groupBy { it.errorClass + "|" + com.androidharness.app.automation.SelfDiagnosisCause.of(it.message) }.maxByOrNull { it.value.size } ?: continue
            if (same.value.size >= 2) stalls += Stall(t, "同じ原因で失敗を繰り返す", "${same.value.size} 回：${same.value.first().message.take(80)}",
                "別のモデルで再開するか、作業探しが計画し直す")
        }
        val nextIds = next.filter { it.blocker == null }.map { it.task.id }.toSet()
        if (running.isEmpty()) for (t in counted.filter { it.id in nextIds && i.now - it.updatedAt > IDLE_RUNNABLE_MIN * 60_000L })
            stalls += Stall(t, "実行できるのに未着手", "${(i.now - t.updatedAt) / 60_000} 分、動いている作業が無いのに始まっていない", "次の見回りで始まるはず。続くなら不具合")

        return View(total = counted.size, done = c(W.TASK_STATE_COMPLETED), running = running.size, notStarted = c(W.TASK_STATE_NOT_STARTED),
            paused = c(W.TASK_STATE_PAUSED), failed = c(W.TASK_STATE_FAILED), rejected = leaves.size - counted.size, awaitingHuman = awaiting,
            percent = if (counted.isEmpty()) null else c(W.TASK_STATE_COMPLETED) * 100.0 / counted.size,
            eta = eta(i, counted.count { it.progressState !in setOf(W.TASK_STATE_COMPLETED, W.TASK_STATE_FAILED) }),
            current = running, roots = roots, next = next, stalls = stalls)
    }

    fun blocker(t: WorkTaskEntity, now: Long, openDeps: List<String>, fileBusy: Boolean): String? = when {
        openDeps.isNotEmpty() -> "先行作業待ち：" + openDeps.joinToString("、") { it.take(30) }
        t.retryAfter == Long.MAX_VALUE -> "止めてある（利用者の対応が必要）：" + t.interruptionReason.orEmpty().take(80)
        (t.retryAfter ?: 0L) > now -> "再開の時刻待ち：" + t.interruptionReason.orEmpty().take(80)
        fileBusy -> "同じファイルを直す作業が実行中"
        else -> null
    }

    /** 全体の見込み。材料が足りなければ時刻を出さない。 */
    fun eta(i: Input, remaining: Int): Eta {
        if (remaining == 0) return Eta(null, "残りの作業なし")
        val week = i.now - 7 * 24 * 60 * 60_000L
        val mins = i.experiences.filter { it.outcome == "SUCCESS" && it.createdAt >= week }.map { it.minutes.toDouble() }.sorted()
        if (mins.size < MIN_SAMPLES) return Eta(null, "未見積もり（直近 7 日の完了が ${mins.size} 件で、${MIN_SAMPLES} 件に足りない）")
        val med = mins[mins.size / 2]
        val runs = i.runs.filter { it.startedAt >= week }
        val perTask = if (runs.isEmpty()) 1.0 else runs.size.toDouble() / runs.map { it.taskId }.toSet().size
        val par = parallelFactor(runs) ?: 1.0
        val minutes = remaining * med * perTask / par
        return Eta(i.now + (minutes * 60_000).toLong(),
            "推定：残り $remaining 件 × 1 件 ${"%.0f".format(med)} 分（直近 7 日の完了 ${mins.size} 件の中央値）× 試行 ${"%.1f".format(perTask)} 回 ÷ 並列 ${"%.1f".format(par)} 倍。" +
                "作業探しが作業を足すと延びる")
    }

    fun parallelFactor(runs: List<RunEventEntity>): Double? {
        if (runs.isEmpty()) return null
        val sum = runs.sumOf { it.endedAt - it.startedAt }
        var wall = 0L; var s = Long.MIN_VALUE; var e = Long.MIN_VALUE
        for (r in runs.sortedBy { it.startedAt }) {
            if (r.startedAt > e) { if (e > s) wall += e - s; s = r.startedAt; e = r.endedAt } else e = maxOf(e, r.endedAt)
        }
        if (e > s) wall += e - s
        return if (wall <= 0) null else (sum.toDouble() / wall).coerceAtLeast(1.0)
    }
}
