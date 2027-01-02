package com.androidharness.app.agent

// 作業の指示に入れる「確定した事実」の区切りを作る（DETERMINISTIC_PLAN.md 段階 4 の子 2）。
// 題名・目的を QuestionTriage で振り分け、確かめ済みの値（今の日時・登録済みの定義）だけを入れる。推測は入れない。

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object ConfirmedFacts {
    const val HEADER = "確定した事実（確かめ済みの値。この区切りの中の値は変えずに使い、食い違う値を書かない）:"

    data class Result(
        /** 題名・目的の振り分けの段（記録用）。 */
        val stage: QuestionTriage.Stage,
        /** 指示に入れる文。対照群では空。 */
        val block: String,
        val control: Boolean,
    )

    /**
     * 作業ごとの対照群（4 件に 1 件は区切りを入れない）。定義・知識の対照群とは別の割り当てにして、効果が混ざらないようにする。
     */
    fun isControl(taskId: String): Boolean = Math.floorMod(("facts-" + taskId).hashCode(), 4) == 0

    private val JST: ZoneId = ZoneId.of("Asia/Tokyo")
    private val FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd（E） HH:mm", Locale.JAPANESE)

    /** 日時を作業の始めに留めておく長さ。これより古くなったら今の時刻に替える（日付が大きくずれないように）。 */
    const val PIN_MILLIS: Long = 6L * 60 * 60 * 1000

    /**
     * 01/02 E-2a-2f：指示文の「今の日時」を 1 分ごとに変えると、提供元の先頭の使い回しが毎手こわれる
     * （01/02 の CORE で変わった最初の行 443 回のうち 320 回が日時の行）。作業ごとに最初に組み立てた時刻へ留め、
     * [PIN_MILLIS] を過ぎたときだけ今の時刻に替える。
     */
    fun pinnedNow(firstMillis: Long?, nowMillis: Long): Long =
        if (firstMillis == null || nowMillis - firstMillis > PIN_MILLIS || nowMillis < firstMillis) nowMillis else firstMillis

    fun nowLine(nowMillis: Long): String = "- 今の日時（JST）：" + FORMAT.format(Instant.ofEpochMilli(nowMillis).atZone(JST))

    /**
     * @param definitionsBrief Definitions.briefForTask の結果（空でもよい）。見出しを外して区切りの中に入れる。
     */
    fun forTask(taskId: String, title: String, purpose: String?, definitionsBrief: String, nowMillis: Long): Result {
        val stage = QuestionTriage.triage(title + "\n" + purpose.orEmpty()).stage
        if (isControl(taskId)) return Result(stage, "", control = true)
        val lines = mutableListOf(nowLine(nowMillis))
        definitionsBrief.lineSequence().map { it.trimEnd() }.filter { it.startsWith("- ") }.forEach { lines.add(it) }
        return Result(stage, HEADER + "\n" + lines.joinToString("\n") + "\n", control = false)
    }
}
