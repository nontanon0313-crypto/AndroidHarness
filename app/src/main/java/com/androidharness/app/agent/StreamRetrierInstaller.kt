package com.androidharness.app.agent

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.androidharness.app.BuildConfig
import com.androidharness.app.MainActivity
import java.io.File

/**
 * 自分自身の APK を [PackageInstaller] Session でインストールし、
 * 完了後に [Context] から Launch Intent でアプリを再起動する。
 *
 * インストール手段の優先順位:
 * a) PackageInstaller API (Session) — REQUEST_INSTALL_PACKAGES 権限があれば利用可能
 * b) ACTION_VIEW + application/vnd.android.package-archive — ユーザー確認が必要
 */
object StreamRetrierInstaller {

    private const val APK_PATH =
        "/storage/emulated/0/Android/data/com.androidharness.app/files/workspace/app/build/outputs/apk/debug/app-debug.apk"

    /**
     * [context] から自分自身の APK をインストールし、新プロセスでアプリを起動する。
     * インストール完了後、現在のプロセスを終了する。
     */
    fun installAndRestart(context: Context) {
        val apkFile = File(APK_PATH)
        if (!apkFile.exists()) {
            throw IllegalStateException("APK not found at $APK_PATH")
        }

        // インストール済みフラグを設定（次回起動時に再インストールを防ぐ）
        context.getSharedPreferences("stream_retrier_install", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("installed_new_apk", true)
            .apply()

        // a) PackageInstaller Session を優先
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try {
                installViaPackageInstaller(context, apkFile)
                return
            } catch (e: Exception) {
                // フォールバックへ
            }
        }

        // b) ACTION_VIEW でパッケージインストーラを開く（ユーザー確認が必要）
        installViaActionView(context, apkFile)
    }

    @Suppress("DEPRECATION")
    private fun installViaPackageInstaller(context: Context, apkFile: File) {
        val installer = context.packageManager.packageInstaller
        val sessionId = installer.createSession(
            android.content.pm.PackageInstaller.SessionParams(
                android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL
            ).apply {
                setAppPackageName(context.packageName)
            }
        )

        val session = installer.openSession(sessionId)
        session.openWrite("base", 0, -1).use { out ->
            apkFile.inputStream().use { input -> input.copyTo(out) }
        }

        val intent = Intent(context, MainActivity::class.java)
        val pendingIntent =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.getActivity(
                    context, sessionId, intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_CANCEL_CURRENT
                )
            } else {
                PendingIntent.getActivity(
                    context, sessionId, intent,
                    PendingIntent.FLAG_CANCEL_CURRENT
                )
            }
        session.commit(pendingIntent.intentSender)

        // コミット後はシステムがインストールを処理し、PendingIntent で MainActivity を開く
        // 現在のプロセスは終了させる
        android.os.Process.killProcess(android.os.Process.myPid())
    }

    private fun installViaActionView(context: Context, apkFile: File) {
        val uri: Uri
        val authority = "${context.packageName}.fileprovider"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            uri = FileProvider.getUriForFile(context, authority, apkFile)
        } else {
            uri = Uri.fromFile(apkFile)
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        if (context is Activity) {
            context.startActivity(intent)
        } else {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        // ユーザー確認が必要なため、ここでプロセスを終了せず待機
    }
}
