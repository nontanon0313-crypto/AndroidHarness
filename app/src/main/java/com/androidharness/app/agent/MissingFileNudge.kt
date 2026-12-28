package com.androidharness.app.agent

/**
 * 作業のモデルが「終わった」と答えたとき、確認が見るファイルがまだ作業場所に無ければ、1 回だけ作るよう促す（12/28）。
 * 確認の判定は変えない（判定は従来どおり実行の後に別に行う）。確認の不合格「作るはずのファイルが無い」のうち
 * どこにも無かった（verifyMissingNowhere 58 回）を、確認の前に減らすためのもの。
 */
object MissingFileNudge {
    /** 1 回の実行で促す回数の上限。 */
    const val MAX = 1

    private val FILE_TYPES = setOf(CompletionVerifier.FILE_EXISTS, CompletionVerifier.FILE_CONTAINS, CompletionVerifier.FILE_LINE_EQUALS)

    /** 確認が見るファイル（type と path の組）のうち、[exists] が false のもの（重なりは除く・最大 10 件）。 */
    fun missing(checks: List<Pair<String, String?>>, exists: (String) -> Boolean): List<String> =
        checks.asSequence()
            .filter { it.first in FILE_TYPES }
            .mapNotNull { it.second?.trim()?.takeIf { p -> p.isNotEmpty() } }
            .distinct()
            .filterNot { p -> runCatching { exists(p) }.getOrDefault(true) }
            .take(10)
            .toList()

    /** モデルに渡す促しの文。 */
    fun message(paths: List<String>): String =
        "まだ終えないでください。この作業の完了の確認が見る次のファイルが、作業場所にまだありません：\n" +
            paths.joinToString("\n") { "- $it" } +
            "\nこの名前・この場所（作業場所の一番上からの相対パス）で作ってから終えてください。" +
            "別の場所や別の名前で作った場合は、この場所に置き直してください。"
}
