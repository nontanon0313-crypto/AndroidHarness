// 役割：モデルへ送る履歴だけを、今の手に要るものへ縮める（原本の履歴は変えない）。決まった規則だけで行い、モデルは使わない。
package com.androidharness.app.agent

import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.Role
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

/**
 * 12/31 利用者「エージェントは行動も全て 1 動作 1 動作、最初から読み直してるの？」「やることを決める→やることのみのリスト化→実行する。
 * コンテキストを実行内容のみに圧縮できる」「極限までコンテキストを圧縮し、効率化すること」（参考：コンテキスト極限圧縮機構）。
 *
 * モデルの窓口は前の手を覚えていないので、1 手ごとに履歴を全部送り直す。成功 1 件 518k トークン（12/31）。ここでは送る写しだけを縮める：
 * - 守るもの：利用者・作業の指示（user の発言）は全部。直近 [keepRounds] 手のやり取りは全部（今の項目の作業に要る）。
 * - 同じ道具を同じ引数で後でもう一度呼んだ古い結果（同じファイルを読み直した等）は、後の結果が最新なので 1 行にする（最新の状態を優先・重複を送らない）。
 * - それより古い手の道具の結果は、先頭だけの 1 行の要約にする（誤りの結果は少し長く残す）。全文は原本に残り、要れば同じ道具でもう一度取れる。
 * - 古い手のモデルの文章は短くし、道具の呼び出しの長い引数（書いたファイルの中身など）は「n 文字・省略」にする（呼んだ事実と対象は残す）。
 * - 古い手の考え（thinking）は送らない。
 * 道具の呼び出しと結果の組は崩さない（提供元が組を確かめるため）。
 */
object ContextCompiler {
    /**
     * 2（01/01）：縮めた組の初回合格が縮めない組より 16pt 低かった（24h 44.8%・87 件 対 61.0%・77 件）ので、縮め方を弱めた。
     * 直近の手 3→[KEEP_ROUNDS]、古い道具の結果の先頭 240→[TOOL_KEEP] 文字（誤りは 600→[ERROR_KEEP]）、古い文章 400→[TEXT_KEEP] 文字。
     * 比べは Evaluation の firstPassCompiledV2 と firstPassUncompiledV2。
     */
    const val VERSION = 2
    const val KEEP_ROUNDS = 6
    const val TOOL_KEEP = 1000
    const val ERROR_KEEP = 2000
    const val TEXT_KEEP = 1200
    /** 切る口（悪くなったら false にして元の送り方へ戻す）。 */
    // 01/01 16:00 L-1 判定：効果：なし。24h で縮めた組（版 2）の初回合格 90.2%（256 件）対 縮めない組 94.9%（273 件）で 4.7 点低く
    // （2 組の差の標準誤差 約 2.3 点の 2 倍）、合格 1 件のトークンは 253k 対 275k で 8% しか減らない（完了の条件は半分以下）。
    // 道具の説明を外す組も 89.1% 対 94.5%。縮めるのをやめる（次の手は一覧で済んだ手を 1 行にする E-2b）。
    @Volatile var enabled = false
    private val json = Json { ignoreUnknownKeys = true }

    data class Result(val messages: List<ChatMessage>, val beforeChars: Int, val afterChars: Int, val shrunk: Int)

    /** 作業の半分だけに入れて、残り半分と比べる（知識の対照群 hash%4 とは別の桁を使う）。 */
    fun inGroup(taskId: String): Boolean = (taskId.hashCode() ushr 3) and 1 == 1

    /**
     * 道具の説明を送らない：名前と引数の名前・型・必須だけにする（説明文・引数の説明・例は外す）。
     * 12/31 利用者「説明はいらない。やることリストを作り、実行させるだけでいい」。道具の名前が目的を表す。
     */
    fun compactTools(tools: List<com.androidharness.app.llm.ToolSchema>): List<com.androidharness.app.llm.ToolSchema> =
        tools.map { t -> t.copy(description = "", parametersJson = stripDescriptions(t.parametersJson) as JsonObject) }

    /** 型の説明の中の description・examples・title を外す。properties の下は引数の名前なので、名前は外さずに中だけ見る。 */
    private fun stripDescriptions(e: kotlinx.serialization.json.JsonElement): kotlinx.serialization.json.JsonElement = when (e) {
        is JsonObject -> JsonObject(e.filterKeys { it != "description" && it != "examples" && it != "title" }.mapValues { (k, v) ->
            if (k == "properties" && v is JsonObject) JsonObject(v.mapValues { stripDescriptions(it.value) }) else stripDescriptions(v) })
        is kotlinx.serialization.json.JsonArray -> kotlinx.serialization.json.JsonArray(e.map { stripDescriptions(it) })
        else -> e
    }

    fun chars(ms: List<ChatMessage>) = ms.sumOf { it.text.length + it.thinking.length + it.toolCalls.sumOf { c -> c.argumentsJson.length } }

    fun compile(history: List<ChatMessage>, keepRounds: Int = KEEP_ROUNDS): Result {
        val before = chars(history)
        // 手の境目：道具を呼んだ assistant の発言の位置
        val roundStarts = history.indices.filter { history[it].role == Role.ASSISTANT && history[it].toolCalls.isNotEmpty() }
        val cut = if (roundStarts.size > keepRounds) roundStarts[roundStarts.size - keepRounds] else 0
        if (cut == 0) return Result(history, before, before, 0)
        // 呼び出し id → (道具名＋引数) と、同じ呼び出しが後にあるか
        val callKey = HashMap<String, String>()
        history.forEach { m -> m.toolCalls.forEach { c -> callKey[c.id] = c.name + "|" + c.argumentsJson } }
        val lastIndexOfKey = HashMap<String, Int>()
        history.forEachIndexed { i, m -> if (m.role == Role.TOOL) m.toolCallId?.let { callKey[it] }?.let { lastIndexOfKey[it] = i } }
        var shrunk = 0
        val out = history.mapIndexed { i, m ->
            if (i >= cut || m.role == Role.USER || m.role == Role.SYSTEM) return@mapIndexed m
            when (m.role) {
                Role.TOOL -> {
                    val k = m.toolCallId?.let { callKey[it] }
                    val newer = k != null && (lastIndexOfKey[k] ?: i) > i
                    val text = when {
                        newer -> "（同じ呼び出しを後でもう一度したので、この古い結果は省略）"
                        m.isError -> digest(m.text, ERROR_KEEP)
                        else -> digest(m.text, TOOL_KEEP)
                    }
                    if (text.length < m.text.length) { shrunk++; m.copy(text = text) } else m
                }
                Role.ASSISTANT -> {
                    val calls = m.toolCalls.map { c -> c.copy(argumentsJson = shortArgs(c.argumentsJson)) }
                    val text = if (m.text.length > TEXT_KEEP) m.text.take(TEXT_KEEP) + "…（省略）" else m.text
                    val n = m.copy(text = text, toolCalls = calls, thinking = "")
                    if (chars(listOf(n)) < chars(listOf(m))) shrunk++
                    n
                }
                else -> m
            }
        }
        return Result(out, before, chars(out), shrunk)
    }

    /** 先頭の [max] 文字と行数・文字数だけにする。 */
    fun digest(text: String, max: Int): String {
        if (text.length <= max) return text
        val lines = text.count { it == '\n' } + 1
        return text.take(max).trimEnd() + "\n…（古い手の結果のため省略。全 $lines 行・${text.length} 文字。要るなら同じ道具でもう一度取る）"
    }

    /** 引数の JSON の長い文字列（200 文字超）を「n 文字・省略」にする。JSON でなければ長さだけ縮める。 */
    fun shortArgs(args: String): String {
        if (args.length <= 300) return args
        val obj = runCatching { json.parseToJsonElement(args).jsonObject }.getOrNull()
            ?: return JsonObject(mapOf("省略" to JsonPrimitive("${args.length} 文字"))).toString()
        return buildJsonObject {
            obj.forEach { (k, v) ->
                val s = (v as? JsonPrimitive)?.takeIf { it.isString }?.content
                if (s != null && s.length > 200) put(k, JsonPrimitive("（${s.length} 文字・省略）")) else put(k, v)
            }
        }.toString()
    }
}
