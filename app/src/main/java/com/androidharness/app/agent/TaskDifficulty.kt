// 役割：作業を始める前に難しさ（1 易しい・2 普通・3 難しい）を見積もり、モデルの強さを難しさごとの合格率で測るための純粋な規則。
package com.androidharness.app.agent

/**
 * 12/29 利用者「難易度を推定するべき」「強さの評価も難易度と合格率両方見るべき」。
 * 始める前に分かる手がかりだけで見積もる（モデルは呼ばない）。12/28 の記録で差がはっきり出ていたもの：
 * ・渡された作業（利用者・外から）は 1 回目の合格 19%、自分で作った作業は 53%。
 * ・前の回で失敗・中断した（やり直し）作業。
 * ・コードの作業・確認の項目が多い作業。
 */
object TaskDifficulty {
    const val EASY = 1
    const val NORMAL = 2
    const val HARD = 3
    const val MANY_CHECKS = 4

    fun estimate(own: Boolean, category: String, checks: Int, priorAttempts: Int): Int {
        var s = 0
        if (!own) s += 3 // 渡された作業は 1 回目の合格 19%：それだけで難しい
        if (priorAttempts > 0) s += 2
        if (category == "CODE") s += 1
        if (checks >= MANY_CHECKS) s += 1
        return when { s >= 3 -> HARD; s >= 1 -> NORMAL; else -> EASY }
    }

    /** 確認の方法に書かれた項目の数（空でない行）。 */
    fun checks(verificationMethod: String?): Int = verificationMethod.orEmpty().lines().count { it.isNotBlank() }

    /**
     * 終わった作業の難しさ（強さを測るため）。確認の項目の数は経験に残っていないので 0 とし、
     * やり直しは「再開・やり直しの回数が 1 以上」で数える。
     */
    fun ofPast(own: Boolean, category: String, attempts: Int): Int = estimate(own, category, 0, attempts)

    /** 1 件の結果の点：1 回目の確認で合格 1.0・やり直して合格 0.6・失敗 0。 */
    fun score(success: Boolean, firstPass: Boolean): Double = if (!success) 0.0 else if (firstPass) 1.0 else 0.6
}
