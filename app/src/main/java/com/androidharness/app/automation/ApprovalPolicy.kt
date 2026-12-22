package com.androidharness.app.automation

import android.content.Context
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 利用者に承認を求めるかどうかと、求めるときの説明（12/22 利用者：何を承認してほしいのか分からない。
 * 作業の報告を承認として出すな。環境や設定を変えるだけなら承認は不要）。
 *
 * - 承認が要るのは、ハーネスが進む方向を変える提案（新しい能力・新しい分野・目標の追加）だけ。
 * - 確認の書き方・手順・規格・テンプレート・設定・環境の整備のような「やり方の改善」は承認なしの自己改善の作業にする。
 * - 承認を求めるときは「承認すると何が始まるか」「なぜ利用者の判断が要るか」「却下するとどうなるか」を、
 *   ファイル名・コマンド・専門用語を使わずに先に書き、作業の中身は後ろに回す。
 */
object ApprovalPolicy {
    /** やり方の改善（承認不要）を示す言葉。 */
    private val PROCESS = listOf("規格", "標準", "テンプレ", "チェックリスト", "書き方", "手順", "設定", "環境", "整備", "ルール", "命名",
        "preflight", "verify", "checks", "確認コマンド", "確認の方法", "lint", "フォーマット", "スクリプト化", "自動化の土台")
    /** 方向を変える提案を示す言葉。 */
    private val DIRECTION = listOf("新しい能力", "新しい分野", "外部", "公開", "利用者", "お金", "購入", "契約", "削除", "本番", "ネットワーク", "権限")

    /** 中期目標として承認を求める必要があるか。 */
    fun needsApproval(title: String, purpose: String): Boolean {
        val t = (title + " " + purpose).lowercase()
        val process = PROCESS.count { t.contains(it.lowercase()) }
        val direction = DIRECTION.count { t.contains(it.lowercase()) }
        return !(process >= 1 && direction == 0)
    }

    data class Ask(val what: String, val why: String, val ifNo: String)

    private fun prefs(c: Context) = c.getSharedPreferences("approval_ask", Context.MODE_PRIVATE)

    fun save(c: Context, id: String, ask: Ask) {
        prefs(c).edit().putString(id, listOf(ask.what, ask.why, ask.ifNo).joinToString("\u0001")).apply()
    }

    fun load(c: Context, id: String): Ask? = prefs(c).getString(id, null)?.split('\u0001')?.takeIf { it.size == 3 }?.let { Ask(it[0], it[1], it[2]) }

    /** モデルの説明が無いときの説明（題名から作る。ファイル名やコマンドは出さない）。 */
    fun fallback(title: String) = Ask(
        what = "ハーネスが「${plain(title)}」を次の大きな目標として、その下の作業を自分で作って進め始めます。",
        why = "中期目標はハーネスが進む方向を決めるものなので、始める前にあなたの判断をもらう決まりです。",
        ifNo = "この目標は進めず、ハーネスは別の目標を提案します。今進んでいる作業には影響しません。")

    /** 説明からファイル名・コマンドらしいものを落とす。 */
    fun plain(s: String): String = s.replace(Regex("""[\w./-]+\.(py|sh|md|json|kt|txt)"""), "ファイル")
        .replace(Regex("""`[^`]*`"""), "").replace(Regex("""\{[^}]*\}"""), "").trim()

    /** 承認の画面・通知の本文。人の言葉を先に、作業の中身は後ろに。 */
    fun text(ask: Ask, purpose: String, checks: List<JsonObject>): String {
        fun c(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val done = checks.joinToString("\n") { o ->
            when (c(o, "type")) {
                "file_exists" -> "・「${c(o, "path").substringAfterLast('/')}」ができている"
                "file_contains" -> "・「${c(o, "path").substringAfterLast('/')}」に必要な内容が入っている"
                else -> "・確認用のプログラムが成功する"
            }
        }
        return "承認してほしいこと：\n${ask.what}\n\nなぜあなたの判断が要るか：\n${ask.why}\n\n却下すると：\n${ask.ifNo}" +
            "\n\n―― 以下は詳しい中身（読まなくても判断できるように上に書いています）――\n" +
            "やること：${purpose.take(300)}\n終わったと判断する方法：\n$done"
    }

    /**
     * 承認のお願いの通知（GoalApproval.post と同じ通知番号・同じ承認／却下の受け口。本文だけを人の言葉にする）。
     * Supervision.kt は安全に関わるファイルなので触らず、ここで出す。
     */
    fun post(context: Context, id: String, title: String, checks: List<JsonObject>, purpose: String) {
        val nm = context.getSystemService(android.app.NotificationManager::class.java) ?: return
        com.androidharness.app.RunResultNotifications.createChannels(context, nm)
        val ask = load(context, id) ?: fallback(title)
        val text = text(ask, purpose, checks)
        fun action(act: String, code: Int) = android.app.PendingIntent.getBroadcast(context, id.hashCode() * 4 + code,
            android.content.Intent(context, GoalApprovalReceiver::class.java).setAction(act).putExtra(GoalApproval.EXTRA_ID, id),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(GoalApproval.notificationId(id), android.app.Notification.Builder(context, com.androidharness.app.AgentService.RESULTS_CHANNEL_ID)
            .setContentTitle("承認のお願い：${title.take(30)}").setContentText(ask.what.take(180))
            .setStyle(android.app.Notification.BigTextStyle().bigText(text))
            .setSmallIcon(com.androidharness.app.R.drawable.ic_launcher_monochrome)
            .setContentIntent(android.app.PendingIntent.getActivity(context, id.hashCode() * 4 + 3,
                android.content.Intent(context, com.androidharness.app.MainActivity::class.java).putExtra(GoalApproval.EXTRA_REVIEW, id)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT))
            .addAction(android.app.Notification.Action.Builder(null, "承認", action(GoalApproval.ACTION_APPROVE, 1)).build())
            .addAction(android.app.Notification.Action.Builder(null, "却下", action(GoalApproval.ACTION_REJECT, 2)).build())
            .setAutoCancel(true).build())
    }
}
