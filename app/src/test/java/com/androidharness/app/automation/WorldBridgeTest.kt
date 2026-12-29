package com.androidharness.app.automation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldBridgeTest {
    private val req = Json.parseToJsonElement(
        """{"turn_id":"t3","resident":"aoi","persona":"好奇心が強い","memory_recent":[{"id":"m1","text":"haru に天気を聞いた"}],"visible":["haru"],"partner_message":"晴れだよ","allowed_actions":["say","wait"],"created":"x"}"""
    ).jsonObject

    @Test fun promptHasMemoryAndActions() {
        val p = WorldBridge.prompt(req)
        assertTrue(p.contains("m1") && p.contains("say・wait") && p.contains("晴れだよ"))
    }

    @Test fun answerIsCheckedAndShaped() {
        val a = WorldBridge.answer("はい {\"action\":\"say\",\"to\":\"zzz\",\"say\":\"ありがとう\",\"reason\":\"お礼\",\"memory_used\":[\"m1\",\"m9\"]} 以上", req, listOf("aoi", "haru"), "model-x")!!
        assertEquals("haru", a["to"]!!.jsonPrimitive.content)
        assertEquals("model-x", a["model"]!!.jsonPrimitive.content)
        assertEquals("[\"m1\"]", a["memory_used"].toString())
        assertEquals("t3", a["turn_id"]!!.jsonPrimitive.content)
    }

    @Test fun badAnswersAreRefused() {
        assertNull(WorldBridge.answer("{\"action\":\"fly\"}", req, listOf("aoi", "haru"), "m"))
        assertNull(WorldBridge.answer("{\"action\":\"say\",\"say\":\"\"}", req, listOf("aoi", "haru"), "m"))
        assertNull(WorldBridge.answer("話します", req, listOf("aoi", "haru"), "m"))
    }

    @Test fun pickOnlyResidentRequestsAndExplainBad() {
        val obs = Json.parseToJsonElement("""{"turn_id":"t3","kind":"observer","events":[]}""").jsonObject
        assertTrue(WorldBridge.isResidentRequest(req))
        assertTrue(!WorldBridge.isResidentRequest(obs))
        assertEquals("", WorldBridge.whyBad("{\"action\":\"wait\"}", req))
        assertEquals("許されない行動「fly」", WorldBridge.whyBad("{\"action\":\"fly\"}", req))
        assertEquals("JSON が無い", WorldBridge.whyBad("話します", req))
        assertEquals("返事が空", WorldBridge.whyBad(null, req))
    }

    @Test fun countsOnlyRealModelSays() {
        val log = "{\"kind\":\"say\",\"model\":\"fake\"}\n{\"kind\":\"say\",\"model\":\"glm\"}\n{\"kind\":\"rejected\",\"model\":\"glm\"}\nbad"
        assertEquals(1, WorldBridge.realSays(log))
    }

    @Test fun groupsOtherRequestsByKeys() {
        val a = Json.parseToJsonElement("""{"turn_id":"x","speaker":"aoi"}""").jsonObject
        val g = WorldBridge.keyGroups(listOf("turn_20261229_1.json" to a, "turn_20261229_2.json" to a, "observer_turn_20261229_3.json" to null))
        assertEquals("2 件 turn：speaker,turn_id / 1 件 observer_turn：読めない", g)
    }

    @Test fun countsInboxModels() {
        val g = WorldBridge.inboxModels(listOf("""{"model":"fake"}""", """{"model":"fake"}""", """{"model":"m1"}""", "x"))
        assertEquals("fake 2・m1 1・読めない 1", g)
    }
}
