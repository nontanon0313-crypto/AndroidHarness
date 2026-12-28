// 役割：提供元の上限が「キー（アカウント）全体で共有」か「モデルごと」かを、公式の説明で分かるものだけ決める（振り分けで使う）。
package com.androidharness.app.llm

/**
 * 12/27 利用者「公式調べて分かるものだけ記録すれば」：12/27 に各社の公式の説明で確かめた上限のかかり方。
 * ・共有：OpenRouter の無料モデル（:free）はアカウント全体で毎分 20 回・1 日 50 回（購入額で 1,000 回）を全部の無料モデルで共有。
 *         Cloudflare Workers AI は 1 日 10,000 Neurons を全部のモデルで共有。
 * ・モデルごと：Gemini はプロジェクトごと・モデルごと。Groq は組織ごと・モデルごと。
 * ・それ以外（Nvidia・ハーネス経由・カスタムエンドポイント）は公式で分からないので「不明」（今までどおりモデルごとに散らす。
 *   ModelCooldown の limitShared・limitSeparate の記録で判断する）。
 * ・12/29 08:32 定期点検：記録で判断した共有（別のモデルの上限から 5 分以内に続けて上限になった回が、別のモデルが休む間に
 *   返事を返した回の 5 倍以上・20 回以上）：requesty（176 対 21）・tokenharbor（107 対 0）・orcarouter（35 対 5）・unorouter（22 対 0）。
 *   Nvidia（297 対 415）・ハーネス経由（16 対 9）・agnes（17 対 9）は共有と言えないので不明のまま。
 */
object ProviderLimitScope {
    enum class Scope { SHARED, PER_MODEL, UNKNOWN }

    /** 公式では分からないが、記録（limitShared・limitSeparate）で共有と判断したホスト。 */
    private val RECORDED_SHARED = listOf("router.requesty.ai", "tokenharbor.ai", "api.orcarouter.ai", "api.unorouter.com")

    fun of(baseUrl: String, type: ProviderType? = null): Scope {
        val u = baseUrl.lowercase()
        return when {
            "openrouter.ai" in u -> Scope.SHARED
            "api.cloudflare.com" in u || "workers.ai" in u || "/ai/run" in u -> Scope.SHARED
            "generativelanguage.googleapis.com" in u || type == ProviderType.GEMINI -> Scope.PER_MODEL
            "api.groq.com" in u -> Scope.PER_MODEL
            RECORDED_SHARED.any { it in u } -> Scope.SHARED
            else -> Scope.UNKNOWN
        }
    }
}
