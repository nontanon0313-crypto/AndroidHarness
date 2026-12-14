package com.androidharness.app.executor

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.androidharness.app.data.env.LinuxEnvironmentManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 判定側の Linux の道具一式を、実行用アプリ（案A / A1）へ渡す。
 *
 * 実行用アプリは通信できないので、パッケージは判定側が取得・確認して入れた自分の道具一式を固め（認証情報は除く）、
 * その SHA-256 と一緒に渡す。実行用アプリは値が合わなければ捨てる。読み取りの許可は実行用アプリにだけ、その都度与える。
 */
/** 実行用アプリへの道具一式の受け渡しを、作業場所（ExecutorFs）から使えるようにする置き場。起動時に設定する。 */
object ExecutorRuntime {
    @Volatile var envSync: ExecutorEnvSync? = null
}

class ExecutorEnvSync(
    private val context: Context,
    private val env: LinuxEnvironmentManager,
    private val client: ExecutorClient = ExecutorClient(context),
) {
    private val lock = Mutex()
    /** 最後に渡し終えたときの判定側のパッケージ構成。同じなら固め直さない（毎回の確認を軽くする）。 */
    @Volatile private var syncedPackageHash: String? = null

    /** シェルの前に呼ぶ軽い版。パッケージ構成が変わっていなければ何もしない。 */
    suspend fun ensureQuick(): String {
        val hash = runCatching { env.packageSetHash() }.getOrNull()
        if (hash != null && hash == syncedPackageHash) return "ENV OK（同じ版）"
        return ensure()
    }

    /** 実行用アプリの道具一式が判定側と同じ印になっているようにする。結果を 1 行で返す。 */
    suspend fun ensure(force: Boolean = false): String = lock.withLock {
        withContext(Dispatchers.IO) {
            if (!client.isInstalled()) return@withContext "ENV 実行用アプリ未インストール"
            if (!env.isReady) return@withContext "ENV 判定側の道具一式が未準備"
            val info = client.info() ?: return@withContext "ENV 実行用アプリ応答なし"
            val filesDir = info.filesDir ?: return@withContext "ENV 実行用アプリが古い（道具一式を受け取れない版）"
            val staged = env.stagedPrefix() ?: return@withContext "ENV 道具一式を固められない"
            val (tar, sha) = staged
            val tag = env.deployedTag() ?: return@withContext "ENV 道具一式の印がない"
            if (!force && info.tag == tag) {
                syncedPackageHash = runCatching { env.packageSetHash() }.getOrNull()
                return@withContext "ENV OK（同じ版）"
            }
            val target = "$filesDir/linux"
            val dir = env.stagingDirectory()
            val shims = File(dir, "${client.pkg}-shims.sh").apply { writeText(env.relocatedShims(target).orEmpty()) }
            val envMap = env.relocatedProcessEnv(target, filesDir, "$target/tmp")
            val envFile = File(dir, "${client.pkg}-env").apply {
                writeText(envMap.entries.joinToString("\u0000") { "${it.key}=${it.value}" })
            }
            val uris = listOf(tar, shims, envFile).map { f ->
                FileProvider.getUriForFile(context, "${context.packageName}.update", f).also {
                    context.grantUriPermission(client.pkg, it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            try {
                val r = client.installEnv(tag, sha, uris[0].toString(), uris[1].toString(), uris[2].toString(), env.relocationSources(), force)
                    ?: return@withContext "ENV 展開の応答なし"
                if (r.exit == 0) {
                    syncedPackageHash = runCatching { env.packageSetHash() }.getOrNull()
                    "ENV OK（${r.stdout.trim()}）"
                } else "ENV NG（${r.stderr.take(160)}）"
            } finally {
                uris.forEach { runCatching { context.revokeUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
                shims.delete(); envFile.delete()
            }
        }
    }
}
