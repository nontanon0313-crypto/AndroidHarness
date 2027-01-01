package com.androidharness.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import com.androidharness.app.ui.common.BiometricAuth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidharness.app.data.AppSettings
import com.androidharness.app.data.ScreenshotPolicy
import com.androidharness.app.data.update.UpdateIntents
import com.androidharness.app.ui.AppNav
import com.androidharness.app.ui.common.RefreshRate
import com.androidharness.app.ui.theme.HarnessTheme
import com.androidharness.app.ui.update.UpdateDialog
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import com.androidharness.app.ui.common.Button

class MainActivity : AppCompatActivity() {

    private lateinit var container: AppContainer
    private var isUnlocked by mutableStateOf(false)
    private var promptShownThisResume by mutableStateOf(false)

    private fun maybeInstallNewApk() {
        val prefs = getSharedPreferences("stream_retrier_install", Context.MODE_PRIVATE)
        if (prefs.getBoolean("installed_new_apk", false)) return
        try {
            com.androidharness.app.agent.StreamRetrierInstaller.installAndRestart(this@MainActivity)
        } catch (e: Exception) {
            // インストールできなかった場合は無視（通常起動を続行）
        }
    }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        val languageTags = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val canonicalTags = com.androidharness.app.ui.settings.canonicalAppLanguageTags(languageTags)
        if (canonicalTags != languageTags) {
            androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
                androidx.core.os.LocaleListCompat.forLanguageTags(canonicalTags),
            )
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container = (application as HarnessApp).container
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                kotlinx.coroutines.delay(2_000)
                container.updates.checkOnForeground()
            }
        }
        // 12/29 利用者の決定：説明書の画面は操作者（与えられた機能だけの利用者の役割）が、画面が開いていて触られていない間に撮る。
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                com.androidharness.app.manual.OperatorSession.loop(this@MainActivity, { isUnlocked }) { path, bytes, msg ->
                    container.resultsReporter.uploadFile(path, bytes, msg)
                }
            }
        }

        lifecycleScope.launch {
            if (container.settings.settings.first().notificationsEnabled && Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        // Open the chat a run-result notification points at, and catch the
        // MCP OAuth redirect when this activity is freshly created for it.
        handleSessionIntent(intent)
        handleNotificationOpen(intent)
        handleMcpOAuth(intent)
        if (savedInstanceState == null) handleShareIntent(intent)

        maybeInstallNewApk()

        setContent {
            val settings by container.settings.settings
                .collectAsStateWithLifecycle(initialValue = null)
            val currentSettings = settings ?: return@setContent

            HarnessTheme(
                themeMode = currentSettings.themeMode,
                dynamicColor = currentSettings.dynamicColor,
                progressBarStyle = currentSettings.progressBarStyle,
                colorPalette = currentSettings.colorPalette,
                customPalette = currentSettings.customPalettes.firstOrNull { it.id == currentSettings.activeCustomPaletteId }
                    .takeUnless { currentSettings.dynamicColor || currentSettings.harnessCanvas.adaptColors },
                canvasSeed = currentSettings.harnessCanvas.takeIf { it.adaptColors && com.androidharness.app.data.HarnessCanvasStore.image(this, it.imageId) != null }?.seed,
                glassEnabled = currentSettings.harnessGlassEnabled,
                liquidGlass = currentSettings.harnessLiquidGlass,
                glassTransparency = currentSettings.harnessGlassTransparency,
                motionBlurEnabled = currentSettings.motionBlurEnabled,
                motionBlurIntensity = currentSettings.motionBlurIntensity,
            ) {
                // Biometric lock prompt on start / when enabled.
                LaunchedEffect(currentSettings.biometricLockEnabled) {
                    if (!currentSettings.biometricLockEnabled) {
                        isUnlocked = true
                    } else if (!isUnlocked) {
                        promptBiometricUnlock()
                    }
                }

                // Screenshots and the recents preview are blocked app wide unless
                // the user allows them, and always blocked while a key or token
                // is on screen (SecureScreenEffect / SecureDialogEffect).
                val credentialScreen by container.screenshotPolicy.credentialScreenVisible
                    .collectAsStateWithLifecycle()
                LaunchedEffect(currentSettings.allowScreenshots, credentialScreen) {
                    if (ScreenshotPolicy.blocked(currentSettings.allowScreenshots, credentialScreen)) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                if (currentSettings.biometricLockEnabled && !isUnlocked) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Icon(
                                Icons.Outlined.Lock,
                                contentDescription = "App Locked",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(64.dp),
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                getString(R.string.ui_androidharness_is_locked),
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                getString(R.string.ui_unlock_with_biometric_or_device_credentials_to),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(24.dp))
                            Button(onClick = { promptBiometricUnlock() }) {
                                Icon(Icons.Outlined.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(getString(R.string.ui_unlock))
                            }
                        }
                    }
                } else {
                    androidx.compose.runtime.DisposableEffect(Unit) {
                        val host = window.decorView as android.view.ViewGroup
                        container.browser.bindReadCaptureHost(host)
                        onDispose { container.browser.unbindReadCaptureHost(host) }
                    }
                    AppNav(container)
                    com.androidharness.app.ui.common.StorageAccessPrompt()
                }

                // The one global update dialog, above everything else.
                val step by container.updates.step.collectAsStateWithLifecycle()
                UpdateDialog(
                    step = step,
                    onDismiss = { container.updates.dismiss() },
                    onUpdate = {
                        val s = container.updates.step.value
                        val release = when (s) {
                            is com.androidharness.app.data.update.UpdateManager.Step.Available -> s.release
                            is com.androidharness.app.data.update.UpdateManager.Step.Error -> s.release
                            else -> null
                        }
                        if (release != null) {
                            kotlinx.coroutines.MainScope().launch {
                                container.updates.startUpdate(
                                    release,
                                    onOpenSystemInstaller = { apk ->
                                        UpdateIntents.installApk(this@MainActivity, apk)
                                    },
                                    onOpenUnknownSourcesSettings = {
                                        UpdateIntents.openUnknownSourcesSettings(this@MainActivity)
                                    },
                                )
                            }
                        } else {
                            // Error without release context = check failure; retry the check.
                            kotlinx.coroutines.MainScope().launch { container.updates.check(manual = true) }
                        }
                    },
                    onOpenSystemInstaller = { apk: File -> UpdateIntents.installApk(this, apk) },
                    onOpenUnknownSources = { UpdateIntents.openUnknownSourcesSettings(this) },
                )
            }
        }
    }

    /**
     * A window that states no refresh rate preference is often pinned to
     * 60 Hz by the vendor's policy, so ask for the fastest mode the screen has.
     */
    private fun requestFastestRefreshRate() {
        val modeId = RefreshRate.fastestModeId(this)
        if (window.attributes.preferredDisplayModeId == modeId) return
        window.attributes = window.attributes.apply { preferredDisplayModeId = modeId }
    }

    private var lastPausedTimestamp: Long = 0L

    override fun dispatchTouchEvent(ev: android.view.MotionEvent?): Boolean {
        com.androidharness.app.manual.OperatorSession.onTouch()
        return super.dispatchTouchEvent(ev)
    }

    override fun onStart() {
        super.onStart()
        container.nineRouter.onAppOpen()
    }

    override fun onPause() {
        container.browser.unbindReadCaptureHost(window.decorView as android.view.ViewGroup)
        super.onPause()
        lastPausedTimestamp = System.currentTimeMillis()
    }

    override fun onResume() {
        super.onResume()
        requestFastestRefreshRate()
        com.androidharness.app.data.env.adb.WirelessAdbService.resume(this)
        container.shizuku.refresh()
        container.dhizuku.refresh()
        promptShownThisResume = false
        offerPendingCiInstall()
        offerPendingGoalReview()
        offerTermuxPermission()
        if (isUnlocked && lastPausedTimestamp > 0L) {
            val settings = runCatching {
                kotlinx.coroutines.runBlocking { container.settings.settings.first() }
            }.getOrNull()
            if (settings != null && settings.biometricLockEnabled) {
                val timeoutMillis = settings.biometricLockTimeoutMinutes * 60 * 1000L
                val elapsed = System.currentTimeMillis() - lastPausedTimestamp
                if (elapsed >= timeoutMillis) {
                    isUnlocked = false
                    promptBiometricUnlock()
                }
            }
        }
        if (isUnlocked) container.browser.bindReadCaptureHost(window.decorView as android.view.ViewGroup)
    }

    private fun promptBiometricUnlock() {
        promptShownThisResume = true
        BiometricAuth.prompt(
            activity = this,
            title = getString(R.string.ui_unlock_androidharness),
            subtitle = getString(R.string.ui_confirm_your_fingerprint_face_or_pin),
            onSuccess = { isUnlocked = true },
            onError = {
                // If biometrics not enrolled or unavailable, fallback unlock so user is not permanently locked out
                if (!BiometricAuth.canAuthenticate(this)) {
                    isUnlocked = true
                }
            },
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleSessionIntent(intent)
        handleNotificationOpen(intent)
        handleMcpOAuth(intent)
        handleShareIntent(intent)
    }

    /**
     * CI から取得した、まだ入れていない版があれば、アプリを開いたときにインストール画面を出す（T2-5）。
     * 通知を押しても何も起きない端末があったため（12/12・12/13 実機）、通知に頼らずにアプリを開いた時点で出す。
     * 同じファイルでは 1 回だけ出す（閉じたあと何度も出さない）。
     */
    private fun offerPendingCiInstall() {
        // 01/01 利用者「通知を出してインストールするだけの承認は必要ない」「またインストール通知が来たんだが？」：アプリを開いたときに
        // インストール画面を出さない（更新は確認なしで自動で入る）。前に出した取得中・インストールの通知も消す。
        runCatching { getSystemService(android.app.NotificationManager::class.java).cancel(com.androidharness.app.tools.CiBuildResultTool.INSTALL_NOTIFICATION_ID) }
        if (true) return
        val apk = runCatching { com.androidharness.app.tools.CiBuildResultTool.pendingApk(this) }.getOrNull() ?: return
        val key = apk.name + ":" + apk.lastModified()
        val prefs = getSharedPreferences("ci_install", MODE_PRIVATE)
        // 同じものを出した後も残っている＝インストールが反映されていない（12/13 実機で、押したのに版が変わらなかった）。
        // 5 分たっても残っていれば、そう伝えてもう一度出す。
        val again = prefs.getString("offered", null) == key
        if (again && System.currentTimeMillis() - prefs.getLong("offered_at", 0L) < 5 * 60_000L) return
        // どのファイルでも、1 分以内には続けて出さない（閉じても出続けることを防ぐ。12/14 実機）。
        if (System.currentTimeMillis() - prefs.getLong("offered_at", 0L) < 60_000L) return
        // Android が読めない（壊れた・書きかけの）ファイルは出さずに消す。
        if (runCatching { packageManager.getPackageArchiveInfo(apk.absolutePath, 0) }.getOrNull() == null) { apk.delete(); return }
        prefs.edit().putString("offered", key).putLong("offered_at", System.currentTimeMillis()).apply()
        val label = when { apk.name.startsWith("ci-") -> "新しい版"; apk.name.startsWith("verifier") -> "確認用アプリ"
            apk.name.startsWith("executor2") -> "実行用アプリ 2"; apk.name.startsWith("executor3") -> "実行用アプリ 3"; else -> "実行用アプリ" }
        val message = runCatching { com.androidharness.app.data.update.UpdateIntents.installApk(this, apk)
            if (again) "前回の${label}のインストールが反映されていません。もう一度インストール画面を開きます" else "${label}のインストール画面を開きます" }
            .getOrElse { "インストール画面を開けませんでした: ${it.message}" }
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
    }

    /**
     * アプリを開いたとき、承認待ちの目標があれば 1 件ずつ見せる（12/19：通知の本文を押してもアプリが開くだけだった。
     * 古い通知には本文の動きが無く、出し直しも定期の回を待っていたため）。同じ目標は 10 分に 1 回まで。
     */
    /** 12/22：株・CFD の見張り役のため「Termux でコマンドを実行」の許可をもらう（何を許可するのかを先に説明する）。 */
    private val termuxPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val w = com.androidharness.app.automation.TermuxWatchdog
        // 12/22：「次へ」の後に Android の許可の画面が出ないことがあった。原因を調べられるよう、権限の種類と結果を記録する。
        w.record(applicationContext, System.currentTimeMillis(), "許可の依頼の結果：${if (ok) "許可" else "許可されなかった"}・" + w.permissionInfo(this), null)
        if (ok) termuxGranted() else termuxFallback()
    }

    private fun termuxGranted() {
        android.widget.Toast.makeText(this, "許可しました。見張り役を 1 回動かします", android.widget.Toast.LENGTH_LONG).show()
        Thread { com.androidharness.app.automation.TermuxWatchdog.runOnce(applicationContext)
            com.androidharness.app.automation.FxSimWatch.run(applicationContext, "許可の直後", false) }.start()
    }

    /** 許可の画面が出なかったとき：Shizuku・無線 ADB があれば自動で許可し、無ければアプリの設定を開く。 */
    private fun termuxFallback() {
        val privileged = runCatching { container.shizuku.hasPrivilegedAccess() }.getOrDefault(false)
        val b = android.app.AlertDialog.Builder(this).setTitle("許可の画面が出ませんでした")
            .setMessage("Android が許可の画面を出さずに断りました（前に断ったことがあると、こうなることがあります）。\n\n" +
                (if (privileged) "「自動で許可する」を押すと、ハーネスが Shizuku（または無線 ADB）を使って、この 1 つの許可だけを出します。"
                else "「アプリの設定を開く」を押し、「権限」の中から「Termux 環境でのコマンドの実行」（「その他の権限」「追加の権限」の中にあることもあります）を探して許可してください。"))
            .setNegativeButton("あとで", null)
            .setNeutralButton("アプリの設定を開く") { _, _ ->
                runCatching { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", packageName, null))) }
            }
        if (privileged) b.setPositiveButton("自動で許可する") { _, _ ->
            lifecycleScope.launch {
                val w = com.androidharness.app.automation.TermuxWatchdog
                val r = runCatching { container.shizuku.runPrivileged(arrayOf("pm", "grant", packageName, w.PERMISSION), null, null, 15_000) }.getOrNull()
                w.record(applicationContext, System.currentTimeMillis(), "Shizuku で許可：終了 ${r?.exitCode}・${r?.stderr.orEmpty().take(120)}", null)
                if (w.granted(this@MainActivity)) termuxGranted()
                else android.widget.Toast.makeText(this@MainActivity, "自動で許可できませんでした：${r?.stderr.orEmpty().take(100)}", android.widget.Toast.LENGTH_LONG).show()
            }
        }
        b.show()
    }

    private fun handleNotificationOpen(intent: Intent?) {
        val what = intent?.getStringExtra(com.androidharness.app.automation.NotificationTaps.EXTRA_OPEN) ?: return
        intent.removeExtra(com.androidharness.app.automation.NotificationTaps.EXTRA_OPEN)
        if (what == com.androidharness.app.automation.NotificationTaps.OPEN_TERMUX_PERMISSION) offerTermuxPermission(force = true)
    }

    private fun offerTermuxPermission(force: Boolean = false) {
        val w = com.androidharness.app.automation.TermuxWatchdog
        if (!w.termuxInstalled(this)) {
            if (force) android.widget.Toast.makeText(this, "Termux が入っていません", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        if (w.granted(this)) {
            if (force) android.widget.Toast.makeText(this, "Termux でコマンドを実行する許可は、もう出ています", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        val prefs = getSharedPreferences("termux_watchdog", MODE_PRIVATE)
        val now = System.currentTimeMillis()
        // 12/22：24 時間に 1 回だと、一度「次へ」を押して許可できなかった後、アプリを開いても出ず手詰まりになった。許可されるまで 10 分に 1 回出す。
        if (!force && now - prefs.getLong("asked_at", 0L) < 10 * 60_000L) return
        prefs.edit().putLong("asked_at", now).apply()
        android.app.AlertDialog.Builder(this)
            .setTitle("Termux でコマンドを実行する許可")
            .setMessage("株・CFD の売買通知とニュースの記録、FX のデモ運用が止まっていないかを確かめるため、ハーネスが Termux の中の見張り役を画面に出さずに動かします。\n" +
                "・株・CFD：1 時間ごとに ~/stock-research/watchdog.sh\n・FX デモ：起動のたびと、平日 8:00・9:45 に ~/fx-research の watchdog_sim.py\n\n" +
                "この許可で Termux に頼むのは、この 2 つの命令だけです。AI は使わず、通信もしません。" +
                "見張り役がボットを動かし直せなかったときだけお知らせします。\n\n次の画面で「許可」を押してください。")
            .setPositiveButton("次へ") { _, _ -> termuxPermission.launch(w.PERMISSION) }
            .setNegativeButton("今はしない", null)
            .show()
    }

    private fun offerPendingGoalReview() {
        lifecycleScope.launch {
            val dao = container.dao
            val pending = runCatching { dao.getAllWorkTasks() }.getOrDefault(emptyList()).filter {
                it.progressState == com.androidharness.app.data.WorkTimelineRepository.TASK_STATE_AWAITING_CHECK_APPROVAL
            }.sortedBy { it.createdAt }
            val prefs = getSharedPreferences("goal_review", MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val next = pending.firstOrNull { now - prefs.getLong(it.id, 0L) > 10 * 60_000L } ?: return@launch
            prefs.edit().putLong(next.id, now).apply()
            handleGoalReview(Intent().putExtra(com.androidharness.app.automation.GoalApproval.EXTRA_REVIEW, next.id))
        }
    }

    /** 目標の確認の通知の本文から来たら、目標の内容と確認の方法を見せて、承認・却下を選べるようにする（12/19）。 */
    private fun handleGoalReview(intent: Intent?): Boolean {
        val id = intent?.getStringExtra(com.androidharness.app.automation.GoalApproval.EXTRA_REVIEW) ?: return false
        intent.removeExtra(com.androidharness.app.automation.GoalApproval.EXTRA_REVIEW)
        lifecycleScope.launch {
            val t = runCatching { container.workTimeline.getWorkTask(id) }.getOrNull()
            if (t == null || t.progressState != com.androidharness.app.data.WorkTimelineRepository.TASK_STATE_AWAITING_CHECK_APPROVAL) {
                android.widget.Toast.makeText(this@MainActivity, "この目標はもう承認・却下が済んでいます", android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            fun send(action: String) = sendBroadcast(Intent(this@MainActivity, com.androidharness.app.automation.GoalApprovalReceiver::class.java)
                .setAction(action).putExtra(com.androidharness.app.automation.GoalApproval.EXTRA_ID, id))
            android.app.AlertDialog.Builder(this@MainActivity)
                .setTitle("承認のお願い：" + t.title)
                .setMessage(com.androidharness.app.automation.ApprovalPolicy.text(
                    com.androidharness.app.automation.ApprovalPolicy.load(this@MainActivity, id) ?: com.androidharness.app.automation.ApprovalPolicy.fallback(t.title),
                    t.purpose.orEmpty(),
                    runCatching { ((kotlinx.serialization.json.Json.parseToJsonElement(t.verificationMethod.orEmpty()) as kotlinx.serialization.json.JsonObject)["checks"]
                        as kotlinx.serialization.json.JsonArray).map { it as kotlinx.serialization.json.JsonObject } }.getOrDefault(emptyList())))
                .setPositiveButton("承認") { _, _ -> send(com.androidharness.app.automation.GoalApproval.ACTION_APPROVE)
                    android.widget.Toast.makeText(this@MainActivity, "承認しました", android.widget.Toast.LENGTH_SHORT).show() }
                .setNegativeButton("却下") { _, _ -> send(com.androidharness.app.automation.GoalApproval.ACTION_REJECT)
                    android.widget.Toast.makeText(this@MainActivity, "却下しました", android.widget.Toast.LENGTH_SHORT).show() }
                .setNeutralButton("あとで", null)
                .show()
        }
        return true
    }

    private fun handleSessionIntent(intent: Intent?) {
        if (handleGoalReview(intent)) return
        // 01/01 利用者「初回だけは通知出しても良かったのに。見に行く方が手間だよ」：補助アプリの初回の通知を押したら、
        // 画面が前面にある今、補助アプリを 1 回ずつ入れる（Android の確認が出る。以後は確認なしで更新）。
        if (intent?.getBooleanExtra(com.androidharness.app.automation.SilentInstaller.EXTRA_INSTALL_HELPERS, false) == true) {
            intent.removeExtra(com.androidharness.app.automation.SilentInstaller.EXTRA_INSTALL_HELPERS)
            val n = com.androidharness.app.tools.CiBuildResultTool.installHelpersNow(this)
            android.widget.Toast.makeText(this, if (n > 0) "補助アプリ $n 件の確認を開きます" else "入れる補助アプリはありません", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        // CI の成果物の通知から来たら、画面が前面にある今、インストール画面を開く（T2-5）。
        intent?.getStringExtra(com.androidharness.app.tools.CiBuildResultTool.EXTRA_INSTALL_APK)?.let { path ->
            intent.removeExtra(com.androidharness.app.tools.CiBuildResultTool.EXTRA_INSTALL_APK)
            val apk = java.io.File(path)
            // 押したあと何が起きたかが利用者に分かるよう、結果を短く表示する（12/12 通知を押しても何も起きなかった件の確認）。
            val message = if (!apk.isFile) "インストールするファイルが見つかりません"
            else runCatching { com.androidharness.app.data.update.UpdateIntents.installApk(this, apk); "インストール画面を開きます" }
                .getOrElse { "インストール画面を開けませんでした: ${it.message}" }
            android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
            return
        }
        if (intent?.getStringExtra(com.androidharness.app.telegram.TelegramService.EXTRA_SETTINGS) == "telegram") {
            container.pendingSettingsScroll.value = "telegram"
        }
        val sessionId = intent?.getStringExtra(AgentService.EXTRA_SESSION_ID) ?: return
        intent.getStringExtra(AgentService.EXTRA_SUBAGENT_CALL_ID)?.let { callId ->
            container.pendingSubagentChat.value = sessionId to callId
            return
        }
        // AppNav observes this to deep-link into the session's chat.
        container.pendingSessionId.tryEmit(sessionId)
    }

    /** Completes the MCP OAuth browser round-trip (androidharness://mcp/oauth?code=…). */
    private fun handleMcpOAuth(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "androidharness" || data.host != "mcp") return
        kotlinx.coroutines.MainScope().launch {
            container.mcp.completeAuthentication(
                stateParam = data.getQueryParameter("state"),
                code = data.getQueryParameter("code"),
            ).fold(
                onSuccess = { name -> android.util.Log.i("McpOAuth", "authenticated '$name'") },
                onFailure = { e -> android.util.Log.w("McpOAuth", "auth failed: ${e.message}") },
            )
        }
    }

    /** Incoming shares are routed by AppNav into a user-selected regular Chat. */
    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        try {
            com.androidharness.app.data.PendingShare.fromIntent(intent)?.let { container.pendingShare.value = it }
        } catch (_: Exception) {
            android.widget.Toast.makeText(this, R.string.chat_share_failed, android.widget.Toast.LENGTH_LONG).show()
        }
    }
}
