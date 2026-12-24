package com.androidharness.app.agent

import android.content.Context

/**
 * 直らない検証の不合格を何度も再開しないための判定（12/22 利用者の指摘：作業の繰り返し・/tmp を何度も見に行く）。
 * 実測：確認の命令が /tmp に書こうとして PermissionError になる作業が、同じ不合格のまま 3 回再開されていた。
 * 判定は「打ち切るかどうか」だけで、合格・不合格そのものは変えない（検証の改ざんにならない）。
 */
object VerifyRepeat {
    /** 同じ不合格がこの回数続いたら打ち切る。 */
    const val SAME_LIMIT = 2

    private val CMD_TMP = Regex("""コマンド「[^」]*/tmp""")
    private val DENIED = Regex("""Permission denied|PermissionError|Read-only file system""")

    /**
     * 確認の命令そのものが、この環境では動かない（作業をいくら直しても合格しない）。
     * 命令が /tmp を使い、かつ書けない誤りが出たときだけ（作業のプログラムが /tmp を使うのは作業側で直せるので含めない）。
     */
    fun envBroken(summary: String): Boolean = CMD_TMP.containsMatchIn(summary) && DENIED.containsMatchIn(summary)

    private val INFRA = Regex("""作業場所の写しに失敗しました: (実行用アプリが応答しません|作業場所が大きすぎます)|確認用アプリが応答しませんでした""")

    /**
     * 確認そのものが実行用・確認用アプリの応答待ちで動かなかった（作業の誤りではない）。
     * 12/24 実測：auto-58a4b33a・auto-d33a4d7d が「作業場所の写しに失敗しました: 実行用アプリが応答しません（read …）」で不合格になった。
     * 共有の作業場所がほかの作業の一時的な複製（pushwork・push-repo、各 34MB）で写しの上限を超えたのも同じ扱い
     * （12/24 06:35 auto-66a1ffdc ほか 4 件・09:30 auto-63510467・auto-62ed5e1d）。その作業の出来とは関係が無い。
     */
    fun infraUnavailable(summary: String): Boolean = INFRA.containsMatchIn(summary)

    /** 数字・パスの揺れを落とした不合格の指紋。 */
    fun fingerprint(summary: String): String = summary.replace(Regex("[0-9]+"), "#").replace(Regex("\\s+"), " ").take(400)

    private fun prefs(c: Context) = c.getSharedPreferences("verify_repeat", Context.MODE_PRIVATE)

    /** 打ち切るなら理由、続けるなら null。呼ぶたびに記録する（1 回の検証につき 1 回だけ呼ぶ）。 */
    fun stop(c: Context, taskId: String, summary: String): String? {
        val p = prefs(c)
        val fp = fingerprint(summary).hashCode().toString()
        val n = if (p.getString("fp_$taskId", null) == fp) p.getInt("n_$taskId", 0) + 1 else 1
        p.edit().putString("fp_$taskId", fp).putInt("n_$taskId", n).apply()
        return decide(summary, n)
    }

    /** 純粋な判定（試験用）。n は同じ不合格が続いた回数。 */
    fun decide(summary: String, n: Int): String? = when {
        envBroken(summary) -> "確認の命令がこの環境では動かない（/tmp などに書けない）"
        n >= SAME_LIMIT -> "同じ不合格が $n 回続いた"
        else -> null
    }

    fun clear(c: Context, taskId: String) { prefs(c).edit().remove("fp_$taskId").remove("n_$taskId").apply() }
}
