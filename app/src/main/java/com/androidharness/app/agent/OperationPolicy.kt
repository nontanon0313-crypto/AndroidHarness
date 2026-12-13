package com.androidharness.app.agent

/**
 * この改造版の運用で禁止している操作を、ツールの実行前にプログラムで止める（T3-2）。
 *
 * 基本ルールとして AI に伝えるだけでは守られないことがあるため、実行の手前で拒否し、
 * 代わりにどうするかを返す。ShellPolicy（危険なコマンドの禁止）とは別の、運用上の決まり。
 */
object OperationPolicy {

    data class Rule(val id: String, val pattern: Regex, val reason: String)

    /**
     * [name] がコマンドとして実行される位置（先頭、; & | ( 改行の後）にあるときだけ一致する正規表現。
     * 前置きの環境変数の代入・sh/bash/exec/nohup/timeout とパス（./ や dir/）は許す。
     * `ls gradle` や `cat gradle/libs.versions.toml` のような引数としての出現には一致しない。
     */
    private fun commandAt(name: String) = Regex(
        """(?:^|[;&|(\n`]|-c\s+['"]|\(['"])\s*(?:\w+=\S*\s+)*(?:(?:ba)?sh\s+(?:-\w+\s+)*|exec\s+|nohup\s+|env\s+|xargs\s+|command\s+|timeout\s+\S+\s+)*(?:\S*/)?""" +
            name + """(?![\w./-])""",
        RegexOption.IGNORE_CASE,
    )

    /** シェルのコマンドに対する決まり。 */
    val SHELL_RULES = listOf(
        Rule(
            id = "no-device-build",
            pattern = commandAt("""(?:gradlew|gradle)(?:\.bat)?"""),
            reason = "端末での Gradle の実行（ビルド・コンパイル・テスト）は禁止です。時間が 10〜20 分と読めず、" +
                "待つ間に確認コマンドを繰り返して会話が壊れるためです。ビルドとテストは GitHub Actions で行います。" +
                "変更をコミットして push し、結果は ci_build_result で 1 回だけ確認してください（待つなら wait_minutes を使い、確認を繰り返さない）。",
        ),
        Rule(
            id = "no-other-media",
            pattern = commandAt("""(?:rish|shizuku)"""),
            reason = "Shizuku など、ハーネスの外の手段を使いに行くことは禁止です。使えずに作業が続けられなくなるためです。" +
                "この端末の通常の手段でできない場合は、request_user_decision で利用者に判断を仰いでください。",
        ),
    )

    private val SHELL_TOOLS = setOf("shell", "shell_background", "device_owner_shell")

    /** 禁止に当たれば理由を返す。当たらなければ null。 */
    fun denyReason(toolName: String, command: String?): String? {
        if (toolName !in SHELL_TOOLS || command.isNullOrBlank()) return null
        return SHELL_RULES.firstOrNull { it.pattern.containsMatchIn(command) }
            ?.let { "禁止（${it.id}）: ${it.reason}" }
    }
}
