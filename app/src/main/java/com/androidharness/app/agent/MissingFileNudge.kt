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

    /** よく使う標準の名前（作業場所に同じ名前のファイルがあっても促さない）。 */
    private val STDLIB = setOf("__future__", "os", "sys", "re", "json", "time", "math", "random", "unittest", "pathlib", "typing",
        "dataclasses", "collections", "itertools", "functools", "datetime", "logging", "subprocess", "tempfile", "shutil", "io",
        "csv", "argparse", "hashlib", "string", "enum", "abc", "copy", "glob", "statistics", "sqlite3", "threading", "uuid",
        "textwrap", "traceback", "contextlib", "inspect", "types", "heapq", "bisect", "pprint", "decimal", "fractions", "queue",
        "signal", "struct", "zlib", "base64", "secrets", "platform", "warnings", "operator", "socket", "pickle", "configparser")

    private val IMPORT = Regex("""^(?:from\s+([A-Za-z_][A-Za-z0-9_]*)[A-Za-z0-9_.]*\s+import\b|import\s+([A-Za-z_][A-Za-z0-9_]*))""", RegexOption.MULTILINE)

    /**
     * 12/29：確認の不合格「読み込むモジュール・ファイルが無い」（24h 58 回・直近 3 時間 27 回）の多くは、試験が別のフォルダの
     * 自前のモジュールを一番上の名前で読み込むもの（ai/safe_log_reader.py を from safe_log_reader import）。
     * 確認の命令が動かす Python のファイルが一番上の行で読み込む名前のうち、読み込める場所（unittest・pytest は作業場所の一番上、
     * どれもファイルのあるフォルダ）に無く、同じ名前の .py が作業場所の別の場所にあるもの（「ファイル → 名前（ある場所）」・最大 5 件）。
     * 標準や外のパッケージは作業場所に同じ名前のファイルが無いので出ない。判定は変えない（促すだけ）。
     */
    fun unresolvedImports(command: String?, read: (String) -> String?, exists: (String) -> Boolean,
                          findByName: (String) -> List<String>): List<String> {
        val c = command.orEmpty()
        val fromTop = Regex("""\b(unittest|pytest)\b""").containsMatchIn(c)
        val out = LinkedHashSet<String>()
        for (f in commandFiles(c).filter { it.endsWith(".py") }) {
            val text = runCatching { read(f) }.getOrNull() ?: continue
            val dir = f.substringBeforeLast('/', "")
            val bases = listOfNotNull(dir, "".takeIf { fromTop }).distinct()
            for (m in IMPORT.findAll(text)) {
                val name = m.groupValues[1].ifEmpty { m.groupValues[2] }
                if (name.isEmpty() || name in STDLIB) continue
                val here = bases.any { b -> val pre = if (b.isEmpty()) "" else "$b/"
                    runCatching { exists("$pre$name.py") || exists("$pre$name") }.getOrDefault(true) }
                if (here) continue
                val elsewhere = runCatching { findByName("$name.py") }.getOrDefault(emptyList()).filter { it.removePrefix("./") != f }
                if (elsewhere.isNotEmpty()) out += "$f → $name（${elsewhere.first().removePrefix("./")} にある）"
            }
        }
        // 12/29 14:32：「python3 -c "import battery_check, token_limit_guard; …"」の中の読み込みも見る（作業場所の一番上で動く）。
        // 中期目標の完了確認 goalcheck-197bd772 が token_limit_guard（ai/ にだけある）で 11 回不合格だった。sys.path を触る命令は見ない。
        for (name in inlineImports(c)) {
            if (runCatching { exists("$name.py") || exists(name) }.getOrDefault(true)) continue
            val elsewhere = runCatching { findByName("$name.py") }.getOrDefault(emptyList())
            if (elsewhere.isNotEmpty()) out += "-c → $name（${elsewhere.first().removePrefix("./")} にある）"
        }
        return out.take(5).toList()
    }

    /** 「python3 -c "…"」の中で一番上の名前で読み込むモジュールの名前（標準を除く）。cd・sys.path・PYTHONPATH を含む命令は空。 */
    fun inlineImports(command: String): List<String> {
        if (Regex("""(^|[;&|(]\s*)(cd|pushd)\s""").containsMatchIn(command) || "sys.path" in command || "PYTHONPATH" in command) return emptyList()
        val code = Regex("""\bpython3?\s+-c\s+(?:"((?:[^"\\]|\\.)*)"|'([^']*)')""").find(command)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
            ?: return emptyList()
        val out = LinkedHashSet<String>()
        for (stmt in code.split(';', '\n').map { it.trim() }) {
            Regex("""^import\s+(.+)$""").find(stmt)?.let { m ->
                m.groupValues[1].split(',').map { it.trim().substringBefore(' ').substringBefore('.') }.forEach { if (it.isNotEmpty()) out += it }
            }
            Regex("""^from\s+([A-Za-z_][A-Za-z0-9_]*)""").find(stmt)?.let { out += it.groupValues[1] }
        }
        return out.filter { Regex("[A-Za-z_][A-Za-z0-9_]*").matches(it) && it !in STDLIB }
    }

    /** 読み込めないモジュールを直すよう促す文。 */
    fun importMessage(command: String, items: List<String>): String =
        "まだ終えないでください。完了の確認は命令「${command.take(120)}」を作業場所の一番上で動かします。" +
            "そのとき次の読み込みが見つからず失敗します：\n" + items.joinToString("\n") { "- $it" } +
            "\n読み込み方を作業場所の一番上から読める形に直す（例：from ai.safe_log_reader import …、必要ならそのフォルダに __init__.py）か、" +
            "ファイルの場所を直してください。" +
            (if (items.any { it.startsWith("-c → ") }) "「-c →」の行は確認の命令そのものの読み込みなので命令は変えず、そのモジュールを作業場所の一番上から読める場所に置いてください（一番上に同じ名前の .py を置き、中で元の場所から読み込むなど）。" else "") +
            "直したら、作業場所の一番上でその命令を動かして通ることを確かめてから終えてください。"

    /** モデルに渡す促しの文。 */
    fun message(paths: List<String>): String =
        "まだ終えないでください。この作業の完了の確認が見る次のファイルが、作業場所にまだありません：\n" +
            paths.joinToString("\n") { "- $it" } +
            "\nこの名前・この場所（作業場所の一番上からの相対パス）で作ってから終えてください。" +
            "別の場所や別の名前で作った場合は、この場所に置き直してください。"

    /**
     * 12/29 16:32：確認の不合格「コマンドは動いたが、期待した出力が出ない」（24h 57 回）の例は、命令は通った（exit 0）が
     * 求める文字列が出ない（「morning」を求めて日本語・「["」を求めて「['」）もの。確認の命令の出力に求める文字列のうち、
     * この作業の道具の結果に一度も出ていないもの（命令と文字列の組・最大 3 件）。判定は変えない（促すだけ）。
     */
    fun unseenOutputs(checks: List<TaskVerificationCheck>, toolOutputs: List<String>): List<Pair<String, String>> =
        checks.asSequence()
            .filter { it.type == CompletionVerifier.COMMAND && !it.text.isNullOrEmpty() && !it.command.isNullOrBlank() }
            .filter { c -> toolOutputs.none { it.contains(c.text!!) } }
            .map { it.command!!.trim() to it.text!! }
            .distinct().take(3).toList()

    /** 出力の文字列を確かめるよう促す文。 */
    fun outputMessage(items: List<Pair<String, String>>): String =
        "まだ終えないでください。完了の確認は次の命令を作業場所の一番上で動かし、出力にその文字列がそのまま" +
            "（大文字・小文字・引用符・記号も同じ）含まれるかを見ます。この作業の中ではまだその文字列が出ていません：\n" +
            items.joinToString("\n") { "- 命令「${it.first.take(160)}」→ 出力に「${it.second.take(120)}」" } +
            "\nその命令を自分で動かして出力を見て、文字列が出るように直してから終えてください（確認の命令は変えないでください）。"
}
