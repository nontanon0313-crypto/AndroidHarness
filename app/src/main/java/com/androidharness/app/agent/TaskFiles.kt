package com.androidharness.app.agent

import com.androidharness.app.data.db.WorkTaskEntity

/**
 * 作業が作る・直すファイルの見積もり（12/22：同じファイルを直す作業を同時に始めないため）。
 * 完了の確認の対象（file_exists・file_contains・file_line_equals の path）と、題名に書かれたファイル名を使う。
 * 目的の文や確認の命令に出るファイルは読むだけのことが多いので含めない。比べるのはファイル名（フォルダを除く）で、
 * 書き方の違い（world.py と world/world.py）でも重なりとみなす（取りこぼすより、少し待つ方を選ぶ）。
 */
object TaskFiles {
    private val FILE = Regex("""[\w./-]*[\w-]+\.(py|sh|md|json|txt|csv|kt|kts|java|js|ts|yaml|yml|toml|cfg|ini|html|css|sql)\b""")

    fun of(task: WorkTaskEntity): Set<String> {
        val spec = CompletionVerifier.parse(task.verificationMethod)
        val fromChecks = spec?.checks.orEmpty().filter { it.type != CompletionVerifier.COMMAND }.map { it.path }
        return ofParts(fromChecks, task.title)
    }

    /** 確認の対象のパス（command 以外）と題名から、[of] と同じ決まりでファイル名を出す（作業探しの候補を登録する前に使う）。 */
    fun ofParts(checkPaths: List<String>, title: String): Set<String> =
        (checkPaths + FILE.findAll(title).map { it.value }.toList()).mapNotNull { norm(it) }.toSet()

    fun norm(path: String): String? = path.trim().substringAfterLast('/').lowercase().takeIf { it.isNotBlank() && '.' in it }
}
