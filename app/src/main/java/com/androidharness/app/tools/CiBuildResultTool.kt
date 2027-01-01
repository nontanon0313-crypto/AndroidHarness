package com.androidharness.app.tools

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * CI（GitHub Actions の nightly）の結果を 1 回の呼び出しで返す（T2-5 / B-4）。
 *
 * - 失敗なら、失敗したジョブとステップと、ログから抜き出した原因の行（[CiLogSummary]）だけを返す。
 * - 成功なら、求められたときにデバッグ APK の成果物を取得してインストール画面を開く（押すのは利用者）。
 * - 待つ場合はこのツールの中で待つ。AI が確認コマンドを繰り返さないようにする（B-2）。
 */
class CiBuildResultTool(
    client: OkHttpClient,
    private val token: suspend () -> String?,
    private val context: Context,
) : Tool {
    private val http = client.newBuilder()
        .callTimeout(5, TimeUnit.MINUTES)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /**
     * APK（約 85MB）の取得用。12/25：取得に 3 分ほどかかり（15:50→15:53・17:50→17:53）、通信が遅い夜は
     * 全体 5 分の上限（callTimeout）を超えて切れ、20:08〜22:09 に「入れる」が 6 回出ても 1 回も入らなかった
     * （記録も残らず、修正版が端末に届かなかった）。全体の上限は 9 分（WorkManager の 10 分の枠の内）にし、
     * 途切れは読み取りの 60 秒で見分ける。
     */
    private val downloadHttp = http.newBuilder()
        .callTimeout(9, TimeUnit.MINUTES)
        .build()

    override val name = NAME
    override val description =
        "Get the result of the latest CI build (GitHub Actions nightly workflow) of this harness's repository in one call. " +
            "On failure it returns only the failed jobs/steps and the error lines extracted from the logs. " +
            "On success, with install=true, it downloads the debug APK artifact and opens the system install screen; " +
            "the user taps Install (this app restarts if it updates itself). " +
            "If the run is still in progress it waits inside the tool up to wait_minutes. " +
            "Never call it repeatedly to poll; call it once with wait_minutes instead."
    override val parametersSchema = Schema.obj(
        mapOf(
            "run_id" to Schema.string("Optional Actions run id. Default: the latest nightly run on main."),
            "wait_minutes" to Schema.integer("Wait inside the tool until the run completes, up to this many minutes (0-40, default 0)."),
            "install" to Schema.boolean("If the run succeeded, download the debug APK and open the install screen (default false)."),
            "failed_only" to Schema.boolean("Look at the latest FAILED nightly run instead of the latest run (default false)."),
        ),
        required = emptyList(),
    )
    override val isReadOnly = false

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult = withContext(Dispatchers.IO) {
        val auth = runCatching { token()?.takeIf { it.isNotBlank() } }.getOrNull()
            ?: return@withContext ToolResult(false,
                "GitHub が連携されていません。設定で GitHub を連携するよう、request_user_decision で利用者に依頼してください。")
        val runId = args["run_id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        val waitMin = (args["wait_minutes"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, 40)
        val install = args["install"]?.jsonPrimitive?.booleanOrNull ?: false
        val failedOnly = args["failed_only"]?.jsonPrimitive?.booleanOrNull ?: false

        var run = findRun(auth, runId, failedOnly) ?: return@withContext ToolResult(false, "nightly の実行が見つかりません。")
        val deadline = System.currentTimeMillis() + waitMin * 60_000L
        while (run.str("status") != "completed" && System.currentTimeMillis() < deadline) {
            delay(POLL_MS)
            run = findRun(auth, run.num("id").toString()) ?: break
        }
        val installed = com.androidharness.app.BuildConfig.GIT_SHA
        val head = "実行 ${run.num("id")}（${run.str("head_sha").take(7)} ${run.obj("head_commit")?.str("message")?.lineSequence()?.firstOrNull().orEmpty().take(60)}）" +
            "［端末の版: $installed］"
        if (run.str("status") != "completed") {
            return@withContext ToolResult(true, "$head はまだ実行中です（${run.str("status")}）。確認を繰り返さず、利用者に伝えて待ってください。")
        }
        val conclusion = run.str("conclusion")
        if (conclusion != "success") {
            return@withContext ToolResult(true, "$head は失敗しました（$conclusion）。\n" + failureSummary(auth, run.num("id")))
        }
        if (!install) return@withContext ToolResult(true, "$head は成功しました。")
        if (run.str("head_sha").startsWith(installed)) {
            // 本体は同じ版でも、実行用アプリ（案A）が入っていなければ、それだけ取り出して差し出す。
            if (!executorInstalled(context)) {
                val exe = downloadApk(auth, run.num("id"), installed, appApk = false)
                    ?: return@withContext ToolResult(false, "$head は成功しました。本体は最新ですが、実行用・確認用アプリの APK が成果物に見つかりませんでした。")
                return@withContext ToolResult(true, "$head は成功しました。本体は最新です。実行用・確認用アプリが入っていないので取得しました。" +
                    offerInstall(exe) + "これ以上ツールを使わずに報告して終えてください。")
            }
            return@withContext ToolResult(true, "$head は成功しました。端末にはすでにこの版が入っているので、インストールは不要です。")
        }
        val apk = downloadApk(auth, run.num("id"), run.str("head_sha").take(7))
            ?: return@withContext ToolResult(false, "$head は成功しましたが、APK の成果物が見つかりませんでした。")
        val opened = offerInstall(apk)
        ToolResult(true, "$head は成功しました。APK（${apk.length() / 1024} KB）を取得しました。$opened" +
            "利用者がインストールを押すと、このアプリが更新される場合は再起動します。これ以上ツールを使わずに報告して終えてください。")
    }

    /**
     * インストールを利用者に差し出す。アプリが裏にあると Android は画面の起動を黙って止めるため、
     * 画面を開く試みに加えて、必ず「タップしてインストール」の通知も出す（12/12 実機で画面が出なかった）。
     * このアプリに「不明なアプリのインストール」の許可がなければ、許可の設定画面を開く通知にする。
     */
    /**
     * 01/01 利用者「またインストール通知が来たんだが？早く直してくれ。直すまでインストールしたくない」
     * 「通知を出してインストールするだけの承認は必要ない」：インストールの画面・通知は出さない。確認なしで入れ、
     * Android が確認を求めたとき（そのアプリを前に入れたのがこのアプリでない）は記録だけ残す（進捗の書き戻しと違和感 install_blocked に出る）。
     */
    private suspend fun offerInstall(apk: File): String {
        val helper = HELPERS.firstOrNull { apk.name == it.file }
        val label = helper?.pkg ?: "本体 ${apk.name}"
        if (!com.androidharness.app.automation.SilentInstaller.supported()) {
            com.androidharness.app.automation.SilentInstaller.note(context, "$label は Android 11 以前のため確認なしでは入れられない（通知は出さない）")
            return "この端末では確認なしでは入れられないため、入れずに記録だけ残しました。"
        }
        return if (com.androidharness.app.automation.SilentInstaller.install(context, apk, label)) "確認なしでインストールに出しました。"
            else "確認なしでは入れられなかったため、記録だけ残しました（通知は出しません）。"
    }

    /**
     * nightly の後の自動確認（CiUpdateWorker から呼ぶ）。最新の nightly が成功していて、端末と違う版で、
     * まだ取っていなければ、APK を取ってインストールを差し出す。何もしなかったときは null。
     * 利用者に頼まれなくても新しい版を用意する。インストールを押すのは利用者。
     */
    suspend fun backgroundCheck(): String? = withContext(Dispatchers.IO) {
        if (!context.packageName.endsWith(".debug")) return@withContext null
        val auth = runCatching { token()?.takeIf { it.isNotBlank() } }.getOrNull() ?: return@withContext null
        val run = findRun(auth, null) ?: return@withContext null
        if (run.str("status") != "completed" || run.str("conclusion") != "success") return@withContext null
        val sha = run.str("head_sha").take(7)
        if (sha.isEmpty()) return@withContext null
        if (sha == com.androidharness.app.BuildConfig.GIT_SHA) {
            // 01/01 11:01：本体が最新でも、取ってある補助アプリが入っていなければ、この版で 1 回だけ確認なしで入れてみる
            // （入らなければ初回だけ 1 つの通知が出る。補助アプリは本体の更新のときにしか試していなかったので、通知が出るまで次の版を待っていた）。
            val prefs = context.getSharedPreferences("ci_install", Context.MODE_PRIVATE)
            installNext(context, null, null)
            if (executorInstalled(context)) return@withContext null
            if (prefs.getString("executor_fetched", null) == sha) return@withContext null
            prefs.edit().putString("executor_fetched", sha).apply()
            val exe = downloadApk(auth, run.num("id"), sha, appApk = false) ?: return@withContext null
            offerInstall(exe)
            return@withContext sha
        }
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "update")
        // 01/01 13:14：取ってあるのに入らなかった版（確認で断られた等）を、次の版まで放っていた。間を空けて入れ直す（[installNext]）。
        File(dir, "ci-$sha.apk").takeIf { it.exists() && it.length() > 0 }?.let { got ->
            installNext(context, got, sha)
            return@withContext null
        }
        // 12/24 利用者の了承：入れるたびに本体が終了し、動いている 10〜20 件の作業が中断する（12/24 は 02:51〜09:54 に 10 回入れた）。
        // 端末の動きが変わらない版は入れない・急がない版はまとめて入れる。決め方は [installDecision]。
        val cmp = runCatching { compare(auth, com.androidharness.app.BuildConfig.GIT_SHA, sha) }.getOrNull()
        val running = runCatching { (context.applicationContext as com.androidharness.app.HarnessApp).container.dao.getAllWorkTasks()
            .count { it.phase != null && it.progressState == com.androidharness.app.data.WorkTimelineRepository.TASK_STATE_IN_PROGRESS } }.getOrDefault(0)
        val ip = context.getSharedPreferences("ci_install", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val since = ip.getLong("pending_since", 0L).takeIf { it > 0 && ip.getString("pending_base", null) == com.androidharness.app.BuildConfig.GIT_SHA }
            ?: now.also { ip.edit().putLong("pending_since", it).putString("pending_base", com.androidharness.app.BuildConfig.GIT_SHA).apply() }
        val decision = installDecision(cmp?.first, cmp?.second, running, now - since)
        if (!decision.install) {
            if (ip.getString("deferred_note", null) != "$sha|${decision.reason}") {
                ip.edit().putString("deferred_note", "$sha|${decision.reason}").apply()
                com.androidharness.app.automation.SilentInstaller.note(context, "本体 $sha は今は入れない：${decision.reason}")
            }
            return@withContext null
        }
        com.androidharness.app.automation.SilentInstaller.note(context, "本体 $sha を入れる：${decision.reason}")
        // APK は約 100MB で取得に数分かかる。ビルドが終わったことは先に知らせる（12/14 実測：完了から通知まで約 6 分）。
        val dlStart = System.currentTimeMillis()
        val dl = runCatching { downloadApk(auth, run.num("id"), sha) }
        val apk = dl.getOrNull() ?: run {
            // 12/25：取得の失敗を記録に残す（理由と秒数。以前は何も残らず、入らない原因が分からなかった）。
            val secs = (System.currentTimeMillis() - dlStart) / 1000
            com.androidharness.app.automation.SilentInstaller.note(context, "本体 $sha の取得に失敗（${secs} 秒）：" +
                (dl.exceptionOrNull()?.let { "${it.javaClass.simpleName} ${it.message.orEmpty().take(100)}" } ?: "APK が見つからないか壊れていた") +
                lastProgress.takeIf { it.isNotEmpty() }?.let { "（$it）" }.orEmpty())
            // 12/27：取り出しの途中で切れて ci-版.apk だけ残ると、次の確認が「取得済み」と見て黙って戻り、入らなかった疑い。
            // 失敗したら本体の APK も消し、次の確認で（続きから）取り直す。
            runCatching { File(dir, "ci-$sha.apk").delete() }
            // 取得に失敗したら「取得中」を残さない。次の確認でやり直す。
            runCatching { context.getSystemService(android.app.NotificationManager::class.java).cancel(INSTALL_NOTIFICATION_ID) }
            return@withContext null
        }
        if (lastProgress.isNotEmpty()) com.androidharness.app.automation.SilentInstaller.note(context, "本体 $sha を取った（$lastProgress）")
        // 12/19：確認なしの自動インストール。安全の仕組みに関わる変更が含まれるとき・差分を確かめられないときは従来どおり。
        val changed = cmp?.first
        // 01/01 利用者「そもそも更新の際何もチェックするものがないから自動で良い。どうしてもチェックしなければならないものではなかった」：
        // 安全の仕組みに関わる変更・差分を確かめられない版も、確認なしで入れる（SAFETY_PATHS は自分の直しの提案を拒む決まりにだけ使う）。
        val silent = com.androidharness.app.automation.SilentInstaller.supported()
        if (silent) {
            runCatching { context.getSystemService(android.app.NotificationManager::class.java).cancel(INSTALL_NOTIFICATION_ID) }
            installNext(context, apk, sha)
        } else {
            com.androidharness.app.automation.SilentInstaller.note(context, "本体 $sha は確認が必要：" +
                "Android 11 以前")
        }
        sha
    }

    /** 最新の nightly がまだ走っている（待ち・実行中）か。走っていれば終わるまで短い間隔で見に行く（CiUpdateWorker）。 */
    suspend fun buildRunning(): Boolean = withContext(Dispatchers.IO) {
        if (!context.packageName.endsWith(".debug")) return@withContext false
        val auth = runCatching { token()?.takeIf { it.isNotBlank() } }.getOrNull() ?: return@withContext false
        val run = findRun(auth, null) ?: return@withContext false
        run.str("status") != "completed" && run.str("head_sha").take(7) != com.androidharness.app.BuildConfig.GIT_SHA
    }

    /** ビルド完了を知らせ、取得中であることを示す。取得が済むとインストールの通知に置き換わる（同じ番号）。 */
    private fun notifyDownloading(sha: String) {
        runCatching {
            val nm = context.getSystemService(android.app.NotificationManager::class.java)
            com.androidharness.app.RunResultNotifications.createChannels(context, nm)
            val text = "新しい版（$sha）のビルドが成功しました。ダウンロードが済むと、インストールの通知に変わります。"
            nm.notify(INSTALL_NOTIFICATION_ID, android.app.Notification.Builder(context, com.androidharness.app.AgentService.RESULTS_CHANNEL_ID)
                .setContentTitle("ビルド成功：ダウンロード中").setContentText(text)
                .setStyle(android.app.Notification.BigTextStyle().bigText(text))
                .setSmallIcon(com.androidharness.app.R.drawable.ic_launcher_monochrome)
                .setProgress(0, 0, true).setOngoing(true).build())
        }
    }

    private fun findRun(auth: String, runId: String?, failedOnly: Boolean = false): JsonObject? = runCatching {
        val filter = if (failedOnly) "&status=failure" else ""
        if (runId != null) getJson(auth, "/repos/$REPO/actions/runs/$runId")
        else getJson(auth, "/repos/$REPO/actions/workflows/$WORKFLOW/runs?branch=main&per_page=1$filter")
            .get("workflow_runs")?.jsonArray?.firstOrNull()?.jsonObject
    }.getOrNull()

    private fun failureSummary(auth: String, runId: Long): String = buildString {
        val jobs = runCatching { getJson(auth, "/repos/$REPO/actions/runs/$runId/jobs?per_page=50")["jobs"]?.jsonArray }
            .getOrNull() ?: JsonArray(emptyList())
        val failed = jobs.map { it.jsonObject }.filter { it.str("conclusion") == "failure" }
        if (failed.isEmpty()) { append("失敗したジョブを特定できませんでした。"); return@buildString }
        failed.take(2).forEach { job ->
            val steps = job["steps"]?.jsonArray?.map { it.jsonObject }?.filter { it.str("conclusion") == "failure" }
                ?.joinToString("、") { it.str("name") }.orEmpty()
            append("失敗したジョブ: ").append(job.str("name"))
            if (steps.isNotEmpty()) append(" / ステップ: ").append(steps)
            append('\n')
            val log = runCatching { getText(auth, "/repos/$REPO/actions/jobs/${job.num("id")}/logs") }.getOrNull()
            if (log == null) append("（ログを取得できませんでした）\n")
            else CiLogSummary.extract(log).forEach { append("  ").append(it).append('\n') }
        }
    }

    /**
     * 成果物から APK を取り出す。[appApk] が true なら本体（ci-<sha>.apk）を返し、実行用アプリも必要なら残す。
     * false なら実行用アプリだけを取り出し、必要なら（入っていないか古い）そのファイルを返す。
     */
    private fun downloadApk(auth: String, runId: Long, sha: String, appApk: Boolean = true): File? {
        lastProgress = ""
        val artifacts = getJson(auth, "/repos/$REPO/actions/runs/$runId/artifacts")["artifacts"]?.jsonArray
            ?.map { it.jsonObject }?.filter { it["expired"]?.jsonPrimitive?.booleanOrNull != true }.orEmpty()
        val art = artifacts.firstOrNull { it.str("name").endsWith(".apk") || it.str("name").contains("apk", true) }
            ?: artifacts.firstOrNull { !it.str("name").contains("report") } ?: return null
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "update").apply { mkdirs() }
        // 12/27：夜は 85MB の取得が 9 分の上限に届かず（21:07・23:10 に 540 秒で時間切れ）、毎回 0 からやり直して
        // 1 回も入らなかった。成果物の zip はまずファイルに書き、切れたら次の確認で続き（Range）から取る。
        // 取った分は回をまたいで積み上がるので、遅い通信でも数回で取り終える。
        val zipFile = File(dir, "art-${art.num("id")}.zip")
        val dl = File(dir, zipFile.name + ".dl")
        dir.listFiles()?.filter { it.name.startsWith("art-") && it.name != zipFile.name && it.name != dl.name }?.forEach { it.delete() }
        if (!zipFile.exists()) fetchResumable(auth, art.str("archive_download_url"), dl, zipFile)
        if (appApk) dir.listFiles()?.filter { it.name.startsWith("ci-") }?.forEach { it.delete() }
        // 名前に版のコミットを入れ、アプリを開いたときに「入っている版と違うか」を見分ける。
        val out = File(dir, "ci-$sha.apk")
        var found = false
        try {
            ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.isDirectory || !e.name.endsWith(".apk")) continue
                    val name = e.name.substringAfterLast('/')
                    val helper = HELPERS.firstOrNull { name.startsWith(it.prefix) }
                    if (helper != null) {
                        // 実行用・確認用アプリ（案A）。入っていないか古いときだけ残し、アプリを開いたときに差し出す。
                        // 書き終えるまでは別の名前にしておく。書きかけをインストール画面に渡さない
                        // （12/14 実機：取得中にアプリを開き「アプリのファイルに問題があります」が繰り返し出た）。
                        val exe = File(dir, helper.file)
                        val part = File(dir, helper.file + ".part")
                        part.outputStream().use { zip.copyTo(it) }
                        if (helperNeedsInstall(context, part, helper.pkg)) check(part.renameTo(exe)) else { part.delete(); exe.delete() }
                    } else if (appApk && !found) {
                        val part = File(dir, out.name + ".part")
                        part.outputStream().use { zip.copyTo(it) }
                        // 壊れていないか（Android が読めるか、このアプリか）を確かめてから本来の名前にする。
                        val info = runCatching { context.packageManager.getPackageArchiveInfo(part.absolutePath, 0) }.getOrNull()
                        if (info?.packageName == context.packageName) { check(part.renameTo(out)); found = true } else part.delete()
                    }
                }
            }
        } catch (e: java.util.zip.ZipException) {
            // 取り終えた zip が壊れていたら、次の確認で最初から取り直す。
            zipFile.delete()
            throw e
        }
        // 取り出し終えた zip は残さない（実行用アプリだけ取る回は、本体の回のために残す）。
        if (appApk) zipFile.delete()
        if (!appApk) return HELPERS.map { File(dir, it.file) }.firstOrNull { it.exists() }
        return out.takeIf { found }
    }

    /** 直近の取得の進み具合（記録用）。「取得済み 40/81MB・この回 150KB/秒」の形。 */
    @Volatile private var lastProgress: String = ""

    /**
     * [url] を [dl] に続きから書き、全部そろったら [done] に名前を変える。途中で切れたら書いた分は残して例外を投げる。
     * サーバーが続き（206）に応じなければ最初から書き直す。
     */
    private fun fetchResumable(auth: String, url: String, dl: File, done: File) {
        val have = if (dl.exists()) dl.length() else 0L
        val start = System.currentTimeMillis()
        var total = -1L
        var size = have
        try {
            downloadHttp.newCall(
                Request.Builder().url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2022-11-28")
                    .header("User-Agent", "AndroidHarness")
                    .header("Authorization", "Bearer $auth")
                    .apply { if (have > 0) header("Range", "bytes=$have-") }
                    .get().build(),
            ).execute().use { resp ->
                if (resp.code == 416) { // 既に全部ある
                    check(dl.renameTo(done)); return
                }
                check(resp.isSuccessful) { "HTTP ${resp.code}" }
                val append = resp.code == 206 && have > 0
                total = if (append) resp.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: -1L
                else resp.body!!.contentLength()
                if (!append) size = 0L
                java.io.FileOutputStream(dl, append).use { os ->
                    val input = resp.body!!.byteStream()
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        os.write(buf, 0, n)
                        size += n
                    }
                }
            }
        } finally {
            val secs = ((System.currentTimeMillis() - start) / 1000).coerceAtLeast(1)
            lastProgress = "取得済み ${size / 1_000_000}/${if (total > 0) (total / 1_000_000).toString() else "?"}MB" +
                "（続きから ${have / 1_000_000}MB）・この回 ${(size - have).coerceAtLeast(0) / 1000 / secs}KB/秒"
        }
        check(total <= 0 || size == total) { "途中で切れた（$size/$total）" }
        check(dl.renameTo(done))
    }

    /** 入っている版から新しい版までに変わったファイル（GitHub の比較）。取れなければ例外。 */
    /** 比較：変わったファイルと、間のコミットの説明。 */
    private fun compare(auth: String, from: String, to: String): Pair<List<String>, List<String>> {
        val cmp = getJson(auth, "/repos/$REPO/compare/$from...$to")
        check(cmp.str("status") == "ahead") { "比較の状態が ${cmp.str("status")}" }
        val files = cmp["files"]?.jsonArray?.map { it.jsonObject.str("filename") }.orEmpty()
        check(files.size < 300) { "変更が多すぎて全部を確かめられない" }
        val msgs = cmp["commits"]?.jsonArray?.mapNotNull { (it.jsonObject["commit"] as? JsonObject)?.str("message") }.orEmpty()
        return files to msgs
    }

    private fun changedFiles(auth: String, from: String, to: String): List<String> {
        val cmp = getJson(auth, "/repos/$REPO/compare/$from...$to")
        check(cmp.str("status") == "ahead") { "比較の状態が ${cmp.str("status")}" }
        val files = cmp["files"]?.jsonArray?.map { it.jsonObject.str("filename") }.orEmpty()
        check(files.size < 300) { "変更が多すぎて全部を確かめられない" } // 比較 API は 300 件で切れる
        return files
    }

    data class InstallDecision(val install: Boolean, val reason: String)

    private fun request(auth: String, url: String, client: OkHttpClient = http) = client.newCall(
        Request.Builder().url(if (url.startsWith("http")) url else API + url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "AndroidHarness")
            .header("Authorization", "Bearer $auth")
            .get().build(),
    ).execute()

    private fun getJson(auth: String, path: String): JsonObject = request(auth, path).use { resp ->
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) throw ToolFailure("GitHub API ${resp.code}: ${body.take(200)}")
        Json.parseToJsonElement(body).jsonObject
    }

    private fun getText(auth: String, path: String): String = request(auth, path).use { resp ->
        if (!resp.isSuccessful) throw ToolFailure("GitHub API ${resp.code}")
        val body = resp.body ?: return ""
        // ログは大きいので末尾側（失敗はたいてい後半）を優先して最大 4MB まで読む。
        val bytes = body.byteStream().readBytes()
        String(if (bytes.size > MAX_LOG_BYTES) bytes.copyOfRange(bytes.size - MAX_LOG_BYTES, bytes.size) else bytes)
    }

    private fun JsonObject.str(key: String) = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
    private fun JsonObject.num(key: String) = this[key]?.jsonPrimitive?.longOrNull ?: 0L
    private fun JsonObject.obj(key: String) = this[key] as? JsonObject

    companion object {
        /** まとめて入れるまでの最長の待ち（最初の新しい版から）。 */
        const val BATCH_MAX_WAIT_MS = 3 * 60 * 60_000L
        /** 動いている作業がこの件数以下なら、急がない版もいま入れる（中断が少ない）。 */
        const val IDLE_RUNNING = 2
        /** 12/27 利用者「急ぎを優先、次に効率化、その他の順」：コミットの説明に「[効率]」がある版は、まとめて入れる待ちをこの長さに縮める。 */
        const val EFFICIENCY_MAX_WAIT_MS = 60 * 60_000L

        /** 端末の動きに関わらないファイル（テスト・説明書など）。これだけの変更なら入れない。 */
        fun noRuntimeEffect(f: String): Boolean = f.startsWith("app/src/test/") || f.startsWith("app/src/androidTest/") ||
            f.startsWith("executor/src/test/") || f.startsWith("docs/") || f.endsWith(".md") || f.startsWith("scripts/") || f.startsWith("wiki/")

        /**
         * 12/24 利用者の了承「ビルドが必要なケースとインストールが必要なケースを整理」：
         * ・入れない：今の版からの違いがテスト・説明書だけ
         * ・すぐ入れる：コミットの説明に「[急ぎ]」（止まる・失敗し続ける不具合の修正など）／データベースの形の変更／差分を確かめられない（従来どおり）
         * ・まとめて入れる：上以外は、動いている作業が [IDLE_RUNNING] 件以下になったとき、または最初の新しい版から [BATCH_MAX_WAIT_MS] たったとき
         * ・12/27 利用者「急ぎを優先、次に効率化、その他の順」：「[効率]」（1 日の合格数を増やす修正）を含む版は、待ちを [EFFICIENCY_MAX_WAIT_MS] に縮める
         */
        fun installDecision(files: List<String>?, messages: List<String>?, running: Int, waitedMs: Long): InstallDecision {
            if (files == null) return InstallDecision(true, "差分を確かめられないので従来どおり")
            val runtime = files.filterNot(::noRuntimeEffect)
            if (runtime.isEmpty()) return InstallDecision(false, "違いがテスト・説明書だけで、端末の動きは変わらない")
            if (messages.orEmpty().any { "[急ぎ]" in it }) return InstallDecision(true, "急ぎの修正を含む")
            if (runtime.any { "/data/db/" in it }) return InstallDecision(true, "データベースの形に関わる変更を含む")
            if (running <= IDLE_RUNNING) return InstallDecision(true, "動いている作業が $running 件で、中断が少ない")
            val efficiency = messages.orEmpty().any { "[効率]" in it }
            val maxWait = if (efficiency) EFFICIENCY_MAX_WAIT_MS else BATCH_MAX_WAIT_MS
            if (waitedMs >= maxWait) return InstallDecision(true, "最初の新しい版から ${waitedMs / 60_000} 分たった（${if (efficiency) "効率化の修正を含む" else "まとめて入れる"}）")
            return InstallDecision(false, "${if (efficiency) "効率化の修正を含む" else "急がない"}変更で、動いている作業が $running 件ある。作業が減るか、${(maxWait - waitedMs) / 60_000} 分後に入れる")
        }

        const val NAME = "ci_build_result"
        /** 通知から MainActivity に渡す、インストールする APK のパス。 */
        const val EXTRA_INSTALL_APK = "ci_install_apk"

        /**
         * まだ入れていない版の APK があれば返す（アプリを開いたときにインストール画面を出すため）。
         * 入っている版と同じものは不要なので消す。
         */
        /** 入れていない補助アプリの数（取ってあるファイルで、入っている版より新しいもの）。 */
        fun helpersWaiting(context: Context): Int {
            val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "update")
            return HELPERS.count { h -> File(dir, h.file).let { it.exists() && helperNeedsInstall(context, it, h.pkg) } }
        }

        /**
         * 01/01 利用者「通知を出してインストールするだけの承認は必要ない」：通知は出さず、利用者が設定で押したときだけ補助アプリを入れる。
         * ここから 1 回入れれば、以後そのアプリはこのアプリが入れたものになり、確認なしで更新できる。押した分の数を返す。
         */
        fun installHelpersNow(context: Context): Int {
            // 01/01 13:14 利用者「一気に全てインストールできず、1個ずつ時間を開けながらインストールしないといけない」：
            // 押したときは 1 つだけ入れる。入り終わったら、残りがあれば通知をもう一度出す（[SilentInstaller.notifyRemaining]）。
            val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "update")
            val h = HELPERS.firstOrNull { File(dir, it.file).let { f -> f.exists() && helperNeedsInstall(context, f, it.pkg) } } ?: return 0
            com.androidharness.app.automation.SilentInstaller.userRequested.add(h.pkg)
            return if (com.androidharness.app.automation.SilentInstaller.install(context, File(dir, h.file), h.pkg)) 1 else 0
        }

        /** 01/01 13:14：同時に入れると断られる（利用者）。自動のインストールどうしの間は最低これだけ空ける。 */
        private const val INSTALL_GAP_MS = 5 * 60_000L
        private const val MAX_TRIES = 6

        /**
         * 1 回の確認で入れるのは 1 つだけ（利用者「1個ずつ時間を開けながら」）。前のインストールから [INSTALL_GAP_MS] たっていなければ何もしない。
         * 順番：補助アプリ（Android の確認が要ると分かった版は飛ばす＝初回の通知から利用者が入れる）→本体（入ると終了するので最後）。
         * 同じもの・同じ版は [MAX_TRIES] 回まで。
         */
        fun installNext(context: Context, mainApk: File?, sha: String?) {
            if (!com.androidharness.app.automation.SilentInstaller.supported()) return
            val p = context.getSharedPreferences("ci_install", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            if (now - p.getLong("last_install_at", 0L) < INSTALL_GAP_MS) return
            val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "update")
            fun ver(f: File) = runCatching { context.packageManager.getPackageArchiveInfo(f.path, 0)?.longVersionCode }.getOrNull() ?: -1L
            fun tries(key: String) = p.getInt("tries_$key", 0)
            val helper = HELPERS.firstOrNull { h ->
                val f = File(dir, h.file)
                f.exists() && helperNeedsInstall(context, f, h.pkg) &&
                    p.getLong("confirm_needed_${h.pkg}", Long.MIN_VALUE) != ver(f) && tries("${h.pkg}@${ver(f)}") < MAX_TRIES
            }
            val (file, label, key) = when {
                helper != null -> File(dir, helper.file).let { Triple(it, helper.pkg, "${helper.pkg}@${ver(it)}") }
                mainApk != null && sha != null && sha != com.androidharness.app.BuildConfig.GIT_SHA && tries("main@$sha") < MAX_TRIES ->
                    Triple(mainApk, "本体 $sha", "main@$sha")
                else -> return
            }
            p.edit().putLong("last_install_at", now).putInt("tries_$key", tries(key) + 1)
                .putLong("attempt_ver_$label", if (helper != null) ver(file) else 0L).apply()
            com.androidharness.app.automation.SilentInstaller.install(context, file, label)
        }

        /** Android の確認が要ると分かった補助アプリの版を覚え、自動では入れ直さない（初回の通知から利用者が入れる）。 */
        fun markConfirmNeeded(context: Context, pkg: String) {
            val p = context.getSharedPreferences("ci_install", Context.MODE_PRIVATE)
            p.edit().putLong("confirm_needed_$pkg", p.getLong("attempt_ver_$pkg", Long.MIN_VALUE)).apply()
        }

        fun pendingApk(context: Context): File? {
            val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "update")
            val files = dir.listFiles()?.filter { it.name.startsWith("ci-") && it.name.endsWith(".apk") }.orEmpty()
            val installed = com.androidharness.app.BuildConfig.GIT_SHA
            // 今の版を入れた時刻より前に取ったものは古い版なので出さずに消す（古い版に戻さない。12/13 実機で、
            // 手で新しい版を入れた後に、前に取った古い版のインストール画面が出た）。
            val installedAt = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }
                .getOrDefault(Long.MAX_VALUE)
            files.filter { it.name == "ci-$installed.apk" || it.lastModified() < installedAt }.forEach { it.delete() }
            files.filter { it.exists() }.maxByOrNull { it.lastModified() }?.let { return it }
            // 本体の更新が済んだら、実行用・確認用アプリ（案A）が入っていないか古ければ、1 つずつ差し出す。
            for (helper in HELPERS) {
                val exe = File(dir, helper.file)
                if (!exe.exists()) continue
                if (helperNeedsInstall(context, exe, helper.pkg)) return exe
                exe.delete()
            }
            return null
        }

        /** 実行用・確認用アプリがどちらも入っているか。 */
        fun executorInstalled(context: Context): Boolean = HELPERS.all { h ->
            runCatching { context.packageManager.getPackageInfo(h.pkg, 0); true }.getOrDefault(false)
        }

        private data class Helper(val prefix: String, val pkg: String, val file: String)
        private val HELPERS = listOf(
            Helper("executor-", EXECUTOR_PACKAGE, "executor.apk"),
            Helper("verifier-", "com.androidharness.verifier", "verifier.apk"),
            Helper("executor2-", "com.androidharness.executor2", "executor2.apk"),
            Helper("executor3-", "com.androidharness.executor3", "executor3.apk"),
        )

        /** 取り出した実行用アプリの APK が、端末に入っていないか、入っているものより新しいか。 */
        fun helperNeedsInstall(context: Context, apk: File, pkg: String): Boolean {
            val pm = context.packageManager
            val archive = runCatching { pm.getPackageArchiveInfo(apk.absolutePath, 0) }.getOrNull() ?: return false
            if (archive.packageName != pkg) return false
            val installed = runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull() ?: return true
            return androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(archive) >
                androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(installed)
        }

        /** 取得した APK を消す（インストール後に端末へ残さない）。[olderThanMs] より古いものだけ。 */
        fun cleanupDownloadedApks(context: Context, olderThanMs: Long = 24 * 60 * 60 * 1000L): Int {
            val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "update")
            val now = System.currentTimeMillis()
            return dir.listFiles()?.filter {
                // 書きかけ（.part）は 1 時間たてば消す（取得が途中で止まった残り）。
                (it.name.endsWith(".part") && now - it.lastModified() > 60 * 60_000L) ||
                    // 成果物の zip の続き取り（art-*）は 1 日たてば消す。
                    (it.name.startsWith("art-") && now - it.lastModified() > olderThanMs) ||
                    ((it.name.startsWith("ci-") || HELPERS.any { h -> it.name == h.file }) && it.name.endsWith(".apk") && now - it.lastModified() > olderThanMs)
            }
                ?.count { it.delete() } ?: 0
        }
        const val REPO = "nontanon0313-crypto/AndroidHarness"
        const val EXECUTOR_PACKAGE = "com.androidharness.executor"
        const val WORKFLOW = "nightly.yml"
        private const val API = "https://api.github.com"
        private const val POLL_MS = 60_000L
        private const val MAX_LOG_BYTES = 4 * 1024 * 1024
        const val INSTALL_NOTIFICATION_ID = 0x0C1B0001
    }
}
