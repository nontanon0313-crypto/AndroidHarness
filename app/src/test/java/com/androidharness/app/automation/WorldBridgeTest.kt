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

    @Test fun countsOnlyRealModelSays() {
        val log = "{\"kind\":\"say\",\"model\":\"fake\"}\n{\"kind\":\"say\",\"model\":\"glm\"}\n{\"kind\":\"rejected\",\"model\":\"glm\"}\nbad"
        assertEquals(1, WorldBridge.realSays(log))
    }
}
