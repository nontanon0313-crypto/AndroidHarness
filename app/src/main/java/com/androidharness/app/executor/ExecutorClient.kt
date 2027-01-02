package com.androidharness.app.executor

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 実行用アプリ（別の利用者 ID・通信権限なし）への呼び出し口（案A）。
 * 判定側から一方向に依頼し、結果だけを受け取る。実行用アプリから判定側へは呼べない。
 */
class ExecutorClient(private val context: Context, val pkg: String = PACKAGE) {

    data class Result(
        val exit: Int, val stdout: String, val stderr: String, val timedOut: Boolean,
        /** WHAT_INFO のときだけ：実行用アプリの filesDir と、展開済みの道具一式の印。 */
        val filesDir: String? = null, val tag: String? = null,
        /** 応答そのもの（ファイル操作の結果を読むため）。 */
        val raw: Bundle = Bundle(),
    )

    fun isInstalled(): Boolean = runCatching { context.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)

    suspend fun info(): Result? = call(WHAT_INFO, Bundle(), 15_000L)

    suspend fun run(command: String, timeoutSec: Int = 60, cwd: String? = null): Result? =
        call(WHAT_RUN, Bundle().apply {
            putString(KEY_COMMAND, command); putInt(KEY_TIMEOUT, timeoutSec)
            if (cwd != null) putString(KEY_CWD, cwd)
        }, timeoutSec * 1000L + 15_000L)

    /** 判定側が確かめた道具一式を渡して展開させる。展開には数分かかることがある。 */
    /** 道具一式の中身の印（実行用・確認用アプリのコードが計算する）。古い版のアプリは exit -1（unknown request）。 */
    suspend fun envHash(): Result? = call(WHAT_ENV_HASH, Bundle(), 180_000L)

    suspend fun installEnv(tag: String, sha256: String, tarUri: String, shimsUri: String, envUri: String, relocateFrom: List<String>, force: Boolean = false): Result? =
        call(WHAT_INSTALL_ENV, Bundle().apply {
            putBoolean(KEY_FORCE, force)
            putString(KEY_TAG, tag); putString(KEY_SHA256, sha256)
            putString(KEY_TAR_URI, tarUri); putString(KEY_SHIMS_URI, shimsUri); putString(KEY_ENV_URI, envUri)
            putStringArray(KEY_RELOCATE_FROM, relocateFrom.toTypedArray())
        }, 15 * 60_000L)

    /**
     * 作業フォルダのファイル操作（A2）。[path] は実行用アプリの作業フォルダからの相対パス。
     * ファイル操作の道具は同期で呼ばれるので、待つ版を用意する（メインスレッドからは呼ばないこと）。
     */
    fun fsBlocking(op: String, path: String, extra: Bundle.() -> Unit = {}): Bundle {
        // 接続の知らせは専用のスレッドで受けるので（Android 10 以上）、画面のスレッドで待っても詰まらない。
        // ただし画面のスレッドでは長く待たない（1.5 秒で失敗として返す。5 秒で「応答していません」になるため）。
        // 12/14 実機：指示文を組み立てる処理が画面のスレッドで隔離作業場所の AGENTS.md を確かめて固まった。
        val onMain = android.os.Looper.myLooper() == android.os.Looper.getMainLooper()
        if (onMain && android.os.Build.VERSION.SDK_INT < 29) {
            throw java.io.IOException("隔離作業場所のファイルは画面の処理中には読めません（$op $path）")
        }
        val r = runBlocking {
            withTimeoutOrNull(if (onMain) 1_500L else 75_000L) {
                call(WHAT_FS, Bundle().apply { putString(KEY_OP, op); putString(KEY_PATH, path); extra() }, 60_000L)
            }
        } ?: throw java.io.IOException("実行用アプリが応答しません（$op $path）")
        if (r.exit != 0) throw java.io.IOException(r.stderr.ifBlank { "実行用アプリのファイル操作に失敗しました（$op $path）" })
        return r.raw
    }

    private suspend fun call(what: Int, data: Bundle, waitMs: Long): Result? {
        val bound = CompletableDeferred<Messenger>()
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service != null) bound.complete(Messenger(service))
            }
            override fun onServiceDisconnected(name: ComponentName?) {}
        }
        val intent = Intent().setComponent(ComponentName(pkg, SERVICE))
        // 接続の知らせは画面のスレッドではなく専用のスレッドで受ける（画面のスレッドが待っていても固まらない）。
        val ok = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 29)
                context.bindService(intent, Context.BIND_AUTO_CREATE, java.util.concurrent.Executor { replyHandler.post(it) }, conn)
            else context.bindService(intent, conn, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
        if (!ok) { runCatching { context.unbindService(conn) }; return null }
        try {
            val messenger = withTimeoutOrNull(10_000L) { bound.await() } ?: return null
            val answer = CompletableDeferred<Bundle>()
            // 応答はメインスレッドではなく専用のスレッドで受ける（ファイル操作を待つ側がどのスレッドでも詰まらない）。
            val replyTo = Messenger(object : Handler(replyHandler.looper) {
                override fun handleMessage(msg: Message) { answer.complete(msg.data ?: Bundle()) }
            })
            val request = Message.obtain(null, what)
            request.data = data
            request.replyTo = replyTo
            messenger.send(request)
            val r = withTimeoutOrNull(waitMs) { answer.await() } ?: return null
            return Result(r.getInt(KEY_EXIT, -1), r.getString(KEY_STDOUT).orEmpty(), r.getString(KEY_STDERR).orEmpty(),
                r.getBoolean(KEY_TIMED_OUT), r.getString(KEY_FILES_DIR), r.getString(KEY_TAG), r)
        } finally {
            runCatching { context.unbindService(conn) }
        }
    }

    companion object {
        private val replyThread: HandlerThread by lazy { HandlerThread("executor-replies").apply { start() } }
        private val replyHandler: Handler by lazy { Handler(replyThread.looper) }

        const val PACKAGE = "com.androidharness.executor"
        /** 確認用アプリ（同じ作りの別アプリ。AI からは届かない）。 */
        const val VERIFIER_PACKAGE = "com.androidharness.verifier"
        const val KEY_FORCE = "force"
        const val SERVICE = "com.androidharness.executor.ExecutorService"
        // 実行用アプリ（executor/ExecutorService.kt）と同じ値にする。
        const val WHAT_RUN = 1
        const val WHAT_INFO = 2
        const val WHAT_INSTALL_ENV = 3
        const val WHAT_FS = 4
        const val WHAT_ENV_HASH = 5
        const val KEY_COMMAND = "command"
        const val KEY_TIMEOUT = "timeout"
        const val KEY_CWD = "cwd"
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
        const val KEY_PACKED = "manifestPacked"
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
        // 01/02 E-7c：256KB の読み書きの返事が、並べた確かめの他の返事と受け渡しの上限（1MB を分け合う）を超え、
        // 「reply failed: TransactionTooLargeException」で差分の写しが失敗していた（7 回・最後 09:18）。128KB にする（実行用アプリ側は求めた大きさまでを返す）。
        const val CHUNK = 128 * 1024
    }
}
