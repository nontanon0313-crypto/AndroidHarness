package com.androidharness.app.automation

import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.TaskMetaEntity
import com.androidharness.app.data.db.WorkTaskEntity

/**
 * 作業の優先順位（12/24 利用者「優先順位を入れ替えて効率よく進めているように見えない」。ChatGPT の案を参考に最小構成で）。
 *
 * 12/24 の調べ（コードで確かめた事実）：
 * - 次に動かす作業は WorkTimelineRepository.getRunnableWorkTasks が選ぶ。依存（dependsOn）が全部「完了」の作業だけを、
 *   作業探しが付けた固定の点（value・urgency・cost・risk・目標の下か）の高い順に並べていた。
 * - 点は登録のときに決まり、その後は変わらなかった（待った時間・失敗の回数・後ろで待つ作業の重さを見ない）。
 * - 依存先が「失敗」「却下」になった作業は、依存が満たされないまま永久に動かなかった。依存の輪も永久に動かない。
 * - 並べ替えの理由や順番の変化は記録されず、画面にも出ていなかった。
 *
 * ここでは、モデルを使わない規則だけで「実効の優先度」を毎回計算する（モデルが使えなくても動く）。
 * - 元の点：作業探しの式（[Discovery.score]）。
 * - 依存の継承：この作業の完了を待っている作業（たどれる限り）の元の点の最大値の 9 割まで引き上げる（重要な作業の前提を先に）。
 * - 待ち時間：作られてから 6 時間ごとに +0.05（最大 +0.2）。低い作業が永久に動かないのを防ぐ。
 * - 利用者が渡した作業：+0.3。
 * - 定期評価の問題（[Bench]）：+0.3。12/24 08:28 の実測で、07:57 に登録した 6 問が元の点 0.45 のまま、作業探しの作業（0.62〜0.66）の
 *   後ろに並び 30 分以上どれも始まらなかった。合格までの分に待ちが入り版ごとの比較が崩れるので先に回す（試験の中身・判定は変えない）。
 * - やり方の改善の作業・中期目標の完了確認：+0.3（12/24 利用者：効率が上がる作業を先にしないと全体が最短にならない）。
 * - 失敗の回数：やり直し 1 回ごとに −0.05（失敗し続ける作業を先頭に置き続けない）。
 * 実行中の作業は止めない（順番が効くのは次に始める作業を選ぶときだけ。中断の判断は今まで通り Lease と再開の仕組み）。
 */
object Prioritizer {
    private val DONE = setOf(WorkTimelineRepository.TASK_STATE_COMPLETED, WorkTimelineRepository.TASK_STATE_FAILED, WorkTimelineRepository.TASK_STATE_REJECTED)

    data class Ranked(val task: WorkTaskEntity, val effective: Double, val base: Double, val reason: String)
    data class Blocked(val task: WorkTaskEntity, val reason: String, val deadDependency: Boolean, val cycle: Boolean)
    data class Plan(val runnable: List<Ranked>, val blocked: List<Blocked>)

    fun deps(t: WorkTaskEntity): List<String> = (t.dependsOn ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }

    fun plan(all: List<WorkTaskEntity>, metas: Map<String, TaskMetaEntity>, now: Long): Plan {
        val byId = all.associateBy { it.id }
        val goalIds = all.filter { it.phase == null }.map { it.id }.toSet()
        val open = all.filter { it.progressState !in DONE }
        val base = all.associate { t -> t.id to Discovery.score(metas[t.id], t.parentId in goalIds) }
        // 依存の逆向き（この作業を待っている作業）
        val waitersOf = HashMap<String, MutableList<String>>()
        for (t in open) for (d in deps(t)) waitersOf.getOrPut(d) { mutableListOf() } += t.id
        fun maxWaiterBase(id: String): Pair<Double, String?> {
            var best = 0.0; var who: String? = null
            val seen = HashSet<String>(); val stack = ArrayDeque(waitersOf[id].orEmpty())
            while (stack.isNotEmpty() && seen.size < 200) {
                val w = stack.removeLast(); if (!seen.add(w)) continue
                val b = base[w] ?: 0.5; if (b > best) { best = b; who = w }
                stack.addAll(waitersOf[w].orEmpty())
            }
            return best to who
        }
        val inCycle = cycleMembers(open)
        val runnable = mutableListOf<Ranked>(); val blocked = mutableListOf<Blocked>()
        for (t in all.filter { it.progressState != WorkTimelineRepository.TASK_STATE_COMPLETED }) {
            val ds = deps(t)
            if (t.id in inCycle) { blocked += Blocked(t, "依存が輪になっている", false, true); continue }
            val dead = ds.filter { d -> byId[d]?.progressState in setOf(WorkTimelineRepository.TASK_STATE_FAILED, WorkTimelineRepository.TASK_STATE_REJECTED) }
            if (dead.isNotEmpty()) { blocked += Blocked(t, "依存先が失敗・却下（${dead.joinToString(",")}）", true, false); continue }
            val waiting = ds.filter { d -> byId[d]?.progressState != WorkTimelineRepository.TASK_STATE_COMPLETED }
            if (waiting.isNotEmpty()) { blocked += Blocked(t, "依存先の完了待ち（${waiting.joinToString(",")}）", false, false); continue }
            val b = base[t.id] ?: 0.5
            val (wb, who) = maxWaiterBase(t.id)
            val inherit = if (wb * 0.9 > b) wb * 0.9 - b else 0.0
            val age = (((now - t.createdAt).coerceAtLeast(0) / (6 * 3_600_000L)) * 0.05).coerceAtMost(0.2)
            val user = if (metas[t.id]?.origin == "USER") 0.3 else 0.0
            val bench = if (metas[t.id]?.origin == Bench.KIND) 0.3 else 0.0
            // 12/24 利用者「作業効率の改善が期待できる作業は優先順位を上げないと、全体の完了時間が最短にならない」：
            // 自己改善（やり方の改善）の作業と、中期目標の完了確認（合格すれば残りの作業が要らなくなる）を先に回す。
            val improve = if (metas[t.id]?.kind == "IMPROVEMENT" || t.id.startsWith(Discovery.GOAL_CHECK_PREFIX)) 0.3 else 0.0
            val fail = 0.05 * t.retryCount
            val eff = b + inherit + age + user + bench + improve - fail
            val why = buildList {
                add("元 %.2f".format(b))
                if (inherit > 0) add("後ろで待つ作業（$who）の分 +%.2f".format(inherit))
                if (age > 0) add("待ち時間 +%.2f".format(age))
                if (user > 0) add("利用者の作業 +0.30")
                if (bench > 0) add("定期評価 +0.30")
                if (improve > 0) add(if (t.id.startsWith(Discovery.GOAL_CHECK_PREFIX)) "目標の完了確認 +0.30" else "やり方の改善 +0.30")
                if (fail > 0) add("やり直し ${t.retryCount} 回 −%.2f".format(fail))
            }.joinToString("・")
            runnable += Ranked(t, eff, b, why)
        }
        return Plan(runnable.sortedByDescending { it.effective }, blocked)
    }

    /** 依存の輪に入っている作業（未完了どうし）。 */
    fun cycleMembers(open: List<WorkTaskEntity>): Set<String> {
        val ids = open.map { it.id }.toSet()
        val edges = open.associate { t -> t.id to deps(t).filter { it in ids } }
        val state = HashMap<String, Int>(); val out = HashSet<String>(); val path = ArrayList<String>()
        fun dfs(v: String) {
            state[v] = 1; path += v
            for (w in edges[v].orEmpty()) {
                when (state[w]) {
                    null -> dfs(w)
                    1 -> out += path.subList(path.indexOf(w), path.size)
                }
            }
            path.removeAt(path.size - 1); state[v] = 2
        }
        for (v in ids) if (state[v] == null) dfs(v)
        return out
    }
}
