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
 */
@Serializable
data class TaskVerificationCheck(
    val type: String,
    val path: String,
    val text: String? = null,
    val line: Int? = null,
)

/** 検証結果。[details] は check ごとの結果（失敗理由を含む）。 */
data class TaskVerificationResult(val passed: Boolean, val details: List<String>) {
    fun summary(): String = details.joinToString(" / ")
}

object CompletionVerifier {
    const val FILE_EXISTS = "file_exists"
    const val FILE_CONTAINS = "file_contains"
    const val FILE_LINE_EQUALS = "file_line_equals"

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 検証仕様を読み取る。JSON でない（自由記述の）場合や check が 1 件もない場合は null。
     * null のタスクはプログラムで完了を確かめられないため、自動では「完了」にしない。
     */
    fun parse(raw: String?): TaskVerificationSpec? {
        val text = raw?.trim().orEmpty()
        if (!text.startsWith("{")) return null
        return runCatching { json.decodeFromString(TaskVerificationSpec.serializer(), text) }
            .getOrNull()
            ?.takeIf { it.checks.isNotEmpty() }
    }

    /**
     * 検証仕様を実行する。[readFile] は相対パスのファイル内容を返す（存在しない・読めない場合は null）。
     * 未知の type や必須項目の欠けた check は不合格として扱う。
     */
    fun verify(spec: TaskVerificationSpec, readFile: (String) -> String?): TaskVerificationResult {
        val details = spec.checks.map { check -> check.path to evaluate(check, readFile) }
        return TaskVerificationResult(
            passed = details.all { it.second == null },
            details = details.map { (path, failure) -> if (failure == null) "合格: $path" else "不合格: $path（$failure）" },
        )
    }

    /** 不合格の理由。合格なら null。 */
    private fun evaluate(check: TaskVerificationCheck, readFile: (String) -> String?): String? {
        val content = runCatching { readFile(check.path) }.getOrNull()
        return when (check.type) {
            FILE_EXISTS -> if (content == null) "ファイルがありません" else null
            FILE_CONTAINS -> when {
                check.text.isNullOrEmpty() -> "text が指定されていません"
                content == null -> "ファイルがありません"
                !content.contains(check.text) -> "「${check.text}」を含みません"
                else -> null
            }
            FILE_LINE_EQUALS -> {
                val line = check.line
                when {
                    check.text == null || line == null || line < 1 -> "line と text が指定されていません"
                    content == null -> "ファイルがありません"
                    else -> {
                        val actual = content.lines().getOrNull(line - 1)?.trimEnd()
                        if (actual == check.text) null else "${line} 行目が「${actual ?: "（行なし）"}」です"
                    }
                }
            }
            else -> "未対応の確認方法です: ${check.type}"
        }
    }

    /** 本番用: ワークスペースからファイルを読む。外部へのパス・ディレクトリ・読めないファイルは null。 */
    fun workspaceReader(workspace: WorkspaceFs): (String) -> String? = { path ->
        runCatching {
            val node = workspace.resolve(path)
            if (node.exists && node.isFile) node.readText() else null
        }.getOrNull()
    }

    /** 再開プロンプトに載せる、人が読める形の検証仕様。 */
    fun describe(spec: TaskVerificationSpec): String = spec.checks.joinToString("\n") { c ->
        when (c.type) {
            FILE_EXISTS -> "- ${c.path} が存在する"
            FILE_CONTAINS -> "- ${c.path} に「${c.text}」が含まれる"
            FILE_LINE_EQUALS -> "- ${c.path} の ${c.line} 行目が「${c.text}」と一致する"
            else -> "- ${c.path}（未対応の確認方法: ${c.type}）"
        }
    }
}
