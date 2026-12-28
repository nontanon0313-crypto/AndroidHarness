// 役割：仮想世界の実装を端末の中で調べる（assets/probe/world_probe.py を自分の作業場所で動かす。AI は呼ばない）。結果の報告書 1 つだけを harness-results に置く。
package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.executor.ExecutorFs
import com.androidharness.app.workspace.WorkspaceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * 12/29 利用者「まず既存の仮想世界の実装を調査」「ファイルが存在するだけで実装済みと判断しない。呼び出し元から利用先まで追跡」
 * 「公開リポジトリへのソース送信は行わない」「報告書の受け渡し：1（進捗の記録と同じ道で報告書だけ送る）OK」「自動でやってくれ」。
 * ・調べるのは端末の中（実行用アプリ・ネットなし）。ソースは外に出さず、調べた結果（部品の名前・つながり・判定・入口を動かした結果の先頭）だけを送る。
 * ・6 時間に 1 回、または調べ方（[VERSION]）が変わったとき。キー・メールに見える文字は伏せる。
 */
object WorldProbe {
    const val VERSION = 1
    private const val GAP_MS = 6 * 60 * 60_000L
    private const val PREFS = "world_probe"
    private const val DIR = ".harness-probe"
    private val SECRET = Regex("(sk-|sk_|AIza|gsk_|nvapi-|ghp_|gho_|github_pat_|xox[bp]-|hf_)[A-Za-z0-9_\\-]{6,}|[\\w.+-]+@[\\w-]+\\.[A-Za-z]{2,}")

    /** キー・トークン・メールに見える文字を伏せる。純粋（試験用）。 */
    fun redact(text: String): String = SECRET.replace(text, "＊伏せ字＊")

    /** 調べる時期か。純粋（試験用）。 */
    fun due(storedVersion: Int, lastAt: Long, now: Long): Boolean = storedVersion != VERSION || now - lastAt >= GAP_MS

    suspend fun maybeRun(c: Context, upload: suspend (String, ByteArray, String) -> Boolean, now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!due(p.getInt("version", 0), p.getLong("at", 0L), now)) return@withContext
        p.edit().putLong("at", now).apply()
        val ws = (c.applicationContext as? com.androidharness.app.HarnessApp)?.container?.workspace ?: return@withContext
        val project = ws.projects.first().firstOrNull { it.kind == WorkspaceManager.KIND_EXECUTOR && it.uri == WorkspaceManager.TASK_URI_PREFIX + Discovery.LONG_GOAL_ID }
        val fs = project?.let { ws.fsFor(it) } as? ExecutorFs
        if (fs == null) { p.edit().putString("outcome", "自分の作業場所が見つからない").apply(); return@withContext }
        val outcome = runCatching {
            val cwd = fs.commandPath(".")
            fs.resolve(DIR).mkdirs()
            fs.resolve("$DIR/world_probe.py").writeText(c.assets.open("probe/world_probe.py").use { String(it.readBytes(), Charsets.UTF_8) })
            val r = fs.run("python3 $DIR/world_probe.py $DIR/world_report.json", cwd, 300)
            if (r.exitCode != 0) return@runCatching "調べる道具が失敗（${r.exitCode}・${if (r.timedOut) "時間切れ" else r.rawStderr.takeLast(160)}）"
            val text = redact(fs.resolve("$DIR/world_report.json").readText())
            if (upload("products/world/report.json", text.toByteArray(), "products: 仮想世界の実装の調査（報告書だけ）")) {
                p.edit().putInt("version", VERSION).apply()
                "送信 ${text.length / 1024}KB"
            } else "送信に失敗"
        }.getOrElse { "誤り：${it.javaClass.simpleName} ${it.message?.take(100)}" }
        FeatureUsage.hit("worldProbe")
        p.edit().putString("outcome", outcome).apply()
    }

    fun status(c: Context): String = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("outcome", "まだ") ?: "まだ"
}
