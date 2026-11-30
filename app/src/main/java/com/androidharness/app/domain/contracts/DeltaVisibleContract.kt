package com.androidharness.app.domain.contracts
import com.androidharness.app.agent.events.AgentEvent

/**
 * ストリーミングイベントにおける delta（差分）と visible（累積全文）の取り扱い規約。
 *
 * 原則4（イベント契約の統一）に基づき、以下を定める:
 *
 * 1. AgentEvent.Text / AgentEvent.Thinking のデータは「今回のチャンク（delta）」のみを渡す。
 * 2. 累積全文（visible）は受信側（LiveRunState 等）で管理し、イベントに含めない。
 * 3. 発行側（AgentEngine）と受信側（RunManager）で delta/visible の意味を揃える。
 *
 * 既知の問題:
 *   AgentEngine.kt の answerText(delta) で、fileBlocks?.feed(delta) の結果を visible として
 *   AgentEvent.Text(visible) に渡していた事例がある。この規約により再発を防止する。
 */
object DeltaVisibleContract {

    /**
     * イベントに渡すべき値は delta のみ。
     * visible（累積全文）をイベントに含めてはならない。
     */
    const val EVENT_DATA_IS_DELTA_ONLY = true

    /**
     * 累積全文は受信側の LiveRunState.streamingText / streamingThinking で管理する。
     */
    const val ACCUMULATION_IS_RECEIVER_SIDE = true
}
