package com.androidharness.app.executor

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 実行用アプリ（別の利用者 ID・通信権限なし）への呼び出し口（案A / A0）。
 * 判定側から一方向に依頼し、結果だけを受け取る。実行用アプリから判定側へは呼べない。
 */
class ExecutorClient(private val context: Context) {

    data class Result(
        val exit: Int, val stdout: String, val stderr: String, val timedOut: Boolean,
        /** WHAT_INFO のときだけ：実行用アプリの filesDir と、展開済みの道具一式の印。 */
        val filesDir: String? = null, val tag: String? = null,
    )

    fun isInstalled(): Boolean = runCatching { context.packageManager.getPackageInfo(PACKAGE, 0); true }.getOrDefault(false)

    suspend fun info(): Result? = call(WHAT_INFO, Bundle(), 15_000L)

    suspend fun run(command: String, timeoutSec: Int = 60): Result? =
        call(WHAT_RUN, Bundle().apply { putString(KEY_COMMAND, command); putInt(KEY_TIMEOUT, timeoutSec) }, timeoutSec * 1000L + 15_000L)

    /** 判定側が確かめた道具一式を渡して展開させる。展開には数分かかることがある。 */
    suspend fun installEnv(tag: String, sha256: String, tarUri: String, shimsUri: String, envUri: String, relocateFrom: List<String>): Result? =
        call(WHAT_INSTALL_ENV, Bundle().apply {
            putString(KEY_TAG, tag); putString(KEY_SHA256, sha256)
            putString(KEY_TAR_URI, tarUri); putString(KEY_SHIMS_URI, shimsUri); putString(KEY_ENV_URI, envUri)
            putStringArray(KEY_RELOCATE_FROM, relocateFrom.toTypedArray())
        }, 15 * 60_000L)

    private suspend fun call(what: Int, data: Bundle, waitMs: Long): Result? {
        val bound = CompletableDeferred<Messenger>()
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service != null) bound.complete(Messenger(service))
            }
            override fun onServiceDisconnected(name: ComponentName?) {}
        }
        val intent = Intent().setComponent(ComponentName(PACKAGE, SERVICE))
        val ok = runCatching { context.bindService(intent, conn, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
        if (!ok) { runCatching { context.unbindService(conn) }; return null }
        try {
            val messenger = withTimeoutOrNull(10_000L) { bound.await() } ?: return null
            val answer = CompletableDeferred<Bundle>()
            val replyTo = Messenger(object : Handler(Looper.getMainLooper()) {
                override fun handleMessage(msg: Message) { answer.complete(msg.data ?: Bundle()) }
            })
            val request = Message.obtain(null, what)
            request.data = data
            request.replyTo = replyTo
            messenger.send(request)
            val r = withTimeoutOrNull(waitMs) { answer.await() } ?: return null
            return Result(r.getInt(KEY_EXIT, -1), r.getString(KEY_STDOUT).orEmpty(), r.getString(KEY_STDERR).orEmpty(),
                r.getBoolean(KEY_TIMED_OUT), r.getString(KEY_FILES_DIR), r.getString(KEY_TAG))
        } finally {
            runCatching { context.unbindService(conn) }
        }
    }

    companion object {
        const val PACKAGE = "com.androidharness.executor"
        const val SERVICE = "com.androidharness.executor.ExecutorService"
        // 実行用アプリ（executor/ExecutorService.kt）と同じ値にする。
        const val WHAT_RUN = 1
        const val WHAT_INFO = 2
        const val WHAT_INSTALL_ENV = 3
        const val KEY_FILES_DIR = "filesDir"
        const val KEY_TAG = "tag"
        const val KEY_SHA256 = "sha256"
        const val KEY_TAR_URI = "tarUri"
        const val KEY_SHIMS_URI = "shimsUri"
        const val KEY_ENV_URI = "envUri"
        const val KEY_RELOCATE_FROM = "relocateFrom"
        const val KEY_COMMAND = "command"
        const val KEY_TIMEOUT = "timeout"
        const val KEY_EXIT = "exit"
        const val KEY_STDOUT = "stdout"
        const val KEY_STDERR = "stderr"
        const val KEY_TIMED_OUT = "timedOut"
    }
}
