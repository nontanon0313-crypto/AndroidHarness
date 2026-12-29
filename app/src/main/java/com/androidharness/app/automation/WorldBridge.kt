// 役割：仮想世界（vworld/）のつなぎ役。世界が書いた要求（vworld/bridge/outbox/<turn>.json）をハーネス本体が読み、モデルに聞き、
// 答えを決まった形で vworld/bridge/inbox/<turn>.json に書く。世界の番は vworld/run_stage1.py を 1 回動かして進める。
package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.executor.ExecutorFs
import com.androidharness.app.workspace.WorkspaceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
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

/**
 * 12/29 利用者の決定（VIRTUAL_WORLD_DESIGN.md）：考えるのはハーネス本体、世界は計算と記録だけ。世界の中からネットには出ない。
 * 12/29 12:32 定期点検：中期目標「段階 1」が、このつなぎ役が無いのに完了になっていた（モデルの答えを書けるのはここだけのはず）。
 * ・8 分に 1 回、1 つの番だけ答える。段階 1 の確かめに要る分（[MAX_TURNS]）で止める（トークンを増やしすぎない）。
 * ・答えた番の id とモデルを作業場所の外（端末の控え）に残し、書き戻しの worldBridge に「答えた数」と「記録にある発言（fake 以外）の数」を並べる。
 *   記録の発言の方が多ければ、つなぎ役を通らずに書かれた答えがある（未確認の成果）。
 * ・答えは形を確かめてから書く（行動は許された中だけ・発言は 1〜400 文字・使った記憶は要求にある id だけ）。読めなければ書かない。
 * 12/29 13:32 定期点検：答えた 0/12・読めない答え 3。待ちの要求を名前順に選んでいたので、住人の要求ではない observer_turn_*.json
 *   （行動の一覧が無い）が先に選ばれていたと見られる。住人の形の要求（resident と allowed_actions がある）だけを選び、
 *   ほかの形の要求の数と鍵、読めなかった理由（[whyBad]）と返事の先頭を控えに残す。
 * 12/29 15:32 定期点検：c9b0122 の後に答えた 1/12・待ち 0・住人以外の形 17・読めない答え 10（返事の先頭は空）。
 *   turn_* の要求も住人の形と見なされていないと見られるが、鍵は最初の 1 件（observer_turn_*）しか残していなかった。
 *   ほかの形の要求を鍵の組ごとに数えて上位 3 組を残し（[keyGroups]）、読めなかった理由ごとの回数とモデルを呼んだときの誤りも残す（記録だけ）。
 * 12/29 17:32 定期点検：c5c6ccb の後も「答える番なし」・待ち 0・ほかの形は observer_turn_* の 28 件だけ。turn_* の要求は既に答え（inbox）があり、
 *   世界の番の実行（run_stage1.py）が新しい住人の要求を出していない疑い。番の実行の出力の末尾、outbox の数と答えのある数、
 *   答え（inbox）のモデルごとの数（[inboxModels]：fake など作業の中で書かれた答えか）を控えに残す（記録だけ）。
 */
object WorldBridge {
    const val MAX_TURNS = 12
    private const val GAP_MS = 8 * 60_000L
    private const val PREFS = "world_bridge"
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** モデルへの頼み方。純粋（試験用）。 */
    fun prompt(req: JsonObject): String = buildString {
        val name = req.str("resident")
        append("あなたは仮想世界の住人「").append(name).append("」です。次の状況で、あなたが次にすることを 1 つ決めてください。\n")
        append("人格：").append(req["persona"]?.toString()?.take(600).orEmpty()).append('\n')
        append("最近の記憶（id と内容）：\n")
        req.arr("memory_recent").forEach { m -> (m as? JsonObject)?.let { append("- ").append(it.str("id")).append("：").append(it.str("text").take(200)).append('\n') } }
        append("見えるもの：").append(req["visible"]?.toString()?.take(600).orEmpty()).append('\n')
        append("相手からの言葉：").append(req.str("partner_message").ifBlank { "（なし）" }.take(400)).append('\n')
        append("できる行動：").append(req.arr("allowed_actions").joinToString("・") { it.jsonPrimitive.contentOrNull.orEmpty() }).append('\n')
        append("答えは次の JSON 1 つだけ：{\"action\":\"行動\",\"to\":\"話す相手の名前\",\"say\":\"言葉（行動が say のとき 1〜400 文字）\",\"reason\":\"理由（短く）\",\"memory_used\":[\"判断に使った記憶の id\"]}")
    }

    /** モデルの返事を決まった形の答えにする。形が合わなければ null。純粋（試験用）。 */
    fun answer(reply: String, req: JsonObject, residents: List<String>, model: String): JsonObject? {
        val start = reply.indexOf('{'); val end = reply.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val o = runCatching { json.parseToJsonElement(reply.substring(start, end + 1)).jsonObject }.getOrNull() ?: return null
        val allowed = req.arr("allowed_actions").mapNotNull { it.jsonPrimitive.contentOrNull }
        val action = o.str("action")
        if (action !in allowed) return null
        val self = req.str("resident")
        val others = residents.filter { it != self }
        val to = o.str("to").takeIf { it in others } ?: others.firstOrNull().orEmpty()
        val say = o.str("say").trim().take(400)
        if (action == "say" && say.isEmpty()) return null
        val known = req.arr("memory_recent").mapNotNull { (it as? JsonObject)?.str("id") }.toSet()
        val used = (o["memory_used"] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }.filter { it in known }.distinct()
        return buildJsonObject {
            put("turn_id", JsonPrimitive(req.str("turn_id")))
            put("action", JsonPrimitive(action)); put("to", JsonPrimitive(to))
            put("say", JsonPrimitive(if (action == "say") say else ""))
            put("reason", JsonPrimitive(o.str("reason").take(200)))
            put("model", JsonPrimitive(model))
            put("memory_used", buildJsonArray { used.forEach { add(JsonPrimitive(it)) } })
        }
    }

    /** 住人の形の要求か（住人の名前と行動の一覧がある）。純粋（試験用）。 */
    fun isResidentRequest(req: JsonObject): Boolean = req.str("resident").isNotBlank() && req.arr("allowed_actions").isNotEmpty()

    /** [answer] が null になる理由。読めるときは ""。純粋（試験用）。 */
    fun whyBad(reply: String?, req: JsonObject): String {
        if (reply.isNullOrBlank()) return "返事が空"
        val start = reply.indexOf('{'); val end = reply.lastIndexOf('}')
        if (start < 0 || end <= start) return "JSON が無い"
        val o = runCatching { json.parseToJsonElement(reply.substring(start, end + 1)).jsonObject }.getOrNull() ?: return "JSON が壊れている"
        val allowed = req.arr("allowed_actions").mapNotNull { it.jsonPrimitive.contentOrNull }
        val action = o.str("action")
        if (action !in allowed) return "許されない行動「${action.take(20)}」"
        if (action == "say" && o.str("say").isBlank()) return "発言が空"
        return ""
    }

    /** ほかの形の要求を、名前の頭（数字の前まで）と鍵の組でまとめた上位 3 組。純粋（試験用）。 */
    fun keyGroups(items: List<Pair<String, JsonObject?>>): String =
        items.groupBy { (n, r) -> n.substringBefore("_2").take(30) + "：" + (r?.keys?.sorted()?.take(10)?.joinToString(",") ?: "読めない") }
            .entries.sortedByDescending { it.value.size }.take(3).joinToString(" / ") { "${it.value.size} 件 ${it.key}" }

    /** 答え（inbox）の model ごとの数。多い順に「名前 n」。読めない答えは「読めない」。純粋（試験用）。 */
    fun inboxModels(texts: List<String>): String = texts.groupingBy { t ->
        runCatching { json.parseToJsonElement(t).jsonObject.str("model").ifBlank { "なし" } }.getOrDefault("読めない")
    }.eachCount().entries.sortedByDescending { it.value }.take(4).joinToString("・") { "${it.key} ${it.value}" }

    /** 観測者の記録で、モデル（fake 以外）の発言の数。純粋（試験用）。 */
    fun realSays(log: String): Int = log.lines().count { l ->
        val o = runCatching { json.parseToJsonElement(l).jsonObject }.getOrNull() ?: return@count false
        o.str("kind") == "say" && o.str("model").let { it.isNotBlank() && it != "fake" }
    }

    suspend fun maybeRun(c: Context, now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getInt("answered", 0) >= MAX_TURNS || now - p.getLong("at", 0L) < GAP_MS) return@withContext
        if (!lock.tryLock()) return@withContext
        try {
            p.edit().putLong("at", now).apply()
            val app = c.applicationContext as? com.androidharness.app.HarnessApp ?: return@withContext
            val ws = app.container.workspace
            val project = ws.projects.first().firstOrNull { it.kind == WorkspaceManager.KIND_EXECUTOR && it.uri == WorkspaceManager.TASK_URI_PREFIX + Discovery.LONG_GOAL_ID }
            val fs = project?.let { ws.fsFor(it) } as? ExecutorFs ?: return@withContext note(p, "自分の作業場所が見つからない")
            if (!fs.resolve("vworld/run_stage1.py").exists) return@withContext note(p, "vworld/run_stage1.py が無い")
            val cwd = fs.commandPath(".")
            suspend fun step(): String { val r = fs.run("python3 vworld/run_stage1.py", cwd, 60)
                p.edit().putString("stepOut", (r.rawOutput + " " + r.rawStderr).replace('\n', ' ').trim().takeLast(160)).apply()
                return if (r.exitCode == 0) "" else "番の実行が失敗（${r.exitCode}・${if (r.timedOut) "時間切れ" else r.rawStderr.takeLast(120).replace('\n', ' ')}）" }
            val e1 = step()
            val outbox = fs.resolve("vworld/bridge/outbox")
            val pending = if (outbox.isDirectory) outbox.list().filter { it.name.endsWith(".json") && !fs.resolve("vworld/bridge/inbox/${it.name}").exists }.sortedBy { it.name } else emptyList()
            val outAll = if (outbox.isDirectory) outbox.list().filter { it.name.endsWith(".json") } else emptyList()
            val inbox = fs.resolve("vworld/bridge/inbox")
            val inTexts = if (inbox.isDirectory) inbox.list().filter { it.name.endsWith(".json") }.mapNotNull { runCatching { it.readText() }.getOrNull() } else emptyList()
            p.edit().putString("boxes", "outbox ${outAll.size}（答えあり ${outAll.size - pending.size}）・最新 ${outAll.maxOfOrNull { it.name }.orEmpty().take(40)}・答えのモデル ${inboxModels(inTexts).ifBlank { "なし" }}").apply()
            val parsed = pending.map { it to runCatching { json.parseToJsonElement(it.readText()).jsonObject }.getOrNull() }
            val waiting = parsed.filter { (_, r) -> r != null && isResidentRequest(r) }.map { it.first }
            val other = parsed.filter { (_, r) -> r == null || !isResidentRequest(r) }
            p.edit().putInt("otherShape", other.size)
                .putString("otherKeys", keyGroups(other.map { (f, r) -> f.name to r })).apply()
            val residents = fs.resolve("vworld/residents/data").let { d -> if (d.isDirectory) d.list().map { it.name }.filter { it.endsWith(".json") }.map { it.removeSuffix(".json") } else emptyList() }
            var outcome = e1.ifBlank { "答える番なし" }
            val node = waiting.firstOrNull()
            if (node != null) {
                val req = runCatching { json.parseToJsonElement(node.readText()).jsonObject }.getOrNull()
                if (req == null) outcome = "要求が読めない（${node.name}）" else {
                    var model = ""
                    var askError = ""
                    val reply = runCatching { app.container.learner.ask(prompt(req), maxOutputTokens = 800, onModel = { model = it }) }
                        .onFailure { askError = "${it.javaClass.simpleName} ${it.message.orEmpty()}".take(100) }.getOrNull()
                    val ans = reply?.let { answer(it, req, residents, model.ifBlank { "unknown" }) }
                    outcome = if (ans == null) "答えが読めない（${model.ifBlank { "応答なし" }}・${whyBad(reply, req)}）".also {
                        val why = whyBad(reply, req).ifBlank { "不明" } + if (askError.isNotBlank()) "（呼び出しの誤り）" else ""
                        val counts = (p.getString("badWhy", "").orEmpty().lines().filter { '\t' in it }.associate { it.substringBefore('\t') to (it.substringAfter('\t').toIntOrNull() ?: 0) }).toMutableMap()
                        counts[why] = (counts[why] ?: 0) + 1
                        p.edit().putInt("bad", p.getInt("bad", 0) + 1)
                            .putString("badWhy", counts.entries.joinToString("\n") { "${it.key}\t${it.value}" })
                            .putString("askError", askError)
                            .putString("badHead", reply.orEmpty().replace('\n', ' ').take(120)).apply()
                    } else {
                        fs.resolve("vworld/bridge/inbox/${node.name}").writeText(ans.toString())
                        val ledger = (p.getString("ledger", "").orEmpty().lines().filter { it.isNotBlank() } + "${req.str("turn_id")}\t$model").takeLast(30)
                        p.edit().putInt("answered", p.getInt("answered", 0) + 1).putString("ledger", ledger.joinToString("\n")).putString("lastModel", model).apply()
                        FeatureUsage.hit("worldBridgeAnswer")
                        step().ifBlank { "答えた（${req.str("resident")}・$model）" }
                    }
                }
            }
            val log = fs.resolve("vworld/observer/log.jsonl").let { if (it.exists) runCatching { it.readText() }.getOrDefault("") else "" }
            p.edit().putInt("realSays", realSays(log)).putInt("waiting", waiting.size).apply()
            note(p, outcome)
        } catch (t: Throwable) {
            note(p, "誤り：${t.javaClass.simpleName} ${t.message?.take(100)}")
        } finally { lock.unlock() }
    }

    private fun note(p: android.content.SharedPreferences, s: String) { p.edit().putString("outcome", s).putLong("outcomeAt", System.currentTimeMillis()).apply() }

    fun status(c: Context): String {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val at = p.getLong("outcomeAt", 0L).takeIf { it > 0 }?.let { java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN).format(java.util.Date(it)) } ?: "まだ"
        return "答えた ${p.getInt("answered", 0)}/${MAX_TURNS} 番・読めない答え ${p.getInt("bad", 0)}・待ちの要求 ${p.getInt("waiting", 0)}・記録の発言（fake 以外）${p.getInt("realSays", 0)}・最後 $at ${p.getString("outcome", "").orEmpty()}・モデル ${p.getString("lastModel", "").orEmpty()}" +
            "・住人以外の形の要求 ${p.getInt("otherShape", 0)}（${p.getString("otherKeys", "").orEmpty()}）・読めなかった返事の先頭「${p.getString("badHead", "").orEmpty()}」" +
            "・読めなかった理由 ${p.getString("badWhy", "").orEmpty().lines().filter { '\t' in it }.joinToString("・") { it.replace('\t', ' ') }.ifBlank { "未記録" }}" +
            "・最後の呼び出しの誤り「${p.getString("askError", "").orEmpty()}」" +
            "・${p.getString("boxes", "").orEmpty()}・番の実行の出力の末尾「${p.getString("stepOut", "").orEmpty()}」"
    }

    private fun JsonObject.str(k: String): String = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.arr(k: String): List<kotlinx.serialization.json.JsonElement> = (this[k] as? JsonArray).orEmpty()
}
