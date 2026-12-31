package com.androidharness.app.automation

import com.androidharness.app.data.db.KnowledgeEntity
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class KnowledgeProfileTest {
    private fun k(id: String, text: String, type: String = "FACT", source: String = "OBSERVED", status: String = "ACTIVE", uses: Int = 0, ok: Int = 0) =
        KnowledgeEntity(id, type, text, "", "", source, 0.5, uses, ok, null, status, 0L, 0L)

    @Test fun misapplyRateIsUsesMinusSuccesses() {
        val all = listOf(k("a", "x", uses = 10, ok = 7), k("b", "y", uses = 10, ok = 10), k("c", "z", status = "SUSPECT", uses = 4, ok = 0))
        val m = KnowledgeProfile.misapply(all)
        assertEquals(7, m["all"]!!.jsonObject["missed"]!!.jsonPrimitive.int)
        assertEquals("29.2", m["all"]!!.jsonObject["rate"]!!.jsonPrimitive.content)
        assertEquals("15.0", m["byStatus"]!!.jsonObject["ACTIVE"]!!.jsonObject["rate"]!!.jsonPrimitive.content)
        assertEquals("100.0", m["byStatus"]!!.jsonObject["SUSPECT"]!!.jsonObject["rate"]!!.jsonPrimitive.content)
    }

    @Test fun shapesByMarks() {
        assertEquals("DEFINITION", KnowledgeProfile.shape(k("a", "中期目標とは長期目標の下の目標")))
        assertEquals("CALCULATION", KnowledgeProfile.shape(k("b", "3 + 4 を足すと 7")))
        assertEquals("PROCEDURE", KnowledgeProfile.shape(k("c", "まずテストを通してから直す")))
        assertEquals("GUESS", KnowledgeProfile.shape(k("d", "たぶん遅い", source = "INFERRED")))
        assertEquals("OTHER", KnowledgeProfile.shape(k("e", "event_bus.py がある")))
    }

    @Test fun countsAndShare() {
        val all = listOf(k("a", "x", uses = 9), k("b", "y", uses = 1), k("c", "z", status = "RETIRED", uses = 50))
        val p = KnowledgeProfile.build(all)
        assertEquals(3, p["total"]!!.jsonPrimitive.int)
        assertEquals(2, p["active"]!!.jsonPrimitive.int)
        assertEquals(2, p["activeUsed"]!!.jsonPrimitive.int)
        assertEquals("100.0", p["top10UseShare"]!!.jsonPrimitive.content)
        assertEquals(2, p["byTypeSourceStatus"]!!.jsonObject["FACT/OBSERVED/ACTIVE"]!!.jsonPrimitive.int)
    }

    @Test fun repeatsGroupSameTextIgnoringDigits() {
        val all = listOf(
            k("a", "選んだもの=モデルA 12:00", type = "DECISION", uses = 3),
            k("b", "選んだもの=モデルA 13:05", type = "DECISION", uses = 2),
            k("c", "選んだもの=モデルA 14:10", type = "DECISION", status = "RETIRED"),
            k("d", "選んだもの=モデルA", type = "FACT"),
            k("e", "別の知識"),
        )
        val r = KnowledgeProfile.repeats(all)
        assertEquals(1, r["groups"]!!.jsonPrimitive.int)
        assertEquals(3, r["entries"]!!.jsonPrimitive.int)
        assertEquals(true, r["top"]!!.jsonArray[0].jsonPrimitive.content.startsWith("3 件 使用 5 DECISION"))
    }
}
