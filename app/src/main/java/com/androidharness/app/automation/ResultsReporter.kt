package com.androidharness.app.automation

import android.content.Context
import android.util.Base64
import com.androidharness.app.data.db.HarnessDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * 結果の書き戻し（自動ループ）。受け取り口（TaskInbox）から来た試験タスクの状態・確認結果・エラーの種類と、
 * アプリが固まった・落ちた記録を、リポジトリの harness-results ブランチの results/latest.json に書く。
 * Claude はそれを読んで次を決める。利用者の貼り付けは要らない。
 *
 * リポジトリは公開なので、チャットの本文・個人のデータは書かない（利用者了承済み 12/14：この範囲なら公開でよい）。
 * main には書かない。内容が前回と同じなら書かない。
 */
class ResultsReporter(
    client: OkHttpClient,
    private val token: suspend () -> String?,
    private val context: Context,
    private val dao: HarnessDao,
) {
    @Volatile private var evalCache: Pair<Long, kotlinx.serialization.json.JsonElement>? = null
    @Volatile private var evalBuilding = false

    private val http = client.newBuilder().callTimeout(60, TimeUnit.SECONDS).build()
    // 01/02 18:45 利用者「どっちも動いてるけど」：latest.json（字下げ付き 1.84MB・base64 で約 2.4MB）の PUT が 60 秒の上限で
    // 15:22〜16:42 の 12 回続けて時間切れになり、端末は動いているのに書き戻しが止まった。送る PUT だけ上限を長くする。
    private val uploadHttp = client.newBuilder().callTimeout(240, TimeUnit.SECONDS).writeTimeout(240, TimeUnit.SECONDS).build()

    /** 最後に失敗した GitHub への呼び出し（測るため。loop_status で見る）。 */
    @Volatile var lastError: String? = null
        private set
    /** 最後に失敗した呼び出しの種類（NetFailure の言葉）。 */
    @Volatile var lastErrorClass: String? = null
        private set

    // 12/29 08:32 定期点検：書き戻しの作成が 330〜1243 秒かかり、定期の回（CiUpdateWorker）の中で動かしていたため
    // Android の約 10 分の制限で 15 回止められていた（ciStopped_report 15・reportAttempts の 12 回中 9 回が取り消し）。
    // 定期の回からは切り離してアプリの中で動かし（reportDetached）、同時に 2 つ作らない（reportLock）。
    private val detachedScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val reportLock = kotlinx.coroutines.sync.Mutex()

    /** 定期の回から呼ぶ。待たずに戻る。既に作っている最中なら何もしない（reportSkipBusy に数える）。 */
    fun reportDetached() {
        if (reportLock.isLocked) { FeatureUsage.hit("reportSkipBusy"); return }
        detachedScope.launch {
            val t = System.currentTimeMillis()
            runCatching { report() }
            FeatureUsage.time("reportDetached", System.currentTimeMillis() - t)
        }
    }

    // どの部分に時間がかかるかを測る（reportPart_<部分>＝その部分の秒。2 秒以上だけ）。取り消されたときは途中の部分を控えに残す。
    @Volatile private var partName = "start"
    @Volatile private var partAt = 0L
    private fun mark(next: String) {
        val now = System.currentTimeMillis()
        if (partAt > 0L && now - partAt >= 2_000L) FeatureUsage.time("reportPart_$partName", now - partAt)
        partName = next; partAt = now
    }

    suspend fun report(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!context.packageName.endsWith(".debug")) return@withContext false
        if (!reportLock.tryLock()) return@withContext false.also { FeatureUsage.hit("reportSkipBusy") }
        try { reportLocked(force) } finally { reportLock.unlock() }
    }

    private suspend fun reportLocked(force: Boolean): Boolean {
        val auth = runCatching { token()?.takeIf { it.isNotBlank() } }.getOrNull()
            ?: return false.also { lastError = "GitHub が連携されていない（トークンなし）" }
        // 12/29 定期点検：書き戻しの作成から GitHub の記録までが 3 分→27 分に伸びた後、2 時間書き戻しが止まった。
        // 作るのにかかった時間と終わり方（書いた・同じ・失敗・取り消し）を控えに残し、次の書き戻しの reportAttempts に出す（記録だけ）。
        val started = System.currentTimeMillis()
        partName = "start"; partAt = started
        runCatching { Heartbeat.noteReportStart(context) }
        lastErrorClass = null
        var outcome = "取り消し・誤り"
        var builtMs = -1L
        try {
            val r = reportInner(auth, force) { builtMs = System.currentTimeMillis() - started }
            // 01/02：失敗の種類（名前解決・時間切れなど）を［］で頭に付ける（監視側が種類ごとに数える）。
            outcome = when (r) { null -> "同じ内容"; true -> "書いた"; false -> "失敗［${lastErrorClass ?: NetFailure.UNKNOWN}］：${lastError?.take(80)}" }
            // 12/29 利用者の決定：仮想世界の実装を端末の中で調べ、報告書だけを置く（6 時間に 1 回）。
            if (r != false) runCatching { WorldProbe.maybeRun(context, ::uploadFile) }
            // 12/31 利用者「必要な知識や道具を即時結びつけられるように見えないので見直して」：知識の引き出しの取り逃しを DB で確かめ、結果だけ置く。
            if (r != false) runCatching { RetrievalAudit.maybeRun(context, dao, ::uploadFile) }
            // 12/30 段階 2-1a：自分のソースの写しを作業場所の self/ に置く（main が変わったときだけ・6 時間に 1 回まで）。
            // 段階 2-1c-2：自分を直す作業が待っていて、動いているものが無ければ、6 時間を待たずに今の main に揃える（古い写しへの直しを出さない）。
            if (r != false) runCatching {
                val self = dao.getAllWorkTasks().filter { it.purpose?.startsWith(SelfPatchTool.MARKER) == true }
                // 中断の作業も self/ を直しかけていることがあるので「動いている」に数え、揃えない。
                val running = self.count { it.runState == "running" || it.progressState in setOf("進行中", "中断") }
                val waiting = self.count { it.progressState == "未着手" && it.runState != "running" }
                val sync = SelfSource.syncBeforeSelfTask(waiting, running)
                val before = SelfSource.baseSha(context)
                SelfSource.refresh(context, this@ResultsReporter, force = sync)
                if (sync && SelfSource.baseSha(context) != before) FeatureUsage.hit("selfSourceSyncBeforeTask")
            }
            // 12/31 E-3c [急ぎ]：共有の作業場所のファイル数を測り、確認の写しの上限に近づいたら古い残り物を退避する（10 分に 1 回まで）。
            if (r != false) runCatching { WorkspaceTidy.maybeRun(context) }
            // 12/29 12:32：仮想世界のつなぎ役（世界の要求にモデルで答える）。書き戻しを待たせないよう別に動かす（8 分に 1 回・1 番だけ）。
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob()).launch { runCatching { WorldBridge.maybeRun(context) } }
            return r == true
        } finally {
            if (builtMs < 0) outcome += "（途中=$partName）"
            mark("done")
            noteAttempt(started, builtMs, System.currentTimeMillis() - started, outcome)
            val ok = outcome == "書いた" || outcome == "同じ内容"
            runCatching { Heartbeat.noteReport(context, ok, outcome == "書いた", if (ok) null else (lastErrorClass ?: if (builtMs < 0) NetFailure.INTERNAL else NetFailure.UNKNOWN), if (ok) null else outcome) }
        }
    }

    private fun noteAttempt(started: Long, builtMs: Long, totalMs: Long, outcome: String) = runCatching {
        val p = context.getSharedPreferences("results_reporter", Context.MODE_PRIVATE)
        val list = p.getString("attempts", "").orEmpty().split('\n').filter { it.isNotBlank() }
        val t = java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN).format(java.util.Date(started))
        val line = "$t 作成 ${if (builtMs < 0) "-" else (builtMs / 1000).toString()}秒・全体 ${totalMs / 1000}秒・$outcome"
        p.edit().putString("attempts", (list + line).takeLast(12).joinToString("\n")).apply()
    }

    /** 書いたら true、失敗なら false、前回と同じ内容なら null。 */
    private suspend fun reportInner(auth: String, force: Boolean, onBuilt: () -> Unit): Boolean? {
        val body = buildReport()
        mark("upload")
        onBuilt()
        // 01/02 18:45：字下げをやめて約 40% 小さくする（読む側は JSON として読むだけ）。
        val text = Json.encodeToString(JsonObject.serializer(), body)
        val hash = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
        val prefs = context.getSharedPreferences("results_reporter", Context.MODE_PRIVATE)
        if (!force && prefs.getString("hash", null) == hash) return null
        if (!ensureBranch(auth)) return false
        val existing = call(auth, "GET", "/repos/$REPO/contents/$PATH?ref=$BRANCH", null)
        val sha = existing?.let { runCatching { Json.parseToJsonElement(it).jsonObject["sha"]?.jsonPrimitive?.contentOrNull }.getOrNull() }
        val put = buildJsonObject {
            put("message", "results: ${body["generatedAt"]?.jsonPrimitive?.contentOrNull}")
            put("branch", BRANCH)
            put("content", Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP))
            if (sha != null) put("sha", sha)
        }
        val ok = call(auth, "PUT", "/repos/$REPO/contents/$PATH", put.toString(), uploadHttp) != null
        if (ok) prefs.edit().putString("hash", hash).apply()
        return ok
    }

    private suspend fun buildReport(): JsonObject {
        val ids = context.getSharedPreferences(TaskInbox.PREFS, Context.MODE_PRIVATE).getStringSet(TaskInbox.KEY_IDS, emptySet()).orEmpty().sorted()
        val pm = context.packageManager
        fun version(pkg: String) = runCatching { androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(pm.getPackageInfo(pkg, 0)) }.getOrNull()
        return buildJsonObject {
            put("generatedAt", java.time.OffsetDateTime.now(java.time.ZoneId.of("Asia/Tokyo")).toString())
            put("appSha", com.androidharness.app.BuildConfig.GIT_SHA)
            put("reportAttempts", JsonArray(context.getSharedPreferences("results_reporter", Context.MODE_PRIVATE)
                .getString("attempts", "").orEmpty().split('\n').filter { it.isNotBlank() }.map { JsonPrimitive(it) }))
            put("executorVersion", version("com.androidharness.executor"))
            put("verifierVersion", version("com.androidharness.verifier"))
            val rw = context.getSharedPreferences("resumption_worker", Context.MODE_PRIVATE)
            put("resumptionLastRun", rw.getLong("last_run", 0L))
            put("resumptionLastAllowed", rw.getBoolean("last_allowed", false))
            put("runInBackground", runInBackground())
            // 使えるモデルの自動選択の結果（サービス名・モデル名・可否・誤りの要約だけ。キーは含めない）。
            val app = context.applicationContext as? com.androidharness.app.HarnessApp
            app?.container?.modelScout?.let { scout ->
                put("modelScoutAt", scout.lastRunAt())
                put("modelLimits", com.androidharness.app.llm.ModelCooldown.summary())
                put("usage", app.container.supervision.usageText())
                // 次世代 B：自己モデル（経験の集計）と経験の件数。
                mark("selfModel")
                put("selfModel", buildJsonArray {
                    for (c in runCatching { SelfModel.compute(dao) }.getOrDefault(emptyList())) add(kotlinx.serialization.json.JsonPrimitive(SelfModel.format(c)))
                })
                put("experiences", runCatching { dao.recentExperiences(500).size }.getOrDefault(0))
                // 次世代 C：知識（種類・状態・確からしさ・使った回数／そのときの成功）と学習の状況。
                put("learned", app.container.learner.learnedCount())
                put("health", com.androidharness.app.automation.Housekeeping(app).health())
                put("autoInstall", buildJsonArray { com.androidharness.app.automation.SilentInstaller.log(app).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                com.androidharness.app.automation.SelfCheck(app).lastReport()?.let { put("selfCheck", it) }
                mark("predictions")
                put("predictions", buildJsonArray { runCatching { com.androidharness.app.automation.Predictor.summary(dao) }.getOrDefault(emptyList()).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                mark("efficiency")
                put("efficiency", buildJsonArray { runCatching { com.androidharness.app.automation.SelfDiagnosis(app).efficiencyByDay() }.getOrDefault(emptyList()).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                mark("freeProviders")
                put("freeProviders", buildJsonArray {
                    val have = runCatching { app.container.providers.providers.first().map { it.baseUrl.substringAfter("://").substringBefore('/').lowercase() }.toSet() }.getOrDefault(emptySet())
                    runCatching { com.androidharness.app.llm.ModelsDev.freeProviders() }.getOrDefault(emptyList())
                        .filter { (i, _) -> i.api?.substringAfter("://")?.substringBefore('/')?.lowercase() !in have }
                        .take(60).forEach { (i, ms) -> add(kotlinx.serialization.json.JsonPrimitive("${i.name}（${i.api ?: "アドレス不明"}）無料 ${ms.size}：${ms.take(4).joinToString()}")) }
                })
                put("fxSimWatch", buildJsonArray { FxSimWatch.log(app).takeLast(30).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                put("termuxWatchdog", buildJsonArray { TermuxWatchdog.log(app).takeLast(30).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                mark("efficiencyByModel")
                put("efficiencyByModel", buildJsonArray { runCatching { com.androidharness.app.automation.SelfDiagnosis(app).efficiencyByModel() }.getOrDefault(emptyList()).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                mark("idleMinutes")
                put("idleMinutes", buildJsonArray { com.androidharness.app.automation.SelfDiagnosis(app).idleByDay().forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                // 評価基盤（12/22）：成果・生産性・禁止操作・記憶・予測・自律性・マルチタスク・モデル別を期間別に集計（AI は呼ばない）。
                mark("evaluation")
                // 12/31 16:45 利用者「処理落ちしてる？」：評価の集計は 1 回 平均 170〜194 秒・最長 1,127 秒で、書き戻し（3〜5 分ごと）のたびに作っていた。
                // 15 分に 1 回だけ作り直し、その間は前の集計を出す。
                // 01/01 16:00 E-1f：15 分ごとの作り直しの回は書き戻しの作成が 67〜124 秒（評価の部分 平均 134 秒）になり、完了の条件（作成 30 秒未満）を
                // 満たさなかった。作り直しは別に動かし、書き戻しは前の集計を出す（初めての 1 回だけは待つ）。
                val cache = evalCache
                if (cache != null) {
                    put("evaluation", cache.second)
                    // 01/02 利用者「0時に更新されているようにして」：日が変わったら 15 分を待たずに作り直す（前日の日ごとの行をすぐ出す）。
                    val dayStart0 = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
                    if ((System.currentTimeMillis() - cache.first >= 15 * 60_000L || cache.first < dayStart0) && !evalBuilding) {
                        evalBuilding = true
                        detachedScope.launch {
                            runCatching { com.androidharness.app.automation.EvaluationCollector.collect(app) }
                                .onSuccess { evalCache = System.currentTimeMillis() to it }
                            evalBuilding = false
                        }
                    }
                } else runCatching { com.androidharness.app.automation.EvaluationCollector.collect(app) }
                    .onSuccess { evalCache = System.currentTimeMillis() to it; put("evaluation", it) }
                    .onFailure { put("evaluationError", kotlinx.serialization.json.JsonPrimitive(it.message.orEmpty().take(200))) }
                mark("discovery")
                put("discovery", buildJsonArray { com.androidharness.app.automation.Discovery(app).log().forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                runCatching { put("weaknessEffect", buildJsonArray { com.androidharness.app.automation.Discovery(app).weaknessEffect().forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }) }
                mark("goals")
                // 01/01 利用者「色んなページに完了したタスクが残り続けている」「今日終わったタスクの一覧がどこにもない」：
                // 終わった作業は今日と昨日に終わった分だけ載せ（5,901 件が毎回積み上がっていた）、今日・昨日に終わった作業の一覧を別に載せる。
                val allTasks = runCatching { dao.getAllWorkTasks() }.getOrDefault(emptyList())
                val dayStart = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
                val endStates = setOf("完了", "却下", "失敗")
                val keepFrom = dayStart - 24 * 60 * 60_000L
                put("goalsFinishedTotal", allTasks.count { it.progressState in endStates })
                put("doneRecent", buildJsonArray {
                    allTasks.filter { it.progressState in endStates && it.updatedAt >= keepFrom }.sortedByDescending { it.updatedAt }.take(400).forEach { t ->
                        add(buildJsonObject {
                            put("id", t.id); put("title", t.title.take(80)); put("state", t.progressState); put("at", t.updatedAt)
                            put("parent", t.parentId ?: "")
                        })
                    }
                })
                put("goals", buildJsonArray {
                    for (g in allTasks) {
                        if (g.progressState in endStates && g.updatedAt < keepFrom) continue
                        val m = runCatching { dao.taskMeta(g.id) }.getOrNull() ?: continue
                        if (m.kind !in setOf("GOAL_LONG", "GOAL_MID") && m.origin != "DISCOVERY") continue
                        add(kotlinx.serialization.json.JsonPrimitive("${m.kind} ${g.id} ${g.progressState} 親=${g.parentId} " +
                            "点=${"%.2f".format(com.androidharness.app.automation.Discovery.score(m, true))} ${g.title.take(60)}"))
                    }
                })
                put("textSimilarity", com.androidharness.app.automation.KnowledgeBase.textSimilarity())
                app.container.learner.lastError()?.let { put("learnerError", it) }
                mark("knowledge")
                val allK = runCatching { dao.allKnowledge(5000) }.getOrDefault(emptyList())
                put("knowledgeCount", allK.size)
                put("knowledgeByStatus", allK.groupingBy { it.status }.eachCount().entries.joinToString(" ") { "${it.key}=${it.value}" })
                // フェーズ 8 段階 3 子 3：確定度ごとの件数（判断の記録は「なし」）。
                put("knowledgeByCertainty", allK.groupingBy { it.certainty ?: "なし" }.eachCount().entries.joinToString(" ") { "${it.key}=${it.value}" })
                runCatching { put("knowledgeProfile", KnowledgeProfile.build(allK)) }
                put("linkCount", runCatching { dao.linkCount() }.getOrDefault(0))
                put("linksByRelation", runCatching { dao.linkCountsByRelation().joinToString(" ") }.getOrDefault(""))
                put("contradictions", buildJsonArray {
                    for (l in runCatching { dao.linksByRelation("CONTRADICTS", 10) }.getOrDefault(emptyList()))
                        add(kotlinx.serialization.json.JsonPrimitive("${l.fromId} ⇔ ${l.toId}（根拠 ${l.evidence}）"))
                })
                put("knowledge", buildJsonArray {
                    for (k in allK.take(150)) add(kotlinx.serialization.json.JsonPrimitive(
                        "${k.id} ${k.status} ${k.type} c=${"%.2f".format(k.confidence)} ${k.successesWhenUsed}/${k.uses} [${k.conditions}] ${k.text}".take(260)))
                })
                // 記憶の設計 M2：最近の検索（候補と経路、除外の内訳、入れたもの、結果）。
                mark("retrievals")
                put("retrievals", buildJsonArray {
                    for (r in runCatching { dao.recentRetrievals(10) }.getOrDefault(emptyList())) add(kotlinx.serialization.json.JsonPrimitive(
                        "${r.taskId} 結果=${r.outcome ?: "作業中"} 入れた=${r.injected.ifEmpty { "なし" }} 除外=${r.excluded.ifEmpty { "なし" }} 候補=${r.candidates.take(300)}"))
                })
                mark("experienceKnowledge")
                put("experienceKnowledge", buildJsonArray {
                    for (e in runCatching { dao.recentExperiences(500) }.getOrDefault(emptyList()).filter { it.knowledgeUsed != null })
                        add(kotlinx.serialization.json.JsonPrimitive("${e.taskId} ${e.outcome} first=${e.verifyPassedFirst} ${e.tokens}tok ${e.minutes}分 k=${e.knowledgeUsed}"))
                })
                mark("bench")
                runCatching { put("bench", Bench.report(context)) }
                mark("daily")
                runCatching { put("daily", dailyBreakdown(dao)) }
                mark("queue")
                runCatching { put("queue", PriorityLog.snapshot(context, dao)) }
                runCatching { put("cooldownCycles", kotlinx.serialization.json.JsonArray(com.androidharness.app.llm.ModelCooldown.learnedCycles().entries.map {
                    kotlinx.serialization.json.JsonPrimitive("${it.key.substringAfter('|')} ${it.value.loMs / 60_000}〜${it.value.hiMs / 60_000} 分（${it.value.n} 回）") })) }
                runCatching { val now = System.currentTimeMillis(); put("cooling", kotlinx.serialization.json.JsonArray(com.androidharness.app.llm.ModelCooldown.cooling().entries
                    .sortedBy { it.value }.map { kotlinx.serialization.json.JsonPrimitive("${it.key.substringAfter('|')} あと ${(it.value - now) / 60_000} 分" +
                        com.androidharness.app.llm.ModelCooldown.reasonOf(it.key).let { r -> if (r.isBlank()) "" else "（理由：$r）" }) })) }
                mark("codeVolume")
                runCatching { put("codeVolume", CodeVolume.snapshot()) }
                // 12/29 利用者「難易度を推定するべき」「弱いモデルでも時間をかければできるのか」：見積もった難しさの当たりと、時間・回数ごとの合格（記録だけ）。
                mark("effortStats")
                runCatching { put("effortStats", EffortStats.snapshot(context, dao)) }
                // 12/29 利用者「作ったものはハーネス自身のものも含めて仕様をすべてまとめる」：自分の作業場所のファイルの一覧（仕様サイトの元）。
                mark("products")
                runCatching { put("products", ProductInventory.snapshot(context, dao)) }
                // 12/29：説明書の画面を撮る操作者の状態（撮った手順の版・最後に撮った時刻・結果）。
                mark("manualShots")
                runCatching { put("manualShots", com.androidharness.app.manual.OperatorSession.status(context)) }
                runCatching { put("worldProbe", WorldProbe.status(context)) }
                runCatching { put("selfSource", SelfSource.status(context)) }
                runCatching { put("workspaceTidy", WorkspaceTidy.status(context)) }
                // 段階 2-1c-3a：自分を直す作業の数と、提案の出た・断られた数・理由（どこで止まったかを見る・記録だけ）。
                runCatching {
                    val self = (dao.getAllWorkTasks() + dao.recentFinishedTasks(500)).distinctBy { it.id }
                        .filter { it.purpose?.startsWith(SelfPatchTool.MARKER) == true }
                    put("selfPatch", SelfPatchProposer.summary(self.map { it.progressState }, SelfPatchProposer.log(context)))
                }
                runCatching { put("worldBridge", WorldBridge.status(context)) }
                // 12/28 17:32 定期点検：始められる作業 30 件で動いている 2 件の違和感は、電池 50% 未満で上限 3 だった（上限の理由の日の回数でしか分からなかった）。
                // 書き出した時点の同時の上限とその分かれ（Discovery.limitFor・limitReason）を出す（記録だけ）。
                runCatching { put("runLimitNow", buildJsonObject { put("v", Discovery.limitFor(context)); put("why", Discovery.limitReason(context)) }) }
                mark("goalLedger")
                runCatching { put("goalLedger", GoalLedger.snapshot(dao)) }
                runCatching { put("featureUsage", kotlinx.serialization.json.JsonObject(FeatureUsage.snapshot().mapValues { kotlinx.serialization.json.JsonPrimitive(it.value) })) }
                mark("advisor")
                runCatching { put("advisor", Advisor.report(context, (context.applicationContext as com.androidharness.app.HarnessApp).container)) }
                mark("models")
                put("models", buildJsonArray {
                    for (p in scout.lastResults()) add(kotlinx.serialization.json.JsonPrimitive(
                        "${if (p.ok) "OK" else "NG"} ${p.provider}:${p.model} ${p.latencyMs}ms ${p.error.orEmpty()}".take(240)))
                })
                put("activeModel", runCatching { app.container.settings.settings.first().let { "${it.activeProviderId}:${it.activeModel}" } }.getOrNull())
                // 12/29：featureUsage の limitShared_<提供元>・limitSeparate_<提供元> や modelLimits は提供元を ID でしか出さないので、
                // どの提供元が上限をまとめてかけるか判定できなかった。ID と名前・接続先のホスト・公式で分かる上限のかかり方を出す（キーは出さない）。
                runCatching { put("providers", buildJsonArray {
                    for (p in app.container.providers.providers.first()) add(buildJsonObject {
                        put("id", p.id); put("name", p.name); put("type", p.type.name)
                        put("host", runCatching { java.net.URI(p.baseUrl).host }.getOrNull().orEmpty())
                        put("scope", com.androidharness.app.llm.ProviderLimitScope.of(p.baseUrl, p.type).name)
                        put("enabled", p.enabled)
                    })
                }) }
            }
            mark("tasks")
            put("tasks", buildJsonArray {
                // 自分で作った作業（発見）のうち、止まっている・失敗したものも出す（流れの終わりで原因を調べるため。最大 10 件）。
                val autoIds = runCatching {
                    dao.getAllWorkTasks().filter { it.progressState in setOf("中断", "失敗", "進行中") && it.id !in ids }
                        .filter { g -> dao.taskMeta(g.id)?.let { it.origin == "DISCOVERY" && it.kind !in setOf("GOAL_LONG", "GOAL_MID") } == true }
                        .sortedByDescending { it.updatedAt }.take(10).map { it.id }
                }.getOrDefault(emptyList())
                // 自己診断の作業（origin=SELFDIAG）は状態を問わず直近 3 件を出す（成果・失敗を定期点検で確かめるため）。
                val selfDiagIds = runCatching {
                    dao.getAllWorkTasks().filter { it.id.startsWith("selfdiag-") && it.id !in ids && it.id !in autoIds }
                        .sortedByDescending { it.updatedAt }.take(3).map { it.id }
                }.getOrDefault(emptyList())
                for (id in ids + autoIds + selfDiagIds) {
                    val t = dao.getWorkTask(id) ?: continue
                    add(buildJsonObject {
                        put("id", t.id)
                        put("title", t.title)
                        put("state", t.progressState)
                        put("retryCount", t.retryCount)
                        put("resumptionAttempts", t.resumptionAttemptCount)
                        put("updatedAt", t.updatedAt)
                        val session = t.sessionId?.let { dao.session(it) }
                        val project = session?.projectId?.let { dao.project(it) }
                        put("workspaceKind", project?.kind)
                        // このタスクで使われたモデルとトークン量（自動で選んだモデルで動いたかを確かめる）。
                        t.sessionId?.let { sid ->
                            val ev = runCatching { dao.usageEventsForSession(sid).first() }.getOrDefault(emptyList())
                            put("models", ev.groupBy { it.model }.entries.joinToString(", ") { (m, v) -> "$m=${v.sumOf { it.inputTokens + it.outputTokens }}/${v.size}" })
                        }
                        // 止まっている・失敗した作業は、作業の流れの終わり 15 件を出す（遠くから原因を調べるため。秘密は伏せる）。
                        if (t.progressState in setOf("中断", "失敗", "進行中")) t.sessionId?.let { sid ->
                            put("trace", (context.applicationContext as com.androidharness.app.HarnessApp).container.learner.traceOf(sid).lines().takeLast(15).joinToString("\n").take(3000))
                        }
                        // AI が plan_subtasks で分けた子タスク（目標から自分で立てたタスク）。
                        put("children", buildJsonArray {
                            for (c in dao.getWorkTasks(id).take(20)) add(buildJsonObject {
                                put("id", c.id)
                                put("title", c.title)
                                put("state", c.progressState)
                                put("verification", c.verificationMethod?.take(400))
                                put("errors", buildJsonArray {
                                    for (e in dao.getErrorRecordsByTask(c.id).take(3)) add(kotlinx.serialization.json.JsonPrimitive("${e.errorClass}: ${e.message.take(300)}"))
                                })
                            })
                        })
                        // このタスクの確認コマンドを、確認用アプリで実行した記録（新しい順に 2 件まで）。
                        val commands = runCatching {
                            Json.parseToJsonElement(t.verificationMethod.orEmpty()).jsonObject["checks"]!!.let { it as kotlinx.serialization.json.JsonArray }
                                .mapNotNull { (it as? JsonObject)?.get("command")?.jsonPrimitive?.contentOrNull }
                        }.getOrDefault(emptyList())
                        put("verifications", buildJsonArray {
                            val logs = File(context.filesDir, "diagnostics/verify").listFiles()?.sortedByDescending { it.name }.orEmpty()
                            for (f in logs) {
                                val text = runCatching { f.readText() }.getOrNull() ?: continue
                                if (commands.none { text.startsWith("command=$it\n") }) continue
                                add(kotlinx.serialization.json.JsonPrimitive(text))
                            }
                        }.let { arr -> kotlinx.serialization.json.JsonArray(arr.take(2)) })
                        put("errors", buildJsonArray {
                            for (e in dao.getErrorRecordsByTask(id).take(8)) add(buildJsonObject {
                                put("at", e.occurredAt)
                                put("stage", e.stage)
                                put("class", e.errorClass)
                                put("exitCode", e.exitCode)
                                // 確認結果などの要約。試験タスクの出力だけだが、念のため長さを切る。
                                put("message", e.message.take(600))
                            })
                        })
                    })
                }
            })
            mark("exits")
            put("exits", buildJsonArray {
                File(context.filesDir, "diagnostics").listFiles { f -> f.name.startsWith("exit-") }?.sortedByDescending { it.name }?.take(3)?.forEach { f ->
                    add(kotlinx.serialization.json.JsonPrimitive(runCatching { f.readLines().take(40).joinToString("\n") }.getOrDefault("")))
                }
            })
            // 落ちた以外の終わり方（低メモリ・OS の停止など）。書き戻しが止まった原因の見分けに使う（12/28）。
            put("exitsOther", buildJsonArray {
                runCatching { File(context.filesDir, "diagnostics/exit-other.txt").takeIf { it.exists() }?.readLines() }.getOrNull()
                    ?.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
            })
        }
    }

    private suspend fun runInBackground(): Boolean? = runCatching {
        (context.applicationContext as com.androidharness.app.HarnessApp).container.settings.settings.first().runInBackground
    }.getOrNull()

    /**
     * 12/29：説明書の画像など、latest.json 以外のファイルを harness-results に置く（中身が同じなら書かない）。
     * 置けたら true。公開のリポジトリなので、渡す側で個人の情報を除いておく。
     */
    suspend fun uploadFile(path: String, bytes: ByteArray, message: String): Boolean = withContext(Dispatchers.IO) {
        if (!context.packageName.endsWith(".debug")) return@withContext false
        val auth = runCatching { token()?.takeIf { it.isNotBlank() } }.getOrNull() ?: return@withContext false
        if (!ensureBranch(auth)) return@withContext false
        val existing = call(auth, "GET", "/repos/$REPO/contents/$path?ref=$BRANCH", null)
        val obj = existing?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
        val sha = obj?.get("sha")?.jsonPrimitive?.contentOrNull
        // GitHub の blob の sha（"blob 長さ\0" + 中身 の SHA-1）が同じなら書かない。
        val md = MessageDigest.getInstance("SHA-1")
        md.update("blob ${bytes.size}\u0000".toByteArray()); md.update(bytes)
        if (sha != null && sha == md.digest().joinToString("") { "%02x".format(it) }) return@withContext true
        val put = buildJsonObject {
            put("message", message); put("branch", BRANCH)
            put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
            if (sha != null) put("sha", sha)
        }
        call(auth, "PUT", "/repos/$REPO/contents/$path", put.toString()) != null
    }

    /** 12/30 段階 2-1a：main の今の版の印（コミットの sha）。取れなければ null。 */
    suspend fun mainSha(): String? = withContext(Dispatchers.IO) {
        val auth = runCatching { token()?.takeIf { it.isNotBlank() } }.getOrNull() ?: return@withContext null
        call(auth, "GET", "/repos/$REPO/commits/main", null)?.let { runCatching { Json.parseToJsonElement(it).jsonObject["sha"]?.jsonPrimitive?.contentOrNull }.getOrNull() }
    }

    /** 12/30 段階 2-1b-2：自分の直しの提案（SelfPatchProposer）を出すための REST 呼び出し。判定側のトークンを使い、実行用アプリには渡さない。 */
    suspend fun githubCall(method: String, path: String, json: String?): String? = withContext(Dispatchers.IO) {
        val auth = runCatching { token()?.takeIf { it.isNotBlank() } }.getOrNull() ?: return@withContext null
        call(auth, method, path, json)
    }

    /** 12/30 段階 2-1a：指定の版のソースの zip（32MB まで）。取れなければ null。 */
    suspend fun downloadZip(sha: String): ByteArray? = withContext(Dispatchers.IO) {
        val auth = runCatching { token()?.takeIf { it.isNotBlank() } }.getOrNull() ?: return@withContext null
        runCatching {
            http.newCall(Request.Builder().url("https://api.github.com/repos/$REPO/zipball/$sha")
                .header("Authorization", "Bearer $auth").header("X-GitHub-Api-Version", "2022-11-28").get().build()).execute().use { r ->
                if (!r.isSuccessful) { lastError = "zipball → ${r.code}"; return@use null }
                val len = r.body?.contentLength() ?: -1
                if (len > 32L * 1024 * 1024) { lastError = "zipball が大きすぎる（$len）"; return@use null }
                r.body?.bytes()?.takeIf { it.size <= 32 * 1024 * 1024 }
            }
        }.onFailure { lastError = "zipball → ${it.javaClass.simpleName}: ${it.message}" }.getOrNull()
    }

    /** 結果用のブランチがなければ、main から作る。 */
    private fun ensureBranch(auth: String): Boolean {
        if (call(auth, "GET", "/repos/$REPO/git/ref/heads/$BRANCH", null) != null) return true
        val main = call(auth, "GET", "/repos/$REPO/git/ref/heads/main", null) ?: return false
        val sha = runCatching { Json.parseToJsonElement(main).jsonObject["object"]!!.jsonObject["sha"]!!.jsonPrimitive.content }.getOrNull() ?: return false
        return call(auth, "POST", "/repos/$REPO/git/refs", buildJsonObject { put("ref", "refs/heads/$BRANCH"); put("sha", sha) }.toString()) != null
    }

    private fun call(auth: String, method: String, path: String, json: String?, client: OkHttpClient = http): String? = runCatching {
        val body = json?.toRequestBody("application/json".toMediaType())
        client.newCall(Request.Builder().url("https://api.github.com$path")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("Authorization", "Bearer $auth")
            .method(method, body).build()).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (r.isSuccessful) text else {
                    // ブランチの有無を確かめる GET の 404 は失敗ではない。
                    if (!(method == "GET" && r.code == 404)) { lastError = "$method $path → ${r.code} ${text.take(200)}"; lastErrorClass = NetFailure.ofHttp(r.code, text) }
                    null
                }
            }
    }.onFailure { lastError = "$method $path → ${it.javaClass.simpleName}: ${it.message}"; lastErrorClass = NetFailure.ofThrowable(it) }.getOrNull()

    companion object {
        const val REPO = TaskInbox.REPO
        const val BRANCH = "harness-results"
        const val PATH = "results/latest.json"
    }

    /**
     * 12/26 利用者「25 日の完了件数が前日の半分だったのは問題ないか」：日ごと（日本時間・直近 3 日）に、実行の枠の使い道を比べる。
     * 実行の回の状態ごとの分とトークン、作業の外（作業探し・相談役など、作業のチャット以外）のトークン、モデルごとのトークンと 1 分あたりのトークン。
     */
    private suspend fun dailyBreakdown(dao: HarnessDao) = kotlinx.serialization.json.buildJsonArray {
        val z = java.time.ZoneId.of("Asia/Tokyo")
        val today = java.time.LocalDate.now(z)
        val since = today.minusDays(2).atStartOfDay(z).toInstant().toEpochMilli()
        val runs = dao.runEventsSince(since)
        val usage = dao.usageEventsSince(since)
        val taskSessions = runs.map { it.sessionId }.toSet()
        for (d in 2 downTo 0) {
            val day = today.minusDays(d.toLong()); val a = day.atStartOfDay(z).toInstant().toEpochMilli(); val b = a + 24 * 60 * 60_000L
            val rn = runs.filter { it.startedAt in a until b }
            val us = usage.filter { it.createdAt in a until b }
            fun tokOf(r: com.androidharness.app.data.db.RunEventEntity) = us.filter { it.sessionId == r.sessionId && it.createdAt in r.startedAt..r.endedAt }.sumOf { it.inputTokens + it.outputTokens }
            add(kotlinx.serialization.json.buildJsonObject {
                put("day", day.toString())
                put("runs", rn.size)
                put("byStatus", kotlinx.serialization.json.buildJsonObject { rn.groupBy { it.status }.forEach { (k, v) -> put(k, kotlinx.serialization.json.buildJsonObject {
                    put("runs", v.size); put("minutes", v.sumOf { it.endedAt - it.startedAt } / 60_000); put("tokens", v.sumOf(::tokOf)) }) } })
                put("tokensAll", us.sumOf { it.inputTokens + it.outputTokens })
                put("tokensOutsideTasks", us.filter { it.sessionId !in taskSessions }.sumOf { it.inputTokens + it.outputTokens })
                // 12/30 09:32 定期点検：成功 1 件のトークンが増えたのが「呼ぶ回数が増えた」か「1 回に送る量（文脈）が増えた」かを分ける（記録だけ）。
                // 合格した実行の回の、モデルを呼んだ回数・1 回の平均の入力と出力のトークン・キャッシュに当たった入力の割合。
                val okCalls = rn.filter { it.status == "completed" }.flatMap { r -> us.filter { it.sessionId == r.sessionId && it.createdAt in r.startedAt..r.endedAt } }
                val okRuns = rn.count { it.status == "completed" }
                put("callsCompleted", kotlinx.serialization.json.buildJsonObject {
                    put("calls", okCalls.size)
                    put("callsPerRun", if (okRuns > 0) okCalls.size * 10 / okRuns / 10.0 else 0.0)
                    put("inputPerCall", if (okCalls.isNotEmpty()) okCalls.sumOf { it.inputTokens } / okCalls.size else 0L)
                    put("outputPerCall", if (okCalls.isNotEmpty()) okCalls.sumOf { it.outputTokens } / okCalls.size else 0L)
                    val inp = okCalls.sumOf { it.inputTokens }
                    put("cachedPct", if (inp > 0) okCalls.sumOf { it.cachedTokens } * 100 / inp else 0L)
                })
                put("byModel", kotlinx.serialization.json.buildJsonArray {
                    rn.groupBy { it.model ?: "不明" }.entries.sortedByDescending { e -> e.value.sumOf { it.endedAt - it.startedAt } }.take(8).forEach { (m, v) ->
                        val min = v.sumOf { it.endedAt - it.startedAt } / 60_000.0; val t = v.sumOf(::tokOf)
                        // 01/02 05:40 定期点検（E-2a-2c）：cachedPct（提供元の先頭の使い回し）の落ちがモデルの寄りか指示文の変化かを分けるため、合格した実行のモデル別の値も出す（記録だけ）。
                        val mc = v.filter { it.status == "completed" }.flatMap { r -> us.filter { it.sessionId == r.sessionId && it.createdAt in r.startedAt..r.endedAt } }
                        val mIn = mc.sumOf { it.inputTokens }
                        add(kotlinx.serialization.json.buildJsonObject { put("model", m); put("runs", v.size); put("completed", v.count { it.status == "completed" })
                            put("minutes", min.toLong()); put("tokens", t); put("tokensPerMin", if (min > 0) (t / min).toLong() else 0L)
                            put("okCalls", mc.size); put("cachedPct", if (mIn > 0) mc.sumOf { it.cachedTokens } * 100 / mIn else 0L) })
                    }
                })
            })
        }
    }
}
