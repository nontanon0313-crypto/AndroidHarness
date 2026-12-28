// 役割：画面の行き来（ナビゲーション）を操作者に渡す口。アプリの画面の側（AppNav）が登録し、操作者は [OperatorRole] の画面だけをここから開く。
package com.androidharness.app.manual

object OperatorBridge {
    /** 行き先を開く（AppNav が登録する）。 */
    @Volatile var open: ((String) -> Unit)? = null
    /** 撮影を始める前の画面に戻る（AppNav が登録する。撮影の前に [mark] を呼ぶ）。 */
    @Volatile var mark: (() -> Unit)? = null
    @Volatile var restore: (() -> Unit)? = null

    /** 操作者が画面を開く。役割に無い画面は開けない。 */
    fun openScreen(screen: String): Boolean {
        val route = OperatorRole.routeOf(screen) ?: return false
        val f = open ?: return false
        f(route)
        return true
    }
}
