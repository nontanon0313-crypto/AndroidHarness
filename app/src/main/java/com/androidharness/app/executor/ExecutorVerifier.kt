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

    /**
     * 12/31 先に効率 E-1e-2：1 回の確かめ（待ちの無いとき 344〜452 秒）の内訳を測る（記録だけ・動作は変えない）。
     * 道具一式の展開・前の写しの消去・写し・コマンドの実行のミリ秒と、写したファイルの数を渡す。
     */
    var onTimings: ((envMs: Long, deleteMs: Long, copyMs: Long, runMs: Long, files: Int) -> Unit)? = null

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
            val env = envSync.ensure(force = true)
            val t1 = System.currentTimeMillis()
            var deleteMs = 0L
            if (!env.startsWith("ENV OK")) return@withContext VerificationCommandRun(false, "確認用アプリの準備に失敗しました: $env")
            val skipped = mutableListOf<String>()
            val copied = try {
                // 前の写しを消してから写す（前の確認の残りを使わせない）。
                ExecutorFs(verifier, "verify").resolve("w").delete()
                deleteMs = System.currentTimeMillis() - t1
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
            val r = verifier.run(command, timeoutSec, "verify/w")
            runCatching { onTimings?.invoke(t1 - t0, deleteMs, t2 - t1 - deleteMs, System.currentTimeMillis() - t2, copied) }
            if (r == null) return@withContext VerificationCommandRun(false, "確認用アプリが応答しませんでした。")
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
