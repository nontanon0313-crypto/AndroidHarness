package com.androidharness.app.agent

// 作業の最後の返事に書かれた日付と「確定した事実」の今の日時（年）の食い違いを、モデルを使わずに数える（DETERMINISTIC_PLAN.md 段階 4 の子 3 の記録の部分）。
// 動作は変えない（差し戻さない）。区切りを入れた作業と対照群で食い違いの割合を比べ、悪ければ差し戻しを検討する。

import java.time.Instant
import java.time.ZoneId

object FactsMismatch {
    /** 完了した回で返事を調べた回数（区切りあり・対照群）。 */
    const val CHECKED_GIVEN = "factsCheckedGiven"
    const val CHECKED_CONTROL = "factsCheckedControl"
    /** そのうち、今の年と違う年の日付を書いた回（区切りあり・対照群）。 */
    const val MISMATCH_GIVEN = "factsMismatchGiven"
    const val MISMATCH_CONTROL = "factsMismatchControl"

    // 2026-12-27・2026/12/27・2026年12月27日 の形だけ（年だけ・年月だけは歴史の話と区別できないので数えない）。
    private val DATE = Regex("""(?<![0-9])((?:19|20)[0-9]{2})(?:[-/](?:0?[1-9]|1[0-2])[-/](?:0?[1-9]|[12][0-9]|3[01])|年(?:0?[1-9]|1[0-2])月(?:0?[1-9]|[12][0-9]|3[01])日)(?![0-9])""")

    /** 返事の中の日付のうち、今の年と違う年のもの（純粋な関数。試験用）。最大 5 件。 */
    fun mismatchedDates(text: String, currentYear: Int): List<String> =
        DATE.findAll(text).filter { it.groupValues[1].toInt() != currentYear }.map { it.value }.distinct().take(5).toList()

    fun currentYear(nowMillis: Long): Int = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.of("Asia/Tokyo")).year

    /** 作業の回が完了したときに 1 回だけ呼ぶ。返事が空なら数えない。 */
    fun record(taskId: String, finalText: String?, nowMillis: Long) {
        runCatching {
            val text = finalText?.takeIf { it.isNotBlank() } ?: return
            val control = ConfirmedFacts.isControl(taskId)
            com.androidharness.app.automation.FeatureUsage.hit(if (control) CHECKED_CONTROL else CHECKED_GIVEN)
            if (mismatchedDates(text, currentYear(nowMillis)).isNotEmpty()) {
                com.androidharness.app.automation.FeatureUsage.hit(if (control) MISMATCH_CONTROL else MISMATCH_GIVEN)
            }
        }
    }
}
