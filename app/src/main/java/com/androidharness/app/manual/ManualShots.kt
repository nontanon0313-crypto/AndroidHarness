// 役割：説明書のために操作者が撮る画面の手順（どの画面を開いて撮るか）。説明書のページ（docs/manual）の画像の名前と同じ。
package com.androidharness.app.manual

/** 1 枚の撮影：説明書での画像の名前・開く画面（[OperatorRole] の呼び名）・開いてから待つ時間。 */
data class Shot(val id: String, val screen: String, val title: String, val waitMs: Long = 2500)

object ManualShots {
    /** 手順を変えたら上げる（上がると次の機会に撮り直す）。 */
    const val VERSION = 1

    /** 「はじめに」（表紙と使い始め）の画面。 */
    val SHOTS = listOf(
        Shot("start-chat", "chat", "会話の画面（アプリを開いたところ）"),
        Shot("start-setup", "setup", "最初の設定"),
        Shot("start-providers", "providers", "AI モデルの登録"),
        Shot("start-progress", "progress", "作業の進み具合"),
        Shot("start-settings", "settings", "設定"),
    )
}
