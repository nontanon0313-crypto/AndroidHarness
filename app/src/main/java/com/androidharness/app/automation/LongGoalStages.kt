// 役割：長期目標までの段階（assets/product/stages.json）を読み、作業探しに「今の段階と、終わったときの状態」を渡す。中期目標はその段階に近づけるものだけにさせる。
package com.androidharness.app.automation

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 12/29 利用者「中期目標より上の階層に長期目標があるはず。長期目標から見ると、中期目標を全て完了するとどんな状態になっているのかが提示されていない」
 * 「OK（段階の案）」。段階の中身と今どの段階かは stages.json が正本（毎時の定期点検が、確かめ方の数字で次の段階へ進める）。
 */
object LongGoalStages {
    /** 今の段階（status が「進行中」）を作業探し用の文にする。純粋（試験用）。 */
    fun brief(json: String): String? = runCatching {
        val root = Json.parseToJsonElement(json).jsonObject
        val st = root["stages"]!!.jsonArray.map { it.jsonObject }
        val cur = st.firstOrNull { it["status"]?.jsonPrimitive?.content == "進行中" } ?: return null
        fun s(o: kotlinx.serialization.json.JsonObject, k: String) = o[k]?.jsonPrimitive?.content.orEmpty()
        val next = st.firstOrNull { (it["no"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0) == (s(cur, "no").toIntOrNull() ?: 0) + 1 }
        buildString {
            append("# 長期目標までの今の段階\n段階 ${s(cur, "no")}「${s(cur, "name")}」：終わったときの状態＝${s(cur, "state")}。確かめ方＝${s(cur, "check")}。\n")
            next?.let { append("次の段階 ${s(it, "no")}「${s(it, "name")}」：${s(it, "state")}。\n") }
            append("新しい中期目標（level=MID）は、今の段階の「終わったときの状態」に近づけるものだけにし、purpose の最初に「段階${s(cur, "no")}：どの状態にどう近づけるか」を 1 文で書く。" +
                "次の段階の準備は、今の段階を妨げない範囲で 1 件まで。どの段階にも当たらない中期目標は出さない。\n\n")
        }
    }.getOrNull()

    fun brief(c: Context): String? = runCatching { c.assets.open("product/stages.json").use { String(it.readBytes()) } }.getOrNull()?.let { brief(it) }
}
