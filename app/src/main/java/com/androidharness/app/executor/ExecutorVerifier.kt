package com.androidharness.app.executor

import com.androidharness.app.agent.VerificationCommandRun
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 完了の確認コマンドを、AI の届かない確認用アプリで行う（案A / A3）。
 *
 * 1. 確認用アプリの道具一式を、毎回展開し直す（前の確認で動いたコードが書き換えた恐れがあるため）。
 * 2. AI の作業場所（実行用アプリの中）のファイルを、判定側が読み、確認用アプリの空のフォルダへ写す。
 * 3. 確認コマンドは、その写しで確認用アプリが実行する。
 *
 * AI は実行用アプリの中でしか動けず、確認用アプリへの呼び出しは判定側以外が拒否されるので、
 * 確認の場所・道具一式・確認コマンドに AI は手を出せない。
 */
class ExecutorVerifier(
    private val verifier: ExecutorClient,
    private val envSync: ExecutorEnvSync,
    /** 確認の記録の置き場（判定側の非公開領域）。結果の書き戻しで、受け取り口のタスクの分だけ読む。 */
    private val logDir: java.io.File? = null,
) {
    private val lock = Mutex()

    suspend fun run(source: ExecutorFs, command: String, timeoutSec: Int = 120): VerificationCommandRun = lock.withLock {
        withContext(Dispatchers.IO) { runUnlocked(source, command, timeoutSec) }.also { record(command, it) }
    }

    private fun record(command: String, r: VerificationCommandRun) {
        val dir = logDir ?: return
        runCatching {
            dir.mkdirs()
            java.io.File(dir, "verify-${System.currentTimeMillis()}.txt")
                .writeText("command=$command\nok=${r.ok}\n${r.output.take(1500)}")
            dir.listFiles { f -> f.name.startsWith("verify-") }?.sortedByDescending { it.name }?.drop(20)?.forEach { it.delete() }
        }
    }

    /** 長い出力は頭と末尾を残す（unittest -v の「OK」は stderr の末尾に出るため、頭だけ残すと確認が落ちる）。 */
    private fun clip(s: String): String =
        if (s.length <= 4000) s else s.take(1000) + "\n…（中略）…\n" + s.takeLast(3000)

    private suspend fun runUnlocked(source: ExecutorFs, command: String, timeoutSec: Int): VerificationCommandRun {
        return withContext(Dispatchers.IO) {
            if (!verifier.isInstalled()) {
                return@withContext VerificationCommandRun(false,
                    "確認用アプリ（AH Verifier）が入っていないため、確認コマンドを実行できません。利用者にインストールを依頼してください。")
            }
            val t0 = System.currentTimeMillis()
            // 12/31：中身の印が展開した直後と同じなら展開し直さない（ExecutorEnvSync.ensureIntact）。
            val env = envSync.ensureIntact()
            com.androidharness.app.automation.FeatureUsage.time(if (env.contains("展開し直さず")) "verifyEnvSkip" else "verifyEnvTime", System.currentTimeMillis() - t0)
            if (!env.startsWith("ENV OK")) return@withContext VerificationCommandRun(false, "確認用アプリの準備に失敗しました: $env")
            val t1 = System.currentTimeMillis()
            val skipped = mutableListOf<String>()
            // 12/31：まず変わった分だけ写す（copyDiff）。写しの中身は確認用アプリのコードが計算した印で確かめるので、前の確認の残りは使わない。
            val diff = runCatching { copyDiff(source, ExecutorFs(verifier, "verify/w"), skipped) }
                .onFailure { com.androidharness.app.automation.FeatureUsage.hit("verifyCopyDiffError_" + (it.message ?: it.javaClass.simpleName).take(24).replace(Regex("[^A-Za-z0-9ぁ-んァ-ヶ一-龥]"), "_")) }
                .getOrNull()
            if (diff != null) com.androidharness.app.automation.FeatureUsage.time("verifyCopyWritten", diff.second.toLong())
            val copied = if (diff != null) diff.first else try {
                // 前の写しを消してから写す（前の確認の残りを使わせない）。
                ExecutorFs(verifier, "verify").resolve("w").delete()
                try {
                    copy(source, ExecutorFs(verifier, "verify/w"), skipped, skipNestedRepos = false)
                } catch (e: IllegalStateException) {
                    if (e.message?.startsWith(TOO_BIG) != true) throw e
                    // 12/24 実測：作業場所に AI が置いた別リポジトリの複製（remote-clone=1641件/56MB）が残り続け、
                    // 進行中の 8 件すべての確認が「大きすぎます」で待ち→再開を繰り返していた。上限を超えたときだけ、
                    // 作業場所の中の別のリポジトリ（.git を持つ下のフォルダ）を写さずにやり直す。写さなかった名前は出力に出す。
                    skipped.clear()
                    ExecutorFs(verifier, "verify").resolve("w").delete()
                    copy(source, ExecutorFs(verifier, "verify/w"), skipped, skipNestedRepos = true)
                }
            } catch (e: Exception) {
                return@withContext VerificationCommandRun(false, "作業場所の写しに失敗しました: ${e.message}")
            }
            val t2 = System.currentTimeMillis()
            com.androidharness.app.automation.FeatureUsage.time("verifyCopyTime", t2 - t1)
            val r = verifier.run(command, timeoutSec, "verify/w")
                ?: return@withContext VerificationCommandRun(false, "確認用アプリが応答しませんでした。")
            com.androidharness.app.automation.FeatureUsage.time("verifyRunTime", System.currentTimeMillis() - t2)
            val out = buildString {
                append("[確認用アプリで、作業場所の写し（${copied} ファイル）に対して実行]\n")
                if (skipped.isNotEmpty()) append("（32MB を超える・通常のファイルでない・一時のため写さなかったもの: ${skipped.sortedByDescending { it.endsWith("（別のリポジトリ）") }.take(5).joinToString()}）\n")
                append("exit code: ").append(if (r.timedOut) "killed (timeout)" else r.exit.toString()).append('\n')
                if (r.stdout.isNotBlank()) append("stdout: ").append(clip(r.stdout.trimEnd())).append('\n')
                if (r.stderr.isNotBlank()) append("stderr: ").append(clip(r.stderr.trimEnd())).append('\n')
            }
            VerificationCommandRun(!r.timedOut && r.exit == 0, out.trimEnd())
        }
    }

    /**
     * 変わった分だけ写す。作業場所（実行用アプリ）と写し（確認用アプリ）の両方の名前と中身の印を、それぞれのアプリのコードに計算させ、
     * 印が同じファイルは写さず、違う・無いファイルだけ写し、作業場所に無いもの（前の確認が残したものを含む）は消す。
     * 上限（ファイル数・大きさ）を超える・古い版で印を計算できないときは null（全部を写すやり方に戻る）。戻り：(写しのファイル数, 写し直した数)。
     */
    private fun copyDiff(source: ExecutorFs, target: ExecutorFs, skipped: MutableList<String>): Pair<Int, Int>? {
        fun disposable(rel: String): Boolean { var p = ""; for (seg in rel.split('/')) { p = if (p.isEmpty()) seg else "$p/$seg"; if (isDisposableDir(p)) return true }; return false }
        // 01/01 E-1e-5：写さないフォルダ（isDisposableDir と同じ）は実行用アプリの側で読まずに飛ばす。かかった時間を verifyManifestTime に測る。
        val tm = System.currentTimeMillis()
        val src = source.manifest(".", skipTop = listOf(".harness-scratch"), skipAny = listOf("__pycache__")).filterNot { disposable(it.first) }
        com.androidharness.app.automation.FeatureUsage.time("verifyManifestTime", System.currentTimeMillis() - tm)
        val files = src.filter { it.second != "D" && it.second != "X" }
        if (files.size > MAX_FILES || files.sumOf { it.third } > MAX_BYTES) { com.androidharness.app.automation.FeatureUsage.hit("verifyCopyDiffTooBig"); return null }
        src.filter { it.second == "X" || (it.second != "D" && it.third > ExecutorFs.MAX_TRANSFER) }.forEach { skipped += it.first }
        val want = src.filter { it.second == "D" || (it.second != "X" && it.third <= ExecutorFs.MAX_TRANSFER) }.associate { it.first to it.second }
        target.resolve(".").mkdirs()
        // 写しの側は全部を見る（前の確認が残した __pycache__ なども消すため）。
        val have = target.manifest(".").associate { it.first to it.second }
        // 要らないもの・種類や中身が違うものを消す（深いものから）
        for ((name, h) in have.entries.sortedByDescending { it.key.count { c -> c == '/' } }) {
            val w = want[name]
            if (w == null || (w == "D") != (h == "D") || (w != "D" && w != h)) {
                if (w == null || (w == "D") != (h == "D")) target.resolve(name).delete()
            }
        }
        var written = 0
        for ((name, h) in want.entries.sortedBy { it.key }) {
            if (h == "D") { if (have[name] != "D") target.resolve(name).mkdirs(); continue }
            if (have[name] == h) continue
            val data = (source.resolve(name).openInputStream() ?: error("読めません: $name")).use { it.readBytes() }
            target.resolve(name).writeBytes(data)
            written++
        }
        // 写した後の中身を確認用アプリのコードでもう一度確かめる（写し損ね・書き換えの残りがあれば全部を写すやり方に戻る）
        val after = target.manifest(".").filter { it.second != "D" }.associate { it.first to it.second }
        val wantFiles = want.filterValues { it != "D" }
        if (after != wantFiles) { com.androidharness.app.automation.FeatureUsage.hit("verifyCopyDiffMismatch"); return null }
        return wantFiles.size to written
    }

    /** 作業場所のファイルを写す。大きすぎる作業場所は写さない。 */
    private fun copy(source: ExecutorFs, target: ExecutorFs, skipped: MutableList<String>, skipNestedRepos: Boolean): Int {
        var files = 0
        var bytes = 0L
        target.resolve(".").mkdirs()
        // 検索用の除外（.git など）は使わず、すべてを写す。確認で git を使うことがあるため（12/14 実機 T12A）。
        // 一時置き場（.harness-scratch：TMPDIR・pip などの一時ファイル）と __pycache__（Python が作り直す）は確認に要らないので写さない。
        // 12/23 共有の作業場所が 1134 ファイルから数分で上限を超え、以後の確認が「作業場所が大きすぎます」で
        // すべて不合格になっていた（auto-81b7df33・auto-b844c7df・auto-64d3be4b）。
        val perTop = HashMap<String, LongArray>()
        fun all(node: com.androidharness.app.workspace.FsNode): Sequence<com.androidharness.app.workspace.FsNode> = sequence {
            yield(node)
            if (node.isDirectory) for (child in node.list()) {
                if (child.isDirectory && isDisposableDir(child.relPath)) { skipped += child.relPath + "/"; continue }
                if (skipNestedRepos && child.isDirectory && isNestedRepo(child.relPath, child.list().map { it.relPath })) {
                    skipped += child.relPath + "/（別のリポジトリ）"; continue
                }
                yieldAll(all(child))
            }
        }
        for (node in all(source.resolve("."))) {
            if (node.relPath == ".") continue
            if (node.isDirectory) { target.resolve(node.relPath).mkdirs(); continue }
            if (!node.isFile) continue
            // 32MB を超える 1 ファイル（AI が作った大きなデータ）で写し全体が失敗し、確認が必ず不合格になっていた
            // （12/21 auto-9e8e9ecf: diagnosis_analysis.csv）。そのファイルだけ写さず、出力に名前を出す。
            if (node.length > ExecutorFs.MAX_TRANSFER) { skipped += node.relPath; continue }
            // 壊れたシンボリックリンクなど通常のファイルでないものは写さない（古い実行用アプリでは一覧で区別できない）。
            // 12/22 .harness-scratch/python3_symlink で写し全体が失敗し、確認が必ず不合格になっていた（auto-ccf334a0・goal-mid-a8809c26）。
            val data = try {
                (node.openInputStream() ?: error("読めません: ${node.relPath}")).use { it.readBytes() }
            } catch (e: Exception) {
                // 作業場所の外を指すシンボリックリンク（12/23 .harness-scratch/python3 → auto-87d37d63・auto-4e490732・auto-69dceeb6）も
                // 実行用アプリが読むのを断るので、写さずに名前を出す（外のファイルは読まない）。
                val m = e.message.orEmpty()
                if (m.contains("not a file") || m.contains("path is outside the workspace")) { skipped += node.relPath; continue } else throw e
            }
            bytes += data.size
            perTop.getOrPut(node.relPath.substringBefore('/')) { LongArray(2) }.let { it[0]++; it[1] += data.size.toLong() }
            if (++files > MAX_FILES || bytes > MAX_BYTES) {
                // 何が大きいのかを記録で確かめられるよう、上位のフォルダ別のファイル数・大きさを出す。
                val top = perTop.entries.sortedByDescending { it.value[0] }.take(5)
                    .joinToString { "${it.key}=${it.value[0]}件/${it.value[1] / 1024 / 1024}MB" }
                error("$TOO_BIG（$MAX_FILES ファイル・${MAX_BYTES / 1024 / 1024}MB まで）。多いもの: $top")
            }
            target.resolve(node.relPath).writeBytes(data)
        }
        return files
    }

    companion object {
        /** 確認に要らない一時・作り直せるフォルダ（作業場所の直下の .harness-scratch と、どこでもの __pycache__）。 */
        fun isDisposableDir(relPath: String): Boolean {
            val p = relPath.trim('/').removePrefix("./")
            return p == ".harness-scratch" || p.substringAfterLast('/') == "__pycache__"
        }

        /**
         * 作業場所の中の別のリポジトリ（作業場所の直下でない、.git を子に持つフォルダ）か。
         * 上限を超えたときのやり直しだけで使う（ふだんは .git も含めてすべて写す）。
         */
        fun isNestedRepo(relPath: String, children: List<String>): Boolean {
            val p = relPath.trim('/').removePrefix("./")
            if (p.isEmpty() || p == ".") return false
            return children.any { it.trim('/').substringAfterLast('/') == ".git" }
        }

        const val TOO_BIG = "作業場所が大きすぎます"
        const val MAX_FILES = 2000
        const val MAX_BYTES = 64L * 1024 * 1024
    }
}
