package com.androidharness.app.tools

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * 深い調査（12/15 利用者が導入を決定）。
 *
 * 複数の検索語で web_search を行い、見つかったページを web_fetch で読み、出典に番号を付けて
 * research/<名前>/sources.md にまとめる。AI はこれを読み、[1] のように出典を示して report.md を書く。
 * 検索と読み込みは本体の道具をそのまま使う（通信は本体が行う）。
 */
class ResearchCollectTool(private val registry: () -> ToolRegistry) : Tool {
    override val name = "research_collect"
    override val description = "Deep research step: run several web searches, read the best pages, and save numbered sources with " +
        "extracts to research/<topic>/sources.md in the workspace. Then read that file and write research/<topic>/report.md " +
        "that cites sources as [1], [2]. Use 3-8 specific queries that look at the question from different angles."
    override val parametersSchema = Schema.obj(mapOf(
        "topic" to Schema.string("Short folder name for this research, letters/digits/hyphens"),
        "queries" to Schema.array(Schema.string("A search query"), "3-8 search queries"),
        "pages_per_query" to Schema.integer("Pages to read per query (1-3, default 2)"),
    ), required = listOf("topic", "queries"))
    override val isReadOnly = false

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val topic = args["topic"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        if (!topic.matches(Regex("[A-Za-z0-9_-]{1,40}"))) throw ToolFailure("topic: use 1-40 letters, digits, '-' or '_'.")
        val queries = (args["queries"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { q -> q.isNotEmpty() } }
            .orEmpty().distinct().take(8)
        if (queries.isEmpty()) throw ToolFailure("Give at least one query.")
        val perQuery = (args["pages_per_query"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 2).coerceIn(1, 3)
        val reg = registry()
        val search = reg.get("web_search") ?: throw ToolFailure("web_search is not available.")
        val fetch = reg.get("web_fetch") ?: throw ToolFailure("web_fetch is not available.")
        val urlRe = Regex("https?://[^\\s\"'<>)\\]]+")
        val seen = LinkedHashMap<String, String>() // url -> query
        val notes = StringBuilder()
        for (q in queries) {
            val r = runCatching { search.execute(buildJsonObject { put("query", JsonPrimitive(q)) }, ctx) }.getOrNull()
            if (r == null || !r.ok) { notes.append("- 検索に失敗: $q\n"); continue }
            urlRe.findAll(r.output).map { it.value.trimEnd('.', ',', ';') }
                .filter { u -> seen.keys.none { it == u } && !u.contains("google.com/search") }
                .take(perQuery).forEach { seen[it] = q }
        }
        val out = StringBuilder("# 出典（$topic）\n\n検索語: ${queries.joinToString(" / ")}\n\n")
        var n = 0
        for ((url, q) in seen.entries.take(MAX_SOURCES)) {
            val page = runCatching { fetch.execute(buildJsonObject { put("url", JsonPrimitive(url)) }, ctx) }.getOrNull()
            if (page == null || !page.ok) { notes.append("- 読めなかった: $url\n"); continue }
            n++
            out.append("## [$n] $url\n検索語: $q\n\n").append(page.output.take(EXTRACT_CHARS).trim()).append("\n\n")
        }
        if (n == 0) throw ToolFailure("No page could be read.\n$notes")
        if (notes.isNotEmpty()) out.append("## 読めなかったもの\n").append(notes)
        val path = "research/$topic/sources.md"
        val node = ctx.workspace.resolve(path)
        runCatching { ctx.workspace.resolve("research/$topic").mkdirs() }
        node.writeText(out.toString())
        return ToolResult(true, "Saved $n sources to $path (${out.length} characters). Read it with read_file, then write " +
            "research/$topic/report.md in Japanese: a short conclusion first, then findings with [n] citations, then the source list.")
    }

    companion object {
        const val MAX_SOURCES = 12
        const val EXTRACT_CHARS = 3_500
    }
}

/**
 * グラフとダッシュボード（12/15 利用者が導入を決定）。
 *
 * 数字のまとめ（見出しの数値）と、棒・折れ線のグラフを、通信のいらない 1 つの HTML にまとめる。
 * 作業場所に dashboards/<名前>.html として保存し、チャットにも表示する（create_artifact と同じ表示）。
 */
class MakeDashboardTool : Tool {
    override val name = "make_dashboard"
    override val description = "Make a dashboard (number tiles plus bar/line charts) as one offline HTML page. Saves it to " +
        "dashboards/<name>.html in the workspace and shows it in this chat. Use for summaries of data you computed."
    override val parametersSchema = Schema.obj(mapOf(
        "name" to Schema.string("File name without extension: letters/digits/hyphens"),
        "title" to Schema.string("Dashboard title"),
        "tiles" to Schema.array(Schema.obj(mapOf(
            "label" to Schema.string("Label"), "value" to Schema.string("Value shown large"),
            "note" to Schema.string("Optional small note"),
        ), required = listOf("label", "value")), "Headline numbers (0-8)"),
        "charts" to Schema.array(Schema.obj(mapOf(
            "title" to Schema.string("Chart title"),
            "type" to Schema.string("bar or line"),
            "labels" to Schema.array(Schema.string("x label"), "X-axis labels"),
            "series" to Schema.array(Schema.obj(mapOf(
                "name" to Schema.string("Series name"),
                "values" to Schema.array(buildJsonObject { put("type", JsonPrimitive("number")) }, "One value per label"),
            ), required = listOf("name", "values")), "1-4 series"),
        ), required = listOf("title", "type", "labels", "series")), "Charts (0-6)"),
    ), required = listOf("name", "title"))
    override val isReadOnly = false

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val name = args["name"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        if (!name.matches(Regex("[A-Za-z0-9_-]{1,40}"))) throw ToolFailure("name: use 1-40 letters, digits, '-' or '_'.")
        val title = args["title"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { name }
        val html = DashboardHtml.render(title,
            (args["tiles"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.take(8),
            (args["charts"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.take(6))
        val path = "dashboards/$name.html"
        runCatching { ctx.workspace.resolve("dashboards").mkdirs() }
        ctx.workspace.resolve(path).writeText(html)
        val artifact = runCatching { com.androidharness.app.artifacts.ChatArtifact.create(title.take(80), html, null) }.getOrNull()
        return ToolResult(true, "Saved $path (${html.length} characters)" + if (artifact != null) " and showed it in this chat." else ".",
            artifact = if (ctx.sessionId != null) artifact else null)
    }
}

internal object DashboardHtml {
    private val colors = listOf("#4C6EF5", "#F59F00", "#12B886", "#E64980")

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun str(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()

    fun render(title: String, tiles: List<JsonObject>, charts: List<JsonObject>): String = buildString {
        append("<!DOCTYPE html><html lang=\"ja\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
        append("<title>").append(esc(title)).append("</title><style>")
        append("body{font-family:system-ui,sans-serif;margin:16px;background:#fafafa;color:#222}h1{font-size:20px}")
        append(".tiles{display:grid;grid-template-columns:repeat(auto-fill,minmax(140px,1fr));gap:10px;margin:12px 0}")
        append(".tile{background:#fff;border-radius:10px;padding:12px;box-shadow:0 1px 3px #0002}.tile .v{font-size:24px;font-weight:600}")
        append(".tile .l,.tile .n{font-size:12px;color:#666}.chart{background:#fff;border-radius:10px;padding:12px;margin:12px 0;box-shadow:0 1px 3px #0002}")
        append(".chart h2{font-size:15px;margin:0 0 8px}.legend span{font-size:12px;margin-right:10px}svg{width:100%;height:auto}")
        append("@media(prefers-color-scheme:dark){body{background:#121212;color:#eee}.tile,.chart{background:#1e1e1e}.tile .l,.tile .n{color:#aaa}}")
        append("</style></head><body><h1>").append(esc(title)).append("</h1>")
        if (tiles.isNotEmpty()) {
            append("<div class=\"tiles\">")
            for (t in tiles) append("<div class=\"tile\"><div class=\"l\">").append(esc(str(t, "label"))).append("</div><div class=\"v\">")
                .append(esc(str(t, "value"))).append("</div>").append(str(t, "note").takeIf { it.isNotBlank() }?.let { "<div class=\"n\">${esc(it)}</div>" }.orEmpty())
                .append("</div>")
            append("</div>")
        }
        for (c in charts) append(chart(c))
        append("</body></html>")
    }

    private fun chart(c: JsonObject): String {
        val labels = (c["labels"] as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.contentOrNull.orEmpty() }
        val series = (c["series"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.take(4).map { s ->
            str(s, "name") to (s["values"] as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull() ?: 0.0 }
        }
        val w = 600.0; val h = 260.0; val left = 48.0; val bottom = 36.0; val top = 10.0
        val all = series.flatMap { it.second }
        val max = (all.maxOrNull() ?: 1.0).coerceAtLeast(0.0)
        val min = (all.minOrNull() ?: 0.0).coerceAtMost(0.0)
        val span = (max - min).takeIf { it > 0 } ?: 1.0
        fun y(v: Double) = top + (h - top - bottom) * (1 - (v - min) / span)
        val n = labels.size.coerceAtLeast(1)
        val slot = (w - left - 8) / n
        val sb = StringBuilder("<div class=\"chart\"><h2>${esc(str(c, "title"))}</h2><svg viewBox=\"0 0 $w $h\" role=\"img\">")
        for (i in 0..4) {
            val v = min + span * i / 4
            val yy = y(v)
            sb.append("<line x1=\"$left\" x2=\"${w - 4}\" y1=\"$yy\" y2=\"$yy\" stroke=\"#8884\"/>")
            sb.append("<text x=\"${left - 4}\" y=\"${yy + 4}\" font-size=\"10\" text-anchor=\"end\" fill=\"#888\">${fmt(v)}</text>")
        }
        labels.forEachIndexed { i, l ->
            val x = left + slot * i + slot / 2
            sb.append("<text x=\"$x\" y=\"${h - bottom + 16}\" font-size=\"10\" text-anchor=\"middle\" fill=\"#888\">${esc(l.take(10))}</text>")
        }
        val bar = str(c, "type").lowercase() != "line"
        series.forEachIndexed { si, (_, values) ->
            val color = colors[si % colors.size]
            if (bar) {
                val bw = slot * 0.8 / series.size
                values.take(n).forEachIndexed { i, v ->
                    val x = left + slot * i + slot * 0.1 + bw * si
                    val y0 = y(0.0); val yv = y(v)
                    sb.append("<rect x=\"$x\" y=\"${minOf(y0, yv)}\" width=\"$bw\" height=\"${kotlin.math.abs(y0 - yv)}\" fill=\"$color\" rx=\"2\"/>")
                }
            } else {
                val pts = values.take(n).mapIndexed { i, v -> "${left + slot * i + slot / 2},${y(v)}" }.joinToString(" ")
                sb.append("<polyline points=\"$pts\" fill=\"none\" stroke=\"$color\" stroke-width=\"2.5\"/>")
            }
        }
        sb.append("</svg><div class=\"legend\">")
        series.forEachIndexed { si, (name, _) -> sb.append("<span style=\"color:${colors[si % colors.size]}\">■ ${esc(name)}</span>") }
        sb.append("</div></div>")
        return sb.toString()
    }

    private fun fmt(v: Double) = if (kotlin.math.abs(v) >= 100 || v == Math.floor(v)) String.format("%.0f", v) else String.format("%.2f", v)
}
