// 役割：説明書の画面を撮る「操作者」のアカウントに渡す機能の一覧（画面を開く・画面を撮るだけ）。渡していない機能は操作者には存在しない。
package com.androidharness.app.manual

/**
 * 12/29 利用者「操作可能なユーザーアカウントとして 1 エージェントを作ればいい。ユーザーの代わりに操作させる。開発者と操作者は分離し、
 * 開発知識なく簡単に操作できるようにしなければならない」「ユーザーはあくまでも与えられた機能のみ操作可能である」。
 * ・操作者は開発者（Claude Code・ハーネス）とは別の利用者の役割。コード・作業場所・設定の保存・承認・送信の機能は渡さない。
 * ・今渡すのは「決まった画面を開く」「今の画面を撮る」だけ（ボタンを押す・文字を入れるは、説明書で必要になったら役割に足す）。
 * ・持ち主の会話の履歴の画面は渡さない（新しい会話の画面だけ）。公開のリポジトリに載せるため。
 */
object OperatorRole {
    /** 操作者が開ける画面（説明書での呼び名 → アプリの中の行き先）。 */
    val SCREENS: Map<String, String> = linkedMapOf(
        "chat" to "chat?kind=CHAT",
        "setup" to "setup",
        "providers" to "providers",
        "progress" to "progress",
        "settings" to "settings",
        "automation" to "automation",
    )

    fun routeOf(screen: String): String? = SCREENS[screen]
}
