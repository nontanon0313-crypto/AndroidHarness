package com.androidharness.app.agent

import com.androidharness.app.workspace.WorkspaceFs
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * タスクの完了条件をプログラムで確かめるための検証仕様（T2-1）。
 *
 * `work_tasks.verificationMethod` に JSON で保存する。例:
 * ```
 * {"checks":[{"type":"file_line_equals","path":"resume_check.txt","line":1,"text":"RESUME-OK"}],
 *  "requiredReads":["AGENTS.md"]}
 * ```
 * すべての check が合格したときだけタスクを「完了」にする。モデルの自己申告では完了にしない。
 */
@Serializable
data class TaskVerificationSpec(
    val checks: List<TaskVerificationCheck>,
    /**
     * 作業を始める前に必ず読む資料（ワークスペースからの相対パス）。
     * すべて read_file で読むまで、読み取り以外のツール実行をプログラムが拒否する（T3-3 / B-7）。
     */
    val requiredReads: List<String> = emptyList(),
)

/**
 * 1 件の確認項目。path はタスクを実行したワークスペースからの相対パス。
 *
 * - `file_exists`: ファイルが存在する
 * - `file_contains`: ファイルの内容に [text] を含む
 * - `file_line_equals`: ファイルの [line] 行目（1 始まり、行末空白を除く）が [text] と一致する
 * - `command`: ワークスペースで [command] を実行し、終了コードが 0 で、[text] があれば出力にそれを含む（T2-4）。
 *   ファイルがあるかではなく、要件どおりに動くかを確かめるために使う（例: DB の値と出力を突き合わせて
 *   食い違いが 0 件なら OK と出すスクリプト）。[text] は改行や引用符を含まない短い語にする。
 */
@Serializable
data class TaskVerificationCheck(
    val type: String,
    val path: String = "",
    val text: String? = null,
    val line: Int? = null,
    val command: String? = null,
)

/** 検証用コマンドの実行結果。[output] は終了コードと標準出力・標準エラーを含む表示用の文字列。 */
data class VerificationCommandRun(val ok: Boolean, val output: String)

/** 検証結果。[details] は check ごとの結果（失敗理由を含む）。 */
data class TaskVerificationResult(val passed: Boolean, val details: List<String>) {
    fun summary(): String = details.joinToString(" / ")
}

object CompletionVerifier {
    const val FILE_EXISTS = "file_exists"
    const val FILE_CONTAINS = "file_contains"
    const val FILE_LINE_EQUALS = "file_line_equals"
    const val COMMAND = "command"
    private const val COMMAND_OUTPUT_TAIL = 300

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 検証仕様を読み取る。JSON でない（自由記述の）場合や check が 1 件もない場合は null。
     * null のタスクはプログラムで完了を確かめられないため、自動では「完了」にしない。
     */
    fun parse(raw: String?): TaskVerificationSpec? {
        val text = raw?.trim().orEmpty()
        if (!text.startsWith("{")) return null
        return (runCatching { json.decodeFromString(TaskVerificationSpec.serializer(), text) }.getOrNull()
            // 01/01 23:32 定期点検（E-1h-4）：作業探しの確認に "text": 0・"line": "3" のような型の違う値が入ると、登録は通るのに
            // 実行の後で読めず「検証仕様がない」で失敗していた（auto-68c15b28・34.8 万トークン）。型だけ緩めて読み直す（中身は変えない）。
            ?: runCatching { lenientJson.decodeFromString(TaskVerificationSpec.serializer(), text) }.getOrNull())
            ?.takeIf { it.checks.isNotEmpty() }
    }

    private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /**
     * 検証仕様を実行する。[readFile] は相対パスのファイル内容を返す（存在しない・読めない場合は null）。
     * 未知の type や必須項目の欠けた check は不合格として扱う。
     */
    fun verify(spec: TaskVerificationSpec, readFile: (String) -> String?): TaskVerificationResult =
        verifyWithDirs(spec, readFile) { false }

    /** [verify] に、フォルダかを返す [isDirectory] を足したもの（file_exists はフォルダがあれば合格）。 */
    fun verifyWithDirs(
        spec: TaskVerificationSpec,
        readFile: (String) -> String?,
        isDirectory: (String) -> Boolean,
    ): TaskVerificationResult {
        val details = spec.checks.map { check -> label(check) to evaluate(check, readFile, isDirectory) }
        return TaskVerificationResult(
            passed = details.all { it.second == null },
            details = details.map { (path, failure) -> if (failure == null) "合格: $path" else "不合格: $path（$failure）" },
        )
    }

    /**
     * コマンドの確認（[COMMAND]）も含めて検証する（T2-4）。[runCommand] がなければコマンドの確認は不合格。
     * コマンドは利用者が決めた検証仕様のものだけを、ワークスペースで実行する。
     */
    suspend fun verifyWithCommands(
        spec: TaskVerificationSpec,
        readFile: (String) -> String?,
        runCommand: (suspend (String) -> VerificationCommandRun)?,
    ): TaskVerificationResult = verifyWithCommandsAndDirs(spec, readFile, { false }, runCommand)

    /** [verifyWithCommands] に、フォルダかを返す [isDirectory] を足したもの（file_exists はフォルダがあれば合格）。 */
    suspend fun verifyWithCommandsAndDirs(
        spec: TaskVerificationSpec,
        readFile: (String) -> String?,
        isDirectory: (String) -> Boolean,
        runCommand: (suspend (String) -> VerificationCommandRun)?,
    ): TaskVerificationResult {
        // 12/31 先に効率 E-1e-1：確認用アプリは 1 つずつしか確かめず 1 回 344 秒・列を含めて 1,204 秒かかる（verifyCmdSolo・verifyCmdTime）。
        // ファイルの確認を先に行い、どれかが不合格なら（またはコマンドが 1 つ不合格なら）残りのコマンドは確認用アプリへ頼まない。
        // 不合格であることは変わらない（合格を増やす向きの変更ではない）。頼まなかった数を verifyCmdSkipped に数える。
        val results = arrayOfNulls<String>(spec.checks.size)
        var failed = false
        spec.checks.forEachIndexed { i, check ->
            if (check.type != COMMAND) evaluate(check, readFile, isDirectory).also { results[i] = it; if (it != null) failed = true }
        }
        spec.checks.forEachIndexed { i, check ->
            if (check.type != COMMAND) return@forEachIndexed
            if (failed && runCommand != null && !check.command.isNullOrBlank()) {
                results[i] = SKIPPED_COMMAND
                com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.VERIFY_CMD_SKIPPED)
            } else {
                evaluateCommand(check, runCommand).also { results[i] = it; if (it != null) failed = true }
            }
        }
        val details = spec.checks.mapIndexed { i, check -> label(check) to results[i] }
        return TaskVerificationResult(
            passed = details.all { it.second == null },
            details = details.map { (path, failure) -> if (failure == null) "合格: $path" else "不合格: $path（$failure）" },
        )
    }

    private suspend fun evaluateCommand(
        check: TaskVerificationCheck,
        runCommand: (suspend (String) -> VerificationCommandRun)?,
    ): String? {
        val command = check.command?.trim().orEmpty()
        if (command.isEmpty()) return "command が指定されていません"
        if (runCommand == null) return "コマンドを実行できません"
        val run = runCatching { runCommand(command) }.getOrElse { return "実行に失敗しました: ${it.message.orEmpty().take(200)}" }
        val tail = run.output.takeLast(COMMAND_OUTPUT_TAIL)
        return when {
            !run.ok -> "コマンドが失敗しました: ${executorPathHint(run.output)}${failureKeyLines(run.output, tail)}$tail"
            !check.text.isNullOrEmpty() && !run.output.contains(check.text) -> "出力に「${check.text}」を含みません: $tail"
            else -> null
        }
    }

    /**
     * 失敗したコマンドの出力全体から、どの試験がなぜ落ちたかの要点の行（FAIL:・ERROR:・Ran N tests・FAILED・〜Error: など）を拾い、
     * 末尾 [COMMAND_OUTPUT_TAIL] 字に無いものだけを「要点: … / 末尾: 」の形で返す。判定は変えない（文だけ）。
     * 12/26 goalcheck-e473cc7d：「python3 -m unittest discover -v 2>&1」が 11 回不合格。unittest の結果と要約は stderr に
     * すぐ出るが、試験の中の print（stdout）は終わりにまとめて出るため、末尾 300 字は print と購読者の誤りの記録だけで、
     * 落ちた試験の名前も理由も渡っていなかった。
     */
    internal fun failureKeyLines(output: String, tail: String): String {
        val lines = output.replace("\\r\\n", "\n").replace("\\n", "\n").lines().map { it.trim() }
        val picked = lines.filter { l -> l.isNotEmpty() && l !in tail && KEY_LINE.containsMatchIn(l) }
            .distinct()
            .take(KEY_LINES_MAX)
        if (picked.isEmpty()) return ""
        return "要点: " + picked.joinToString(" / ") { it.take(160) }.take(KEY_LINES_CHARS) + " / 末尾: "
    }

    private val KEY_LINE = Regex(
        "^(FAIL|ERROR): |^Ran \\d+ tests? |^FAILED( |\\(|$)|^OK( \\(|$)|^[A-Za-z_.]*(Error|Exception|Failure)(: |$)|" +
            "^E {2,}|^=+ .*\\b(failed|passed|error|errors)\\b",
    )
    private const val KEY_LINES_MAX = 8
    private const val KEY_LINES_CHARS = 500

    /**
     * 確認用アプリの出力に実行用アプリの道具の場所が出ていれば、直書きを直す案内を返す。
     * 12/23 auto-1147e327・auto-2354d803・auto-70b7aff4：スクリプトに
     * 「/system/bin/linker64 /data/user/0/com.androidharness.executor/…/python3」を書き、
     * 確認用アプリでは「unable to open file」で同じ不合格 2 回→失敗。判定は変えない。
     */
    internal fun executorPathHint(output: String): String =
        if (output.contains(EXECUTOR_FILES)) {
            "（スクリプトに実行用アプリの場所（$EXECUTOR_FILES…）が直書きされています。確認は別の確認用アプリで動き、" +
                "その場所はありません。python3・bash などはコマンド名で呼び、linker64 や道具の絶対パスを書かないでください）"
        } else {
            ""
        }

    private const val EXECUTOR_FILES = "/com.androidharness.executor/files/"

    /** 前の確認が不合格だったので、確認用アプリへ頼まなかったコマンドの不合格の文（E-1e-1）。 */
    const val SKIPPED_COMMAND = "前の確認が不合格のため、このコマンドは実行していません。前の不合格を直すと次の確認で実行します"

    private fun label(check: TaskVerificationCheck): String =
        if (check.type == COMMAND) "コマンド「${check.command.orEmpty().take(60)}」" else check.path

    /** 不合格の理由。合格なら null。 */
    private fun evaluate(
        check: TaskVerificationCheck,
        readFile: (String) -> String?,
        isDirectory: (String) -> Boolean = { false },
    ): String? {
        val content = runCatching { readFile(check.path) }.getOrNull()
        // 12/27：フォルダを作る作業（memory・tests など）の file_exists は、フォルダが読めない（null）ため
        // 必ず「ファイルがありません」で落ち、何度再開しても合格できなかった。フォルダがあれば有るとみなす。
        val dir = content == null && runCatching { isDirectory(check.path) }.getOrDefault(false)
        return when (check.type) {
            FILE_EXISTS -> if (content == null && !dir) "ファイルがありません" else null
            FILE_CONTAINS -> when {
                check.text.isNullOrEmpty() -> "text が指定されていません"
                dir -> "フォルダです（中身を確かめるにはフォルダの中のファイルを指定してください）"
                content == null -> "ファイルがありません"
                !content.contains(check.text) -> "「${check.text}」を含みません"
                else -> null
            }
            FILE_LINE_EQUALS -> {
                val line = check.line
                when {
                    check.text == null || line == null || line < 1 -> "line と text が指定されていません"
                    dir -> "フォルダです（中身を確かめるにはフォルダの中のファイルを指定してください）"
                    content == null -> "ファイルがありません"
                    else -> {
                        val actual = content.lines().getOrNull(line - 1)?.trimEnd()
                        if (actual == check.text) null else "${line} 行目が「${actual ?: "（行なし）"}」です"
                    }
                }
            }
            COMMAND -> "コマンドの確認には実行環境が必要です"
            else -> "未対応の確認方法です: ${check.type}"
        }
    }

    /**
     * 12/26 20:32：確認の不合格の最多「作るはずのファイルが無い」（24h で 42 回）の原因を確かめるため、
     * 「ファイルがありません」で落ちた path と同じ名前のファイルが作業場所の別の場所にあれば、その場所を不合格の文に添える。
     * 別の場所に作った（＝確認が見る場所と違う）のか、まったく作っていないのかを記録で分けられるようにし、
     * 次の再開でモデルが置き場所を直せるようにする。判定は変えない（合格にはしない）。
     * [findByName] はファイル名から作業場所の相対パスの一覧を返す（見つからなければ空）。
     * 戻り値の second は (別の場所にあった数, どこにも無かった数)。
     */
    fun addMissingFileHints(
        result: TaskVerificationResult,
        spec: TaskVerificationSpec,
        findByName: (String) -> List<String>,
    ): Pair<TaskVerificationResult, Pair<Int, Int>> {
        if (result.passed) return result to (0 to 0)
        var found = 0; var none = 0
        val details = result.details.mapIndexed { i, d ->
            val check = spec.checks.getOrNull(i)
            // 01/01 E-3e：確認のコマンドが「No module named 'X'」で落ちたら、作業場所の X.py の場所を添える
            //（確認の不合格 2 番目「読み込むモジュールが無い」：作業が別のフォルダに作ったのかを次の再開で直せるように）。
            if (check != null && check.type == COMMAND) {
                val mod = MODULE_MISSING.find(d)?.groupValues?.get(1)?.substringBefore('.')
                if (mod.isNullOrEmpty()) return@mapIndexed d
                val where = runCatching { findByName("$mod.py") }.getOrDefault(emptyList()).take(3)
                // 数（found・none）はファイルの確認だけに使うので、ここでは数えない
                return@mapIndexed if (where.isEmpty()) d else {
                    d.removeSuffix("）") + "。モジュール $mod の $mod.py は作業場所の " + where.joinToString("・") +
                        " にあります。確認のコマンドが読み込む場所（sys.path・cd 先）に置くか、コマンドが見る場所に合わせてください）"
                }
            }
            if (check == null || !d.endsWith("（ファイルがありません）")) return@mapIndexed d
            val name = check.path.trim().trimEnd('/').substringAfterLast('/')
            if (name.isEmpty()) return@mapIndexed d
            val wanted = check.path.trim().trimStart('.', '/')
            val others = runCatching { findByName(name) }.getOrDefault(emptyList()).filter { it != wanted }.take(3)
            if (others.isEmpty()) { none++; d } else {
                found++
                d.removeSuffix("）") + "。同じ名前のファイルが別の場所にあります：" + others.joinToString("・") +
                    "。確認は「" + check.path + "」を見ます）"
            }
        }
        return TaskVerificationResult(result.passed, details) to (found to none)
    }

    private val MODULE_MISSING = Regex("No module named '([A-Za-z0-9_.]+)'")

    /** 本番用：作業場所から同じ名前のファイルを探す（見る数に上限あり）。 */
    fun workspaceNameFinder(workspace: WorkspaceFs, maxNodes: Int = 5000): (String) -> List<String> = { name ->
        runCatching {
            workspace.walk(".").take(maxNodes).filter { it.isFile && it.name == name }.map { it.relPath }.take(5).toList()
        }.getOrDefault(emptyList())
    }

    /** 本番用: ワークスペースからファイルを読む。外部へのパス・ディレクトリ・読めないファイルは null。 */
    fun workspaceReader(workspace: WorkspaceFs): (String) -> String? = { path ->
        runCatching {
            val node = workspace.resolve(path)
            if (node.exists && node.isFile) node.readText() else null
        }.getOrNull()
    }

    /** 本番用：作業場所の中のフォルダか。外部へのパスは false。 */
    fun workspaceDirChecker(workspace: WorkspaceFs): (String) -> Boolean = { path ->
        runCatching { val node = workspace.resolve(path); node.exists && node.isDirectory }.getOrDefault(false)
    }

    /** file_exists がフォルダで合格した数（12/27 の修正の効果を測る）。 */
    fun dirExistsPasses(spec: TaskVerificationSpec, isDirectory: (String) -> Boolean): Int =
        spec.checks.count { it.type == FILE_EXISTS && runCatching { isDirectory(it.path) }.getOrDefault(false) }

    /** 再開プロンプトに載せる、人が読める形の検証仕様。 */
    fun describe(spec: TaskVerificationSpec): String = spec.checks.joinToString("\n") { c ->
        when (c.type) {
            FILE_EXISTS -> "- ${c.path} が存在する"
            FILE_CONTAINS -> "- ${c.path} に「${c.text}」が含まれる"
            FILE_LINE_EQUALS -> "- ${c.path} の ${c.line} 行目が「${c.text}」と一致する"
            COMMAND -> "- コマンド「${c.command}」が成功する" + (c.text?.let { "（出力に「$it」を含む）" } ?: "")
            else -> "- ${c.path}（未対応の確認方法: ${c.type}）"
        }
    }
}
