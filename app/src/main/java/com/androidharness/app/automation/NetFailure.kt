// 役割：通信の失敗を、例外の型と HTTP の状態・本文から種類に分ける（書き戻し・生存通知の失敗の原因の記録に使う）。
// モデルは使わない。種類の名前は監視側（scripts/device_state.py の classify）と同じ言葉にそろえる。
package com.androidharness.app.automation

object NetFailure {
    const val DNS = "名前解決の失敗"
    const val CONNECT_TIMEOUT = "接続の時間切れ"
    const val READ_TIMEOUT = "読み書きの時間切れ"
    const val NO_NETWORK = "未接続・接続拒否"
    const val TLS = "暗号化通信の失敗"
    const val CONN_LOST = "通信の切断"
    const val CANCELLED = "取り消し"
    const val AUTH = "認証の失敗"
    const val RATE_LIMIT = "API の回数制限"
    const val SIZE = "サイズの上限"
    const val CONFLICT = "書き込みの競合"
    const val SERVER = "GitHub 側の障害"
    const val HTTP = "HTTP のエラー"
    const val INTERNAL = "アプリ内部の例外"
    const val UNKNOWN = "原因不明"

    /** 例外（原因の連鎖も 6 段まで見る）から種類を決める。 */
    fun ofThrowable(t: Throwable?): String {
        if (t == null) return UNKNOWN
        var c: Throwable? = t
        var depth = 0
        while (c != null && depth < 6) {
            val msg = c.message.orEmpty()
            when (c) {
                is java.net.UnknownHostException -> return DNS
                // SocketTimeoutException は InterruptedIOException の子なので先に見る。
                is java.net.SocketTimeoutException -> return if (msg.contains("connect", ignoreCase = true)) CONNECT_TIMEOUT else READ_TIMEOUT
                is java.net.NoRouteToHostException, is java.net.ConnectException -> return NO_NETWORK
                is javax.net.ssl.SSLException -> return TLS
                // OkHttp の呼び出し全体の上限（callTimeout）は InterruptedIOException("timeout")。
                is java.io.InterruptedIOException -> return if (msg.contains("timeout", ignoreCase = true)) READ_TIMEOUT else CANCELLED
            }
            c = c.cause
            depth++
        }
        return if (t is java.io.IOException) CONN_LOST else INTERNAL
    }

    /** HTTP の失敗（成功でない状態）から種類を決める。 */
    fun ofHttp(code: Int, body: String): String {
        val b = body.lowercase()
        return when {
            code == 429 || (code == 403 && "rate limit" in b) -> RATE_LIMIT
            code == 401 || code == 403 -> AUTH
            code == 413 || "too large" in b || "too big" in b -> SIZE
            code == 409 || (code == 422 && "sha" in b) -> CONFLICT
            code >= 500 -> SERVER
            else -> HTTP
        }
    }
}
