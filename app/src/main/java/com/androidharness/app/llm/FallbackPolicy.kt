package com.androidharness.app.llm

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

@Serializable
data class FallbackTarget(val providerId: String, val model: String)

@Serializable
data class FallbackPolicy(
    val enabled: Boolean = false,
    val targets: List<FallbackTarget> = emptyList(),
    val retries: Int = 3,
    val sameProviderOnly: Boolean = false,
) {
    fun valid(): Boolean = retries in 0..5 && targets.size <= MAX_TARGETS &&
        targets.distinct().size == targets.size && targets.all {
            it.providerId.isNotBlank() && it.providerId.length <= 500 && it.model.isNotBlank() && it.model.length <= 500
        }
    companion object {
        // 無料のモデルを順に回すため、切り替え先を増やす（12/16）。
        // 12/21：使えるモデルを全部記録して順に使う（利用者の仕様）ため 40 まで。
        // 12/23：使えるモデル 60 のうち 40 しか切り替え先に入らず、その 40 が 1 日の上限に達すると、残り 20 があるのに
        // 作業も作業探しも「モデルが使えない」で止まっていた。全部入るように広げる。
        const val MAX_TARGETS = 200
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(raw: String?): FallbackPolicy = raw?.let {
            runCatching { json.decodeFromString(serializer(), it).also { policy -> require(policy.valid()) } }.getOrNull()
        } ?: FallbackPolicy()
        fun encode(policy: FallbackPolicy): String {
            require(policy.valid()) { "Choose up to four unique models and zero to five retries." }
            return json.encodeToString(serializer(), policy)
        }
    }
}

@Serializable
enum class FallbackMode { DEFAULT, CUSTOM, OFF }

/** Null preserves opt-in ChatGPT account rotation when no chain was configured. */
fun effectiveFallback(default: FallbackPolicy, mode: FallbackMode, custom: FallbackPolicy?): FallbackPolicy? = when (mode) {
    FallbackMode.DEFAULT -> default.takeIf { it.enabled && it.valid() }
    FallbackMode.CUSTOM -> custom?.takeIf { it.valid() } ?: FallbackPolicy()
    FallbackMode.OFF -> FallbackPolicy()
}

/** Run-owned consent; reread before switching so disabling routing takes effect immediately. */
class FallbackRun(val primary: ProviderConfig? = null, val policy: suspend () -> FallbackPolicy?) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<FallbackRun>
}

/**
 * 12/26 定期点検：打ち切り（返答の繰り返し・出力のループ）で終わった回の 8 割強が、途中の切り替え（混雑・上限で切り替え先へ）で
 * 来たモデルの回だった（loopStopSwitchedModel 35・新規 5）。始めのモデルの並びでは打ち切り・検証の不合格が多いモデルを後回しにしたが、
 * 途中の切り替え先は設定の順に回していた。切り替え先でも同じモデルを後回しにする（外さない：他に使えるものが無ければ使う）。
 * 中身は作業を始めるたびに [com.androidharness.app.agent.WorkResumptionManager] が直近 24 時間の記録から入れ直す。
 */
object FallbackDefer {
    @Volatile var models: Set<String> = emptySet()

    /** 後回しにするモデルを、並びの順を保ったまま後ろへ回す純粋な関数。 */
    fun order(targets: List<FallbackTarget>, prone: Set<String> = models): List<FallbackTarget> {
        if (prone.isEmpty()) return targets
        val (keep, later) = targets.partition { it.model !in prone }
        return keep + later
    }
}
