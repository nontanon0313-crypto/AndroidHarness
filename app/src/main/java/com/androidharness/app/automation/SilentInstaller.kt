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

    fun touchesSafety(files: List<String>): Boolean = files.any { f -> SAFETY_PATHS.any { f.startsWith(it) || f.endsWith(it) || "/$it" in f } }
}

class SilentInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val label = intent.getStringExtra(SilentInstaller.EXTRA_LABEL).orEmpty()
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> SilentInstaller.note(context, "$label を確認なしでインストールした")
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // Android が確認を求めた（そのアプリを前に入れたのがこのアプリでない＝ファイルの画面などから入れた）。
                // 01/01 利用者「何回も通知出るせいで更新拒否してしまった。自動で更新してくれよ」：アプリごとに 1 つだけの通知に
                // Android の確認画面をつなぐ（同じアプリの通知は置き換え、積み重ねない）。ここから 1 回入れれば、以後このアプリが
                // 入れたアプリになり、確認なしで入る。
                SilentInstaller.note(context, "$label は Android の確認が必要（前に別のアプリから入れたため）。1 回だけ通知から入れれば以後は自動")
                runCatching {
                    @Suppress("DEPRECATION")
                    val confirm = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                        else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return@runCatching
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val pi = PendingIntent.getActivity(context, label.hashCode(), confirm,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    val nm = context.getSystemService(android.app.NotificationManager::class.java)
                    nm.notify(9300 + Math.floorMod(label.hashCode(), 100), android.app.Notification.Builder(context, com.androidharness.app.AgentService.RESULTS_CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.stat_sys_download_done)
                        .setContentTitle("$label の更新（初回だけ確認）")
                        .setContentText("1 回入れると、次からは確認なしで自動で入ります")
                        .setContentIntent(pi).setAutoCancel(true).setOnlyAlertOnce(true).build())
                }
            }
            else -> SilentInstaller.note(context, "$label のインストール失敗（$status）: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty().take(120)}")
        }
    }
}
