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

    private val RUNNERS = setOf("python", "python3", "bash", "sh", "unittest", "pytest")
    private val SCRIPT = Regex("""^[A-Za-z0-9_][A-Za-z0-9_./-]*\.(py|sh)$""")
    private val MODULE = Regex("""^[a-z_][a-z0-9_]*(\.[a-z_][a-z0-9_]*)*$""")

    /**
     * 12/28 22:32：確認の命令（command）が作業場所の一番上で直接動かすファイル（相対パス・最大 5 件）。
     * 「python3 x.py」「python3 -m unittest tests/test_x.py」「unittest tests.test_x」「pytest -q tests/test_x.py」など。
     * 場所を変える命令（cd・pushd）を含むときは見ない。確認の不合格「読み込むモジュール・ファイルが無い」の
     * 「No module named 'tests/test_x'」は、命令の名前のファイルがその場所に無かったもの。
     */
    fun commandFiles(command: String?): List<String> {
        val c = command?.trim().orEmpty()
        if (c.isEmpty() || Regex("""(^|[;&|(]\s*)(cd|pushd)\s""").containsMatchIn(c)) return emptyList()
        val tokens = c.split(Regex("""[\s;&|]+""")).map { it.trim('"', '\'') }.filter { it.isNotEmpty() }
        val out = LinkedHashSet<String>()
        for ((i, raw) in tokens.withIndex()) {
            var j = i - 1
            while (j >= 0 && tokens[j].startsWith("-") && tokens[j] != "-c" && tokens[j] != "-m") j--
            val prev = tokens.getOrNull(j)?.substringAfterLast('/') ?: continue
            if (prev !in RUNNERS) continue
            val t = raw.substringBefore("::").removePrefix("./")
            if (".." in t || t.startsWith("/")) continue
            when {
                SCRIPT.matches(t) -> out += t
                prev == "unittest" && t != "discover" && MODULE.matches(t) -> out += t.replace('.', '/') + ".py"
            }
        }
        return out.take(5).toList()
    }

    /** モデルに渡す促しの文。 */
    fun message(paths: List<String>): String =
        "まだ終えないでください。この作業の完了の確認が見る次のファイルが、作業場所にまだありません：\n" +
            paths.joinToString("\n") { "- $it" } +
            "\nこの名前・この場所（作業場所の一番上からの相対パス）で作ってから終えてください。" +
            "別の場所や別の名前で作った場合は、この場所に置き直してください。"
}
