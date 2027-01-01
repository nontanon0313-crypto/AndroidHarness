// 役割：段階 2-1b-3。作業から「自分の直しを出す」道具（propose_self_patch）。差分は実行用アプリで作り、判定側が中身の食い違いと決まりを確かめてから提案を出す。
package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.tools.Schema
import com.androidharness.app.tools.Tool
import com.androidharness.app.tools.ToolContext
import com.androidharness.app.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 変わること：ハーネスの作業が、self/ で直した自分のコードを提案（self-patch/ の枝とプルリクエスト）として出せる。
 * ・差分は実行用アプリ（ネットなし）で self_diff.py が作る。判定側は元の版（self-base.zip）と今の self/ の行数で差分の数え方と食い違わないかを確かめる
 *   （差分を小さく見せて大きな書き換えを送ることを防ぐ）。
 * ・決まり（SelfPatchRules）と送るファイルの一致は SelfPatchProposer.check が当てる。main には直接入らない。
 * ・WorkspaceToolRouting は変えない（安全の仕組みのファイルに触れないため、自動インストールで入る）。
 */
class SelfPatchTool(private val context: Context, private val reporter: ResultsReporter) : Tool {
    override val name = NAME
    override val description =
        "Propose a change to the harness's own source. Edit files under self/ in the self workspace first (a copy of main), then call this. " +
            "The harness diffs self/ against the base copy, checks the rules (no safety or measuring files, at most " +
            "${SelfPatchRules.MAX_LINES} lines and ${SelfPatchRules.MAX_FILES} files), and opens a pull request on a self-patch/ branch. " +
            "The body must contain 「変わること」 and 「確かめ方」. It never merges."
    override val parametersSchema = Schema.obj(mapOf(
        "id" to Schema.string("Short id for the branch (letters, digits, -)."),
        "title" to Schema.string("Pull request title (Japanese)."),
        "body" to Schema.string("Pull request body. Must include 「変わること」 and 「確かめ方」."),
    ), required = listOf("id", "title", "body"))
    override val isReadOnly = false

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        fun arg(k: String) = (args[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val id = arg("id"); val title = arg("title"); val body = arg("body")
        if (id.isBlank() || title.isBlank()) return ToolResult(false, "SELF_PATCH 断った：id と title が要る")
        val outcome = runCatching { run(id, title, body) }.getOrElse { SelfPatchProposer.Outcome(false, "誤り：${it.javaClass.simpleName} ${it.message?.take(120)}") }
        SelfPatchProposer.record(context, id, outcome)
        return ToolResult(outcome.ok, "SELF_PATCH " + outcome.message + (outcome.url?.let { " $it" } ?: ""))
    }

    private suspend fun run(id: String, title: String, body: String): SelfPatchProposer.Outcome {
        val fs = SelfSource.workspace(context) ?: return SelfPatchProposer.Outcome(false, "自分の作業場所が見つからない")
        // 元の版は判定側の記録で決める（作業が self/.harness-self.json を書き換えても提案の親は変わらない）。写しが壊れていれば取り直して断る。
        val baseSha = SelfSource.baseSha(context) ?: return SelfPatchProposer.Outcome(false, "写しの元の版が分からない（まだ写しを取っていない）")
        SelfSource.restoreIfBroken(context, fs)?.let { return SelfPatchProposer.Outcome(false, it) }
        fs.resolve(".harness-probe/self_diff.py").writeText(context.assets.open("probe/self_diff.py").use { String(it.readBytes(), Charsets.UTF_8) })
        val r = fs.run("python3 .harness-probe/self_diff.py .harness-probe/self-base.zip ${SelfSource.DIR}", fs.commandPath("."), 300)
        if (r.exitCode != 0) return SelfPatchProposer.Outcome(false, "差分を作れない（${r.exitCode}・${r.rawStderr.takeLast(160)}）")
        val diff = r.rawOutput
        val changes = SelfPatchRules.parse(diff)
        val paths = changes.map { it.path }
        val files = paths.associateWith { p -> fs.resolve("${SelfSource.DIR}/$p").let { n -> if (n.exists) n.readText() else null } }
        val base = fs.resolve(".harness-probe/self-base.zip").openInputStream()?.use { baseTexts(it, paths.toSet()) }
            ?: return SelfPatchProposer.Outcome(false, "元の版の写し（self-base.zip）が無い")
        val mismatch = mismatched(changes, base, files)
        if (mismatch.isNotEmpty()) return SelfPatchProposer.Outcome(false, "断った：差分と中身の行数が合わない：" + mismatch.take(3).joinToString("、"), reasons = mismatch)
        return SelfPatchProposer.propose({ m, p, j -> reporter.githubCall(m, p, j) }, ResultsReporter.REPO, baseSha, id, title, body, diff, files)
    }

    companion object {
        const val NAME = "propose_self_patch"

        /** 段階 2-1c-1：作業探しが出す「自分を直す作業」の目的の先頭の印。この印のある作業にだけ、軽量モードのモデルにもこの道具を渡す。 */
        const val MARKER = "[自分の直し]"

        /** 今の作業の目的がこの印で始まるか（システムプロンプトの「- 目的: 」の行で見る）。純粋（試験用）。 */
        fun offered(systemPrompt: String): Boolean = "- 目的: $MARKER" in systemPrompt

        /** 段階 2-1c-3b：自分を直す作業が道具を 1 回も呼ばずに終わろうとしているか（促すのは 1 回だけ）。純粋（試験用）。 */
        fun needsNudge(systemPrompt: String, toolTexts: List<String>, nudged: Int): Boolean =
            nudged < 1 && offered(systemPrompt) && toolTexts.none { "SELF_PATCH " in it }

        const val NUDGE_MESSAGE = "この作業は自分の直しの作業です。self/ のファイルを直したなら、終える前に $NAME を呼んで提案を出してください" +
            "（body に「変わること」「確かめ方」を書く）。断られたら理由に合わせて直してもう一度呼んでください。直す必要が無かったなら、その理由を書いて終えてください。"

        /** 文字の行数（最後の改行の後は数えない）。純粋（試験用）。 */
        fun lineCount(text: String?): Int = when {
            text.isNullOrEmpty() -> 0
            text.endsWith("\n") -> text.count { it == '\n' }
            else -> text.count { it == '\n' } + 1
        }

        /** 元の行数＋足した行−消した行が今の行数と合わないファイル。純粋（試験用）。 */
        fun mismatched(changes: List<SelfPatchRules.FileChange>, base: Map<String, String?>, now: Map<String, String?>): List<String> =
            changes.filter { c -> lineCount(base[c.path]) + c.added - c.removed != lineCount(now[c.path]) }.map { it.path }

        /** GitHub の zip（先頭に 1 段のフォルダ）から、指定のファイルの文字を取り出す。無いものは null。 */
        fun baseTexts(input: java.io.InputStream, want: Set<String>): Map<String, String?> {
            val out = want.associateWith<String, String?> { null }.toMutableMap()
            java.util.zip.ZipInputStream(input).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val rel = e.name.substringAfter('/', "")
                    if (!e.isDirectory && rel in want) out[rel] = String(z.readBytes(), Charsets.UTF_8)
                }
            }
            return out
        }
    }
}
