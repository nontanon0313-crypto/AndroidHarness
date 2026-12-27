# 提供元の上限のかかり方（公式で確かめたものだけ）

12/27 利用者「公式調べて分かるものだけ記録すれば」。振り分け（ModelAssignment）は、上限を共有する提供元の中では強いモデルを選び、モデルごとの提供元では動いている作業の少ないモデルに散らす。コードは `app/src/main/java/com/androidharness/app/llm/ProviderLimitScope.kt`。

| 提供元 | かかり方 | 公式の説明（12/27 確認） |
|---|---|---|
| OpenRouter（:free） | 共有 | 無料モデルはアカウント全体で毎分 20 回・1 日 50 回（10 クレジット以上購入で 1,000 回）。https://openrouter.ai/docs/api/reference/limits ・ https://openrouter.zendesk.com/hc/en-us/articles/39501163636379 |
| Cloudflare Workers AI | 共有（1 日の量） | 無料枠は 1 日 10,000 Neurons を全部のモデルで共有。毎分の回数は作業の種類・モデルごと。https://developers.cloudflare.com/workers-ai/platform/pricing/ ・ https://developers.cloudflare.com/workers-ai/platform/limits/ |
| Gemini | モデルごと | プロジェクトごと（キーごとではない）・モデルごとに上限。https://ai.google.dev/gemini-api/docs/rate-limits |
| Groq | モデルごと | 組織ごと・モデルごとに上限（同じ組織のキーは共有）。https://console.groq.com/docs/rate-limits |
| Nvidia（build.nvidia.com） | 不明 | 公式の文書で共有かモデルごとか書かれていない（フォーラムでは毎分 40 回、モデル・使い方・混み具合による、という回答のみ）。featureUsage の limitShared_／limitSeparate_ で判断する |
| ハーネス経由・カスタムエンドポイント | 不明 | 同上 |
