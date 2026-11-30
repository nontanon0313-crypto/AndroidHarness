package com.androidharness.signatureprobe

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import java.io.File
import java.lang.reflect.Method
import java.security.MessageDigest

private const val TARGET_PACKAGE = "com.androidharness.app"
private const val ACTION_GET_SIGNATURE = "com.androidharness.signatureprobe.action.GET_SIGNATURE"
private const val ACTION_RESULT = "com.androidharness.signatureprobe.action.RESULT"
private const val EXTRA_PACKAGE = "pkg"
private const val EXTRA_INSTALLED = "installed"
private const val EXTRA_VERSION_CODE = "verCode"
private const val EXTRA_CURRENT_SHA256 = "curSha256"
private const val EXTRA_HISTORY_SHA256 = "histSha256"
private const val EXTRA_SUCCESS = "success"
private const val EXTRA_ERROR_CLASS = "errClass"
private const val EXTRA_ERROR_MESSAGE = "errMsg"

private lateinit var RESULT_FILE: File

class SignatureProbeService : Service() {

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        RESULT_FILE = File(
            getExternalFilesDir(null) ?: filesDir,
            "signature_result.json"
        )

        if (intent?.action == ACTION_GET_SIGNATURE) {
            val result = getSignatureInfo()

            // 結果をファイルに書き出し（AndroidHarnessが読み取れるように）
            writeResultToFile(result)

            // 結果をブロードキャストで返す
            val replyIntent = Intent(ACTION_RESULT).apply {
                putExtra(EXTRA_PACKAGE, result.packageName)
                putExtra(EXTRA_INSTALLED, result.installed)
                putExtra(EXTRA_VERSION_CODE, result.versionCode)
                putExtra(EXTRA_CURRENT_SHA256, result.currentSha256)
                putExtra(EXTRA_HISTORY_SHA256, result.historySha256)
                putExtra(EXTRA_SUCCESS, result.success)
                if (result.error != null) {
                    putExtra(EXTRA_ERROR_CLASS, result.error::class.simpleName ?: "Unknown")
                    putExtra(EXTRA_ERROR_MESSAGE, result.error.message ?: "Unknown error")
                }
                setPackage("com.androidharness.app")
            }

            sendBroadcast(replyIntent)

            Log.d("SignatureProbe", "Signature probe completed: success=${result.success}, sha256=${result.currentSha256}")
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    private data class SignatureResult(
        val packageName: String,
        val installed: Boolean,
        val versionCode: Long,
        val currentSha256: String?,
        val historySha256: String?,
        val success: Boolean,
        val error: Exception?
    )

    private fun getSignatureInfo(): SignatureResult {
        return try {
            val pm = this.packageManager
            val flags = if (android.os.Build.VERSION.SDK_INT >= 28) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }

            val info = pm.getPackageInfo(TARGET_PACKAGE, flags)

            val currentSha256 = if (android.os.Build.VERSION.SDK_INT >= 28) {
                info.signingInfo?.apkContentsSigners?.digestSha256()
            } else {
                info.signatures?.digestSha256()
            }

            val historySha256 = if (android.os.Build.VERSION.SDK_INT >= 28) {
                info.signingInfo?.signingCertificateHistory?.digestSha256()
            } else {
                null
            }

            SignatureResult(
                packageName = TARGET_PACKAGE,
                installed = true,
                versionCode = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong(),
                currentSha256 = currentSha256,
                historySha256 = historySha256,
                success = true,
                error = null
            )
        } catch (e: Exception) {
            SignatureResult(
                packageName = TARGET_PACKAGE,
                installed = false,
                versionCode = -1,
                currentSha256 = null,
                historySha256 = null,
                success = false,
                error = e
            )
        }
    }

    private fun writeResultToFile(result: SignatureResult) {
        try {
            val json = buildString {
                appendLine("{")
                appendLine("  \"packageName\": \"${result.packageName}\",")
                appendLine("  \"installed\": ${result.installed},")
                appendLine("  \"versionCode\": ${result.versionCode},")
                appendLine("  \"currentSha256\": \"${result.currentSha256}\",")
                appendLine("  \"historySha256\": \"${result.historySha256}\",")
                appendLine("  \"success\": ${result.success},")
                if (result.error != null) {
                    appendLine("  \"errorClass\": \"${result.error::class.simpleName ?: "Unknown"}\",")
                    appendLine("  \"errorMessage\": \"${result.error.message ?: "Unknown error"}\"")
                }
                appendLine("}")
            }
            RESULT_FILE.writeText(json)
            Log.d("SignatureProbe", "Result written to ${RESULT_FILE.absolutePath}")
        } catch (e: Exception) {
            Log.e("SignatureProbe", "Failed to write result file", e)
        }
    }

    private fun Array<out Any>?.digestSha256(): String? {
        if (this == null || isEmpty()) return null
        val first = this.first()
        val cert = try {
            val certMethod: Method = first.javaClass.getMethod("getCertificate")
            certMethod.invoke(first) as? java.security.cert.Certificate
        } catch (e: Exception) {
            null
        }
        return cert
            ?.encoded
            ?.let { MessageDigest.getInstance("SHA-256").digest(it) }
            ?.joinToString("") { b -> "%02x".format(b) }
    }

    private fun Array<Signature>?.digestSha256(): String? {
        if (this == null || isEmpty()) return null
        return this.first()
            .toByteArray()
            ?.let { MessageDigest.getInstance("SHA-256").digest(it) }
            ?.joinToString("") { b -> "%02x".format(b) }
    }
}
