package com.androidharness.app.automation

import android.content.Context
import android.os.BatteryManager
import com.androidharness.app.agent.LeanMode
import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.Role
import com.androidharness.app.data.ProviderRepository
import com.androidharness.app.data.SettingsRepository
import com.androidharness.app.data.db.ExperienceEntity
import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.data.db.KnowledgeEntity
import com.androidharness.app.data.db.WorkTaskEntity
import com.androidharness.app.llm.ModelCooldown
import com.androidharness.app.llm.ProviderFactory
import com.androidharness.app.llm.RequestOptions
import com.androidharness.app.llm.StreamEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * 次世代 C：知識の利用と効果測定。
 *
 * - 作業タスクの開始時に、作業の種類が合う知識を最大 [MAX_INJECT] 件、タスクの文脈に入れる（AgentEngine から呼ぶ）。
 * - 入れた知識の id をタスクごとに覚え、経験ができたときに「使った回数・使ったときの成功」を数える。
 * - 使ったときの成績が、使わなかった同じ種類の作業より悪いままなら SUSPECT、さらに続けば RETIRED にする。
 *   「保存しただけで学習完了としない」を、この比較で判定する。
 */
object KnowledgeBase {
    @Volatile var dao: HarnessDao? = null
    @Volatile var appContext: Context? = null

    const val MAX_INJECT = 5
    /** これ未満の回数では成績を判定しない。 */
    const val MIN_USES = 3
    /** SUSPECT のまま、この回数まで悪ければ RETIRED。 */
    const val RETIRE_USES = 5
    const val MARGIN = 0.1
    /** 本文の近さ（2 文字組の重なり）がこれ以上なら、語が違っても候補にする（初期値。自己点検で調整する）。 */
    const val TEXT_SIMILARITY = 0.12

    fun textSimilarity(): Double = appContext?.getSharedPreferences("memory_tuning", Context.MODE_PRIVATE)
        ?.getFloat("text_similarity", TEXT_SIMILARITY.toFloat())?.toDouble() ?: TEXT_SIMILARITY

    fun setTextSimilarity(v: Double) {
        appContext?.getSharedPreferences("memory_tuning", Context.MODE_PRIVATE)?.edit()?.putFloat("text_similarity", v.toFloat())?.apply()
    }
    /** 関連をたどって足す候補の上限。 */
    const val LINK_LIMIT = 20

    /**
     * 探す対象にする知識の上限。12/25 01:40 定期点検：取り消していない知識が 2028 件（ACTIVE 1927・SUSPECT 101）あるのに、
     * 確からしさの高い順に 1000 件だけを見ていたため、新しい知識（確からしさ 0.30 から始まる）が探す対象にも、
     * 重複・矛盾の照合にも入らなかった（記憶ありで再発した作業の多くで、元の失敗の経験からの知識が渡っていない：
     * 返答の繰り返し 29 件中 20 件・出力のループ 12 件中 12 件）。全件が入る上限にし、同じ確からしさでは新しい順にする。
     */
    const val POOL_LIMIT = 5000
    /** 同じ種類の作業で最近起きた失敗の経験から学んだ注意書きを探す期間（12/25 18:40）。 */
    const val RECENT_FAIL_DAYS = 3
    /** 失敗として数える誤りの種類（評価の learning の「再発」と同じ）。 */
    val FAIL_CLASSES = setOf("TASK_FAILED", "VERIFICATION_FAILED", "OUTPUT_LOOP", "EXCEPTION")

    /**
     * 12/25 18:40 定期点検：記憶ありで同じ失敗が再発した作業の多くで、元の失敗の作業から学んだ知識が検索の候補（上位 30）にも
     * 入っていなかった（返答の繰り返し 17/22・予期しない失敗 19/20・進行中のまま残った 18/21）。候補は同じ目標＋関連の経路で
     * 何度も使われた確からしさの高い数件（k-f44ccd5d など）が毎回上位を占め、新しい注意書き（確からしさ 0.30・関連なし）は
     * 埋もれていた。同じ種類の作業で直近 [RECENT_FAIL_DAYS] 日に失敗（[FAIL_CLASSES]）した作業の経験から学んだ注意書き
     * （PITFALL）を経路 RECENT_FAIL で拾い、新しい失敗ほど点を高くする（知識 id → 点）。
     * 種類は、経験の種類（道具で決まる）と始める前の種類（題名だけ）のどちらかが今の作業と同じなら同じと見る。
     */
    fun recentFailurePitfalls(task: WorkTaskEntity, cat: String, exps: List<ExperienceEntity>,
                              all: List<KnowledgeEntity>, now: Long): Map<String, Double> {
        val since = now - RECENT_FAIL_DAYS * 86_400_000L
        val startCat = ExperienceRecorder.startCategory(task.id, task.title)
        val failAt = exps.filter { e ->
            e.taskId != task.id && e.createdAt >= since &&
                e.errorClasses.orEmpty().split(',').any { it.trim() in FAIL_CLASSES } &&
                (e.category == cat || ExperienceRecorder.startCategory(e.taskId, e.title) == startCat)
        }.associate { it.id to it.createdAt }
        if (failAt.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, Double>()
        for (k in all) {
            if (k.type != "PITFALL") continue
            val latest = k.evidence.split(',').mapNotNull { failAt[it.trim()] }.maxOrNull() ?: continue
            // 新しい失敗ほど高い（今 4.0、3 日前 2.0）
            out[k.id] = 4.0 - 2.0 * (now - latest).toDouble() / (RECENT_FAIL_DAYS * 86_400_000L)
        }
        return out
    }

    /** 廃止した知識との近さ（2 文字組の重なり）。これ以上で、その知識に従った経験から学んだものは廃止。 */
    const val TAINT_SIMILARITY = 0.3

    /**
     * 廃止した知識 [retired] の中身を引き継いでいるか。言い換えると文字の重なりは小さくなる（実測 0.06〜0.09）ので、
     * 「」で囲んだ決め手の語（例「答え: 」）をそのまま含むかでも判定する。
     */
    fun resembles(retired: String, text: String): Boolean {
        fun norm(x: String) = x.filterNot { it.isWhitespace() }
        val quoted = Regex("「([^」]{1,20})」").findAll(retired).map { norm(it.groupValues[1]) }.filter { it.length >= 2 }.toList()
        return quoted.any { it in norm(text) } || Learner.similarity(retired, text) >= TAINT_SIMILARITY
    }

    private fun prefs() = appContext?.getSharedPreferences("knowledge_used", Context.MODE_PRIVATE)

    /** 見つけた経路（記憶の設計 §2-2）。 */
    enum class Route { KEYWORD, TEXT, GOAL, PROVEN, LINK, TRIAL, RECENT_FAIL, ENTITY }

    data class Candidate(val k: KnowledgeEntity, val routes: MutableSet<Route>, var score: Double)

    /**
     * タスクに入れる知識を、複数の経路で探し、当てはまらないものを除き、評価して選ぶ（記憶の設計 M2）。
     * 経路：①固有の語の一致 ②本文の近さ（2 文字組の重なり＝端末内の全文検索）③同じ目標の経験から学んだ知識
     * ④使って成績が良いと確かめた知識 ⑤関連（memory_links）を 2 段までたどる（段ごとに重みを半分、合計 [LINK_LIMIT] 件まで）。
     * 除外：種類が違い、どの経路の手がかりも無い／期限切れ／置き換え済み。
     * 種類が同じだけで未検証の知識は「試しの枠」1 件だけ。当てはまるものが無ければ何も入れない。
     * 何を探し、何が候補で、何を除き、何を入れたかを retrievals に残す。
     */
    /** 最後の引き出しで当たった語句（記録用）。 */
    @Volatile var lastTerms: List<String> = emptyList()

    /** extraQuery：作業の途中で分かった語句（最近の誤りの文など）。題名・目的に無い語句でも知識を引けるようにする。 */
    suspend fun forTask(task: WorkTaskEntity, extraQuery: String = ""): List<KnowledgeEntity> {
        // 12/31 利用者「1 回で良いんだよ。出力の度に読むんじゃなくて、探索は探索」：引き出しは文脈を組むたび（1 手ごと）に呼ばれ、
        // 今日 3,226 回・平均 8 秒（約 7 時間ぶん）端末を使っていた。探すのは作業の始めの 1 回と、新しい誤り（途中の語句）が出たときだけにし、
        // それ以外の手では同じ結果を使う。
        val key = task.id + "|" + extraQuery.hashCode()
        val now = System.currentTimeMillis()
        memo[key]?.let { FeatureUsage.hit("knowledgeForTaskReused"); return it.second }
        val t0 = System.currentTimeMillis()
        return forTaskInner(task, extraQuery).also {
            FeatureUsage.time("knowledgeForTask", System.currentTimeMillis() - t0)
            if (memo.size > 300) memo.entries.sortedBy { e -> e.value.first }.take(100).forEach { e -> memo.remove(e.key) }
            memo[key] = now to it
        }
    }

    private val memo = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<KnowledgeEntity>>>()

    private suspend fun forTaskInner(task: WorkTaskEntity, extraQuery: String): List<KnowledgeEntity> {
        val d = dao ?: return emptyList()
        val cat = ExperienceRecorder.categorize(task, emptySet())
        val text = (task.title + " " + task.purpose.orEmpty()).lowercase()
        val now = System.currentTimeMillis()
        val all = runCatching { d.activeKnowledge(POOL_LIMIT) }.getOrDefault(emptyList()).filter { it.type != Decisions.TYPE }
        val found = linkedMapOf<String, Candidate>()
        fun add(k: KnowledgeEntity, r: Route, sc: Double) {
            val c = found.getOrPut(k.id) { Candidate(k, mutableSetOf(), 0.0) }
            c.routes += r; c.score += sc
        }
        // ①②④
        val textThreshold = textSimilarity()
        for (k in all) {
            val hits = keywordHits(k, text)
            if (hits > 0) add(k, Route.KEYWORD, 3.0 * hits)
            val sim = Learner.similarity(task.title + " " + task.purpose.orEmpty(), k.text + " " + k.conditions)
            if (sim >= textThreshold) add(k, Route.TEXT, 10.0 * sim)
            if (proven(k) && matches(k, cat, text)) add(k, Route.PROVEN, 2.0)
        }
        // ⑦ 語句（実体）：作業の題名・目的・最近の誤りに出てくる語句について持っている知識（12/31 利用者「その語句について関連した知識を持っているかどうか」）
        val qTerms = TermIndex.terms(task.title + " " + task.purpose.orEmpty() + " " + extraQuery)
        val (ent, usedTerms) = TermIndex.lookup(TermIndex.index(all), qTerms)
        if (ent.isNotEmpty()) { val byIdE = all.associateBy { it.id }
            for ((id, sc) in ent) byIdE[id]?.let { add(it, Route.ENTITY, 2.0 * sc) } }
        lastTerms = usedTerms.take(12)
        // ③ 同じ目標（最上位のタスク）の経験から学んだ知識
        val goal = runCatching { rootId(d, task) }.getOrNull()
        if (goal != null) {
            val goalExp = runCatching { d.recentExperiences(2000) }.getOrDefault(emptyList()).filter { it.goalId == goal }.map { it.id }.toSet()
            if (goalExp.isNotEmpty()) for (k in all) if (k.evidence.split(',').any { it in goalExp }) add(k, Route.GOAL, 1.5)
        }
        // ⑥ 同じ種類の作業で最近失敗した作業の経験から学んだ注意書き（12/25 18:40）
        val recentExp = runCatching { d.recentExperiences(2000) }.getOrDefault(emptyList())
        val failPitfalls = recentFailurePitfalls(task, cat, recentExp, all, now)
        if (failPitfalls.isNotEmpty()) { val byIdAll = all.associateBy { it.id }
            for ((id, sc) in failPitfalls) byIdAll[id]?.let { add(it, Route.RECENT_FAIL, sc) } }
        // ⑤ 関連を 2 段まで
        val byId = all.associateBy { it.id }
        var frontier = found.keys.toList(); var weight = 1.0; var linked = 0
        repeat(2) {
            if (frontier.isEmpty() || linked >= LINK_LIMIT) return@repeat
            weight /= 2
            val next = mutableListOf<String>()
            for (l in runCatching { d.linksTouching(frontier) }.getOrDefault(emptyList())) {
                if (l.relation == "CONTRADICTS" || l.relation == "DERIVED_FROM") continue
                val other = if (l.fromId in frontier) l.toId else l.fromId
                val k = byId[other] ?: continue
                if (linked >= LINK_LIMIT) break
                if (k.id !in found) { next += k.id; linked++ }
                add(k, Route.LINK, 2.0 * weight * l.weight)
            }
            frontier = next
        }
        // 除外
        val excluded = mutableMapOf<String, Int>()
        fun drop(reason: String) { excluded[reason] = (excluded[reason] ?: 0) + 1 }
        val kept = found.values.filter { c ->
            val k = c.k
            when {
                k.supersededBy != null -> { drop("置き換え済み"); false }
                k.validUntil != null && k.validUntil < now -> { drop("期限切れ"); false }
                !matches(k, cat, text) && c.routes.none { it == Route.KEYWORD || it == Route.TEXT || it == Route.GOAL || it == Route.RECENT_FAIL } -> { drop("種類が違う"); false }
                else -> true
            }
        }
        // 矛盾：CONTRADICTS で結ばれた 2 件が両方残ったら、成績（確からしさ）の良い方だけ
        val contradicts = runCatching { d.linksTouching(kept.map { it.k.id }) }.getOrDefault(emptyList()).filter { it.relation == "CONTRADICTS" }
        // 勝ち負け：片方を入れた作業から、もう片方を学んだなら、学んだ方が勝ち（入れた知識を実際に試した後の、
        // 確認で分かったことなので）。12/19 実測 T31A：古い決まりに従って書き、作業中の確認で NG になって直したが、
        // 最終の確認は初回合格のため、初回不合格を条件にすると古い知識（確からしさ 0.6）が勝ってしまう。
        // それ以外は確からしさの高い方。
        val exps = if (contradicts.isEmpty()) emptyList() else runCatching { d.recentExperiences(2000) }.getOrDefault(emptyList())
        fun correctedBy(wrong: KnowledgeEntity, fix: KnowledgeEntity) = fix.evidence.split(',').any { ev ->
            exps.firstOrNull { it.id == ev }?.let { e -> wrong.id in e.knowledgeUsed.orEmpty().split(',') } == true }
        val loser = contradicts.mapNotNull { l ->
            val a = kept.firstOrNull { it.k.id == l.fromId }; val b = kept.firstOrNull { it.k.id == l.toId }
            when {
                a == null || b == null -> null
                correctedBy(a.k, b.k) -> a.k.id
                correctedBy(b.k, a.k) -> b.k.id
                a.k.confidence >= b.k.confidence -> b.k.id
                else -> a.k.id
            }
        }.toSet()
        if (loser.isNotEmpty()) repeat(loser.size) { drop("矛盾で負け") }
        val ranked = kept.filter { it.k.id !in loser }
            .onEach { c -> c.score += c.k.confidence + (if (c.k.status == "ACTIVE") 0.5 else 0.0) -
                (now - c.k.updatedAt) / (60.0 * 86_400_000) }
            .sortedByDescending { it.score }
        // 12/31 8-2：知識を渡した作業の初回合格が対照群より低い（3 日 45.6% 対 50.6%）。経路ごとでは PROVEN を含む 52.0%・
        // KEYWORD を含む 41.2% で、試し（TRIAL）は渡した全部に 1 枠入り、残り 4 枠も同じ目標（GOAL）・関連（LINK）だけの弱い候補で
        // 埋まっていた。作業 id で 4 件に 2 件（絞り込みの組）は、弱い経路だけの候補と試しの枠を外し、従来の組（4 件に 1 件）と比べた。
        // 01/01 19:40：従来の組より 5.7pt 高かったので、対照群以外の全部を絞り込みの組にした（isNarrowArm）。
        val control = Math.floorMod(task.id.hashCode(), 4) == 0
        val narrow = !control && isNarrowArm(task.id)
        val specific = reserveRecentFail(if (narrow) ranked.filter { c -> c.routes.any { it in STRONG_ROUTES } } else ranked, MAX_INJECT - 1)
        val trial = if (narrow) null else all.filter { k -> k.id !in specific.map { it.k.id } && k.status == "ACTIVE" && !proven(k) &&
            matches(k, cat, "") && k.supersededBy == null && (k.validUntil == null || k.validUntil >= now) }
            .minWithOrNull(compareBy<KnowledgeEntity> { it.uses }.thenByDescending { it.createdAt })
            ?.let { Candidate(it, mutableSetOf(Route.TRIAL), 0.0) }
        // 12/21：知識の効果を公平に測るための対照群。タスクの id から決まる 4 件に 1 件は知識を入れない（候補は記録する）。
        // 知識を入れた作業と入れなかった作業が同じ時期・同じ種類の作業になるので、作業の難しさの違いで効果を見誤らない
        // （それまでの比較は「知識なし＝初期の簡単な試験」「知識あり＝最近の難しい作業」で、知識が害に見えていた）。
        if (control) excluded["対照群"] = 1
        if (narrow) excluded[NARROW_MARK] = 1
        val picked = if (control) emptyList() else specific + listOfNotNull(trial)
        runCatching {
            // 同じタスクで同じ結果の検索は 1 件にまとめる（文脈は毎回組み立て直すため、そのままだと同じ記録が並ぶ）。
            val sig = picked.joinToString(",") { it.k.id }.hashCode().toString(16)
            d.upsertRetrieval(com.androidharness.app.data.db.RetrievalEntity(id = "r-" + task.id + "-" + sig, taskId = task.id,
                query = "種類=$cat ${text.take(200)} 語句=${lastTerms.joinToString(",")}",
                candidates = found.values.sortedByDescending { it.score }.take(30).joinToString(",") { c -> c.k.id + ":" + c.routes.joinToString("+") },
                excluded = excluded.entries.joinToString(",") { "${it.key}=${it.value}" },
                injected = picked.joinToString(",") { c -> c.k.id + ":" + c.routes.joinToString("+") },
                outcome = null, createdAt = now))
        }
        if (picked.isNotEmpty()) recordUse(task.id, picked.map { it.k.id })
        if (narrow) FeatureUsage.hit("knowledgeNarrowArm")
        // 最近の失敗からの注意書きを渡した回・候補はあったが渡せなかった回（対照群を除く）を数える
        if (!control && failPitfalls.isNotEmpty()) FeatureUsage.hit(
            if (picked.any { Route.RECENT_FAIL in it.routes }) "recentFailNoteGiven" else "recentFailNoteDropped")
        return picked.map { it.k }
    }

    /**
     * 絞り込みの組。12/31 8-2 で作業 id の 4 件に 2 件から始め、01/01 19:40 に対照群（4 件に 1 件）以外の全部へ広げた
     * （同じ時期で 絞り込みの組 87.0%〔470 件〕・従来の組 81.3%〔214 件〕・対照群 88.8%〔240 件〕。従来の組との差 5.7pt は
     * 標準誤差 3.1pt より大きく、対照群との差 -1.8pt は標準誤差 2.6pt より小さい揺れ）。
     */
    fun isNarrowArm(taskId: String) = Math.floorMod(taskId.hashCode(), 4) != 0

    /** 引き出しの記録の除外の欄に付ける、絞り込みの組の印。 */
    const val NARROW_MARK = "絞り込みの組"

    /** 作業の題名・目的・誤りの語句や成績から当たった経路。同じ目標（GOAL）・関連（LINK）・試し（TRIAL）だけの候補は弱いとみなす。 */
    val STRONG_ROUTES = setOf(Route.KEYWORD, Route.TEXT, Route.PROVEN, Route.RECENT_FAIL, Route.ENTITY)

    /**
     * 上位 [n] 件を選ぶ。最近の失敗からの注意書き（RECENT_FAIL）が上位に 1 件も無く、候補にはあるなら、
     * 最後の 1 枠をその最上位と入れ替える（同じ失敗の再発を防ぐ注意書きの枠。12/25 18:40）。
     */
    fun reserveRecentFail(ranked: List<Candidate>, n: Int): List<Candidate> {
        val top = ranked.take(n)
        if (n <= 0 || top.any { Route.RECENT_FAIL in it.routes }) return top
        val best = ranked.drop(n).firstOrNull { Route.RECENT_FAIL in it.routes } ?: return top
        return top.dropLast(1) + best
    }

    private suspend fun rootId(d: HarnessDao, t: WorkTaskEntity): String? {
        var cur = t
        repeat(10) {
            val parent = cur.parentId?.let { d.getWorkTask(it) } ?: return cur.id
            if (parent.parentId == null) return cur.id
            cur = parent
        }
        return cur.id
    }

    /** 条件の先頭は作業の種類（または ALL）。続く語が題名・目的に出ていれば、種類が違っても当てはまる。 */
    fun matches(k: KnowledgeEntity, category: String, text: String): Boolean {
        val tokens = k.conditions.split(' ', ',', '、').map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return false
        if (tokens.any { it.equals("ALL", true) || it.equals(category, true) }) return true
        return tokens.drop(1).any { it.length >= 3 && it.lowercase() in text }
    }

    /** 使ったときの初回合格が、十分な回数で良かった知識。 */
    fun proven(k: KnowledgeEntity): Boolean = k.uses >= MIN_USES && k.successesWhenUsed.toDouble() / k.uses >= 0.8

    /** 鍵・トークンらしい文字列を伏せる。振り返りに渡す作業の流れと、知識に保存する文に使う。 */
    fun redact(x: String): String = SECRET.replace(x) { "〔秘密を伏せた〕" }

    private val SECRET = Regex("(ghp_|gho_|ghs_|github_pat_|glpat-|xox[abp]-|gsk_|sk-(?:or-|ant-|proj-)?)[A-Za-z0-9_-]{16,}|" +
        "AIza[0-9A-Za-z_-]{30,}|(?i)bearer\\s+[A-Za-z0-9._~+/=-]{16,}|(?i)(api[_-]?key|token|password|secret)[\"']?\\s*[:=]\\s*[\"']?[^\\s\"',}]{8,}")

    /** 条件の 2 語目以降と、本文の「」・<>・英数字の語のうち、題名・目的に出てくる数。 */
    fun keywordHits(k: KnowledgeEntity, text: String): Int {
        val words = k.conditions.split(' ', ',', '、').drop(1) +
            Regex("[A-Za-z_][A-Za-z0-9_.-]{2,}").findAll(k.text).map { it.value }.toList()
        val ws = words.map { it.lowercase().trim() }.filter { it.length >= 3 && it !in GENERIC }.distinct()
        // 番号違いの同じ系統の名前（ledger30a.txt と ledger30b.txt）も当てはまるよう、数字の前までの語幹でも見る（4 文字以上）。
        val stems = ws.mapNotNull { STEM.find(it)?.groupValues?.get(1) }.filter { it.length >= 4 && it !in GENERIC && it !in ws }.distinct()
        return ws.count { it in text } + stems.count { it in text }
    }

    private val STEM = Regex("^([a-z_]+)[0-9]")

    /** どの作業にも出てくる道具名などは、固有の語として数えない。 */
    private val GENERIC = setOf("shell", "write_file", "read_file", "file_info", "python3", "python", "list_dir", "apply_patch",
        "todo_write", "plan_subtasks", "grep", "code", "git", "isolated_git_push", "isolated_git_clone", "sha256")

    fun block(list: List<KnowledgeEntity>): List<String> = list.map { k ->
        val tag = when (k.type) { "PITFALL" -> "注意"; "PROCEDURE" -> "手順"; "DECISION_RULE" -> "判断"; else -> "事実" }
        "［$tag${if (k.status == "SUSPECT") "・効果を検証中" else ""}］${k.text}"
    }

    private fun recordUse(taskId: String, ids: List<String>) {
        val p = prefs() ?: return
        val now = p.getString(taskId, "").orEmpty().split(',').filter { it.isNotBlank() }
        // 1 回の作業で知識の顔ぶれが変わっても、数えるのは最初に入れた分を含む最大 MAX_INJECT 件まで。
        p.edit().putString(taskId, (now + ids).distinct().take(MAX_INJECT).joinToString(",")).apply()
    }

    fun usedBy(taskId: String): List<String> =
        prefs()?.getString(taskId, "").orEmpty().split(',').filter { it.isNotBlank() }

    /**
     * 知識ごとに、経験から使用回数・そのときの成功を数え直し、状態と確からしさを決め直す。
     * 状態は記録から毎回計算する（積み上げないので、誤った分類を直せば判定も直る）。
     * - モデルの上限などで止まった経験（INFRA）は数えない。
     * - 裏付けがすべて INFRA の経験だけの知識は、作業の知識ではないので RETIRED。
     * - 使った回数 [MIN_USES] 以上で、使わなかった同じ種類より初回合格率が [MARGIN] 以上低ければ SUSPECT、
     *   [RETIRE_USES] 以上なら RETIRED。
     */
    suspend fun recount() {
        val d = dao ?: return
        val all = d.recentExperiences(2000)
        val infra = all.filter { it.outcome == "INFRA" }.map { it.id }.toSet()
        val ex = all.filter { it.outcome != "INFRA" }
        fun good(e: ExperienceEntity) = e.outcome == "SUCCESS" && e.verifyPassedFirst
        val now = System.currentTimeMillis()
        val knowledge = d.allKnowledge(2000)
        val retired = knowledge.filter { it.status == "RETIRED" && it.source != "INFERRED" || it.status == "RETIRED" && it.uses >= RETIRE_USES }
        for (k in knowledge.filter { it.type != Decisions.TYPE }) {
            val used = ex.filter { k.id in it.knowledgeUsed.orEmpty().split(',') }
            val uses = used.size
            val succ = used.count { good(it) }
            val evidence = k.evidence.split(',').filter { it.isNotBlank() }
            val cat = k.conditions.split(' ', ',', '、').firstOrNull { it.isNotBlank() }.orEmpty()
            val base = ex.filter { (cat.equals("ALL", true) || it.category.equals(cat, true)) && k.id !in it.knowledgeUsed.orEmpty().split(',') }
            val baseRate = if (base.size >= MIN_USES) base.count { good(it) }.toDouble() / base.size else null
            val usedRate = if (uses > 0) succ.toDouble() / uses else null
            // 廃止した知識に従った経験から、その知識に似た内容を学んでいたら、それも廃止（誤りが広まるのを防ぐ。12/18 実測）。
            val tainted = retired.any { r -> r.id != k.id && resembles(r.text, k.text) &&
                evidence.any { ev -> all.firstOrNull { it.id == ev }?.knowledgeUsed.orEmpty().split(',').contains(r.id) } }
            val status = when {
                evidence.isNotEmpty() && evidence.all { it in infra } -> "RETIRED"
                tainted -> "RETIRED"
                uses >= MIN_USES && baseRate != null && usedRate != null && usedRate + MARGIN < baseRate ->
                    if (uses >= RETIRE_USES) "RETIRED" else "SUSPECT"
                else -> "ACTIVE"
            }
            val prior = (if (k.source == "SEEDED") 0.6 else 0.3) + 0.15 * (evidence.size - 1).coerceAtLeast(0)
            val conf = (if (uses >= MIN_USES && usedRate != null) 0.5 * prior.coerceAtMost(0.9) + 0.5 * usedRate else prior)
                .coerceIn(0.0, 0.95)
            val last = used.maxOfOrNull { it.createdAt }
            if (k.uses != uses || k.successesWhenUsed != succ || k.status != status || kotlin.math.abs(k.confidence - conf) > 1e-6)
                d.upsertKnowledge(k.copy(uses = uses, successesWhenUsed = succ, status = status, confidence = conf,
                    lastUsedAt = last ?: k.lastUsedAt, updatedAt = now))
        }
    }
}

/**
 * 次世代 C：学習（振り返り→抽出→統合）。15 分ごとに経験を 1 件だけ振り返る（モデル 1 回）。
 *
 * - 失敗・やり直し・初回不合格の経験を先に選ぶ（原因と次の対策＝PITFALL を求める）。次に成功（効いた手順＝PROCEDURE）。
 * - 出力は JSON の配列（最大 3 件）だけを受け付け、形が違えば捨てる。モデルの推測なので confidence 0.3 から始める。
 * - 似た知識が既にあれば、新しく作らず裏付け（evidence）を足して confidence を上げる。
 * - 端末の負荷で抑える（12/17 利用者の決定）：電池が少なく充電していないときは学習しない。
 */
class Learner(
    private val context: Context,
    private val providers: ProviderRepository,
    private val settings: SettingsRepository,
    private val dao: HarnessDao,
) {
    private fun prefs() = context.getSharedPreferences("learner", Context.MODE_PRIVATE)

    fun learnedCount(): Int = prefs().getStringSet(KEY_DONE, emptySet()).orEmpty().size
    fun lastError(): String? = prefs().getString(KEY_ERR, null)

    suspend fun step(): String? = withContext(Dispatchers.IO) {
        if (lowBattery()) return@withContext null
        val done = prefs().getStringSet(KEY_DONE, emptySet()).orEmpty()
        val e = dao.recentExperiences(200).filter { it.tokens > 0 && it.outcome != "INFRA" && it.id !in done }
            .sortedByDescending { it.createdAt } // 新しい経験から（失敗を先にすると、最近の成功から学ぶのが何時間も遅れた）
            .firstOrNull() ?: return@withContext null
        val reply = ask(prompt(e))
        if (reply == null) return@withContext null // 全モデルが休み中など。次の回にやり直す。
        val items = parse(reply)
        val empty = reply.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim() == "[]"
        if (items.isEmpty() && !empty) {
            // 形が崩れた（途中で切れた等）ときは済みにせず、次の回にやり直す。3 回までで諦める。
            val tries = prefs().getInt("tries_${e.id}", 0) + 1
            prefs().edit().putInt("tries_${e.id}", tries).putString(KEY_ERR, "形式が違う応答（${tries} 回目）: ${reply.take(120)}").apply()
            if (tries < 3) return@withContext null
        }
        val before = dao.allKnowledge(5000).map { it.id }.toSet()
        val saved = items.count { integrate(it, e) }
        // 記憶の設計 M3：新しく作った知識と、既存の近い知識が食い違っていないかを、まとめて 1 回だけ尋ねる。
        val fresh = dao.allKnowledge(5000).filter { it.id !in before }
        if (fresh.isNotEmpty()) runCatching { checkContradictions(fresh, e) }
        linkSolutions(e)
        prefs().edit().putStringSet(KEY_DONE, (done + e.id).toList().takeLast(2000).toSet())
            .apply { if (items.isNotEmpty() || empty) remove(KEY_ERR) }.apply()
        "経験 ${e.id} から知識 $saved 件"
    }

    private fun lowBattery(): Boolean = runCatching {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) in 0..19 && !bm.isCharging
    }.getOrDefault(false)

    private suspend fun prompt(e: ExperienceEntity): String {
        val errors = runCatching { dao.getErrorRecordsByTask(e.taskId) }.getOrDefault(emptyList())
            .take(3).joinToString("\n") { "- ${it.errorClass}: ${it.message.take(200)}" }
        val sameCat = SelfModel.compute(dao).firstOrNull { it.name == e.category }?.let { SelfModel.format(it) }.orEmpty()
        val existing = dao.activeKnowledge(200).filter { KnowledgeBase.matches(it, e.category, "") }
            .take(10).joinToString("\n") { "- [${it.type}] ${it.text}" }
        val task = runCatching { dao.getWorkTask(e.taskId) }.getOrNull()
        val trace = task?.sessionId?.let { traceOf(it) }.orEmpty()
        val wanted = if (e.outcome != "SUCCESS" || !e.verifyPassedFirst || e.attempts > 0)
            "失敗・やり直しの原因と、次に同じ種類の作業で取るべき対策（type は PITFALL）"
        else "この作業で分かった、この種類の作業に固有の決まり・形式・名前・つまずき（確認で求められた出力の形など）。" +
            "なければ効いた手順（type は FACT・PROCEDURE・DECISION_RULE）"
        return buildString {
            append("あなたは作業の振り返り係です。次の作業 1 件の記録から、次の作業に役立つ知識を最大 3 件だけ取り出してください。\n")
            append("求めるもの: ").append(wanted).append("\n\n")
            append("# 作業\n- 題名: ").append(e.title).append("\n- 種類: ").append(e.category)
            append("\n- 結果: ").append(e.outcome).append("（初回の確認で合格: ").append(e.verifyPassedFirst).append("）")
            append("\n- やり直し: ").append(e.attempts).append(" 回、時間: ").append(e.minutes).append(" 分、トークン: ").append(e.tokens)
            append("\n- 使った道具: ").append(e.toolsUsed ?: "なし")
            append("\n- 目的: ").append(task?.purpose.orEmpty().take(400))
            append("\n- 失敗の記録:\n").append(errors.ifEmpty { "なし" })
            append("\n\n# 作業の流れ（道具の呼び出しと結果の抜粋。ここで見つかった決まり・つまずき・解決が知識の材料。")
            append("「〔以下は記録係が省略〕」は、この抜粋を作るときに短くしただけで、実際の引数や結果は切れていない）\n").append(trace.ifEmpty { "なし" })
            append("\n\n# 同じ種類の作業の成績\n").append(sameCat.ifEmpty { "なし" })
            append("\n\n# 既にある知識（同じものは出さない）\n").append(existing.ifEmpty { "なし" })
            append("\n\n# 出力の形（これ以外は書かない）\n")
            append("JSON の配列だけ。例: [{\"type\":\"PITFALL\",\"text\":\"…（日本語で 120 字まで、具体的に）\",\"conditions\":\"")
            append(e.category).append(" 道具名や語\"}]\n")
            append("conditions の先頭は必ず作業の種類 ").append(e.category).append("。記録から言えないことは書かない。役立つものが無ければ [] を返す。\n")
            append("「既にある知識」に従った結果が悪かった場合、その知識を言い換えて広めてはいけない。")
            append("道具の使い方の一般論（読んでから書く・実行して確かめる・終了コードを見る等）は書かない。どの作業でも言えることは不要。")
            append("具体的な値（例: 出力の形「…」、ファイル名、コマンド）をそのまま書き、conditions には題名・目的に出てくる固有の語（ファイル名の頭など）を入れる。")
        }
    }

    /** 似た知識があれば裏付けを足す。無ければ INFERRED・confidence 0.3 で作る。 */
    private suspend fun integrate(item: Item, e: ExperienceEntity): Boolean {
        val now = System.currentTimeMillis()
        // 条件の先頭は必ず経験の種類にそろえる（モデルが別の種類を書いても、経験から言える範囲に限る）。
        val tokens = item.conditions.split(' ', ',', '、').filter { it.isNotBlank() }
        val cond = (listOf(e.category) + tokens.filterNot { it.equals(e.category, true) }).joinToString(" ").take(120)
        val existing = dao.activeKnowledge(KnowledgeBase.POOL_LIMIT)
        // 似ていても、決め手の値（「…」・<…>・[…]・ファイル名・数字入りの語）が違えば別の知識（12/18：「TOTAL[合計]」が
        // 「SUM<合計>」の知識に吸収されると、同じ形の別の決まりを学べない）。
        val similar = existing.firstOrNull { it.type == item.type &&
            it.conditions.substringBefore(' ').equals(e.category, true) && similarity(it.text, item.text) >= 0.5 &&
            distinctive(it.text) == distinctive(item.text) }
        if (similar != null) {
            if (e.id in similar.evidence.split(',')) return false
            // 別の経験でも確かめられた：確認日時を更新し、期限のある知識は期限を延ばす。
            dao.upsertKnowledge(similar.copy(evidence = (similar.evidence.split(',').filter { it.isNotBlank() } + e.id).takeLast(20).joinToString(","),
                confidence = (similar.confidence + 0.15).coerceAtMost(0.9), lastVerifiedAt = now, updatedAt = now,
                validUntil = similar.validUntil?.let { now + VOLATILE_DAYS * 86_400_000L }))
            link(similar.id, e.id, "DERIVED_FROM", 1.0, e.id)
            return true
        }
        val id = "k-" + java.util.UUID.randomUUID().toString().take(8)
        // 記憶 M4：時間や環境で変わりうる内容（API・版・モデル・外部サービス）は期限を付け、作った時の版を残す。
        val volatile = VOLATILE.containsMatchIn(item.text + " " + cond)
        dao.upsertKnowledge(KnowledgeEntity(id = id, type = item.type,
            text = item.text, conditions = cond, evidence = e.id, source = "INFERRED", confidence = 0.3, uses = 0,
            successesWhenUsed = 0, lastUsedAt = null, status = "ACTIVE", createdAt = now, updatedAt = now,
            lastVerifiedAt = now, validUntil = if (volatile) now + VOLATILE_DAYS * 86_400_000L else null,
            env = com.androidharness.app.BuildConfig.GIT_SHA, certainty = "GUESS"))
        // 関連：元の経験、同じ経験から出た他の知識（同じ作業の決まりと手順は一緒に役立つ）、同じ種類で中身が近い知識。
        link(id, e.id, "DERIVED_FROM", 1.0, e.id)
        existing.filter { e.id in it.evidence.split(',') }.forEach { link(id, it.id, "SIMILAR", 0.8, e.id) }
        existing.filter { it.conditions.substringBefore(' ').equals(e.category, true) && e.id !in it.evidence.split(',') }
            .map { it to similarity(it.text, item.text) }.filter { it.second >= 0.3 }.sortedByDescending { it.second }.take(3)
            .forEach { (k, sim) -> link(id, k.id, "SIMILAR", sim, e.id) }
        // 失敗・やり直しの経験から出た PITFALL は、同じ経験から出た手順と「解決」で結ぶ。
        return true
    }

    /** 道具なしで頼むときの指示（作業用の指示は道具の使い方を含み、道具の呼び出しの形で返すモデルがあった）。 */
    private val NO_TOOL_PROMPT = "あなたは自律エージェントの計画・分析の補助です。道具は使えません。道具の呼び出しの形（<|…|> や {\"name\":…}）や、" +
        "「まず調べます」のような前置きは書かず、指示された形式（JSON など）の答えだけを返してください。"

    /** 使うモデル→切り替え先の順に、休み中でないものへ 1 回ずつ頼む。道具は渡さない。 */
    /** [avoidModels]：使わないモデル（相談役で、作業役と同じモデルを避ける）。 */
    /**
     * [accept]：返事の形を確かめる（作業探しなら JSON の配列があるか）。合わなければそのモデルを 24 時間この用途で使わず、次のモデルに聞く。
     * 12/24 実測：作業探しの返事が「<|message_model|>shell…」（道具の呼び出しの形）や「Let me first explore…」で、1 件も読めない回が続いた。
     * 道具を渡していないのに、作業用の指示（道具の使い方が書いてある）を渡していたのが一因なので、指示も道具なし用にした。
     * [onModel]：答えたモデルの名前を受け取る（仮想世界のつなぎ役が答えに書く）。
     */
    suspend fun ask(prompt: String, avoidModels: Set<String> = emptySet(), maxOutputTokens: Int = 4096, accept: ((String) -> Boolean)? = null, onModel: ((String) -> Unit)? = null): String? {
        val now0 = System.currentTimeMillis()
        val badForm = if (accept != null) prefs().getString("bad_form", "").orEmpty().lines().mapNotNull { l ->
            l.substringAfterLast('\t').toLongOrNull()?.takeIf { it > now0 }?.let { l.substringBeforeLast('\t') } }.toSet() else emptySet()
        val s = settings.settings.first()
        val order = buildList {
            val p = s.activeProviderId; val m = s.activeModel
            if (p != null && m != null) add(p to m)
            s.fallbackPolicy.targets.forEach { add(it.providerId to it.model) }
        }.distinct()
        val configs = providers.providers.first()
        for ((pid, model) in order) {
            if (ModelCooldown.isCooling(pid, model) || model in avoidModels || "$pid|$model" in badForm) continue
            val cfg = configs.firstOrNull { it.id == pid && it.enabled } ?: continue
            val key = providers.apiKey(pid)?.takeIf { it.isNotBlank() } ?: continue
            val text = StringBuilder()
            var failed: String? = null
            fun handle(ev: StreamEvent) {
                when (ev) {
                    is StreamEvent.TextDelta -> text.append(ev.text)
                    is StreamEvent.Batch -> ev.events.forEach { handle(it) }
                    is StreamEvent.Failure -> failed = "${ev.code ?: ""} ${ev.message}".trim()
                    else -> Unit
                }
            }
            val job = CoroutineScope(Dispatchers.IO + SupervisorJob()).async {
                runCatching {
                    ProviderFactory.create(cfg).streamChat(cfg.copy(model = model), key, NO_TOOL_PROMPT,
                        listOf(ChatMessage(Role.USER, prompt)), emptyList(), RequestOptions(maxOutputTokens = maxOutputTokens, cacheKey = "learner"))
                        .collect { handle(it) }
                }.onFailure { failed = it.message ?: it.javaClass.simpleName }
            }
            val ok = withTimeoutOrNull(TIMEOUT_MS) { job.await() }
            if (ok == null) job.cancel()
            val err = failed
            if (ok != null && err == null && text.isNotBlank()) {
                ModelCooldown.succeeded(pid, model)
                if (accept == null || accept(text.toString())) return text.toString().also { onModel?.invoke(model) }
                val until = System.currentTimeMillis() + 24 * 60 * 60_000L
                val kept = prefs().getString("bad_form", "").orEmpty().lines().filter { it.isNotBlank() && (it.substringAfterLast('\t').toLongOrNull() ?: 0) > System.currentTimeMillis() }
                prefs().edit().putString("bad_form", (kept + "$pid|$model\t$until").takeLast(200).joinToString("\n"))
                    .putString(KEY_ERR, "$model: 返事の形が違う（${text.take(60)}）").apply()
                continue
            }
            if (err != null && (err.startsWith("429") || "quota" in err.lowercase())) ModelCooldown.limited(pid, model, err, null)
            prefs().edit().putString(KEY_ERR, "$model: ${err ?: "応答なし"}".take(200)).apply()
        }
        return null
    }

    /**
     * 作業の流れの抜粋：道具の呼び出し（名前と引数の先頭）と結果の先頭を、終わりから最大 30 件。
     * 12/18 実測：題名・道具の回数だけでは、作業中に見つかった具体的な決まり（例「TOTAL=合計」）を学べなかった。
     */
    suspend fun traceOf(sessionId: String): String = runCatching {
        // 保存形式の鍵は argumentsJson（ToolCallData）。"arguments" だけを探していたため、呼び出し側（→）の行が一度も出ていなかった（12/20 点検）。
        val callRe = Regex("\"name\"\\s*:\\s*\"([^\"]+)\"[^}]*?\"arguments(?:Json)?\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.){0,300})")
        dao.messages(sessionId).flatMap { m ->
            when (m.role.lowercase()) {
                "assistant" -> callRe.findAll(m.toolCallsJson).map { "→ ${it.groupValues[1]} ${clip(it.groupValues[2].replace(Regex("(\\\\)+n"), "⏎"), 240)}" }.toList()
                "tool" -> listOf("← ${m.toolName ?: ""}${if (m.isError) "（誤り）" else ""} ${clip(m.text.replace('\n', ' '), 200)}")
                else -> emptyList()
            }
        }.takeLast(30).joinToString("\n").take(5000).let { KnowledgeBase.redact(it) }
    }.getOrDefault("")

    /** 抜粋で短くしたことを明示する（12/18 実測：短くした引数を「途中で切れた引数」と誤って学んだ）。 */
    private fun clip(x: String, n: Int) = if (x.length <= n) x else x.take(n) + "〔以下は記録係が省略〕"

    /**
     * 新しい知識と、同じ種類で近い（文字の重なり 0.25 以上、または条件の語が共通）既存の知識を最大 6 件並べ、
     * 食い違う組だけをモデルに答えさせて CONTRADICTS で結ぶ。どちらかを消すことはしない（成績の良い方を検索で選ぶ）。
     */
    private suspend fun checkContradictions(fresh: List<KnowledgeEntity>, e: ExperienceEntity) {
        val others = dao.activeKnowledge(KnowledgeBase.POOL_LIMIT).filter { k -> k.id !in fresh.map { it.id } &&
            k.conditions.substringBefore(' ').equals(e.category, true) && e.id !in k.evidence.split(',') }
        fun words(k: KnowledgeEntity) = k.conditions.split(' ').drop(1).map { it.lowercase() }.filter { it.length >= 4 }.toSet()
        val near = others.map { o -> o to fresh.maxOf { f -> similarity(f.text, o.text) + if ((words(f) intersect words(o)).isNotEmpty()) 0.3 else 0.0 } }
            .filter { it.second >= 0.25 }.sortedByDescending { it.second }.take(6).map { it.first }
        if (near.isEmpty()) return
        val prompt = buildString {
            append("次の「新しい知識」と「既存の知識」の組で、同じ状況について逆のこと・両立しないことを言っている組だけを挙げてください。\n")
            append("言い方が違うだけ・別の状況の話・片方が詳しいだけ、は食い違いではありません。\n\n# 新しい知識\n")
            fresh.forEachIndexed { i, k -> append("N").append(i + 1).append(": ").append(k.text).append("\n") }
            append("\n# 既存の知識\n")
            near.forEachIndexed { i, k -> append("E").append(i + 1).append(": ").append(k.text).append("\n") }
            append("\n# 出力（これ以外は書かない）\nJSON だけ。例: {\"pairs\":[[\"N1\",\"E2\"]]}。無ければ {\"pairs\":[]}")
        }
        val reply = ask(prompt) ?: return
        val obj = runCatching { Json.parseToJsonElement(reply.substring(reply.indexOf('{'), reply.lastIndexOf('}') + 1)) as? JsonObject }
            .getOrNull() ?: return
        val pairs = obj["pairs"] as? JsonArray ?: return
        for (pair in pairs) {
            val ids = (pair as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: continue
            val n = ids.firstOrNull { it.startsWith("N") }?.drop(1)?.toIntOrNull()?.let { fresh.getOrNull(it - 1) } ?: continue
            val o = ids.firstOrNull { it.startsWith("E") }?.drop(1)?.toIntOrNull()?.let { near.getOrNull(it - 1) } ?: continue
            link(n.id, o.id, "CONTRADICTS", 0.8, e.id)
        }
    }

    /** 失敗・やり直しの経験から出た注意（PITFALL）と、同じ経験から出た手順・決まりを「解決」（SOLVES）で結ぶ。 */
    private suspend fun linkSolutions(e: ExperienceEntity) {
        val fromExp = dao.allKnowledge(5000).filter { e.id in it.evidence.split(',') }
        val pitfalls = fromExp.filter { it.type == "PITFALL" }
        for (sol in fromExp.filter { it.type != "PITFALL" }) for (p in pitfalls) link(sol.id, p.id, "SOLVES", 0.7, e.id)
    }

    private suspend fun link(from: String, to: String, relation: String, weight: Double, evidence: String?) {
        if (from == to) return
        runCatching { dao.insertLink(com.androidharness.app.data.db.MemoryLinkEntity("$from>$relation>$to", from, to, relation,
            weight.coerceIn(0.0, 1.0), evidence, System.currentTimeMillis())) }
    }

    data class Item(val type: String, val text: String, val conditions: String)

    companion object {
        fun parse(reply: String): List<Item> {
            val s = reply.indexOf('['); val t = reply.lastIndexOf(']')
            // 配列が途中で切れていても、閉じた {…} だけは拾う（12/18 実測：出力の上限で切れて全部捨てていた）。
            val arr: List<kotlinx.serialization.json.JsonElement> =
                (if (s >= 0 && t > s) runCatching { Json.parseToJsonElement(reply.substring(s, t + 1)) as? JsonArray }.getOrNull() else null)
                    ?: Regex("\\{[^{}]*\\}").findAll(if (s >= 0) reply.substring(s) else reply)
                        .mapNotNull { runCatching { Json.parseToJsonElement(it.value) }.getOrNull() }.toList()
            return arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val type = o["type"]?.jsonPrimitive?.contentOrNull?.uppercase() ?: return@mapNotNull null
                val text = o["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val cond = o["conditions"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (type !in TYPES || text.length !in 5..200 || cond.isEmpty() || cond.length > 120 ||
                KnowledgeBase.redact(text) != text) null
                else Item(type, text, cond)
            }.take(3)
        }

        /** 決め手の値：「…」・<…>・[…] で囲んだもの、ファイル名、数字を含む英字の語。 */
        fun distinctive(x: String): Set<String> =
            (Regex("「([^」]{1,30})」|<[^>\\s]{1,30}>|\\[[^\\]\\s]{1,30}\\]|[A-Za-z0-9_-]+\\.[A-Za-z0-9]{1,5}|[A-Za-z_]+[0-9]+[A-Za-z0-9_]*")
                .findAll(x).map { it.value.lowercase() }).toSet()

        /** 時間や環境で変わりうる内容の目印。 */
        val VOLATILE = Regex("(?i)http [0-9]{3}|api|エンドポイント|/repos/|/pulls|バージョン|version|v[0-9]+\\.[0-9]|モデル|model|gpt|gemini|groq|openrouter|kilo|android [0-9]|sdk|gradle|上限|429|quota")
        const val VOLATILE_DAYS = 30L

        val TYPES = setOf("FACT", "PROCEDURE", "PITFALL", "DECISION_RULE")
        const val TIMEOUT_MS = 90_000L
        /** v2：作業の流れを渡すようにしたので、全部を振り返り直す（12/18）。 */
        const val KEY_DONE = "done_v3"
        const val KEY_ERR = "last_error"

        /** 文字の 2 つ組の重なり（Jaccard）。日本語でも使える簡単な近さ。 */
        fun similarity(a: String, b: String): Double {
            fun grams(s: String) = s.lowercase().filterNot { it.isWhitespace() }.windowed(2).toSet()
            val x = grams(a); val y = grams(b)
            if (x.isEmpty() || y.isEmpty()) return 0.0
            return (x intersect y).size.toDouble() / (x union y).size
        }
    }
}
