package com.androidharness.executor

import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.system.Os
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * 判定側（ハーネス）からの依頼だけを実行するサービス（案A）。
 *
 * - 依頼ごとに、送り主が判定側のアプリ（同じ署名・決まったアプリ名）かを確かめ、違えば何もしない。
 * - コマンドは自分の作業フォルダ（filesDir/workspace）で実行する。
 *   このアプリは判定側と別の利用者 ID なので、判定側の DB や設定には OS の仕組みで触れられない。
 * - インターネットの権限を持たないので、コマンドから外部へは接続できない。
 * - Linux の道具一式（bash・python・git など）は、判定側が改ざんのないことを確かめて渡したものを
 *   自分の領域（filesDir/linux）に展開して使う（A1）。自分では取りに行けない。
 */
class ExecutorService : Service() {
    private lateinit var worker: HandlerThread
    private lateinit var messenger: Messenger

    override fun onCreate() {
        super.onCreate()
        worker = HandlerThread("executor").apply { start() }
        messenger = Messenger(object : Handler(worker.looper) {
            override fun handleMessage(msg: Message) {
                // 01/01 E-1e-4：前は 1 本のスレッドで全部の依頼を順に処理していたので、ある作業のコマンド（最長 600 秒）の間、
                // 他の作業のコマンドもファイル操作（確認の写しの manifest など）も待たされ、判定側で 75 秒の「応答しません」になっていた
                // （verifyCopyDiffError 131 回）。送り主の確かめは各スレッドで従来どおり行い、コマンドとファイル操作は別々の決まった数のスレッドで並べて動かす。
                // Message は戻ると使い回されるので、要る値をここで取り出す。
                val what = msg.what; val data = Bundle(msg.data); val replyTo = msg.replyTo; val uid = msg.sendingUid
                // 01/03 02:40 E-6a：道具一式の印（WHAT_ENV_HASH・確認のたびに 1 回・この 2 時間 平均 53 秒）と展開が fsPool の 1 本を使い、
                // 書く側の鍵を待つ間に他の写しのファイル操作が鍵の後ろに並んで 75 秒の「応答しません（mkdir verify/w…）」になっていた（今日 14 回）。
                // 印と展開はコマンドと同じ runPool で動かし、fsPool はファイル操作だけにする。
                val pool = if (what == WHAT_RUN || what == WHAT_INSTALL_ENV || what == WHAT_ENV_HASH) runPool else fsPool
                pool.execute { handle(what, data, replyTo, uid) }
            }
        })
    }

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        worker.quitSafely()
        super.onDestroy()
    }

    private fun handle(what: Int, data: Bundle, replyTo: Messenger?, uid: Int) {
        val reply = Bundle()
        if (!isJudge(uid)) {
            reply.putInt(KEY_EXIT, -1)
            reply.putString(KEY_STDERR, "rejected: caller is not the harness")
        } else runCatching {
            // 道具一式の展開と中身の印（tmp・home を消す）は、コマンドと同時に動かさない（書く側の鍵）。
            // 01/03 E-6a：ファイル操作は作業フォルダ（workspace）の中だけで（fs の require で外を断る）、道具一式（linux・env-state）に触れないので鍵を取らない。
            // 前は公平な鍵の読む側を取っていたため、印が書く側の鍵を待つ間、他の写しのファイル操作まで止まっていた。
            val l = when (what) {
                WHAT_INSTALL_ENV, WHAT_ENV_HASH -> envLock.writeLock()
                WHAT_FS -> null
                else -> envLock.readLock()
            }
            l?.lock()
            try { dispatch(what, data, reply) } finally { l?.unlock() }
        }.onFailure {
            reply.putInt(KEY_EXIT, -1)
            reply.putString(KEY_STDERR, "${it.javaClass.simpleName}: ${it.message}")
        }
        runCatching { replyTo?.send(Message.obtain(null, what).apply { this.data = reply }) }.onFailure { e ->
            // 01/02 E-7b：返事が受け渡しの上限（1MB を同時の受け渡しで分け合う）を超えると、前は黙って捨てられ、判定側が 60 秒待って
            // 「応答しません（manifest …）」になっていた（07:57 から 470 回）。小さな失敗の返事を送り直し、判定側がすぐ理由を知れるようにする。
            runCatching {
                replyTo?.send(Message.obtain(null, what).apply {
                    this.data = Bundle().apply { putInt(KEY_EXIT, -1); putString(KEY_STDERR, "reply failed: ${e.javaClass.simpleName}") }
                })
            }
        }
    }

    private fun dispatch(what: Int, data: Bundle, reply: Bundle) {
            when (what) {
                WHAT_RUN -> run(data, reply)
                WHAT_INFO -> {
                    reply.putInt(KEY_EXIT, 0)
                    reply.putString(KEY_STDOUT, "uid=${Process.myUid()} workspace=${workspace().absolutePath} version=$VERSION")
                    reply.putString(KEY_FILES_DIR, filesDir.absolutePath)
                    reply.putString(KEY_TAG, envTag())
                }
                WHAT_INSTALL_ENV -> installEnv(data, reply)
                WHAT_FS -> fs(data, reply)
                WHAT_ENV_HASH -> envHash(reply)
                else -> { reply.putInt(KEY_EXIT, -1); reply.putString(KEY_STDERR, "unknown request") }
            }
    }

    private fun isJudge(uid: Int): Boolean {
        if (uid < 0 || uid == Process.myUid()) return false
        val names = packageManager.getPackagesForUid(uid).orEmpty()
        if (names.none { it in JUDGE_PACKAGES }) return false
        return packageManager.checkSignatures(Process.myUid(), uid) == PackageManager.SIGNATURE_MATCH
    }

    private fun workspace(): File = File(filesDir, "workspace").apply { mkdirs() }
    private fun prefix(): File = File(filesDir, "linux")
    private fun stateDir(): File = File(filesDir, "env-state").apply { mkdirs() }
    private fun envTag(): String? = runCatching { File(stateDir(), "tag").readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
    private fun shimFile(): File = File(stateDir(), "shims.sh")
    private fun envFile(): File = File(stateDir(), "env")

    private fun linkerPath(): String? = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> null
        File("/system/bin/linker64").exists() -> "/system/bin/linker64"
        File("/apex/com.android.runtime/bin/linker64").exists() -> "/apex/com.android.runtime/bin/linker64"
        File("/system/bin/linker").exists() -> "/system/bin/linker"
        else -> null
    }

    private fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"

    /** 道具一式が使えるなら bash で、なければ端末の sh で実行する。 */
    private fun commandLine(command: String): Pair<List<String>, Map<String, String>> {
        val bash = File(prefix(), "bin/bash")
        if (envTag() != null && bash.isFile) {
            val prelude = if (shimFile().isFile) ". ${q(shimFile().absolutePath)} 2>/dev/null; " else ""
            val argv = listOfNotNull(linkerPath(), bash.absolutePath, "-c", prelude + command)
            // 「bash x.sh」で動かすスクリプトの中でも shim が効くよう、BASH_ENV で読ませる
            // （bash はスクリプトの実行時に BASH_ENV を読む）。無いと中の python3 などが
            // W^X で Permission denied（12/23 auto-0ddb279d・auto-6fbe93bf の確認が 126）。
            val env = readEnv().let { e -> if (shimFile().isFile) e + ("BASH_ENV" to shimFile().absolutePath) else e }
            return argv to env
        }
        return listOf("/system/bin/sh", "-c", command) to emptyMap()
    }

    private fun readEnv(): Map<String, String> = runCatching {
        envFile().readText().split('\u0000').filter { it.contains('=') }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
    }.getOrDefault(emptyMap())

    /** 作業フォルダの中の [rel] を返す。外へ出る指定（.. やリンク）は拒否する。 */
    private fun inside(rel: String?): File {
        val root = workspace().canonicalFile
        val clean = rel.orEmpty().trim().trimStart('/').ifEmpty { "." }
        val f = File(root, clean).canonicalFile
        require(f == root || f.path.startsWith(root.path + File.separator)) { "path is outside the workspace: $rel" }
        return f
    }

    /**
     * 判定側のファイル操作（A2）。AI の作業場所は実行用アプリの中にあり、判定側はこの窓口だけで読み書きする。
     * 大きなファイルは分けて送る（1 回の受け渡しの上限があるため）。
     */
    private fun fs(data: Bundle, reply: Bundle) {
        val f = inside(data.getString(KEY_PATH))
        reply.putInt(KEY_EXIT, 0)
        when (data.getString(KEY_OP)) {
            "stat" -> {
                reply.putBoolean(KEY_EXISTS, f.exists())
                reply.putBoolean(KEY_IS_DIR, f.isDirectory)
                reply.putBoolean(KEY_IS_FILE, f.isFile)
                reply.putLong(KEY_LENGTH, if (f.isFile) f.length() else 0L)
            }
            // 12/31：フォルダの下の全部の名前と中身の印（このアプリのコードが計算する）。確認の写しを変わった分だけにするために使う。
            // 印は通常のファイルは SHA-256、フォルダは "D"、作業場所の外を指すリンクなど読めないものは "X"。
            "manifest" -> {
                val root = workspace().canonicalFile
                val names = ArrayList<String>(); val hashes = ArrayList<String>(); val lengths = ArrayList<Long>()
                val buf = ByteArray(256 * 1024)
                val started = System.currentTimeMillis(); var misses = 0
                // 01/01 E-1e-5：判定側が写さないフォルダ（直下の一時置き場 .harness-scratch・どこでも __pycache__）は、中を読まない。
                // 前は全部を SHA-256 で読んでから判定側で捨てていたので、pip などの一時ファイルの多い作業場所で 75 秒を超え、
                // 版 8 でも写しの差分が毎回「応答しません（manifest）」になっていた（04:07〜04:27 の 7 回中 7 回）。古い判定側は何も渡さない（従来どおり）。
                val skipTop = data.getStringArray(KEY_SKIP_TOP)?.toSet().orEmpty()
                val skipAny = data.getStringArray(KEY_SKIP_ANY)?.toSet().orEmpty()
                // 01/02 E-7b：まとめて縮めた 1 つの値で返す（判定側が求めたときだけ・版 12 から）。前の名前と印の文字列の配列は
                // 2000 ファイルで約 500KB になり、受け渡しの上限で返事が捨てられていた。
                val packed = data.getBoolean(KEY_PACKED, false)
                fun walk(dir: File, rel: String) {
                    for (c in dir.listFiles().orEmpty().sortedBy { it.name }) {
                        val r = if (rel.isEmpty()) c.name else "$rel/${c.name}"
                        if (c.isDirectory && ((rel.isEmpty() && c.name in skipTop) || c.name in skipAny)) continue
                        // 判定側は 2000 ファイルまでしか差分で写さない（ExecutorVerifier.MAX_FILES）。それより多ければすぐ返す。
                        check(names.size < 6_000) { "too many files" }
                        // 01/02 E-7b：60 秒の待ちを超える前に切り上げる（スレッドを塞ぎ続けない。判定側は全部を写すやり方に戻る）。
                        check(System.currentTimeMillis() - started < 45_000L) { "manifest too slow (${names.size} entries)" }
                        val isLink = runCatching { Os.readlink(c.absolutePath) }.isSuccess
                        val inside = runCatching { c.canonicalFile.path.startsWith(root.path + File.separator) }.getOrDefault(false)
                        when {
                            c.isDirectory && !isLink -> { names += r; hashes += "D"; lengths += 0L; walk(c, r) }
                            c.isFile && inside -> {
                                // 12/31 20:45：作業場所の全部のファイルを毎回 SHA-256 で読むと 60〜75 秒を超え、判定側で「応答しません」になっていた
                                // （verifyCopyDiffError 12 回）。大きさと更新時刻が前に読んだときと同じなら、そのときの印を使う（このアプリの中だけで持つ）。
                                val len = c.length(); val mt = c.lastModified(); val key = c.absolutePath
                                // 01/02 E-7b：判定側が写さない 32MiB 超のファイル（ExecutorFs.MAX_TRANSFER）は読まずに "B" とする。
                                val hit = if (len > 32L * 1024 * 1024) "B" else synchronized(manifestCache) { manifestCache[key] }?.takeIf { it.first == len && it.second == mt }?.third
                                if (hit == null) misses++
                                val h = hit ?: run {
                                    val md = MessageDigest.getInstance("SHA-256")
                                    c.inputStream().use { ins -> while (true) { val n = ins.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
                                    md.digest().joinToString("") { "%02x".format(it) }.also { synchronized(manifestCache) { manifestCache[key] = Triple(len, mt, it) } }
                                }
                                names += r; hashes += h; lengths += len
                            }
                            else -> { names += r; hashes += "X"; lengths += 0L }
                        }
                    }
                }
                if (f.isDirectory) walk(f, "")
                // 01/02 E-7：印を読み直した数・かかった時間・使い回しの数を返す（判定側が verifyManifestMiss に記録する）。
                reply.putInt(KEY_MANIFEST_MISSES, misses)
                reply.putLong(KEY_MANIFEST_MS, System.currentTimeMillis() - started)
                reply.putInt(KEY_MANIFEST_CACHE, synchronized(manifestCache) { manifestCache.size })
                if (packed && names.none { '\n' in it || '\t' in it }) {
                    val text = StringBuilder()
                    for (i in names.indices) text.append(hashes[i]).append('\t').append(lengths[i]).append('\t').append(names[i]).append('\n')
                    val out = java.io.ByteArrayOutputStream()
                    java.util.zip.DeflaterOutputStream(out).use { it.write(text.toString().toByteArray(Charsets.UTF_8)) }
                    check(out.size() < 400_000) { "manifest too large (${names.size} entries)" }
                    reply.putByteArray(KEY_PACKED, out.toByteArray())
                } else {
                    reply.putStringArray(KEY_NAMES, names.toTypedArray())
                    reply.putStringArray(KEY_HASHES, hashes.toTypedArray())
                    reply.putLongArray(KEY_LENGTHS, lengths.toLongArray())
                }
            }
            "list" -> {
                val children = f.listFiles().orEmpty().sortedBy { it.name }
                reply.putStringArray(KEY_NAMES, children.map { it.name }.toTypedArray())
                reply.putBooleanArray(KEY_DIRS, children.map { it.isDirectory }.toBooleanArray())
                // 壊れたシンボリックリンクなど、フォルダでも通常のファイルでもないものを区別する（12/22 python3_symlink で写しが失敗）。
                // 作業場所の外を指すリンク（12/23 .harness-scratch/python3）は読めないので、通常のファイルとして示さない。
                val root = workspace().canonicalFile
                fun insideFile(c: File) = c.isFile && runCatching { c.canonicalFile.path.startsWith(root.path + File.separator) }.getOrDefault(false)
                reply.putBooleanArray(KEY_FILES, children.map { insideFile(it) }.toBooleanArray())
                reply.putLongArray(KEY_LENGTHS, children.map { if (insideFile(it)) it.length() else 0L }.toLongArray())
            }
            "read" -> {
                require(f.isFile) { "not a file: ${data.getString(KEY_PATH)}" }
                val offset = data.getLong(KEY_OFFSET, 0L)
                val want = data.getInt(KEY_SIZE, CHUNK).coerceIn(0, CHUNK)
                val bytes = java.io.RandomAccessFile(f, "r").use { raf ->
                    raf.seek(offset)
                    val buf = ByteArray(minOf(want.toLong(), (raf.length() - offset).coerceAtLeast(0L)).toInt())
                    raf.readFully(buf); buf
                }
                reply.putByteArray(KEY_BYTES, bytes)
                reply.putLong(KEY_LENGTH, f.length())
            }
            "write" -> {
                // begin で一時ファイルを作り、append で足し、commit で置き換える（途中で切れても元のファイルは壊れない）。
                val token = data.getString(KEY_TOKEN).orEmpty()
                require(token.matches(Regex("[A-Za-z0-9-]{8,64}"))) { "bad token" }
                val temp = File(f.parentFile, ".harness-upload-$token")
                when (data.getString(KEY_MODE)) {
                    "begin" -> { f.parentFile?.mkdirs(); temp.writeBytes(data.getByteArray(KEY_BYTES) ?: ByteArray(0)) }
                    "append" -> temp.appendBytes(data.getByteArray(KEY_BYTES) ?: ByteArray(0))
                    "commit" -> {
                        require(!f.isDirectory) { "cannot overwrite a directory" }
                        check(temp.renameTo(f)) { "could not replace ${data.getString(KEY_PATH)}" }
                    }
                    "abort" -> temp.delete()
                    else -> error("bad mode")
                }
            }
            "mkdir" -> { f.mkdirs(); require(f.isDirectory) { "could not create directory" } }
            "delete" -> {
                require(f != workspace().canonicalFile) { "cannot delete the workspace root" }
                reply.putBoolean(KEY_OK, f.deleteRecursively())
            }
            "rename" -> {
                val name = data.getString(KEY_NEW_NAME).orEmpty()
                require(name.isNotBlank() && '/' !in name && name != "." && name != "..") { "bad name" }
                val target = File(f.parentFile, name)
                require(!target.exists()) { "destination already exists" }
                reply.putBoolean(KEY_OK, f.renameTo(target))
            }
            else -> error("unknown fs op")
        }
    }

    private fun run(data: Bundle, reply: Bundle) {
        val command = data.getString(KEY_COMMAND).orEmpty()
        val timeoutSec = data.getInt(KEY_TIMEOUT, 60).coerceIn(1, 600)
        val (argv, env) = commandLine(command)
        val cwd = inside(data.getString(KEY_CWD)).also { it.mkdirs() }
        val pb = ProcessBuilder(argv).directory(cwd)
        if (env.isNotEmpty()) pb.environment().putAll(env)
        val proc = pb.start()
        proc.outputStream.close()
        val out = StringBuilder()
        val err = StringBuilder()
        val tOut = Thread { out.append(proc.inputStream.bufferedReader().readText()) }.apply { start() }
        val tErr = Thread { err.append(proc.errorStream.bufferedReader().readText()) }.apply { start() }
        val finished = proc.waitFor(timeoutSec.toLong(), TimeUnit.SECONDS)
        if (!finished) proc.destroyForcibly()
        tOut.join(2_000); tErr.join(2_000)
        reply.putInt(KEY_EXIT, if (finished) proc.exitValue() else 124)
        reply.putBoolean(KEY_TIMED_OUT, !finished)
        reply.putString(KEY_STDOUT, out.toString().takeLast(MAX_OUTPUT))
        reply.putString(KEY_STDERR, err.toString().takeLast(MAX_OUTPUT))
    }

    /**
     * 判定側が渡した道具一式（tar.gz）を展開する。中身の SHA-256 が判定側の示した値と違えば捨てる。
     * 展開は別の場所に行い、揃ってから入れ替える（途中で止まっても前の道具一式は壊れない）。
     */
    /** 書き込みの権限を外したフォルダも消せるよう、権限を戻しながら消す（消し切れなくても例外にしない）。 */
    private fun forceDelete(f: File) {
        fun open(d: File) {
            if (java.nio.file.Files.isSymbolicLink(d.toPath()) || !d.isDirectory) return
            d.setWritable(true, true); d.setExecutable(true, true); d.setReadable(true, true)
            d.listFiles()?.forEach { open(it) }
        }
        runCatching { open(f) }
        runCatching { f.deleteRecursively() }
    }

    private fun installEnv(data: Bundle, reply: Bundle) {
        val tag = data.getString(KEY_TAG).orEmpty()
        val sha = data.getString(KEY_SHA256).orEmpty().lowercase()
        require(tag.isNotEmpty() && sha.length == 64) { "tag and sha256 are required" }
        // force：確認用アプリでは、前の確認で動いたコードが道具一式を書き換えた恐れがあるので、毎回展開し直す。
        if (!data.getBoolean(KEY_FORCE) && envTag() == tag && File(prefix(), "bin/bash").isFile) {
            reply.putInt(KEY_EXIT, 0); reply.putString(KEY_STDOUT, "already installed"); return
        }
        val tarUri = Uri.parse(data.getString(KEY_TAR_URI).orEmpty())
        val shims = readUri(data.getString(KEY_SHIMS_URI))
        val env = readUri(data.getString(KEY_ENV_URI))
        val from = data.getStringArray(KEY_RELOCATE_FROM)?.toList().orEmpty()
        val target = prefix().absolutePath

        val staging = File(filesDir, "linux.new")
        forceDelete(staging)
        staging.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
        var files = 0
        contentResolver.openInputStream(tarUri)!!.use { raw ->
            val dis = DigestInputStream(raw.buffered(256 * 1024), digest)
            TarArchiveInputStream(GZIPInputStream(dis, 64 * 1024)).use { tar ->
                while (true) {
                    val e = tar.nextEntry ?: break
                    val rel = e.name.removePrefix("linux/").removePrefix("linux").trimStart('/')
                    if (rel.isEmpty()) continue
                    val out = File(staging, rel)
                    // 展開先の外へ出る名前は受け付けない。
                    require(out.canonicalPath.startsWith(staging.canonicalPath + File.separator)) { "bad entry: ${e.name}" }
                    when {
                        e.isSymbolicLink -> {
                            out.parentFile?.mkdirs()
                            runCatching { Os.symlink(e.linkName, out.absolutePath) }
                        }
                        e.isDirectory -> out.mkdirs()
                        else -> {
                            out.parentFile?.mkdirs()
                            out.outputStream().use { tar.copyTo(it) }
                            runCatching { Os.chmod(out.absolutePath, if (e.mode and 0x49 != 0) 0x1ED else 0x1A4) }
                            files++
                        }
                    }
                }
                // 残り（tar の終わりと gzip の終わり）も、閉じる前に読み切ってからハッシュを取る。
                // （閉じた後に読むと Stream closed になる。12/14 実機）
                val buf = ByteArray(64 * 1024)
                while (dis.read(buf) >= 0) Unit
            }
        }
        val got = digest.digest().joinToString("") { "%02x".format(it) }
        if (got != sha) {
            staging.deleteRecursively()
            reply.putInt(KEY_EXIT, -1)
            reply.putString(KEY_STDERR, "sha256 mismatch: expected $sha got $got")
            return
        }
        relocateScripts(File(staging, "bin"), from, target)
        // 01/01 16:40 [急ぎ]：前は古い道具一式を消してから入れ替えていたが、時間切れで残った子のプロセスが tmp に書き続けたり、作業のコードが
        // 書き込みの権限を外したフォルダを作ったりすると消し切れず、入れ替えに失敗して道具一式が半分消えたまま（python3 が無い）になった。
        // しかも印が変わらないので、シェルのたびに数分の展開を書き込みの鍵で繰り返し、ファイル操作が全部時間切れになった（14:40〜）。
        // 古い方は名前を変えて脇へよけ（フォルダ 1 つの名前の変更なので中身が使用中でもできる）、新しい方を入れてから古い方を消す。
        val cur = prefix()
        val aside = File(filesDir, "linux.old-${System.currentTimeMillis()}")
        if (cur.exists() && !cur.renameTo(aside)) forceDelete(cur)
        if (!staging.renameTo(cur)) { forceDelete(cur); check(staging.renameTo(cur)) { "could not move the new environment into place" } }
        filesDir.listFiles { f -> f.name.startsWith("linux.old-") }?.forEach { forceDelete(it) }
        File(prefix(), "tmp").mkdirs(); File(prefix(), "home").mkdirs()
        shimFile().writeText(shims)
        envFile().writeText(env)
        File(stateDir(), "tag").writeText(tag)
        reply.putInt(KEY_EXIT, 0)
        reply.putString(KEY_STDOUT, "installed files=$files")
    }

    /**
     * 12/31 利用者「定期点検をさせているのに…作業してるフリしてあまり問題解決してない」：確認用アプリは前の確認のコードが道具一式を
     * 書き換えた恐れがあるので毎回展開し直していた（1 回 数分・確認の列 16.7 件待ち）。展開し直す代わりに、道具一式の全ファイルの
     * 中身（シンボリックリンクは指し先）とシムと環境の印を、このアプリのコードで計算して返す。判定側は展開した直後（確認のコマンドが
     * まだ動いていない時）の印を覚え、同じなら展開を省く。違えば展開し直す。一時置き場（tmp・home）は確認のたびに空にして印に入れない。
     */
    private fun envHash(reply: Bundle) {
        val root = prefix()
        if (!File(root, "bin/bash").isFile) { reply.putInt(KEY_EXIT, -1); reply.putString(KEY_STDERR, "no environment"); return }
        listOf("tmp", "home").forEach { d -> File(root, d).let { it.deleteRecursively(); it.mkdirs() } }
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(256 * 1024)
        var files = 0
        fun walk(dir: File, rel: String) {
            val kids = dir.listFiles()?.sortedBy { it.name } ?: return
            for (f in kids) {
                val r = if (rel.isEmpty()) f.name else "$rel/${f.name}"
                if (rel.isEmpty() && (f.name == "tmp" || f.name == "home")) continue
                val link = runCatching { Os.readlink(f.absolutePath) }.getOrNull()
                md.update(r.toByteArray()); md.update(0)
                when {
                    link != null -> { md.update("L".toByteArray()); md.update(link.toByteArray()) }
                    f.isDirectory -> { md.update("D".toByteArray()); walk(f, r) }
                    else -> {
                        md.update("F".toByteArray())
                        runCatching { md.update(Integer.toOctalString(Os.stat(f.absolutePath).st_mode and 0x1FF).toByteArray()) }
                        f.inputStream().use { ins -> while (true) { val n = ins.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
                        files++
                    }
                }
                md.update(0)
            }
        }
        walk(root, "")
        listOf(shimFile(), envFile(), File(stateDir(), "tag")).forEach { f -> md.update(f.name.toByteArray()); if (f.isFile) md.update(f.readBytes()) }
        reply.putInt(KEY_EXIT, 0)
        reply.putString(KEY_STDOUT, md.digest().joinToString("") { "%02x".format(it) })
        reply.putString(KEY_STDERR, "files=$files")
    }

    private fun readUri(uri: String?): String =
        if (uri.isNullOrEmpty()) "" else contentResolver.openInputStream(Uri.parse(uri))!!.use { it.readBytes().toString(Charsets.UTF_8) }

    /** bin/ のスクリプトの 1 行目（#!）にある判定側の場所を、自分の場所に書き換える。 */
    private fun relocateScripts(bin: File, from: List<String>, target: String) {
        if (from.isEmpty()) return
        bin.listFiles()?.forEach { f ->
            if (!f.isFile || runCatching { Os.readlink(f.absolutePath) }.isSuccess) return@forEach
            val head = runCatching { f.inputStream().use { val b = ByteArray(2); if (it.read(b) == 2) b else null } }.getOrNull() ?: return@forEach
            if (head[0] != '#'.code.toByte() || head[1] != '!'.code.toByte()) return@forEach
            val text = runCatching { f.readText() }.getOrNull() ?: return@forEach
            val nl = text.indexOf('\n').let { if (it < 0) text.length else it }
            val first = text.substring(0, nl)
            val fixed = from.fold(first) { acc, p -> acc.replace(p, target) }
            if (fixed != first) runCatching { f.writeText(fixed + text.substring(nl)) }
        }
    }

    companion object {
        /** 12/31：manifest の中身の印の使い回し（絶対パス→大きさ・更新時刻・印）。01/01：判定側は依頼のたびに接続を切るのでサービスが作り直されて
         *  使い回せていなかった。プロセスが生きているあいだ持つ（このアプリの中だけ）。 */
        /** 01/02 E-7：前は 6 万件で足すのを止めていた（消さない）ため、作業場所を使い切ったあと（01/02 04:00 から）新しいファイルの印が
         *  一切使い回されず、毎回全部を読み直して 60 秒を超え、確認の写しの差分が 100% 失敗していた。古く使っていないものから捨てる。 */
        private val manifestCache = object : java.util.LinkedHashMap<String, Triple<Long, Long, String>>(1024, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Triple<Long, Long, String>>?): Boolean = size > 60_000
        }
        const val KEY_MANIFEST_MISSES = "manifestMisses"
        const val KEY_MANIFEST_MS = "manifestMs"
        const val KEY_MANIFEST_CACHE = "manifestCache"
        const val KEY_PACKED = "manifestPacked"
        /** 01/01 E-1e-4：同時に動かすコマンドの数と、ファイル操作の数（コマンドが長くてもファイル操作を待たせない）。 */
        private val runPool = java.util.concurrent.Executors.newFixedThreadPool(4)
        private val fsPool = java.util.concurrent.Executors.newFixedThreadPool(3)
        private val envLock = java.util.concurrent.locks.ReentrantReadWriteLock(true)
        const val VERSION = 5
        const val WHAT_RUN = 1
        const val WHAT_INFO = 2
        const val WHAT_INSTALL_ENV = 3
        const val WHAT_FS = 4
        /** 12/31：道具一式の中身の印（このアプリのコードが読んで計算する。シェルは使わない）。 */
        const val WHAT_ENV_HASH = 5
        const val KEY_CWD = "cwd"
        const val KEY_OP = "op"
        const val KEY_PATH = "path"
        const val KEY_EXISTS = "exists"
        const val KEY_IS_DIR = "isDir"
        const val KEY_IS_FILE = "isFile"
        const val KEY_LENGTH = "length"
        const val KEY_NAMES = "names"
        const val KEY_HASHES = "hashes"
        const val KEY_SKIP_TOP = "skipTop"
        const val KEY_SKIP_ANY = "skipAny"
        const val KEY_DIRS = "dirs"
        const val KEY_FILES = "files"
        const val KEY_LENGTHS = "lengths"
        const val KEY_OFFSET = "offset"
        const val KEY_SIZE = "size"
        const val KEY_BYTES = "bytes"
        const val KEY_TOKEN = "token"
        const val KEY_MODE = "mode"
        const val KEY_OK = "ok"
        const val KEY_NEW_NAME = "newName"
        const val CHUNK = 256 * 1024
        const val KEY_COMMAND = "command"
        const val KEY_TIMEOUT = "timeout"
        const val KEY_EXIT = "exit"
        const val KEY_STDOUT = "stdout"
        const val KEY_STDERR = "stderr"
        const val KEY_TIMED_OUT = "timedOut"
        const val KEY_FILES_DIR = "filesDir"
        const val KEY_TAG = "tag"
        const val KEY_SHA256 = "sha256"
        const val KEY_TAR_URI = "tarUri"
        const val KEY_SHIMS_URI = "shimsUri"
        const val KEY_ENV_URI = "envUri"
        const val KEY_RELOCATE_FROM = "relocateFrom"
        const val KEY_FORCE = "force"
        const val MAX_OUTPUT = 64 * 1024
        val JUDGE_PACKAGES = setOf("com.androidharness.app.debug", "com.androidharness.app")
    }
}
