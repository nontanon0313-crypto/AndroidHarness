// 役割：段階 2-1a。ハーネス自身のソース（main の今の版）の写しを、自分の作業場所の self/ に置く。main が変わったときだけ取り直す。
package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.executor.ExecutorFs
import com.androidharness.app.workspace.WorkspaceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * 12/30 利用者「ハーネスは修正して良い。実行用のアカウントが別にある」・段階 2「自分を直せる」（docs/autonomy/SELF_MODIFY_DESIGN.md）。
 * 変わること：ハーネスが自分のコードを読める（作業場所の self/）。
 * ・取るのは判定側のアプリ（アプリに入っている GitHub のアカウント）。実行用アプリはネットにつながらないので、zip を渡して中で展開する。
 * ・main の版（sha）が前と同じなら取り直さない。6 時間に 1 回まで（force のときは除く）。
 */
object SelfSource {
    const val DIR = "self"
    private const val GAP_MS = 6 * 60 * 60_000L
    /** 01/01 17:45：前の回が失敗（道具一式の壊れで展開が 127 など）なら、6 時間待たずにこの間隔で取り直す。 */
    private const val RETRY_MS = 15 * 60_000L
    private const val PREFS = "self_source"

    /**
     * 写しの置き方の版。12/31 16:32 定期点検：self/ に全部（約 2,800 ファイル）を置いたため共有の作業場所が確認の写しの上限
     * （2,000 ファイル）を超え、14:47 から全部の作業の確認が止まった。直す対象の場所だけを置く版（2）に上げ、
     * 前の版で置いた写しは main の版が同じでも 6 時間を待たずに置き直す。
     */
    const val UNPACK_VER = 2

    /** 置き方の版が古く、すぐ置き直す必要があるか。純粋（試験用）。 */
    fun layoutStale(storedVer: Int, hasCopy: Boolean): Boolean = hasCopy && storedVer != UNPACK_VER

    /** 取り直す時期か。純粋（試験用）。 */
    fun due(storedSha: String?, remoteSha: String?, lastAt: Long, now: Long, force: Boolean): Boolean =
        remoteSha != null && remoteSha != storedSha && (force || now - lastAt >= GAP_MS || storedSha == null)

    /**
     * 01/01 17:45 定期点検：実行用アプリの道具一式が壊れていた間（14:40〜17:23）に展開が「python3: inaccessible」（127）で失敗すると、
     * 確かめた時刻（checkedAt）と最後に成功した時刻（at）の 6 時間の間隔で、直った後も最大 6 時間取り直さず、self/ が古い版のままだった。
     * 前の回が失敗なら、確かめてから 15 分たてば取り直す。純粋（試験用）。
     */
    fun retryAfterFailure(lastOutcome: String?, checkedAt: Long, now: Long): Boolean =
        lastOutcome != null && lastOutcome != "まだ" && !lastOutcome.startsWith("最新") && now - checkedAt >= RETRY_MS

    suspend fun refresh(c: Context, reporter: ResultsReporter, force: Boolean = false, now: Long = System.currentTimeMillis()): String = withContext(Dispatchers.IO) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stale = layoutStale(p.getInt("unpackVer", 1), p.getString("sha", null) != null)
        val retry = retryAfterFailure(p.getString("outcome", null), p.getLong("checkedAt", 0L), now)
        if (!force && !stale && !retry && now - p.getLong("checkedAt", 0L) < GAP_MS) return@withContext status(c)
        p.edit().putLong("checkedAt", now).apply()
        val remote = reporter.mainSha()
        if (!(stale && remote != null) && !due(p.getString("sha", null), remote, p.getLong("at", 0L), now, force || retry)) return@withContext status(c)
        val outcome = runCatching {
            val fs = workspace(c) ?: return@runCatching "自分の作業場所が見つからない"
            val zip = reporter.downloadZip(remote!!) ?: return@runCatching "zip を取れなかった（${reporter.lastError?.take(120)}）"
            fs.resolve(".harness-probe").mkdirs()
            fs.resolve(".harness-probe/self.zip").writeBytes(zip)
            fs.resolve(".harness-probe/self_unpack.py").writeText(c.assets.open("probe/self_unpack.py").use { String(it.readBytes(), Charsets.UTF_8) })
            val r = fs.run("python3 .harness-probe/self_unpack.py .harness-probe/self.zip $remote", fs.commandPath("."), 300)
            if (r.exitCode != 0) return@runCatching "展開に失敗（${r.exitCode}・${r.rawStderr.takeLast(160)}）"
            p.edit().putString("sha", remote).putLong("at", now).putInt("unpackVer", UNPACK_VER).apply()
            FeatureUsage.hit(if (stale) "selfSourceRelayout" else "selfSource")
            "最新（${remote.take(8)}・${zip.size / 1024}KB）"
        }.getOrElse { "誤り：${it.javaClass.simpleName} ${it.message?.take(100)}" }
        p.edit().putString("outcome", outcome).apply()
        outcome
    }

    /**
     * 段階 2-1c-2：自分を直す作業（目的が [自分の直し] で始まる）が始まる前に、写しを今の main に揃える時期か。
     * まだ始まっていない作業があり、動いている・中断の自分を直す作業が無いときだけ（直しかけの self/ を消さない）。純粋（試験用）。
     */
    fun syncBeforeSelfTask(waiting: Int, running: Int): Boolean = waiting > 0 && running == 0

    /** 判定側が覚えている写しの元の版。作業は self/.harness-self.json を書き換えられるので、提案の親はこちらで決める。 */
    fun baseSha(c: Context): String? = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("sha", null)

    /** self/.harness-self.json が今の版を指しているか。純粋（試験用）。 */
    fun metaMatches(meta: String?, sha: String): Boolean = meta != null && meta.contains("\"$sha\"")

    /**
     * 12/30 18:32 定期点検：試しの作業で self/.harness-self.json が無く（作業が自分で作り直した）、道具が「元の版が分からない」と断り続けた。
     * 写しが壊れていたら、残してある元の版の zip（self-base.zip）から取り直す（ネットは使わない）。取り直したら説明の文、壊れていなければ null。
     */
    suspend fun restoreIfBroken(c: Context, fs: ExecutorFs): String? = withContext(Dispatchers.IO) {
        val sha = baseSha(c) ?: return@withContext null
        val meta = runCatching { fs.resolve("$DIR/.harness-self.json").readText() }.getOrNull()
        if (metaMatches(meta, sha)) return@withContext null
        val base = fs.resolve(".harness-probe/self-base.zip")
        if (!base.exists) return@withContext "self/ の写しも元の版の zip も無い"
        val before = runCatching { fs.run("find $DIR -type f 2>/dev/null | wc -l", fs.commandPath("."), 60).rawOutput.trim() }.getOrDefault("?")
        val bytes = base.openInputStream()?.use { it.readBytes() } ?: return@withContext "元の版の zip を読めない"
        fs.resolve(".harness-probe/self.zip").writeBytes(bytes)
        fs.resolve(".harness-probe/self_unpack.py").writeText(c.assets.open("probe/self_unpack.py").use { String(it.readBytes(), Charsets.UTF_8) })
        val r = fs.run("python3 .harness-probe/self_unpack.py .harness-probe/self.zip $sha", fs.commandPath("."), 300)
        FeatureUsage.hit(if (r.exitCode == 0) "selfCopyRestored" else "selfCopyRestoreFailed")
        if (r.exitCode != 0) "self/ の写しが壊れていて取り直しにも失敗（${r.exitCode}・${r.rawStderr.takeLast(120)}）"
        else "self/ の写しが壊れていた（ファイル $before 個・.harness-self.json が ${if (meta == null) "無い" else "元の版と違う"}）ので元の版 ${sha.take(8)} から取り直した。self/ の直しをやり直してから、もう一度呼ぶ"
    }

    /** 写しを置く自分の作業場所（長期目標の隔離作業場所）。無ければ null。 */
    suspend fun workspace(c: Context): ExecutorFs? {
        val ws = (c.applicationContext as com.androidharness.app.HarnessApp).container.workspace
        val project = ws.projects.first().firstOrNull { it.kind == WorkspaceManager.KIND_EXECUTOR && it.uri == WorkspaceManager.TASK_URI_PREFIX + Discovery.LONG_GOAL_ID }
        return project?.let { ws.fsFor(it) } as? ExecutorFs
    }

    fun status(c: Context): String = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let { p ->
        "${p.getString("outcome", "まだ")}${p.getString("sha", null)?.let { "・版 ${it.take(8)}" } ?: ""}"
    }
}
