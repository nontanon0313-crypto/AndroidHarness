package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.AppContainer
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.coroutines.flow.first

/**
 * 相談役（12/23 利用者の了承。Anthropic の advisor strategy）。
 *
 * 作業は普段どおり割り当てられたモデルが進める。前の回に失敗・中断した作業をやり直すときだけ、ハーネスが
 * 別の強いモデル（モデルの選び直しで上位のもの。作業役と違うモデル）に、作業の内容・前回の結果・作業の流れの抜粋を見せて
 * 「原因の見立て・次の手順・避けること」を短く聞き、やり直しの指示に添える。
 *
 * - 弱いモデルは自分から相談しないことが多いので、呼ぶ時期はハーネスが決める（基盤側で補う）。
 * - 1 回のやり直しにつき 1 回だけ（同じやり直しで何度も呼ばない）。応答は 1,200 文字まで。
 * - 効果を測るため、作業 id で 4 件に 1 件は相談しない（対照群）。結果は書き戻しの advisor に出す。
 * - 相談役の答えは方針の参考で、完了の判定には使わない（判定は確認用アプリだけ）。
 */
object Advisor {
    private fun prefs(c: Context) = c.getSharedPreferences("advisor", Context.MODE_PRIVATE)

    /** 対照群（相談しない）か。作業 id で決めるので、同じ作業はいつも同じ側になる。 */
    fun control(taskId: String): Boolean = Math.floorMod(taskId.hashCode(), 4) == 0

    /**
     * 12/28 03:32 定期点検：再開の判定のロックの中では相談役の返事を待たない。先読み（[adviceFor] の保存）が済んでいれば
     * その方針を、相談が要らなければ null を、まだ済んでいなければ [NOT_READY] を返す（待たずに方針なしで始める）。
     * 相談した／しなかったの比べ（24h：相談 170/271＝63%・対照群 80/127＝63%）で差が無く、待つ 1 回 平均 56 秒の間ほかの作業が始まらないため。
     */
    fun cachedAdvice(context: Context, task: WorkTaskEntity, previousResult: String?): String? {
        if (task.progressState == com.androidharness.app.data.WorkTimelineRepository.TASK_STATE_NOT_STARTED && task.retryCount == 0) return null
        if (previousResult.isNullOrBlank() && task.lastError.isNullOrBlank()) return null
        if (control(task.id)) return null
        val attemptKey = "${task.id}#${task.resumptionAttemptCount}#${task.retryCount}"
        return prefs(context).getString("a_$attemptKey", null)?.ifBlank { null } ?: if (prefs(context).contains("a_$attemptKey")) null else NOT_READY
    }

    /** [cachedAdvice] の「まだ相談の返事が無い」の印。 */
    const val NOT_READY = "\u0000not-ready"

    /** やり直しなら相談役の方針を返す（相談しない・できないときは null）。 */
    suspend fun adviceFor(context: Context, c: AppContainer, task: WorkTaskEntity, previousResult: String?): String? {
        if (task.progressState == com.androidharness.app.data.WorkTimelineRepository.TASK_STATE_NOT_STARTED && task.retryCount == 0) return null
        if (previousResult.isNullOrBlank() && task.lastError.isNullOrBlank()) return null
        val p = prefs(context)
        val attemptKey = "${task.id}#${task.resumptionAttemptCount}#${task.retryCount}"
        p.getString("a_$attemptKey", null)?.let { return it.ifBlank { null } }
        if (control(task.id)) {
            p.edit().putString("a_$attemptKey", "").putStringSet("control", (p.getStringSet("control", emptySet()).orEmpty() + task.id).toList().takeLast(500).toSet()).apply()
            return null
        }
        val workerModels = task.sessionId?.let { sid -> runCatching { c.dao.usageEventsForSession(sid).first() }.getOrDefault(emptyList()).map { it.model }.toSet() }.orEmpty()
        val trace = task.sessionId?.let { runCatching { c.learner.traceOf(it) }.getOrNull() }.orEmpty().lines().takeLast(20).joinToString("\n").take(3500)
        val prompt = buildString {
            append("あなたは相談役です。別のモデルがこの作業に失敗し、これからやり直します。作業役に渡す方針だけを、日本語で 8 行以内に書いてください。\n")
            append("書くこと：1) 失敗の原因の見立て 2) 次にやる手順（具体的に・順番に） 3) 避けること。コードは書かない（必要なら関数名やコマンド名だけ）。\n\n")
            append("作業：").append(task.title).append('\n')
            task.purpose?.let { append("目的：").append(it.take(600)).append('\n') }
            task.completionCondition?.let { append("完了条件：").append(it.take(300)).append('\n') }
            task.verificationMethod?.let { append("確認の方法（プログラムが判定する）：").append(it.take(800)).append('\n') }
            append("前回の結果：").append((previousResult ?: task.lastError).orEmpty().take(800)).append('\n')
            if (trace.isNotBlank()) append("前回の作業の流れ（終わりの部分）：\n").append(trace).append('\n')
        }
        // 作業の開始を長く止めないよう、相談は全体で 90 秒まで（間に合わなければ相談なしで始める）。
        val reply = kotlinx.coroutines.withTimeoutOrNull(90_000L) { runCatching { c.learner.ask(prompt, avoidModels = workerModels, maxOutputTokens = 1200) }.getOrNull() }?.trim()?.take(1200)
        p.edit().putString("a_$attemptKey", reply.orEmpty())
            .putStringSet("advised", if (reply.isNullOrBlank()) p.getStringSet("advised", emptySet()).orEmpty() else (p.getStringSet("advised", emptySet()).orEmpty() + task.id).toList().takeLast(500).toSet())
            .putInt("calls", p.getInt("calls", 0) + 1).apply()
        return reply?.ifBlank { null }
    }

    /** 書き戻し用：相談したやり直しと、相談しなかったやり直し（対照群）の、その後の完了率。 */
    suspend fun report(context: Context, c: AppContainer): kotlinx.serialization.json.JsonObject {
        val p = prefs(context)
        val tasks = c.dao.getAllWorkTasks().associateBy { it.id }
        fun stat(ids: Set<String>): Pair<Int, Int> {
            val finished = ids.mapNotNull { tasks[it] }.filter { it.progressState in setOf(com.androidharness.app.data.WorkTimelineRepository.TASK_STATE_COMPLETED, com.androidharness.app.data.WorkTimelineRepository.TASK_STATE_FAILED) }
            return finished.size to finished.count { it.progressState == com.androidharness.app.data.WorkTimelineRepository.TASK_STATE_COMPLETED }
        }
        val (an, ad) = stat(p.getStringSet("advised", emptySet()).orEmpty())
        val (cn, cd) = stat(p.getStringSet("control", emptySet()).orEmpty())
        return kotlinx.serialization.json.buildJsonObject {
            put("calls", kotlinx.serialization.json.JsonPrimitive(p.getInt("calls", 0)))
            put("advisedFinished", kotlinx.serialization.json.JsonPrimitive(an)); put("advisedCompleted", kotlinx.serialization.json.JsonPrimitive(ad))
            put("controlFinished", kotlinx.serialization.json.JsonPrimitive(cn)); put("controlCompleted", kotlinx.serialization.json.JsonPrimitive(cd))
            put("note", kotlinx.serialization.json.JsonPrimitive("やり直しの作業のうち、相談役の方針を添えたもの／添えなかったもの（作業 id で 4 件に 1 件）が、その後に完了した数。各 10 件未満なら差は判断しない"))
        }
    }
}
