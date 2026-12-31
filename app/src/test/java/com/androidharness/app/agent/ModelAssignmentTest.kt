package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAssignmentTest {
    private fun c(m: String, s: Double, ok: Boolean = true, busy: Boolean = false) = ModelAssignment.Candidate("p-$m", m, s, ok, busy)

    @Test fun hardTaskRunsOnWeakModelWhileStrongUnavailable() {
        val all = listOf(c("strong", 0.9, ok = false), c("mid", 0.6, ok = false), c("weak", 0.3))
        // 12/29：強いモデルが使えない間は先送りせず、弱いモデルで始める
        assertEquals("weak", (ModelAssignment.choose(all, hard = true) as ModelAssignment.Choice.Pick).c.model)
        // 易しい作業はすぐ始める
        assertEquals("weak", (ModelAssignment.choose(all, hard = false) as ModelAssignment.Choice.Pick).c.model)
    }

    @Test fun prefersIdleProviderThenStrength() {
        val all = listOf(c("a", 0.9, busy = true), c("b", 0.7), c("c", 0.8))
        assertEquals("c", (ModelAssignment.choose(all, hard = false) as ModelAssignment.Choice.Pick).c.model)
    }

    @Test fun noneWhenNothingUsable() {
        assertTrue(ModelAssignment.choose(listOf(c("a", 0.9, ok = false)), hard = false) is ModelAssignment.Choice.None)
    }

    @Test fun avoidListExpires() {
        val now = 10 * ModelAvoid.TTL_MS
        val m = ModelAvoid.parse("h|kilo@${now - 1000};g|x@${now - ModelAvoid.TTL_MS - 1};bad", now)
        assertEquals(setOf("h|kilo"), m.keys)
    }

    @Test fun weakModelsAreUsedOnlyWhenNothingElseIsAvailable() {
        val weak = ModelAssignment.Candidate("p1", "weak", 0.9, available = true, busy = false, weak = true)
        val ok = ModelAssignment.Candidate("p2", "ok", 0.4, available = true, busy = true)
        assertEquals("ok", (ModelAssignment.choose(listOf(weak, ok), false) as ModelAssignment.Choice.Pick).c.model)
        assertEquals("weak", (ModelAssignment.choose(listOf(weak, ok.copy(available = false)), false) as ModelAssignment.Choice.Pick).c.model)
    }

    @Test fun startKindSeparatesHowTheAvoidedModelCameBack() {
        val av = setOf("p1|nemo")
        assertEquals(com.androidharness.app.automation.FeatureUsage.MODEL_AVOID_PRIMARY_SAME, ModelAvoid.startKind(av, "p1", "nemo", true, false))
        assertEquals(com.androidharness.app.automation.FeatureUsage.MODEL_AVOID_PICKED_SAME, ModelAvoid.startKind(av, "p1", "nemo", false, false))
        assertEquals(com.androidharness.app.automation.FeatureUsage.MODEL_AVOID_OTHER_PROVIDER_SAME_NAME, ModelAvoid.startKind(av, "p2", "nemo", false, false))
        assertEquals(com.androidharness.app.automation.FeatureUsage.MODEL_AVOID_HARNESS_AUTO, ModelAvoid.startKind(av, "h", "auto", false, true))
        assertEquals(com.androidharness.app.automation.FeatureUsage.MODEL_AVOID_OTHER, ModelAvoid.startKind(av, "p3", "glm", false, false))
    }

    @Test fun loopProneModelIsPickedLast() {
        val loopy = c("loopy", 0.9).copy(loopProne = true)
        val other = c("other", 0.5, busy = true)
        assertEquals("other", (ModelAssignment.choose(listOf(loopy, other), false) as ModelAssignment.Choice.Pick).c.model)
        assertTrue(ModelAssignment.wouldPickLoopProne(listOf(loopy, other), false))
        // 他に使えるものが無ければ打ち切りの多いモデルでも始める
        assertEquals("loopy", (ModelAssignment.choose(listOf(loopy, other.copy(available = false)), false) as ModelAssignment.Choice.Pick).c.model)
    }

    @Test fun loopProneNeedsEnoughRunsAndHighRate() {
        val runs = List(40) { ("a" to (it < 8)) } + List(100) { ("b" to (it < 2)) } + List(10) { ("c" to (it < 5)) }
        // 全体 15/150=10%。a は 20%（1.5 倍以上・10% 以上）、b は 2%、c は 50% だが回数不足
        assertEquals(setOf("a"), ModelAssignment.loopProne(runs))
        assertTrue(ModelAssignment.loopProne(emptyList()).isEmpty())
    }

    @Test fun verifyProneModelIsPickedAfterOthers() {
        val bad = ModelAssignment.Candidate("p1", "bad", 0.9, available = true, busy = false, verifyProne = true, running = 0)
        val ok = ModelAssignment.Candidate("p1", "ok", 0.5, available = true, busy = true, running = 2)
        assertEquals("ok", (ModelAssignment.choose(listOf(bad, ok), false) as ModelAssignment.Choice.Pick).c.model)
        assertTrue(ModelAssignment.wouldPickVerifyProne(listOf(bad, ok), false))
        // 他に使えるものが無ければ検証の不合格が多いモデルでも始める
        assertEquals("bad", (ModelAssignment.choose(listOf(bad, ok.copy(available = false)), false) as ModelAssignment.Choice.Pick).c.model)
        // 打ち切りの多いモデルより先に選ぶ
        val loopy = ok.copy(model = "loopy", loopProne = true)
        assertEquals("bad", (ModelAssignment.choose(listOf(bad, loopy), false) as ModelAssignment.Choice.Pick).c.model)
    }

    @Test fun verifyProneNeedsEnoughRunsAndHighRate() {
        val runs = List(24) { ("granite" to (it < 18)) } + List(200) { ("b" to (it < 20)) } + List(9) { ("c" to true) }
        // 全体 47/233≈20%。granite は 75%（2 倍以上・25% 以上）、b は 10%、c は 100% だが件数不足
        assertEquals(setOf("granite"), ModelAssignment.verifyProne(runs))
        assertTrue(ModelAssignment.verifyProne(emptyList()).isEmpty())
    }

    @Test fun spreadsToLessLoadedModelFirst() {
        val strongLoaded = ModelAssignment.Candidate("p1", "strong", 0.9, available = true, busy = true, running = 3)
        val weakerFree = ModelAssignment.Candidate("p1", "other", 0.6, available = true, busy = true, running = 0)
        val pick = ModelAssignment.choose(listOf(strongLoaded, weakerFree), hard = false)
        assertEquals("other", (pick as ModelAssignment.Choice.Pick).c.model)
    }

    @Test fun `動いている作業の少ない提供元のモデルを先に選ぶ`() {
        val crowded = ModelAssignment.Candidate("nvidia", "a", 0.9, available = true, busy = true, running = 0, providerRunning = 12)
        val spare = ModelAssignment.Candidate("gemini", "b", 0.6, available = true, busy = true, running = 1, providerRunning = 1)
        val pick = ModelAssignment.choose(listOf(crowded, spare), hard = false)
        assertEquals("b", (pick as ModelAssignment.Choice.Pick).c.model)
    }

    @Test fun `上限を共有する提供元の中では動いている数より強さで選ぶ`() {
        val strong = ModelAssignment.Candidate("or", "strong", 0.9, available = true, busy = true, running = 2, providerRunning = 2, sharedLimit = true)
        val weak = ModelAssignment.Candidate("or", "weak", 0.4, available = true, busy = true, running = 0, providerRunning = 2, sharedLimit = true)
        assertEquals("strong", (ModelAssignment.choose(listOf(weak, strong), hard = false) as ModelAssignment.Choice.Pick).c.model)
        val strongM = strong.copy(sharedLimit = false); val weakM = weak.copy(sharedLimit = false)
        assertEquals("weak", (ModelAssignment.choose(listOf(weakM, strongM), hard = false) as ModelAssignment.Choice.Pick).c.model)
    }

    @Test fun `公式で分かる提供元の上限のかかり方`() {
        assertEquals(com.androidharness.app.llm.ProviderLimitScope.Scope.SHARED, com.androidharness.app.llm.ProviderLimitScope.of("https://openrouter.ai/api/v1"))
        assertEquals(com.androidharness.app.llm.ProviderLimitScope.Scope.PER_MODEL, com.androidharness.app.llm.ProviderLimitScope.of("https://api.groq.com/openai/v1"))
        assertEquals(com.androidharness.app.llm.ProviderLimitScope.Scope.UNKNOWN, com.androidharness.app.llm.ProviderLimitScope.of("https://integrate.api.nvidia.com/v1"))
        assertEquals(com.androidharness.app.llm.ProviderLimitScope.Scope.SHARED, com.androidharness.app.llm.ProviderLimitScope.of("https://router.requesty.ai/v1"))
    }

    @Test fun `難しい作業は提供元の散らしより合格率を先に見る`() {
        val strongBusyProvider = ModelAssignment.Candidate("p1", "strong", 0.8, true, false, providerRunning = 3)
        val weakIdleProvider = ModelAssignment.Candidate("p2", "weak", 0.4, true, false, providerRunning = 0)
        assertEquals("strong", (ModelAssignment.choose(listOf(strongBusyProvider, weakIdleProvider), hard = true) as ModelAssignment.Choice.Pick).c.model)
        // 易しい作業は従来どおり空いている提供元へ
        assertEquals("weak", (ModelAssignment.choose(listOf(strongBusyProvider, weakIdleProvider), hard = false) as ModelAssignment.Choice.Pick).c.model)
    }

    @Test fun `成功 1 件のトークンが全体より 3 割以上多いモデルを後回しにする`() {
        val runs = List(10) { Triple("light", 100L, true) } + List(5) { Triple("heavy", 500L, true) } + List(5) { Triple("few", 9999L, false) }.take(3)
        // 全体：(1000+2500+29997)/15 ≈ 2233。heavy は 500/件 で軽い、few は 3 件で下限未満。
        assertEquals(emptySet<String>(), ModelAssignment.tokenHeavy(runs))
        val runs2 = List(10) { Triple("light", 100L, true) } + List(5) { Triple("heavy", 1000L, true) }
        // 全体 (1000+5000)/15 = 400。heavy は 1000/件 ≥ 800。
        assertEquals(setOf("heavy"), ModelAssignment.tokenHeavy(runs2))
        val all = listOf(c("heavy", 0.9).copy(tokenHeavy = true), c("light", 0.6))
        assertEquals("light", (ModelAssignment.choose(all, hard = false) as ModelAssignment.Choice.Pick).c.model)
        assertEquals("light", (ModelAssignment.choose(all, hard = true) as ModelAssignment.Choice.Pick).c.model)
        assertTrue(ModelAssignment.wouldPickTokenHeavy(all, hard = true))
    }
}
