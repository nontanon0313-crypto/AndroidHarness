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
            cur["items"]?.jsonArray?.map { it.jsonObject }?.takeIf { it.isNotEmpty() }?.let { items ->
                append("この段階の作業（中期目標はこのどれかの「変わること」を進めるものだけ。purpose に作業の番号を書く）：\n")
                items.forEach { append("- ${s(it, "id")} ${s(it, "name")}：変わること＝${s(it, "change")}（目安 ${s(it, "target")}）\n") }
            }
            if ((s(cur, "no").toIntOrNull() ?: 0) in 2..4) append(selfPatchBrief())
            next?.let { append("次の段階 ${s(it, "no")}「${s(it, "name")}」：${s(it, "state")}。\n") }
            append("新しい中期目標（level=MID）は、今の段階の「終わったときの状態」に近づけるものだけにする。purpose は次の形で書く（無いものは受け付けない）：\n" +
                "  段階${s(cur, "no")}：（1 文）。変わること：（ハーネス本体・仮想世界・段階の数字のどれが、どう変わるか）。確かめ方：（どの数字・記録で確かめるか）。\n" +
                "作業場所に道具や関数を作るだけで、ハーネス本体の動き・仮想世界・段階の数字のどれにもつながらないもの（例：汎用の CSV 合計関数、汎用のテスト枠組み）は出さない。" +
                "練習の目標にするなら、どの失敗の種類（例：Permission denied・ファイルが無い）を何件から何件に減らすための練習かを「変わること」に書く。" +
                "最近完了した中期目標と同じ方向（同じ枠組み・同じ関数の作り直し）は出さない。次の段階の準備は、今の段階を妨げない範囲で 1 件まで。\n\n")
        }
    }.getOrNull()

    /**
     * 段階 2-1c-1（12/30）：Claude が試しの作業を置かなくても、作業探しが自分のコードを直す作業を出せるよう、書き方と決まりを渡す。
     * 決まりは道具の側（SelfPatchRules）でも当てるので、ここは断られない作業を出させるための説明。
     */
    fun selfPatchBrief(): String =
        "自分を直す作業：作業場所の self/ はハーネス本体の main の写し。この段階の中期目標の下の作業（level=SHORT）として、" +
            "self/ の中のハーネスのコードを直し propose_self_patch で提案（main には入らない）を出す作業を出してよい。" +
            "その作業の purpose は「${SelfPatchTool.MARKER}」で始め、直す失敗や遅さ（例：確認の不合格の種類・中断の理由）と、変わること：・確かめ方：を書く。" +
            "直すのは self/ の下だけ・${SelfPatchRules.MAX_LINES} 行 ${SelfPatchRules.MAX_FILES} ファイルまで・安全の仕組み（executor/・AndroidManifest.xml・WorkspaceToolRouting.kt・GitTools.kt・承認・インストール・.github/workflows/）と" +
            "測る仕組み（評価・違和感・効率の記録）のファイルは直さない。self/.harness-self.json は書かない。" +
            "確認（checks）は self/ の直したファイルの中身で確かめ、completion に「propose_self_patch を呼んだこと」を入れる。\n"

    /** 中期目標の目的に「変わること」と「確かめ方」が書かれているか。純粋（試験用）。 */
    fun statesChange(purpose: String): Boolean = Regex("変わること[：:]\\s*\\S{4,}").containsMatchIn(purpose) && Regex("確かめ方[：:]\\s*\\S{4,}").containsMatchIn(purpose)

    /** 別の欄の change・verify を purpose に足す（purpose に既に書いてあれば足さない）。純粋（試験用）。 */
    fun withChange(purpose: String, change: String, verify: String): String {
        if (statesChange(purpose)) return purpose
        val add = buildString {
            if (change.isNotBlank() && !Regex("変わること[：:]").containsMatchIn(purpose)) append("変わること：").append(change.removePrefix("変わること：").removePrefix("変わること:").trim()).append("。")
            if (verify.isNotBlank() && !Regex("確かめ方[：:]").containsMatchIn(purpose)) append("確かめ方：").append(verify.removePrefix("確かめ方：").removePrefix("確かめ方:").trim()).append("。")
        }
        return if (add.isEmpty()) purpose else (purpose.trimEnd() + (if (purpose.isBlank()) "" else " ") + add)
    }

    fun brief(c: Context): String? = runCatching { c.assets.open("product/stages.json").use { String(it.readBytes()) } }.getOrNull()?.let { brief(it) }
}
