package com.androidharness.app.agent

/**
 * 12/27 フェーズ 12「ソースの地図と構成の方針」の確かめ：作業の中でモデルが write_file で書いたファイルの行数を、
 * 作業の指示の目安（400 行まで・先頭に役割）に照らして featureUsage に数える。動作は変えない（記録だけ）。
 */
object WrittenFileSize {
    const val SOFT_LIMIT = 400
    const val HARD_LIMIT = 800

    /** 行数（末尾の改行は 1 行に数えない）。空なら 0。 */
    fun lineCount(content: String): Int {
        if (content.isEmpty()) return 0
        val n = content.count { it == '\n' }
        return if (content.endsWith("\n")) n else n + 1
    }

    /** 数える種類（書き戻しの featureUsage に出る名前）。 */
    fun keys(content: String): List<String> {
        val lines = lineCount(content)
        val out = mutableListOf(WRITE_FILE)
        if (lines > SOFT_LIMIT) out += WRITE_FILE_OVER_400
        if (lines > HARD_LIMIT) out += WRITE_FILE_OVER_800
        return out
    }

    /** write_file が成功するたびに呼ぶ。 */
    fun record(content: String) {
        runCatching { keys(content).forEach { com.androidharness.app.automation.FeatureUsage.hit(it) } }
    }

    /** write_file で書いた回数。 */
    const val WRITE_FILE = "writeFileLines"
    /** 400 行を超えるファイルを書いた回数。 */
    const val WRITE_FILE_OVER_400 = "writeFileLinesOver400"
    /** 800 行を超えるファイルを書いた回数。 */
    const val WRITE_FILE_OVER_800 = "writeFileLinesOver800"
}
