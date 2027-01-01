package com.androidharness.app.tools

/**
 * 分けた実行用アプリの中では /tmp を使えない（書けない・見ても何も無い）。命令に /tmp があれば実行前に断り、使う場所を伝える。
 * /data/local/tmp/androidharness-scratch のような「…/tmp/…」の途中一致は対象外。
 */
object TmpGuard {
    private val TMP = Regex("""(^|[\s'"=:(<>|;&`])/tmp(/|$|[\s'"):;|&`])""")

    fun reason(command: String): String? = if (!TMP.containsMatchIn(command)) null else
        "この作業場所（分けた実行用アプリ）では /tmp は使えません（書けず、中身もありません）。" +
            "一時ファイルは作業場所の .harness-scratch/ を使ってください。例：mkdir -p .harness-scratch && export TMPDIR=\"\$PWD/.harness-scratch\"。" +
            "/tmp を確かめ直す必要はありません。"
}
