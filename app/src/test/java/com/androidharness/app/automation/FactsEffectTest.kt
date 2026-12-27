package com.androidharness.app.automation

import com.androidharness.app.agent.ConfirmedFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 確定した事実の区切りあり・対照群の比べ方（FactsEffect）を確かめる。 */
class FactsEffectTest {
    private fun e(id: String, created: Long, ok: Boolean, first: Boolean, tokens: Long = 100, minutes: Long = 2) =
        FactsEffect.E(id, "集計の関数を作る", null, created, ok, first, tokens, minutes)

    /** 対照群に当たる id と当たらない id を見つける。 */
    private fun ids(control: Boolean, n: Int): List<String> =
        generateSequence(0) { it + 1 }.map { "t$it" }.filter { ConfirmedFacts.isControl(it) == control }.take(n).toList()

    @Test fun splitsByControlAndDropsOldTasks() {
        val g = ids(false, 3); val c = ids(true, 2)
        val list = listOf(e(g[0], 10, true, true), e(g[1], 10, true, false), e(g[2], 5, true, true),
            e(c[0], 10, false, false), e(c[1], 10, true, true))
        val (given, control) = FactsEffect.split(list, since = 10)
        assertEquals(2, given.size)
        assertEquals(2, control.size)
        val gg = FactsEffect.group(given)
        assertEquals(50.0, gg.firstPassRate(), 0.01)
        assertEquals(100L, gg.tokensPerSuccess())
        val cc = FactsEffect.group(control)
        assertEquals(50.0, cc.successRate(), 0.01)
        assertEquals(4.0, cc.minutesPerSuccess()!!, 0.01)  // 失敗した回の分も含めて成功 1 件で割る
    }

    @Test fun emptyGroupHasNoPerSuccessValues() {
        val g = FactsEffect.group(emptyList())
        assertEquals(0.0, g.firstPassRate(), 0.01)
        assertNull(g.tokensPerSuccess())
    }

    @Test fun jsonHasGivenControlAndStages() {
        val list = ids(false, 2).map { e(it, 10, true, true) } + ids(true, 1).map { e(it, 10, true, false) }
        val j = FactsEffect.json(list, since = 0)
        assertEquals("2", j["given"]!!.let { (it as kotlinx.serialization.json.JsonObject)["n"].toString() })
        assertEquals(true, (j["byStage"] as kotlinx.serialization.json.JsonObject).isNotEmpty())
    }
}
