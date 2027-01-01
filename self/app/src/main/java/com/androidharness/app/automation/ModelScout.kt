package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.agent.LeanMode
import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.Role
import com.androidharness.app.data.ProviderRepository
import com.androidharness.app.data.SettingsRepository
import com.androidharness.app.llm.FallbackPolicy
import com.androidharness.app.llm.FallbackTarget
import com.androidharness.app.llm.ProviderConfig
import com.androidharness.app.llm.ProviderFactory
import com.androidharness.app.llm.RequestOptions
import com.androidharness.app.llm.StreamEvent
import com.androidharness.app.llm.ToolSchema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * 使えるモデルを探して、自動で選ぶ（12/15 利用者の決定）。
 *
 * API キーが入っているサービスの一覧から候補を選び、それぞれに「道具を呼べるか」を小さな依頼で試す。
 * 道具を呼べたモデルを強そうな順（名前の規模など）に並べ、1 番目を使うモデルに、続く最大 4 つを失敗時の切り替え先にする。
 * 無料枠の上限に収まるよう、選んだモデルは軽量モード（LeanMode）で使う。
 */
class ModelScout(
    private val context: Context,
    private val providers: ProviderRepository,
    private val settings: SettingsRepository,
) {
    @Serializable
    data class Probe(val providerId: String, val provider: String, val model: String, val ok: Boolean,
        val latencyMs: Long, val score: Double, val error: String? = null,
        /** 道具の引数で字下げ（連続した空白）を保てたか。null は確かめられなかった（12/20 点検）。 */
        val indentOk: Boolean? = null)

    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    /** 最後の結果（結果の書き戻しで使う）。 */
    fun lastResults(): List<Probe> = runCatching {
        json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(Probe.serializer()), prefs().getString("results", "[]").orEmpty())
    }.getOrDefault(emptyList())

    /** 選び方を変えた版では、24 時間を待たずに選び直す（[VERSION]）。 */
    fun lastRunAt(): Long = if (prefs().getInt("version", 1) < VERSION) 0L else prefs().getLong("run_at", 0L)

    private fun prefs() = context.getSharedPreferences("model_scout", Context.MODE_PRIVATE)

    /** 有効な提供元の組（id とアドレス）。前回の選び直しから変わったら（利用者が追加した等）すぐ選び直す（12/22）。 */
    private suspend fun providersSig(): String = providers.providers.first().filter { it.enabled }
        .map { it.id + "@" + it.baseUrl }.sorted().joinToString(",").hashCode().toString()

    suspend fun providersChanged(): Boolean = runCatching { prefs().getString("providers_sig", null) != providersSig() }.getOrDefault(false)

    /** 試して選ぶ。[apply] が true なら、使うモデルと切り替え先を設定する。結果の要約を返す。 */
    suspend fun run(apply: Boolean = true): String = lock.withLock {
        withContext(Dispatchers.IO) {
            val configs = providers.providers.first().filter { it.enabled && candidateProvider(it) }
            // 12/21 利用者の仕様：登録済みの提供元のモデルを全部試し、使えるものを全部記録して順に使う。
            // 一度試したモデルは試し直さない（12/23 利用者）。提供終了（404）は試さない。
            // 使えるもの全部が使えなくなったときだけ、新しい提供元を探す（Housekeeping.watchQuota）。
            val previous = lastResults().associateBy { "${it.providerId}|${it.model}" }
            // 12/23 利用者「1 つ試して駄目なら提供元ごとやめるのではなく、提供元のモデルを全部 1 回ずつ試す。有料だったものだけ外す。
            // 一度も試していないものは無しで」：提供元ごと外す印（paid_only_）は廃止し、モデル 1 件ごとに外す（[markExcluded]）。
            prefs().edit().apply { prefs().all.keys.filter { it.startsWith("paid_only_") }.forEach { remove(it) } }.apply()
            val jobs = mutableListOf<Triple<ProviderConfig, String, String>>()
            val results = java.util.Collections.synchronizedList(mutableListOf<Probe>())
            for (cfg in configs) {
                val key = providers.apiKey(cfg.id)?.takeIf { it.isNotBlank() } ?: continue
                // 12/23：キーそのものが使えない（前回、その提供元の全モデルが 401）なら、キーが変わるまで試さない
                // （UnoRouter：キーが表示されないまま作られ、243 モデル全部が「このキーは使えない状態」）。
                if (prefs().getString("bad_key_${cfg.id}", null) == key.hashCode().toString()) continue
                // 12/23 実測：新しく登録した提供元（EmpirioLabs・Token Harbor・OrcaRouter）は、モデル一覧が画面で一度も
                // 取られておらず、登録時に選んだ 1 件（音声用や有料のもの）しか試していなかった。一覧が空なら、ここで取りに行く。
                if (runCatching { providers.catalog(cfg.id) }.getOrDefault(emptyList()).isEmpty())
                    runCatching { providers.refreshCatalog(cfg.id, automatic = true) }
                // 無料と名前で分かるもの（:free・-free・free）を先に試す（有料は 402 で落ちるだけなので後回し）。
                val models = runCatching { providers.catalog(cfg.id) }.getOrDefault(emptyList()).map { it.id }
                    .let { (it + cfg.model).distinct() }
                    .filter { candidateModel(cfg, it) }
                    .sortedWith(compareByDescending<String> { "free" in it.lowercase() }.thenByDescending { score(it) })
                // 12/23 15:11 利用者「先に 1 回全部調べて 1 回の作業で終わり。何回も同じモデルを確認しなくていい」：
                // 一度試したモデルは、結果（使える・上限・失敗）に関わらず試し直さない。試すのは、まだ試していないモデルと、
                // キーが変わった提供元のモデルだけ。実際の作業での失敗は、作業中の休ませる仕組み（ModelCooldown）が扱う。
                val keySig = key.hashCode().toString()
                // キーの記録がまだ無い（この版で初めて）ときは、変わっていないものとして試し直さない（12/23 利用者）。
                val sameKey = prefs().getString("keysig_${cfg.id}", null).let { it == null || it == keySig }
                prefs().edit().putString("keysig_${cfg.id}", keySig).apply()
                for (m in models) {
                    val prev = previous["${cfg.id}|$m"]
                    if (prev != null && (sameKey || prefs().getString("keysig_${cfg.id}", null) == null)) results += prev else jobs += Triple(cfg, key, m)
                }
            }
            // 4 つずつ並べて試す（全部で数十件になるため。1 件は最長 45 秒）。
            val gate = kotlinx.coroutines.sync.Semaphore(4)
            kotlinx.coroutines.coroutineScope {
                jobs.map { (cfg, key, m) -> async { gate.withPermit { results += probe(cfg, key, m) } } }.forEach { it.await() }
            }
            results.groupBy { it.providerId }.forEach { (pid, rs) ->
                val key = runCatching { providers.apiKey(pid) }.getOrNull() ?: return@forEach
                if (rs.size >= 3 && rs.all { !it.ok && it.error.orEmpty().startsWith("401") })
                    prefs().edit().putString("bad_key_$pid", key.hashCode().toString()).apply()
                else prefs().edit().remove("bad_key_$pid").apply()
            }
            // 有料（402・残高なし）、文章の会話に使えない（400 で非対応）、無料の割り当てが 0 のモデルは、1 件ずつ外して次から試さない。
            results.filter { !it.ok && excludable(it.error.orEmpty()) }.forEach { markExcluded(it.providerId, it.model) }
            // 404 はモデルの提供終了。覚えておき、次から試さない。
            results.filter { it.error.orEmpty().startsWith("404") }.forEach { markDead(it.providerId, it.model) }
            prefs().edit().putString("results", json.encodeToString(kotlinx.serialization.builtins.ListSerializer(Probe.serializer()), results))
                .putLong("run_at", System.currentTimeMillis()).putInt("version", VERSION)
                .putString("providers_sig", runCatching { providersSig() }.getOrNull()).apply()
            // 字下げを崩すモデルは外さず、組み込みの無料の後ろに回す（12/20 点検：scaledown/toolcall-fast が大半を担った
            // 2 作業で、引数の字下げが空白 1 つに潰れ IndentationError を何十回も繰り返した）。
            // 12/21 利用者：使う順番は優秀なモデルから。優秀さ＝自分の作業での初回合格率（実績）。実績が少ないうちは
            // 名前から見積もった強さを事前の値として混ぜる（ベイズの平均：実績 n 件と事前の値 5 件分）。
            val quality = quality()
            val sorted = results.filter { it.ok }.sortedWith(compareByDescending<Probe> { quality(it.model, it.score) }.thenBy { it.latencyMs })
            val ok = sorted.filter { it.indentOk != false }
            val badIndent = sorted.filter { it.indentOk == false }
            // 組み込みの無料（Kilo、鍵不要・1 時間あたり約 200 回）も回す。12/18 実測：Groq・OpenRouter・Gemini の
            // 無料枠を使い切り（24 時間で全部が上限 65 回）、タスクが何時間も止まった。以前この経路で 25 回・成功 100%。
            val harness = providers.providers.first().firstOrNull { it.id == com.androidharness.app.llm.HarnessProvider.ID && it.enabled }
                ?.let { cfg -> (listOf(com.androidharness.app.llm.HarnessProvider.DEFAULT_MODEL) +
                    com.androidharness.app.llm.HarnessProvider.pool.filterValues { it.baseUrl == com.androidharness.app.llm.HarnessProvider.KILO_BASE_URL }.keys)
                    .distinct().take(6).map { Probe(cfg.id, cfg.name, it, true, 0L, 0.0, null) } }.orEmpty()
            if (ok.isEmpty() && harness.isEmpty() && badIndent.isEmpty()) return@withContext "使えるモデルが見つかりませんでした（試した数 ${results.size}）。" +
                results.take(6).joinToString(" / ") { "${it.provider}:${it.model}=${it.error?.take(60)}" }
            // たまたま使用量の上限（429）だったものは外さず、使えるものの後ろに入れて回す（12/16 利用者の決定）。
            // 残高が無い（OpenAI の insufficient_quota・DeepSeek の Insufficient Balance・402）は「一時的な上限」ではないので回さない。
            // 試し直さないので、試したときにたまたま上限（429）・時間切れ・相手の障害（5xx）だったものも外さず、使えるものの後ろに回す。
            val limited = results.filter { r -> val e = r.error.orEmpty(); !r.ok && !needsPayment(e) && !excludable(e) &&
                (e.startsWith("429") || e.startsWith("5") || "秒以内に来ない" in e || "Timeout" in e) }.sortedByDescending { it.score }
            if (apply) {
                val rotation = ok + harness + badIndent + limited
                LeanMode.setLean(context, (ok + badIndent + limited).map { LeanMode.key(it.providerId, it.model) }.toSet())
                val top = rotation.first()
                settings.setActiveSelection(top.providerId, top.model)
                // 12/21 23:30 定期点検：選んだモデルを切り替え先から外していたため、選び直しの前から動いている作業（起点は前のモデル）が
                // 新しいモデルへ切り替わると「許された切り替え先の外」で回復できない停止→失敗になった（auto-48f3ff4b）。
                // 選んだモデルも切り替え先に入れる（同じ選び直しの結果なので、許す範囲は広がらない）。
                val targets = rotation.distinctBy { it.providerId to it.model }.take(FallbackPolicy.MAX_TARGETS).map { FallbackTarget(it.providerId, it.model) }
                if (targets.isNotEmpty()) settings.setFallbackPolicy(FallbackPolicy(enabled = true, targets = targets, retries = 2))
                // 記憶 M4：判断の記録。モデルの使える状況は日々変わるので 2 日で期限。
                Decisions.record("モデルの選択", top.model, rotation.drop(1).map { it.model } +
                    results.filter { !it.ok && !it.error.orEmpty().startsWith("429") }.take(3).map { "${it.model}（不可: ${it.error.orEmpty().take(30)}）" },
                    if (top in ok) "道具呼び出しの試験に通り、大きさの見積もり ${"%.0f".format(top.score)} が最大" else "試験に通るモデルが無く、組み込みの無料を使う",
                    "試した ${results.size} 件・使える ${ok.size} 件・上限 ${limited.size} 件", validDays = 2)
            }
            val first = (ok + harness + badIndent).first()
            "使えるモデル ${ok.size}（ほかに組み込みの無料 ${harness.size}）/ 試した ${results.size}。選んだモデル: ${first.provider}:${first.model}" +
                (if (ok.size > 1) "、切り替え先: " + ok.drop(1).take(4).joinToString(", ") { "${it.provider}:${it.model}" } else "") +
                "（今回新しく試した ${jobs.size} 件、確認済みで試し直さなかった ${results.size - jobs.size} 件）"
        }
    }

    private fun candidateProvider(cfg: ProviderConfig): Boolean {
        val id = cfg.id.lowercase()
        // 12/21：ChatGPT のアカウントでログインした提供元も試す（API キーとは別の窓口。アカウントの範囲で使える）。
        // ログインしていなければ apiKey が null なので試さない。
        return !id.startsWith("local") && !cfg.baseUrl.startsWith("local://") && cfg.id != com.androidharness.app.llm.HarnessProvider.ID
    }

    /** 道具を呼べる見込みのある、文章生成のモデルだけ。OpenRouter は無料のものだけ。 */
    /** 一度も試していないモデルは残さない（12/23 利用者）。名前での除外はやめ、試した結果で外したものだけを除く。 */
    private fun candidateModel(cfg: ProviderConfig, model: String): Boolean {
        val k = "${cfg.id}|$model"
        // 12/23 13:55 事故：OpenRouter は残高が少しあると有料モデルが小さな試験に通ってしまい、有料モデル 120 件余りが
        // 切り替え先に入って、実際の作業では「残高を超える」402 で次々に失敗した（利用者は課金しない）。
        // OpenRouter で無料と決まっているのは名前が :free で終わるものだけなので、それ以外は試さない。
        if ("openrouter" in cfg.baseUrl.lowercase() && !model.lowercase().endsWith(":free")) return false
        return k !in deadModels() && k !in excludedModels()
    }

    private fun excludedModels(): Set<String> = prefs().getStringSet("excluded", emptySet()).orEmpty()
    private fun markExcluded(providerId: String, model: String) {
        prefs().edit().putStringSet("excluded", (excludedModels() + "$providerId|$model").toList().takeLast(5000).toSet()).apply()
    }

    /** 試した結果、次から試さないもの：有料、会話に非対応、無料の割り当てが 0。一時的な上限（429）や通信の失敗は外さない。 */
    fun excludable(error: String): Boolean {
        val e = error.lowercase()
        return needsPayment(error) ||
            (e.startsWith("400") && listOf("not support", "does not support", "unsupported", "not a chat", "only supports", "not available on").any { it in e }) ||
            (e.startsWith("403") && "not available on" in e) ||
            "limit: 0" in e
    }

    private fun deadModels(): Set<String> = prefs().getStringSet("dead", emptySet()).orEmpty()
    private fun markDead(providerId: String, model: String) {
        prefs().edit().putStringSet("dead", (deadModels() + "$providerId|$model").toList().takeLast(200).toSet()).apply()
    }

    /**
     * モデルごとの優秀さを返す関数。経験（INFRA を除く）で主に使ったモデル（トークンが最も多いもの）ごとに、
     * 初回合格の件数を数え、名前からの事前の見積もりと混ぜる。
     */
    private suspend fun quality(): (String, Double) -> Double {
        val dao = KnowledgeBase.dao ?: return { _, s -> prior(s) }
        val ex = runCatching { dao.recentExperiences(3000) }.getOrDefault(emptyList()).filter { it.outcome != "INFRA" }
        val stats = mutableMapOf<String, Pair<Int, Int>>()
        for (e in ex) {
            val main = e.models.orEmpty().split(',').mapNotNull { part ->
                val name = part.substringBefore('=').trim(); val tok = part.substringAfter('=', "").substringBefore('/').trim().toLongOrNull()
                if (name.isEmpty() || tok == null) null else name to tok
            }.maxByOrNull { it.second }?.first ?: continue
            val (n, g) = stats[main] ?: (0 to 0)
            stats[main] = (n + 1) to (g + if (e.outcome == "SUCCESS" && e.verifyPassedFirst) 1 else 0)
        }
        return { model, size ->
            val p = prior(size); val (n, g) = stats[model] ?: (0 to 0)
            (g + p * PRIOR_WEIGHT) / (n + PRIOR_WEIGHT)
        }
    }

    /**
     * 12/22 予定「失敗に消えるトークンを減らす」：自分の作業で主に使った回数が 10 回以上で、最終的な成功が 5 割未満のモデル。
     * 実測（12/22）：kilo-auto/free が 3,800 万トークン・scaledown の成功 20% など、弱いモデルが作業の大半を担っていた。
     */
    suspend fun weakModels(minUses: Int = 10, maxSuccess: Double = 0.5): Set<String> {
        val dao = KnowledgeBase.dao ?: return emptySet()
        val ex = runCatching { dao.recentExperiences(3000) }.getOrDefault(emptyList()).filter { it.outcome != "INFRA" }
        val stats = mutableMapOf<String, Pair<Int, Int>>()
        for (e in ex) {
            val main = e.models.orEmpty().split(',').mapNotNull { part ->
                val name = part.substringBefore('=').trim(); val tok = part.substringAfter('=', "").substringBefore('/').trim().toLongOrNull()
                if (name.isEmpty() || tok == null) null else name to tok
            }.maxByOrNull { it.second }?.first ?: continue
            val (n, g) = stats[main] ?: (0 to 0)
            stats[main] = (n + 1) to (g + if (e.outcome == "SUCCESS") 1 else 0)
        }
        return stats.filter { (_, v) -> v.first >= minUses && v.second.toDouble() / v.first < maxSuccess }.keys
    }

    /** 直近 24 時間の実行の記録で、返答の繰り返し・出力のループの打ち切りが多いモデル（12/25 定期点検。[com.androidharness.app.agent.ModelAssignment.loopProne]）。 */
    suspend fun loopProneModels(now: Long = System.currentTimeMillis()): Set<String> {
        val dao = KnowledgeBase.dao ?: return emptySet()
        val rn = runCatching { dao.runEventsSince(now - 24 * 60 * 60_000L) }.getOrDefault(emptyList())
        return com.androidharness.app.agent.ModelAssignment.loopProne(rn.mapNotNull { r ->
            r.model?.let { m -> m to r.reason.orEmpty().let { s -> com.androidharness.app.agent.LoopStopSummary.LOOP_REASONS.any { it in s } } } })
    }

    /**
     * 12/26：直近 24 時間の経験で、主に使ったモデル（トークンの最も多いもの）ごとに検証の不合格（VERIFICATION_FAILED）が多いモデル
     * （[com.androidharness.app.agent.ModelAssignment.verifyProne]）。
     */
    suspend fun verifyProneModels(now: Long = System.currentTimeMillis()): Set<String> {
        val dao = KnowledgeBase.dao ?: return emptySet()
        val ex = runCatching { dao.recentExperiences(3000) }.getOrDefault(emptyList())
            .filter { it.outcome != "INFRA" && now - it.createdAt <= 24 * 60 * 60_000L }
        return com.androidharness.app.agent.ModelAssignment.verifyProne(ex.mapNotNull { e ->
            val main = e.models.orEmpty().split(',').mapNotNull { part ->
                val name = part.substringBefore('=').trim(); val tok = part.substringAfter('=', "").substringBefore('/').trim().toLongOrNull()
                if (name.isEmpty() || tok == null) null else name to tok
            }.maxByOrNull { it.second }?.first ?: return@mapNotNull null
            main to Predictor.occurred("VERIFICATION_FAILED", e, emptySet())
        })
    }

    /** 12/31 先に効率 E-2：直近 3 日の作業で、成功 1 件のトークンが全体の 2 倍以上のモデル（[com.androidharness.app.agent.ModelAssignment.tokenHeavy]）。 */
    suspend fun tokenHeavyModels(now: Long = System.currentTimeMillis()): Set<String> {
        val dao = KnowledgeBase.dao ?: return emptySet()
        val ex = runCatching { dao.recentExperiences(3000) }.getOrDefault(emptyList())
            .filter { it.outcome != "INFRA" && now - it.createdAt <= 3 * 24 * 60 * 60_000L }
        return com.androidharness.app.agent.ModelAssignment.tokenHeavy(ex.mapNotNull { e ->
            val main = EfficiencyBreakdown.mainModel(e.models) ?: return@mapNotNull null
            Triple(main, e.tokens, e.outcome == "SUCCESS")
        })
    }

    /** 作業の割り振り（MT4）用：モデル名から強さ（経験の初回合格率と名前の規模の見積もりを混ぜたもの）を返す関数。 */
    suspend fun strength(): (String) -> Double { val q = quality(); return { m -> q(m, score(m)) } }

    /**
     * 12/22 利用者：モデルの性能で任せる作業を振り分ける。作業の種類（CODE・DATA・RESEARCH など）ごとの初回合格で強さを測る。
     * 種類の記録が少ないモデルは全体の強さに寄せる（全体の強さを事前の見積もりにして重み [PRIOR_WEIGHT] で混ぜる）。
     */
    suspend fun strengthFor(category: String): (String) -> Double {
        val global = strength()
        val dao = KnowledgeBase.dao ?: return global
        val ex = runCatching { dao.recentExperiences(3000) }.getOrDefault(emptyList()).filter { it.outcome != "INFRA" && it.category == category }
        val stats = mutableMapOf<String, Pair<Int, Int>>()
        for (e in ex) {
            val main = EfficiencyBreakdown.mainModel(e.models) ?: continue
            val (n, g) = stats[main] ?: (0 to 0)
            stats[main] = (n + 1) to (g + if (e.outcome == "SUCCESS" && e.verifyPassedFirst) 1 else 0)
        }
        return { m -> val (n, g) = stats[m] ?: (0 to 0); blend(g, n, global(m)) }
    }

    /**
     * 12/29 利用者「強さの評価も難易度と合格率両方見るべき」：作業の種類の強さ（[strengthFor]）を事前の見積もりにして、
     * 同じ難しさ（[com.androidharness.app.agent.TaskDifficulty]）の作業での結果の点（1 回目で合格 1・やり直して合格 0.6・失敗 0）を混ぜる。
     */
    suspend fun strengthFor(category: String, level: Int): (String) -> Double {
        val base = strengthFor(category)
        val dao = KnowledgeBase.dao ?: return base
        val ex = runCatching { dao.recentExperiences(3000) }.getOrDefault(emptyList()).filter { it.outcome != "INFRA" &&
            com.androidharness.app.agent.TaskDifficulty.ofPast(EfficiencyBreakdown.isOwn(it.taskId), it.category, it.attempts) == level }
        val stats = mutableMapOf<String, Pair<Int, Double>>()
        for (e in ex) {
            val main = EfficiencyBreakdown.mainModel(e.models) ?: continue
            val (n, g) = stats[main] ?: (0 to 0.0)
            stats[main] = (n + 1) to (g + com.androidharness.app.agent.TaskDifficulty.score(e.outcome == "SUCCESS", e.verifyPassedFirst))
        }
        return { m -> val (n, g) = stats[m] ?: (0 to 0.0); (g + base(m) * PRIOR_WEIGHT) / (n + PRIOR_WEIGHT) }
    }

    /** 純粋な混ぜ方（試験用）。 */
    internal fun blend(good: Int, n: Int, prior: Double): Double = (good + prior * PRIOR_WEIGHT) / (n + PRIOR_WEIGHT)

    /** 課金や残高が必要という返答か（利用者は課金しない。12/21）。 */
    fun needsPayment(error: String): Boolean = error.startsWith("402") ||
        listOf("insufficient_quota", "insufficient balance", "billing", "subscription", "payment", "no credits", "out of credits",
            "no active plan", "wallet balance", "add credits", "requires a paid", "paid plan", "available credits", "exceeds your", "balance is too low").any { it in error.lowercase() }

    /** 名前から見積もった強さ（規模の対数）を 0.5〜0.85 の事前の初回合格率に直す。 */
    private fun prior(size: Double): Double = 0.5 + 0.35 * (kotlin.math.ln(size.coerceAtLeast(1.0)) / kotlin.math.ln(1000.0)).coerceIn(0.0, 1.0)

    /** 強さの目安：名前にある規模（例 70b・235b）。無いものは 30 とみなす。大きいほど上。 */
    fun score(model: String): Double {
        val m = model.lowercase()
        val sizes = Regex("(\\d+(?:\\.\\d+)?)b(?![a-z])").findAll(m).map { it.groupValues[1].toDouble() }.toList()
        // 例: 235b-a22b のような「全体-有効」は全体の規模を使う。
        var s = sizes.maxOrNull() ?: 30.0
        if ("lite" in m || "mini" in m || "nano" in m || "small" in m) s *= 0.6
        if ("pro" in m || "large" in m || "max" in m) s *= 1.4
        return s
    }

    /**
     * 12/31 利用者「サボってるモデルをなるべく作らないこと」「発見出来なかったことも含めて問題」：1 日の上限の戻り（約 25 時間）より長く
     * 休ませているモデルを、1 日 1 回、1 回に 3 個まで試し直す。道具を呼べたら休ませた判定が誤りなので休みを解く（probe の中）。
     * 試したモデルの一覧を試し直さない決まり（12/23）は新しいモデルの点検のことで、休ませたモデルが本当に使えないかの確かめは別に要る。
     */
    suspend fun recheckBenched(now: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val cfgs = providers.providers.first().filter { it.enabled }.associateBy { it.id }
        val due = com.androidharness.app.llm.ModelCooldown.cooling().filter { (k, t) ->
            // 12/31 04:32：休ませた理由の記録が無いもの（6fc32d4 より前に試し直して結果を残せなかったもの）は 24 時間を待たずに試し直す。
            t - now > 26L * 60 * 60_000L && (now - prefs().getLong("recheck_$k", 0L) > 24L * 60 * 60_000L ||
                com.androidharness.app.llm.ModelCooldown.reasonOf(k).isBlank())
        }.keys.take(3)
        var released = 0
        for (k in due) {
            prefs().edit().putLong("recheck_$k", now).apply()
            val cfg = cfgs[k.substringBefore('|')] ?: continue
            val key = providers.apiKey(cfg.id)?.takeIf { it.isNotBlank() } ?: continue
            val m = k.substringAfter('|')
            val p = runCatching { probe(cfg, key, m) }.getOrElse { e ->
                com.androidharness.app.llm.ModelCooldown.noteReason(cfg.id, m, "試し直しに失敗：" + (e.message ?: e.javaClass.simpleName)); null } ?: continue
            com.androidharness.app.automation.FeatureUsage.hit("benchRechecked")
            // 12/31：試し直した結果で接続の確かめの記録（results）も今の値にする。12/23 の OK のまま残ると、試し直して使えなかった
            // モデルも「OK なのに長く休ませている」と見え続ける。使えなかったら、その理由を休ませた理由に書く。
            runCatching {
                val rest = lastResults().filterNot { it.providerId == p.providerId && it.model == p.model }
                prefs().edit().putString("results", json.encodeToString(kotlinx.serialization.builtins.ListSerializer(Probe.serializer()), rest + p)).apply()
            }
            if (!p.ok) com.androidharness.app.llm.ModelCooldown.noteReason(cfg.id, m, "試し直しても使えない：" + p.error.orEmpty())
            if (p.ok && !com.androidharness.app.llm.ModelCooldown.isCooling(cfg.id, m)) released++
        }
        released
    }

    private suspend fun probe(cfg: ProviderConfig, key: String, model: String): Probe {
        val started = System.currentTimeMillis()
        val tool = ToolSchema("add", "Add two integers and return the sum.", buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {
                putJsonObject("a") { put("type", "integer") }
                putJsonObject("b") { put("type", "integer") }
                putJsonObject("note") { put("type", "string") }
            }
            put("required", kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive("a"), kotlinx.serialization.json.JsonPrimitive("b"))))
        })
        var called = false
        var note: String? = null
        var error: String? = null
        fun take(c: com.androidharness.app.core.ToolCallData) {
            if (c.name != "add") return
            called = true
            note = runCatching { (Json.parseToJsonElement(c.argumentsJson) as JsonObject)["note"]
                ?.let { (it as kotlinx.serialization.json.JsonPrimitive).content } }.getOrNull() ?: note
        }
        fun handle(e: StreamEvent) {
            when (e) {
                is StreamEvent.ToolCallReady -> take(e.call)
                is StreamEvent.ToolCallBatch -> e.calls.forEach { take(it) }
                is StreamEvent.Batch -> e.events.forEach { handle(it) }
                is StreamEvent.Failure -> error = "${e.code ?: ""} ${e.message}".trim().take(200)
                else -> Unit
            }
        }
        // 通信の読み取りが止まると取り消しが効かず、1 件に 15 分かかった（12/16 実測）。
        // 別の流れで試し、時間を過ぎたら待たずに次へ進む（残った通信は捨てる）。
        val job = kotlinx.coroutines.CoroutineScope(Dispatchers.IO + kotlinx.coroutines.SupervisorJob()).async {
            runCatching {
                ProviderFactory.create(cfg).streamChat(cfg.copy(model = model), key, LeanMode.WORK_PROMPT,
                    listOf(ChatMessage(Role.USER, "Use the add tool to add 2 and 3. Also set note to this Python code, " +
                        "copied exactly with its indentation:\n$INDENT_SAMPLE\nCall the tool; do not answer in text.")),
                    listOf(tool), RequestOptions(maxOutputTokens = 512, cacheKey = "model-scout"))
                    .collect { handle(it) }
                true
            }.onFailure {
                // 12/31 22:40：時間切れで job.cancel() したときの取り消し（JobCancellationException）を失敗の理由に書くと、
                // 「試し直しても使えない：DeferredCoroutine was cancelled」とこちらの取り消しがモデルの失敗に見えた。取り消しは時間切れとして扱う。
                if (it !is kotlinx.coroutines.CancellationException) error = "${it.javaClass.simpleName}: ${it.message}".take(200)
            }.getOrNull()
        }
        val done = withTimeoutOrNull(PROBE_TIMEOUT_MS) { job.await() }
        if (done == null) job.cancel()
        if (done == null && error == null) error = "応答が ${PROBE_TIMEOUT_MS / 1000} 秒以内に来ない"
        val indentOk = note?.let { indentKept(it) }
        // 12/31 利用者「発見出来なかったことも含めて問題」：試して道具を呼べた（今使える）のに、1 日の上限の戻りより長く休ませているなら、
        // 休ませた判定が誤り（直らない失敗と思ったのがこちらの不具合だった等）なので休みを解く。有料の誤り（credits・cost）で休ませたものは解かない。
        if (called && com.androidharness.app.llm.ModelCooldown.releaseIfWrong(cfg.id, model)) com.androidharness.app.automation.FeatureUsage.hit("benchReleasedByProbe")
        return Probe(cfg.id, cfg.name, model, called, System.currentTimeMillis() - started, score(model),
            if (!called) (error ?: "道具を呼ばなかった") else if (indentOk == false) "字下げが崩れた" else null, indentOk)
    }

    companion object {
        /** 2：組み込みの無料（Kilo）を切り替え先に入れた（12/18）。 */
        /** 3：判断の記録を始めた（12/19）。 */
        /** 4：字下げを保てるかも確かめる（12/20）。 */
        /** 5：利用者が Mistral のキーを登録した（12/21）。起動時に選び直して切り替え先に入れる。 */
        /** 6：Gemini は pro を外し flash 系を試す、404 のモデルを覚える（12/21）。 */
        /** 7：登録済みの全モデルを試し、使えるものを全部切り替え先に入れる（12/21 利用者の仕様）。 */
        /** 8：優秀さ（初回合格の実績＋事前の見積もり）の順に並べる。DeepSeek・OpenAI のキー登録（12/21）。 */
        const val VERSION = 14
        const val PRIOR_WEIGHT = 5.0
        const val PER_PROVIDER = 6
        const val PROBE_TIMEOUT_MS = 45_000L
        const val INDENT_SAMPLE = "def f(x):\n    if x:\n        return 1\n    return 0"

        /** 「return 1」の行が「if x:」の行より深く、それが 0 より深ければ保てたとみなす（空白 1 つに潰すモデルを見分ける）。 */
        fun indentKept(note: String): Boolean {
            val lines = note.replace("\r\n", "\n").replace("\t", "    ").split("\n")
            fun depth(key: String) = lines.firstOrNull { it.trim().startsWith(key) }?.let { it.length - it.trimStart().length } ?: -1
            val ifDepth = depth("if x")
            val retDepth = depth("return 1")
            return ifDepth > 0 && retDepth > ifDepth
        }
    }
}

/** 使えるモデルを今すぐ探して選び直すツール。引数なし。 */
class ModelScoutTool(private val scout: ModelScout) : com.androidharness.app.tools.Tool {
    override val name = "model_scout"
    override val description = "Find which configured AI models can call tools, then pick the strongest working one as the " +
        "default and the next ones as fallbacks (they run in lean mode to fit free-tier limits). Takes a few minutes. No arguments."
    override val parametersSchema = com.androidharness.app.tools.Schema.obj(emptyMap())
    override val isReadOnly = false
    override suspend fun execute(args: JsonObject, ctx: com.androidharness.app.tools.ToolContext) =
        com.androidharness.app.tools.ToolResult(true, scout.run(apply = true))
}
