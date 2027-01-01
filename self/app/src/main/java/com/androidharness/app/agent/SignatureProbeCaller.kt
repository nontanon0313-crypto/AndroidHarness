package com.androidharness.app.agent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import java.util.concurrent.atomic.AtomicReference

/**
 * 診断APK (com.androidharness.signatureprobe) を呼び出し、
 * 既存 Release 版 "com.androidharness.app" の署名情報を取得する。
 */
object SignatureProbeCaller {

    private const val TARGET_PACKAGE = "com.androidharness.signatureprobe"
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

    private val resultRef = AtomicReference<SignatureProbeResult?>(null)
    private var receiverRegistered = false

    /**
     * 診断サービスを呼び出し、署名情報を取得する。
     * 結果は [result] プロパティに格納される。
     */
    fun callSignatureProbe(context: Context): SignatureProbeResult {
        resultRef.set(null)

        // ブロードキャストレシーバを登録して結果を受け取る
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent?) {
                if (intent?.action != ACTION_RESULT) return
                val result = SignatureProbeResult(
                    packageName = intent.getStringExtra(EXTRA_PACKAGE) ?: "",
                    installed = intent.getBooleanExtra(EXTRA_INSTALLED, false),
                    versionCode = intent.getLongExtra(EXTRA_VERSION_CODE, -1),
                    currentSha256 = intent.getStringExtra(EXTRA_CURRENT_SHA256),
                    historySha256 = intent.getStringExtra(EXTRA_HISTORY_SHA256),
                    success = intent.getBooleanExtra(EXTRA_SUCCESS, false),
                    errorClass = intent.getStringExtra(EXTRA_ERROR_CLASS),
                    errorMessage = intent.getStringExtra(EXTRA_ERROR_MESSAGE)
                )
                resultRef.set(result)
                context.unregisterReceiver(this)
                receiverRegistered = false
            }
        }

        val filter = IntentFilter(ACTION_RESULT)
        context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        receiverRegistered = true

        // 診断サービスを起動
        val intent = Intent(ACTION_GET_SIGNATURE).apply {
            setPackage(TARGET_PACKAGE)
        }

        try {
            context.startService(intent)
        } catch (e: Exception) {
            resultRef.set(SignatureProbeResult(
                packageName = "com.androidharness.app",
                installed = false,
                versionCode = -1,
                currentSha256 = null,
                historySha256 = null,
                success = false,
                errorClass = e::class.simpleName ?: "Unknown",
                errorMessage = e.message ?: "Failed to start signature probe service"
            ))
            context.unregisterReceiver(receiver)
            receiverRegistered = false
            return resultRef.get()!!
        }

        // 同期待ち（最大10秒）
        val start = System.currentTimeMillis()
        while (resultRef.get() == null && System.currentTimeMillis() - start < 10000) {
            Thread.sleep(100)
        }

        return resultRef.get() ?: SignatureProbeResult(
            packageName = "com.androidharness.app",
            installed = false,
            versionCode = -1,
            currentSha256 = null,
            historySha256 = null,
            success = false,
            errorClass = "TimeoutException",
            errorMessage = "Signature probe timed out after 10 seconds"
        )
    }

    data class SignatureProbeResult(
        val packageName: String,
        val installed: Boolean,
        val versionCode: Long,
        val currentSha256: String?,
        val historySha256: String?,
        val success: Boolean,
        val errorClass: String? = null,
        val errorMessage: String? = null
    )
}
