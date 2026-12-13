package com.androidharness.executor

import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.Process
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 判定側（ハーネス）からの依頼だけを実行するサービス（案A / A0）。
 *
 * - 依頼ごとに、送り主が判定側のアプリ（同じ署名・決まったアプリ名）かを確かめ、違えば何もしない。
 * - コマンドは自分の作業フォルダ（filesDir/workspace）で /system/bin/sh により実行する。
 *   このアプリは判定側と別の利用者 ID なので、判定側の DB や設定には OS の仕組みで触れられない。
 * - インターネットの権限を持たないので、コマンドから外部へは接続できない。
 */
class ExecutorService : Service() {

    private lateinit var worker: HandlerThread
    private lateinit var messenger: Messenger

    override fun onCreate() {
        super.onCreate()
        worker = HandlerThread("executor").apply { start() }
        messenger = Messenger(object : Handler(worker.looper) {
            override fun handleMessage(msg: Message) = handle(msg)
        })
    }

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        worker.quitSafely()
        super.onDestroy()
    }

    private fun handle(msg: Message) {
        val reply = Bundle()
        if (!isJudge(msg.sendingUid)) {
            reply.putInt(KEY_EXIT, -1)
            reply.putString(KEY_STDERR, "rejected: caller signature does not match")
        } else when (msg.what) {
            WHAT_RUN -> run(msg.data, reply)
            WHAT_INFO -> {
                reply.putInt(KEY_EXIT, 0)
                reply.putString(KEY_STDOUT, "uid=${Process.myUid()} workspace=${workspace().absolutePath} version=$VERSION")
            }
            else -> { reply.putInt(KEY_EXIT, -1); reply.putString(KEY_STDERR, "unknown request") }
        }
        runCatching { msg.replyTo?.send(Message.obtain(null, msg.what).apply { data = reply }) }
    }

    private fun isJudge(uid: Int): Boolean {
        if (uid < 0 || uid == Process.myUid()) return false
        val names = packageManager.getPackagesForUid(uid).orEmpty()
        if (names.none { it in JUDGE_PACKAGES }) return false
        return packageManager.checkSignatures(Process.myUid(), uid) == PackageManager.SIGNATURE_MATCH
    }

    private fun workspace(): File = File(filesDir, "workspace").apply { mkdirs() }

    private fun run(data: Bundle, reply: Bundle) {
        val command = data.getString(KEY_COMMAND).orEmpty()
        val timeoutSec = data.getInt(KEY_TIMEOUT, 60).coerceIn(1, 600)
        val proc = ProcessBuilder("/system/bin/sh", "-c", command).directory(workspace()).start()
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

    companion object {
        const val VERSION = 1
        const val WHAT_RUN = 1
        const val WHAT_INFO = 2
        const val KEY_COMMAND = "command"
        const val KEY_TIMEOUT = "timeout"
        const val KEY_EXIT = "exit"
        const val KEY_STDOUT = "stdout"
        const val KEY_STDERR = "stderr"
        const val KEY_TIMED_OUT = "timedOut"
        const val MAX_OUTPUT = 64 * 1024
        val JUDGE_PACKAGES = setOf("com.androidharness.app.debug", "com.androidharness.app")
    }
}
