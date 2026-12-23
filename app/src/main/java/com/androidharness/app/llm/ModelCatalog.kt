package com.androidharness.app.llm

import com.androidharness.app.llm.jsonArrayOrAbsent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * One entry of a provider's model catalog. [reasoning] is a tri-state:
 * true/false when the endpoint reports capability (e.g. OpenRouter's
 * `supported_parameters`), null when unknown, the UI then falls back to
 * [reasoningCapable] id heuristics.
 */
@Serializable
data class ModelEntry(
    val id: String,
    val reasoning: Boolean? = null,
    val contextTokens: Long? = null,
    val custom: Boolean = false,
    val note: String? = null,
    val displayName: String? = null,
    val reasoningEfforts: List<String>? = null,
    val defaultReasoningEffort: String? = null,
    /** Distinguishes Gemini's reported thinking field from older cached family-name guesses. */
    val reasoningReported: Boolean = false,
    /** Explicit catalog metadata only. Null means this connection did not report it. */
    val tools: Boolean? = null,
    val imageInput: Boolean? = null,
)

/** Family-based thinking-capability hint for endpoints that don't report it. */
fun reasoningCapable(modelId: String): Boolean {
    val m = modelId.lowercase()
    return Regex(
        "(^|/)(o[1345]([-.]|$)|gpt-5)" +                 // OpenAI reasoning families
            "|deepseek-(r1|reasoner)|deepseek-v[4-9]" +   // DeepSeek reasoners / v4+
            "|claude" +                                   // Claude 3.7+ all support thinking
            "|gemini-[23]\\.[0-9]" +                      // Gemini 2.x/3.x flash/pro
            "|qwen3|glm-[45]|minimax-m2|nemotron|hy3|kimi-latest|k2",
    ).containsMatchIn(m)
}

/**
 * Family-based vision-capability heuristic.
 * Returns false for models known to reject multimodal/image input payloads.
 */
fun visionCapable(modelId: String): Boolean {
    val m = modelId.lowercase()
    if (m.contains("-vl") || m.contains("vision") || m.contains("omni") || m.contains("4o") ||
        m.contains("gemini") || m.contains("claude") || m.contains("gpt-4-turbo") ||
        // V4 Pro is text-only; only the Flash variants support image input.
        m.contains("deepseek-v4-flash") || m.contains("deepseek-v4.1-flash")
    ) {
        return true
    }
    return !Regex(
        "(^|/)(deepseek-(chat|coder|r1|reasoner|v[0-9])|qwen.*coder|o1-mini|codellama|mistral-(tiny|small|embed)|llama-.*-(?!.*vision))",
    ).containsMatchIn(m)
}

/** Fetches the model catalog from a provider, also doubles as a connection test. */
object ModelCatalog {

    @Volatile var chatGptModels: (suspend (String) -> List<ModelEntry>)? = null

    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    sealed interface Result {
        data class Models(val models: List<ModelEntry>, val latencyMs: Long) : Result
        data class Failed(val message: String, val status: Int? = null) : Result
    }

    suspend fun listModels(config: ProviderConfig, apiKey: String, httpClient: OkHttpClient = client): Result =
        withContext(Dispatchers.IO) {
            if (com.androidharness.app.chatgpt.ChatGptProtocol.isProvider(config.id)) {
                return@withContext try {
                    Result.Models(checkNotNull(chatGptModels) { "Connect ChatGPT in Settings > Connected accounts." }(config.id), 0)
                } catch (e: kotlinx.coroutines.CancellationException) { throw e
                } catch (e: Exception) { Result.Failed(e.message ?: "Could not refresh ChatGPT models.") }
            }
            if (com.androidharness.app.local.LocalModelCatalog.isLocal(config.id)) {
                return@withContext Result.Models(listOf(ModelEntry(config.model, note = "On-device · tools and vision depend on model and projector")), 0)
            }
            val started = System.currentTimeMillis()
            try {
                val request = buildRequest(config, apiKey)
                ProviderHeaders.client(config, httpClient).newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@use Result.Failed("HTTP ${resp.code}: ${resp.message}", resp.code)
                    }
                    val body = resp.body?.string() ?: return@use Result.Failed("Empty response")
                    val entries = if (config.id == HarnessProvider.ID) HarnessProvider.parseKiloCatalog(body)
                        else parseCatalog(config.type, body)
                    Result.Models(entries, System.currentTimeMillis() - started)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.Failed(e.message ?: "Connection failed")
            }
        }

    internal fun buildRequest(config: ProviderConfig, apiKey: String): Request {
        if (config.id == HarnessProvider.ID) return Request.Builder()
            .url(HarnessProvider.KILO_BASE_URL + "/models")
            .header("User-Agent", HarnessProvider.USER_AGENT).build()
        val authed = apiKey.isNotBlank() && apiKey != OpenAiCompatProvider.LOCAL_KEY
        val (url, requestBuilder) = when (config.type) {
            // Responses is OpenAI-only; its model listing is identical.
            ProviderType.OPENAI_COMPAT, ProviderType.OPENAI_RESPONSES ->
                (cloudflareModelsUrl(config.baseUrl) ?: (config.baseUrl.trimEnd('/') + "/models")) to
                    Request.Builder().apply { if (authed) header("Authorization", "Bearer $apiKey") }

            ProviderType.ANTHROPIC -> config.baseUrl.trimEnd('/') + "/v1/models" to
                Request.Builder()
                    .apply { if (authed) header("x-api-key", apiKey) }
                    .header("anthropic-version", "2023-06-01")

            ProviderType.GEMINI ->
                config.baseUrl.trimEnd('/') + "/models" to
                    Request.Builder().apply { if (authed) header("x-goog-api-key", apiKey) }
        }
        val rawRequest = requestBuilder.url(url).build()
        val request = when {
            config.id == HarnessProvider.ID -> HarnessProvider.anonymous(rawRequest)
            HarnessProvider.isOpenCode(config) -> HarnessProvider.withSession(rawRequest.newBuilder(), null).build()
            else -> rawRequest
        }
        return ProviderHeaders.apply(request.newBuilder(), config).build()
    }

    /**
     * Cloudflare Workers AI の OpenAI 互換の入口（…/accounts/<id>/ai/v1）には /models が無く 405 になる（12/22 利用者の報告）。
     * 代わりに同じキーで使えるモデル検索（…/ai/models/search）から、文章を作るモデルを取る。
     */
    internal fun cloudflareModelsUrl(baseUrl: String): String? {
        val m = Regex("""^(https://api\.cloudflare\.com/client/v4/accounts/[^/]+/ai)(/v1)?/?$""").find(baseUrl.trim()) ?: return null
        return m.groupValues[1] + "/models/search?task=Text%20Generation&per_page=100"
    }

    /** Pure parser, unit-testable without HTTP. */
    internal fun parseCatalog(type: ProviderType, body: String): List<ModelEntry> {
        val parsed = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return emptyList()
        // 12/23：一覧を {"data":[…]} ではなく配列そのもので返す提供元がある（EmpirioLabs でモデルが 1 件も取れなかった）。
        val root = (parsed as? kotlinx.serialization.json.JsonArray)?.let { JsonObject(mapOf("data" to it)) }
            ?: (parsed as? JsonObject) ?: return emptyList()
        // Cloudflare のモデル検索：{"result":[{"name":"@cf/openai/gpt-oss-120b",…}],"success":true}
        if (root["data"] == null && root["models"] == null) root["result"]?.jsonArrayOrAbsent()?.let { arr ->
            return arr.mapNotNull { el ->
                ((el as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { ModelEntry(it) }
            }.sortedBy { it.id }
        }
        return when (type) {
            ProviderType.OPENAI_COMPAT, ProviderType.OPENAI_RESPONSES, ProviderType.ANTHROPIC ->
                root["data"]?.jsonArrayOrAbsent()?.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val id = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }
                        ?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val effort = obj["effort"] as? JsonObject
                    val efforts = reportedEfforts(effort?.get("supported_levels")
                        ?: obj["supported_reasoning_efforts"] ?: obj["supported_reasoning_levels"])
                    val defaultEffort = ((effort?.get("default_level") ?: obj["default_reasoning_effort"]
                        ?: obj["default_reasoning_level"]) as? JsonPrimitive)?.takeIf { it.isString }
                        ?.content?.trim()?.lowercase(java.util.Locale.ROOT)?.takeIf { it in efforts.orEmpty() }
                    // OpenRouter-style capability reporting; absent elsewhere.
                    val reasoning = (obj["reasoning"] as? JsonPrimitive)?.booleanOrNull
                        ?: (obj["capabilities"]?.jsonObjectOrAbsent()?.get("reasoning") as? JsonPrimitive)?.booleanOrNull
                        ?: efforts?.any { it !in setOf("none", "disabled", "off") }
                        ?: obj["supported_parameters"]?.jsonArrayOrAbsent()?.let { params ->
                        params.any { p ->
                            (p as? JsonPrimitive)?.contentOrNull?.contains("reasoning") == true
                        }
                    }
                    // llm7 reports {"tokens":400000,"chars":null} rather than
                    // a scalar context_window. Unknown metadata must not block setup.
                    val window = obj["context_window"]
                    val ctx = sequenceOf(obj["context_length"], obj["max_tokens"], window,
                        window.jsonObjectOrAbsent()?.get("tokens"))
                        .mapNotNull { (it as? JsonPrimitive)?.longOrNull }.firstOrNull()
                    ModelEntry(id, reasoning, ctx,
                        reasoningEfforts = efforts, defaultReasoningEffort = defaultEffort,
                        reasoningReported = efforts != null,
                        tools = reportedTools(obj), imageInput = reportedImageInput(obj))
                } ?: emptyList()

            ProviderType.GEMINI ->
                root["models"]?.jsonArrayOrAbsent()?.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val name = (obj["name"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                        ?.removePrefix("models/")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val thinking = (obj["thinking"] as? JsonPrimitive)?.booleanOrNull
                    ModelEntry(name, reasoning = thinking, reasoningReported = thinking != null)
                } ?: emptyList()
        }.sortedBy { it.id }
    }

    private fun reportedEfforts(value: JsonElement?): List<String>? {
        val array = value as? JsonArray ?: return null
        if (array.size > 16) return null
        val names = array.map { item ->
            val name = ((if (item is JsonObject) item["effort"] else item) as? JsonPrimitive)
                ?.takeIf { it.isString }?.content?.trim() ?: return null
            if (name.isBlank() || name.length > 32 || name.any(Char::isISOControl)) return null
            name.lowercase(java.util.Locale.ROOT)
        }
        return names.distinct()
    }

    internal fun reportedTools(obj: JsonObject): Boolean? {
        val parameters = obj["supported_parameters"] as? JsonArray ?: return null
        if (parameters.any { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content == "tools" }) return true
        return false.takeIf { parameters.all { it is JsonPrimitive && it.isString } }
    }

    internal fun reportedImageInput(obj: JsonObject): Boolean? = inputImages(
        (obj["architecture"] as? JsonObject)?.get("input_modalities"),
    )

    internal fun inputImages(value: JsonElement?): Boolean? {
        val modalities = value as? JsonArray ?: return null
        if (modalities.any { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content == "image" }) return true
        return false.takeIf { modalities.all { it is JsonPrimitive && it.isString } }
    }
}
