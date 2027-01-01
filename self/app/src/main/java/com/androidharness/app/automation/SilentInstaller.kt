package com.androidharness.app.automation

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File

/**
 * 確認なしの自動インストール（12/19 利用者の承認）。Android 12 以降で、インストールするアプリが
 * 「前にそのアプリを入れたアプリ」である場合（本体の自己更新・本体が入れた補助アプリの更新）に限り、
 * PackageInstaller に「利用者の操作は不要」と伝えると、確認の画面を出さずに入る。
 * 条件を満たさない（初回・Android 11 以前など）ときは、Android が確認を求める＝従来どおり通知で差し出す。
 * 署名の鍵が同じでなければ更新できないので、他人のアプリに置き換わることはない。
 */
object SilentInstaller {
    const val ACTION_RESULT = "com.androidharness.app.SILENT_INSTALL_RESULT"
    const val EXTRA_LABEL = "label"

    fun supported(): Boolean = Build.VERSION.SDK_INT >= 31

    /** セッションを作って書き込み、確定する。結果は [SilentInstallReceiver] に届く。失敗したら false。 */
    fun install(context: Context, apk: File, label: String): Boolean = runCatching {
        val pi = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (supported()) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        params.setSize(apk.length())
        abandonStale(context, pi, apk)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("base.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val intent = Intent(context, SilentInstallReceiver::class.java).setAction(ACTION_RESULT).putExtra(EXTRA_LABEL, label)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            s.commit(PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
        }
        note(context, "$label を自動インストールに出した")
        true
    }.getOrElse { note(context, "$label の自動インストールに失敗: ${it.message}"); false }

    /**
     * 01/01 11:32：Android の確認待ちのまま残ったセッションは消えず、1 アプリの上限（50）に達して
     * 「Too many active sessions」で本体の更新まで入らなくなる（11:20 に実行用 2・3 で発生）。
     * 同じアプリの古いセッションは新しく作る前に捨てる（確認を押さずに置いたものは、次の回に作り直す）。
     */
    private fun abandonStale(context: Context, pi: PackageInstaller, apk: File) {
        runCatching {
            val pkg = context.packageManager.getPackageArchiveInfo(apk.path, 0)?.packageName ?: return
            var n = 0
            // 01/01 13:03：名前がまだ無いセッション（書き込み中）まで捨てて、同じ回の確認用アプリの更新を壊していた
            //（INSTALL_FAILED_INVALID_APK: No packages staged）。同じアプリで、書き込みが済んだものだけ捨てる。
            for (s in pi.mySessions) if (s.appPackageName == pkg && !s.isActive) {
                runCatching { pi.abandonSession(s.sessionId); n++ }
            }
            if (n > 0) note(context, "$pkg の残っていたインストールのセッション ${n} 個を捨てた")
        }
    }

    /**
     * 01/01 12:09：前の版が捨てずに残した確認待ちのセッションが上限に達し、本体の更新まで「Too many active sessions」で入らなくなった。
     * アプリの起動時（インストールの途中ではない）に、自分が作ったセッションを全部捨てる。
     */
    fun abandonAll(context: Context) {
        runCatching {
            val pi = context.packageManager.packageInstaller
            var n = 0
            for (s in pi.mySessions) runCatching { pi.abandonSession(s.sessionId); n++ }
            if (n > 0) note(context, "起動時に残っていたインストールのセッション ${n} 個を捨てた")
        }
    }

    /** 確認待ちのまま使わないセッションを捨てる（[SilentInstallReceiver] から）。 */
    fun abandon(context: Context, sessionId: Int) {
        if (sessionId < 0) return
        runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
    }

    fun note(context: Context, text: String) {
        val p = context.getSharedPreferences("silent_install", Context.MODE_PRIVATE)
        val list = p.getString("log", "").orEmpty().split('\n').filter { it.isNotBlank() }
        val line = "${java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN).format(java.util.Date())} $text"
        p.edit().putString("log", (list + line).takeLast(20).joinToString("\n")).apply()
    }

    fun log(context: Context): List<String> =
        context.getSharedPreferences("silent_install", Context.MODE_PRIVATE).getString("log", "").orEmpty().split('\n').filter { it.isNotBlank() }

    /**
     * 安全の仕組みに関わるファイル。自分の直しの提案（SelfPatchRules）がこれに触れたら拒む。
     * 01/01 利用者の指示で、更新のインストールの確認には使わない（版が新しければ確認なしで入れる）。
     */
    val SAFETY_PATHS = listOf(
        "executor/",                                   // 実行用・確認用アプリ（ネットワーク遮断・分離）
        "app/src/main/java/com/androidharness/app/executor/",
        "app/src/main/AndroidManifest.xml",            // 権限
        "WorkspaceToolRouting.kt",                     // 判定側での shell の遮断
        "GitTools.kt",                                 // Git のフック無効化・危険な設定の拒否
        "PlanApproval.kt", "Supervision.kt",           // 承認
        "SilentInstaller.kt", "CiBuildResultTool.kt",  // インストールの経路そのもの
        ".github/workflows/",                          // ビルドの手順
    )

    const val EXTRA_INSTALL_HELPERS = "com.androidharness.app.INSTALL_HELPERS"
    private const val FIRST_TIME_NOTIFICATION_ID = 0x0C1B0002

    /**
     * 01/01 10:25 利用者「いや初回だけは通知出しても良かったのに。見に行く方が手間だよ」：確認なしで入らない補助アプリがあるときは、
     * 補助アプリ全部で 1 つの通知（同じ番号で置き換え）を、そのアプリのその版について 1 回だけ出す。押すと補助アプリを 1 回ずつ入れる。
     * 1 回入れれば以後はこのアプリが入れたものになり、確認なしで更新される（通知はもう出ない）。
     */
    fun notifyFirstTime(context: Context, label: String) {
        val ver = runCatching { context.packageManager.getPackageInfo(label, 0).longVersionCode }.getOrDefault(-1L)
        val p = context.getSharedPreferences("silent_install", Context.MODE_PRIVATE)
        val key = "first_notified3_$label"
        if (p.getLong(key, Long.MIN_VALUE) == ver) return
        p.edit().putLong(key, ver).apply()
        postHelperNotice(context, "補助アプリを入れる（初回だけ）")
    }

    /** 利用者が入れた補助アプリが入り終わり、まだ確認の要る補助アプリが残っていれば、次の 1 つのための通知を出す。 */
    fun notifyRemaining(context: Context) {
        val n = com.androidharness.app.tools.CiBuildResultTool.helpersWaiting(context)
        if (n > 0) postHelperNotice(context, "補助アプリを入れる（残り $n 件）")
    }

    /**
     * 01/01 13:14 利用者「出てない」：実行の結果の通知の種類（run_results）に出していたが、結果の通知は多いので
     * 端末の設定で止められている疑いがある。更新の通知は専用の種類（重要度 高）に出し、出せたか・止められているかを記録に残す。
     */
    private fun postHelperNotice(context: Context, title: String) {
        runCatching {
            val nm = context.getSystemService(android.app.NotificationManager::class.java)
            nm.createNotificationChannel(android.app.NotificationChannel(UPDATE_CHANNEL_ID, "アプリの更新", android.app.NotificationManager.IMPORTANCE_HIGH))
            val tap = Intent(context, com.androidharness.app.MainActivity::class.java).putExtra(EXTRA_INSTALL_HELPERS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pi = PendingIntent.getActivity(context, FIRST_TIME_NOTIFICATION_ID, tap, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            nm.notify(FIRST_TIME_NOTIFICATION_ID, android.app.Notification.Builder(context, UPDATE_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText("押すと 1 つだけ Android の確認が出ます。1 回入れれば次からは自動です")
                .setContentIntent(pi).setAutoCancel(true).build())
            val ch = nm.getNotificationChannel(UPDATE_CHANNEL_ID)
            note(context, "通知「$title」を出した（通知の許可 ${if (nm.areNotificationsEnabled()) "あり" else "なし"}・種類の重要度 ${ch?.importance}）")
        }.onFailure { note(context, "通知「$title」を出せなかった：${it.javaClass.simpleName} ${it.message.orEmpty().take(80)}") }
    }

    const val UPDATE_CHANNEL_ID = "app_update"
    private const val MAIN_FALLBACK_NOTIFICATION_ID = 0x0C1B0003

    fun notifyMainFallback(context: Context, sha: String) {
        runCatching {
            val p = context.getSharedPreferences("silent_install", Context.MODE_PRIVATE)
            if (p.getString("main_fallback_notified", null) == sha) return
            val apk = File(File(context.getExternalFilesDir(null) ?: context.filesDir, "update"), "ci-$sha.apk")
            if (!apk.isFile) return
            p.edit().putString("main_fallback_notified", sha).apply()
            val nm = context.getSystemService(android.app.NotificationManager::class.java)
            nm.createNotificationChannel(android.app.NotificationChannel(UPDATE_CHANNEL_ID, "アプリの更新", android.app.NotificationManager.IMPORTANCE_HIGH))
            val tap = Intent(context, com.androidharness.app.MainActivity::class.java)
                .putExtra(com.androidharness.app.tools.CiBuildResultTool.EXTRA_INSTALL_APK, apk.absolutePath)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pi = PendingIntent.getActivity(context, MAIN_FALLBACK_NOTIFICATION_ID, tap, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            nm.notify(MAIN_FALLBACK_NOTIFICATION_ID, android.app.Notification.Builder(context, UPDATE_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("本体を入れる（自動で入らなかった）")
                .setContentText("押すとこの版（$sha）を入れます")
                .setContentIntent(pi).setAutoCancel(true).build())
            note(context, "通知「本体を入れる（$sha）」を出した（通知の許可 ${if (nm.areNotificationsEnabled()) "あり" else "なし"}）")
        }.onFailure { note(context, "通知「本体を入れる」を出せなかった：${it.javaClass.simpleName} ${it.message.orEmpty().take(80)}") }
    }

    /** 利用者が通知や設定から入れると決めた補助アプリ（確認待ちになったらその場で画面を開き、入り終わったら次の通知を出す）。 */
    val userFlow: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** 利用者が設定から入れると決めたアプリ（この名前の確認だけは画面を開く）。 */
    val userRequested: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    fun touchesSafety(files: List<String>): Boolean = files.any { f -> SAFETY_PATHS.any { f.startsWith(it) || f.endsWith(it) || "/$it" in f } }
}

class SilentInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val label = intent.getStringExtra(SilentInstaller.EXTRA_LABEL).orEmpty()
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> {
                SilentInstaller.note(context, "$label をインストールした")
                if (SilentInstaller.userFlow.remove(label)) SilentInstaller.notifyRemaining(context)
            }
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // Android が確認を求めた（そのアプリを前に入れたのがこのアプリでない＝ファイルの画面などから入れた）。
                // 01/01 05:56 利用者「またインストール通知が来たんだが？…直すまでインストールしたくない」：通知も確認画面も出さない。
                // 記録だけ残す（違和感 install_blocked で Claude が気付き、利用者に 1 回だけまとめて伝える）。
                // 利用者が設定の「補助アプリを入れる」を押したときだけ、その場で Android の確認画面を開く（通知は出さない）。
                if (SilentInstaller.userRequested.remove(label)) {
                    SilentInstaller.userFlow.add(label)
                    runCatching {
                        @Suppress("DEPRECATION")
                        val confirm = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                            else intent.getParcelableExtra(Intent.EXTRA_INTENT))
                        confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity)
                    }
                    SilentInstaller.note(context, "$label は利用者の操作で Android の確認画面を開いた")
                } else {
                    SilentInstaller.note(context, "$label は Android の確認が必要（前に別のアプリから入れたため）")
                    // 確認画面を開かないセッションは残すと上限に達するので捨てる（通知を押したときに作り直す）。
                    SilentInstaller.abandon(context, intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1))
                    com.androidharness.app.tools.CiBuildResultTool.markConfirmNeeded(context, label)
                    SilentInstaller.notifyFirstTime(context, label)
                }
            }
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                SilentInstaller.note(context, "$label のインストール失敗（$status）: ${msg.take(120)}")
                // 01/01 14:25 E-1e-8：本体の自分での更新が「Install not allowed」で断られることがある。
                // 01/01 14:50 利用者：端末の Google Play プロテクトの「アプリのスキャン」が勝手に有効になっていたので無効にした（断りの出どころの疑い）。
                // 利用者「初回だけは通知出しても良かったのに」に合わせ、その版について 1 回だけ「本体を入れる」の通知を出し、押せばその場で入れる。
                if (label.startsWith("本体 ") && "VERIFICATION_FAILURE" in msg) SilentInstaller.notifyMainFallback(context, label.removePrefix("本体 ").removePrefix("ci-").removeSuffix(".apk"))
            }
        }
    }
}
