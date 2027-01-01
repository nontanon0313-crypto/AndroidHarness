package com.androidharness.app.executor

import com.androidharness.app.data.env.ExecutionTier
import com.androidharness.app.data.env.ShellRunResult
import com.androidharness.app.tools.ToolFailure
import com.androidharness.app.workspace.FsNode
import com.androidharness.app.workspace.WorkspaceFs
import com.androidharness.app.workspace.WorkspaceIgnore
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Paths

/**
 * 実行用アプリの中にある作業場所（案A / A2）。
 *
 * AI のファイル操作とシェルは、すべて実行用アプリ（別の利用者 ID・通信なし）の中で行われる。
 * 判定側はこの窓口から読み書きするだけで、AI が書いたものを判定側の権限で実行しない。
 * [base] は実行用アプリの作業フォルダの中の、この作業場所のフォルダ（例: projects/<id>）。
 *
 * shellRoot は null のままにする：判定側の java.io.File の操作に、この作業場所の場所が渡らないようにする。
 */
class ExecutorFs(val client: ExecutorClient, val base: String) : WorkspaceFs {
    override val shellRoot: File? = null
    override val isSaf = false
    override val displayPath = "executor://$base"

    /** [path] を実行用アプリの作業フォルダからの相対パスにする。作業場所の外は拒否する。 */
    fun commandPath(path: String = "."): String {
        val rel = path.trim().removePrefix("/").ifEmpty { "." }
        val normalized = Paths.get(base, rel).normalize().toString()
        if (normalized != base && !normalized.startsWith("$base/")) throw ToolFailure("Path is outside this workspace: $path")
        return normalized
    }

    override fun resolve(path: String): FsNode = Node(commandPath(path))

    override fun walk(path: String): Sequence<FsNode> = sequence {
        suspend fun SequenceScope<FsNode>.visit(node: FsNode) {
            yield(node)
            if (node.isDirectory) for (child in node.list()) {
                if (!WorkspaceIgnore.shouldSkip(child.relPath, path)) visit(child)
            }
        }
        visit(resolve(path))
    }

    /** シェルのコマンドを実行用アプリで実行する。 */
    /** フォルダの下の全部の（名前, 印, 大きさ）。印はファイルが SHA-256・フォルダが D・読めないものが X。実行用・確認用アプリのコードが計算する。古い版は例外。 */
    fun manifest(path: String = ".", skipTop: List<String> = emptyList(), skipAny: List<String> = emptyList()): List<Triple<String, String, Long>> {
        // 01/01 E-1e-5：写さないフォルダの中を実行用アプリに読ませない（版 9 から。古い版は無視して全部を返す）。
        val r = client.fsBlocking("manifest", commandPath(path)) {
            if (skipTop.isNotEmpty()) putStringArray(ExecutorClient.KEY_SKIP_TOP, skipTop.toTypedArray())
            if (skipAny.isNotEmpty()) putStringArray(ExecutorClient.KEY_SKIP_ANY, skipAny.toTypedArray())
            // 01/02 E-7b：縮めた 1 つの値で返してもらう（版 12 から。古い版は無視して配列で返す）。
            putBoolean(ExecutorClient.KEY_PACKED, true)
        }
        recordManifest(r)
        r.getByteArray(ExecutorClient.KEY_PACKED)?.let { bytes ->
            com.androidharness.app.automation.FeatureUsage.hit("verifyManifestPacked")
            val text = java.util.zip.InflaterInputStream(bytes.inputStream()).use { it.readBytes() }.toString(Charsets.UTF_8)
            return text.split('\n').filter { it.isNotEmpty() }.map { line ->
                val a = line.split('\t', limit = 3)
                Triple(a[2], a[0], a[1].toLong())
            }
        }
        val names = r.getStringArray(ExecutorClient.KEY_NAMES) ?: error("manifest に対応していない版")
        val hashes = r.getStringArray(ExecutorClient.KEY_HASHES) ?: error("manifest に対応していない版")
        val lengths = r.getLongArray(ExecutorClient.KEY_LENGTHS) ?: LongArray(names.size)
        return names.indices.map { Triple(names[it], hashes[it], lengths[it]) }
    }

    /** 01/02 E-7：実行用アプリ側で印を計算した時間と、読み直した数（版 11 から。古い版は返さない）。 */
    private fun recordManifest(r: android.os.Bundle) {
        if (!r.containsKey("manifestMs")) return
        val fu = com.androidharness.app.automation.FeatureUsage
        fu.time("verifyManifestExecTime", r.getLong("manifestMs"))
        if (r.getInt("manifestMisses") > 200) fu.hit("verifyManifestMissMany")
    }

    suspend fun run(command: String, cwd: String, timeoutSec: Int): ShellRunResult {
        // 道具一式が判定側と同じになるようにしてから実行する（変わっていなければすぐ戻る）。
        val env = ExecutorRuntime.envSyncFor(client.pkg)?.ensureQuick()
        val r = client.run(command, timeoutSec, cwd)
            ?: return ShellRunResult(-1, false, "", "実行用アプリが応答しませんでした。", ExecutionTier.APP_LINUX, NOTE)
        val note = if (env != null && !env.startsWith("ENV OK")) "$NOTE\n[toolchain not ready in the executor: $env]" else NOTE
        return ShellRunResult(r.exit, r.timedOut, r.stdout, r.stderr, ExecutionTier.APP_LINUX, note)
    }

    data class Stat(val exists: Boolean, val isDir: Boolean, val isFile: Boolean, val length: Long)

    inner class Node(private val path: String, private var snapshot: Stat? = null) : FsNode {
        override val relPath = path.removePrefix(base).trimStart('/').ifEmpty { "." }
        override val name = path.substringAfterLast('/')

        private fun stat(): Stat = snapshot ?: client.fsBlocking("stat", path).let {
            Stat(it.getBoolean(ExecutorClient.KEY_EXISTS), it.getBoolean(ExecutorClient.KEY_IS_DIR),
                it.getBoolean(ExecutorClient.KEY_IS_FILE), it.getLong(ExecutorClient.KEY_LENGTH))
        }.also { snapshot = it }

        override val exists get() = stat().exists
        override val isDirectory get() = stat().isDir
        override val isFile get() = stat().isFile
        override val length get() = stat().length

        override fun list(): List<FsNode> {
            val r = client.fsBlocking("list", path)
            val names = r.getStringArray(ExecutorClient.KEY_NAMES).orEmpty()
            val dirs = r.getBooleanArray(ExecutorClient.KEY_DIRS) ?: BooleanArray(names.size)
            val lens = r.getLongArray(ExecutorClient.KEY_LENGTHS) ?: LongArray(names.size)
            // 古い実行用アプリは files を返さないので、そのときは「フォルダでなければファイル」とみなす。
            val files = r.getBooleanArray(ExecutorClient.KEY_FILES)?.takeIf { it.size == names.size }
            return names.indices.map { i ->
                Node("$path/${names[i]}", Stat(true, dirs[i], files?.get(i) ?: !dirs[i], lens[i]))
            }
        }

        override fun openInputStream(): java.io.InputStream {
            val out = java.io.ByteArrayOutputStream()
            var offset = 0L
            while (true) {
                val r = client.fsBlocking("read", path) {
                    putLong(ExecutorClient.KEY_OFFSET, offset); putInt(ExecutorClient.KEY_SIZE, ExecutorClient.CHUNK)
                }
                val bytes = r.getByteArray(ExecutorClient.KEY_BYTES) ?: ByteArray(0)
                val total = r.getLong(ExecutorClient.KEY_LENGTH)
                if (total > MAX_TRANSFER) throw ToolFailure("File is larger than 32 MiB: $relPath")
                out.write(bytes)
                offset += bytes.size
                if (bytes.isEmpty() || offset >= total) break
            }
            return ByteArrayInputStream(out.toByteArray())
        }

        override fun readText() = openInputStream().bufferedReader(Charsets.UTF_8).use { it.readText() }
        override fun writeText(content: String) = writeBytes(content.toByteArray(Charsets.UTF_8))
        override fun writeFrom(input: java.io.InputStream) = writeBytes(input.readBytes())

        override fun writeBytes(data: ByteArray) {
            if (data.size > MAX_TRANSFER) throw ToolFailure("File is larger than 32 MiB: $relPath")
            val token = java.util.UUID.randomUUID().toString()
            fun send(mode: String, chunk: ByteArray?) = client.fsBlocking("write", path) {
                putString(ExecutorClient.KEY_TOKEN, token); putString(ExecutorClient.KEY_MODE, mode)
                if (chunk != null) putByteArray(ExecutorClient.KEY_BYTES, chunk)
            }
            try {
                var i = 0
                do {
                    val end = minOf(data.size, i + ExecutorClient.CHUNK)
                    send(if (i == 0) "begin" else "append", data.copyOfRange(i, end))
                    i = end
                } while (i < data.size)
                send("commit", null)
                snapshot = null
            } catch (e: Exception) {
                runCatching { send("abort", null) }
                throw e
            }
        }

        override fun mkdirs() { client.fsBlocking("mkdir", path); snapshot = null }

        override fun delete(): Boolean {
            if (path == base) throw ToolFailure("Cannot delete the workspace root")
            return client.fsBlocking("delete", path).getBoolean(ExecutorClient.KEY_OK).also { snapshot = null }
        }

        override fun renameTo(newName: String): Boolean {
            if (path == base) throw ToolFailure("Cannot rename the workspace root")
            return client.fsBlocking("rename", path) { putString(ExecutorClient.KEY_NEW_NAME, newName) }
                .getBoolean(ExecutorClient.KEY_OK).also { snapshot = null }
        }

        override fun isBinary(): Boolean {
            val r = client.fsBlocking("read", path) { putLong(ExecutorClient.KEY_OFFSET, 0L); putInt(ExecutorClient.KEY_SIZE, 8192) }
            val bytes = r.getByteArray(ExecutorClient.KEY_BYTES) ?: return false
            return bytes.any { it == 0.toByte() }
        }

        override fun createFile(name: String): FsNode = child(name).also {
            if (it.exists) throw ToolFailure("Already exists: ${it.relPath}")
            it.writeBytes(byteArrayOf())
        }

        override fun createDir(name: String): FsNode = child(name).also { it.mkdirs() }

        private fun child(name: String): FsNode {
            if (name.isBlank() || '/' in name || name == "." || name == "..") throw ToolFailure("Invalid name: $name")
            return Node("$path/$name")
        }
    }

    companion object {
        const val MAX_TRANSFER = 32L * 1024 * 1024
        const val NOTE = "[ran in the separated executor app: its own sandbox, no network access]"
    }
}
