package com.androidharness.app.automation

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * 通知を押したときに開く先（12/22：押しても何も起きない通知を出していた。12/19 にも同じ失敗）。
 * 自分で出す通知は必ずこれを setContentIntent に渡す。試験（NotificationTapTest）で、押した先の無い通知を作れないようにしている。
 */
object NotificationTaps {
    const val EXTRA_OPEN = "harness_open"
    /** Termux でコマンドを実行する許可の画面を開く。 */
    const val OPEN_TERMUX_PERMISSION = "termux_permission"
    /** アプリを開くだけ。 */
    const val OPEN_APP = "app"

    fun open(context: Context, what: String, code: Int): PendingIntent = PendingIntent.getActivity(context, code,
        Intent(context, com.androidharness.app.MainActivity::class.java).putExtra(EXTRA_OPEN, what)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
