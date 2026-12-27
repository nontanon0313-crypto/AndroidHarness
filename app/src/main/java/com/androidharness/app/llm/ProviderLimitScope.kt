// 役割：提供元の上限が「キー（アカウント）全体で共有」か「モデルごと」かを、公式の説明で分かるものだけ決める（振り分けで使う）。
package com.androidharness.app.llm

/**
 * 12/27 利用者「公式調べて分かるものだけ記録すれば」：12/27 に各社の公式の説明で確かめた上限のかかり方。
 * ・共有：OpenRouter の無料モデル（:free）はアカウント全体で毎分 20 回・1 日 50 回（購入額で 1,000 回）を全部の無料モデルで共有。
 *         Cloudflare Workers AI は 1 日 10,000 Neurons を全部のモデルで共有。
 * ・モデルごと：Gemini はプロジェクトごと・モデルごと。Groq は組織ごと・モデルごと。
 * ・それ以外（Nvidia・ハーネス経由・カスタムエンドポイント）は公式で分からないので「不明」（今までどおりモデルごとに散らす。
 *   ModelCooldown の limitShared・limitSeparate の記録で判断する）。
 */
object ProviderLimitScope {
    enum class Scope { SHARED, PER_MODEL, UNKNOWN }

    fun of(baseUrl: String, type: ProviderType? = null): Scope {
        val u = baseUrl.lowercase()
        return when {
            "openrouter.ai" in u -> Scope.SHARED
            "api.cloudflare.com" in u || "workers.ai" in u || "/ai/run" in u -> Scope.SHARED
            "generativelanguage.googleapis.com" in u || type == ProviderType.GEMINI -> Scope.PER_MODEL
            "api.groq.com" in u -> Scope.PER_MODEL
            else -> Scope.UNKNOWN
        }
    }
}
