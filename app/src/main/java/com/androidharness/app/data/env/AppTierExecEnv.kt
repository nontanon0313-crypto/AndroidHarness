package com.androidharness.app.data.env

/**
 * 実行用・確認用アプリ（別のアプリの利用者 ID）へ渡す道具一式の環境変数のうち、termux-exec が
 * 「アプリの領域のファイルだから linker 経由で動かす」と判断するための場所を、渡し先の filesDir から決める。
 * これが無いと termux-exec は自分のアプリの場所と分からず直接 exec し、W^X で Permission denied になる
 * （12/28 確認の不合格の 1 番目「実行の権限が無い」47 回：python の subprocess・bash -c の中の python3・mkdir）。
 */
internal object AppTierExecEnv {
    private val FILES_DIR = Regex("^/data/(user/\\d+|data)/([A-Za-z0-9_.]+)/files/?$")

    /** [filesDir] がアプリの filesDir なら、TERMUX_APP__DATA_DIR と TERMUX_APP__LEGACY_DATA_DIR を返す。違えば空。 */
    fun vars(filesDir: String): Map<String, String> {
        val m = FILES_DIR.matchEntire(filesDir) ?: return emptyMap()
        val pkg = m.groupValues[2]
        return mapOf(
            "TERMUX_APP__DATA_DIR" to filesDir.trimEnd('/').removeSuffix("/files"),
            "TERMUX_APP__LEGACY_DATA_DIR" to "/data/data/$pkg",
        )
    }
}
